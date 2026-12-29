package app.kobuggi.hyuabot.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.MapPageQuery
import app.kobuggi.hyuabot.MapPageSearchQuery
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.commuter.GeoPoint
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 시트 안 검색 상태. 입력이 없으면 [Idle], 건물 목록을 보여 준다. */
sealed interface MapSearchState {
    data object Idle : MapSearchState
    data object Loading : MapSearchState
    data class Done(val results: MapSearchResults) : MapSearchState
    data object Failed : MapSearchState
}

data class MapUiState(
    val mode: MapMode = MapMode.Browse,
    /** 지도에 보이는 영역의 건물. 조회에 실패해도 이전 값을 그대로 둔다. */
    val buildings: List<MapBuilding> = emptyList(),
    /** 처음 건물을 불러오는 중(검색 바 오른쪽 스피너). */
    val loadingBuildings: Boolean = true,
    /** 선택한 건물. 영역 밖으로 나가도 핀을 유지한다. 결과 모드에서는 결과가 속한 건물. */
    val selected: MapBuilding? = null,
    val query: String = "",
    val search: MapSearchState = MapSearchState.Idle,
    val result: RoomItem? = null,
    /** 목록의 큰 단계(둘러보기에서 시트를 위로 끈 상태). */
    val listExpanded: Boolean = false,
    val guideOpen: Boolean = false,
    /** 강의실 보기 시트. 안내 시트처럼 모드가 아니라 위에 겹친다. */
    val roomsOpen: Boolean = false,
    /** 모든 건물과 강의실. 받기 전 · 받지 못했으면 null이고, 그동안 검색은 서버 검색을 쓴다. */
    val catalog: List<CatalogBuilding>? = null,
    /** 저장된 최근 검색(새것부터). 그릴 때 건물 목록에서 찾는다. */
    val recents: List<MapRecent> = emptyList(),
    val camera: CameraRequest? = null,
    /** 마지막으로 확인한 내 위치. 있으면 지도에 파란 점으로 보인다. */
    val userLocation: GeoPoint? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val catalogStore: MapBuildingCatalog,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    /** 화면을 다시 만들 때 같은 자리에서 시작하도록 마지막 카메라를 기억한다. */
    var lastCamera: CameraPosition? = null
        private set

    private val regionGate = RequestGate()
    private var regionJob: Job? = null
    private var lastRegion: DoubleArray? = null
    private var cameraSeq = 0L

    /** 디버그 픽스처가 상태를 정해 둔 동안은 서버 조회로 덮어쓰지 않는다. */
    private var isFixture = false

    /** 문의하기에서 '지도 보기'로 열었다: 사무실 핀 하나만 보여 주고, 둘러보기로 나가기 전까지 건물을 조회하지 않는다. */
    private var focusOnly = false
    private var focusHandled = false
    private val searchRequests = MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        // 검색어는 300ms 쉬었다가 조회하고, 새 검색어가 오면 이전 요청은 취소한다(마지막 요청만 반영).
        viewModelScope.launch {
            searchRequests.debounce(MapLogic.SEARCH_DEBOUNCE_MS).collectLatest { runSearch(it) }
        }
        viewModelScope.launch {
            catalogStore.buildings.collect { if (it != null) onCatalog(it) }
        }
        viewModelScope.launch {
            userPreferencesRepository.mapRecentSearches.collect { text ->
                if (!isFixture) _state.update { it.copy(recents = MapCatalogLogic.decodeRecents(text)) }
            }
        }
    }

    /** 디버그 전용: 디자인 보드의 상태([MapFixture])를 그대로 보여 준다. */
    fun applyFixture(fixture: MapUiState) {
        isFixture = true
        _state.value = fixture
    }

    /** 셔틀버스 사무실 한 곳만 지도에 띄운다. */
    fun focusOffice(name: String, latitude: Double, longitude: Double) {
        // 화면을 다시 만들어도 한 번만: 사용자가 이미 둘러보기로 나왔다면 다시 사무실만 보이게 하지 않는다.
        if (focusHandled) return
        focusHandled = true
        focusOnly = true
        _state.update {
            it.copy(
                mode = MapMode.Building,
                buildings = emptyList(),
                loadingBuildings = false,
                selected = MapBuilding(name, latitude, longitude, null, standalone = true),
                camera = nextCamera(latitude, longitude, MapLogic.RESULT_ZOOM),
            )
        }
    }

    // ───────────── 건물 목록 (모든 건물과 강의실) ─────────────

    /** 지도 화면이 뜰 때마다 부른다. 목록이 없거나 오래됐을 때만 받는다. */
    fun loadCatalog() {
        if (isFixture) return
        viewModelScope.launch { catalogStore.refreshIfNeeded() }
    }

    /** 건물 목록이 도착했다. 검색 중이면 기다리던 서버 검색을 버리고 기기 안 검색으로 바꾼다. */
    private fun onCatalog(catalog: List<CatalogBuilding>) {
        if (isFixture) return
        _state.update {
            it.copy(catalog = catalog, search = if (it.mode == MapMode.Searching) searchState(it.query, catalog) else it.search)
        }
        searchRequests.tryEmit("")
    }

    // ───────────── 건물 (보이는 영역) ─────────────

    /** 카메라가 멈출 때마다 부른다. 결과·검색 모드에서는 조회하지 않고, 영역이 쓸 만할 때만 조회한다. */
    fun onCameraIdle(north: Double, south: Double, west: Double, east: Double, camera: CameraPosition) {
        lastCamera = camera
        lastRegion = doubleArrayOf(north, south, west, east)
        if (isFixture || focusOnly) return
        if (_state.value.mode == MapMode.Result || _state.value.mode == MapMode.Searching) return
        fetchBuildings()
    }

    private fun fetchBuildings() {
        val region = lastRegion ?: return
        if (!MapLogic.isRegionUsable(region[0], region[1], region[2], region[3])) return
        val token = regionGate.begin()
        regionJob?.cancel()
        regionJob = viewModelScope.launch {
            val response = apolloClient.query(MapPageQuery(region[0], region[1], region[2], region[3]))
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
            if (!regionGate.isCurrent(token)) return@launch
            val data = response.data?.building
            if (response.exception != null || data == null) {
                // 실패해도 캐시된 핀은 그대로 두고 오류 화면은 띄우지 않는다.
                _state.update { it.copy(loadingBuildings = false) }
            } else {
                val buildings = data.map { MapBuilding(it.name, it.latitude, it.longitude, it.url) }
                _state.update { it.copy(buildings = buildings, loadingBuildings = false) }
            }
        }
    }

    // ───────────── 검색 ─────────────

    fun onSearchFocus() {
        val current = _state.value
        if (current.mode == MapMode.Searching) return
        regionGate.invalidate()
        _state.update {
            it.copy(
                mode = MapMode.Searching,
                listExpanded = true,
                result = null,
                selected = null,
                search = searchState(it.query, it.catalog),
            )
        }
        if (current.catalog == null && MapLogic.isSearchVisible(current.query)) searchRequests.tryEmit(current.query)
    }

    /** 건물 목록이 있으면 기다리지 않고 바로 찾고, 없으면 서버 검색을 기다린다. */
    private fun searchState(query: String, catalog: List<CatalogBuilding>?): MapSearchState = when {
        !MapLogic.isSearchVisible(query) -> MapSearchState.Idle
        catalog != null -> MapSearchState.Done(MapCatalogLogic.search(query, catalog))
        else -> MapSearchState.Loading
    }

    fun onQueryChange(text: String) {
        _state.update {
            it.copy(
                query = text,
                mode = if (it.mode == MapMode.Result || it.mode == MapMode.Building) MapMode.Searching else it.mode,
                search = searchState(text, it.catalog),
            )
        }
        // 건물 목록이 있으면 서버 검색은 하지 않는다(빈 값은 기다리던 요청만 취소한다).
        searchRequests.tryEmit(if (_state.value.catalog == null) text else "")
    }

    fun retrySearch() {
        val query = _state.value.query
        // 건물 목록을 받지 못해 서버 검색으로 돌아간 것이므로 목록도 다시 받아 본다.
        loadCatalog()
        if (!MapLogic.isSearchVisible(query)) return
        _state.update { it.copy(search = searchState(query, it.catalog)) }
        if (_state.value.catalog == null) searchRequests.tryEmit(query)
    }

    private suspend fun runSearch(keyword: String) {
        if (!MapLogic.isSearchVisible(keyword)) return
        val response = apolloClient.query(MapPageSearchQuery(keyword)).fetchPolicy(FetchPolicy.CacheFirst).execute()
        val current = _state.value
        // 검색을 끝냈거나 검색어가 바뀐 뒤의 응답, 그사이 건물 목록이 도착해 기기 안에서 찾은 뒤의 응답은 버린다.
        if (current.mode != MapMode.Searching || current.query != keyword || current.catalog != null) return
        val data = response.data?.building
        if (response.exception != null || data == null) {
            _state.update { it.copy(search = MapSearchState.Failed) }
            return
        }
        val buildings = data.map { MapBuilding(it.name, it.latitude, it.longitude, it.url) }
        val rooms = data.flatMap { building ->
            building.rooms.map { room ->
                RoomItem(room.name, room.number, building.name, building.latitude, building.longitude, building.url)
            }
        }
        _state.update { it.copy(search = MapSearchState.Done(MapLogic.searchResults(keyword, buildings, rooms))) }
    }

    /** '취소': 검색어를 지우고 둘러보기의 작은 단계로 돌아간다. */
    fun cancelSearch() {
        focusOnly = false
        _state.update {
            it.copy(
                mode = MapMode.Browse,
                query = "",
                search = MapSearchState.Idle,
                result = null,
                selected = null,
                listExpanded = false,
            )
        }
        searchRequests.tryEmit("")
        fetchBuildings()
    }

    /** 지우기: 검색어만 지운다. 결과 모드에서는 둘러보기로 돌아간다. */
    fun clearQuery() {
        if (_state.value.mode == MapMode.Result) {
            showAllBuildings()
            return
        }
        _state.update { it.copy(query = "", search = MapSearchState.Idle) }
        searchRequests.tryEmit("")
    }

    // ───────────── 선택 ─────────────

    /**
     * 핀·목록 행·건물 검색 결과를 눌렀다. [moveCamera]면 줌은 두고 중심만 옮긴다.
     * [fromSearch]는 검색 결과 · 최근 검색에서 고른 것으로, 최근 검색에 남긴다(핀 · 둘러보기 목록은 남기지 않는다).
     */
    fun selectBuilding(building: MapBuilding, moveCamera: Boolean, fromSearch: Boolean = false) {
        if (fromSearch) addRecent(MapCatalogLogic.recentOf(building.name, null, _state.value.catalog))
        _state.update {
            it.copy(
                mode = MapMode.Building,
                selected = building,
                result = null,
                // 검색에서 고른 건물은 닫으면 작은 단계로 돌아간다(목록에서 고른 건물은 펼친 목록으로 돌아간다).
                listExpanded = if (it.mode == MapMode.Searching) false else it.listExpanded,
                query = "",
                search = MapSearchState.Idle,
                camera = if (moveCamera) nextCamera(building.latitude, building.longitude, null) else it.camera,
            )
        }
        searchRequests.tryEmit("")
    }

    fun deselect() {
        val wasFocus = focusOnly
        focusOnly = false
        if (wasFocus) fetchBuildings()
        _state.update { it.copy(mode = MapMode.Browse, selected = null, result = null, query = "", search = MapSearchState.Idle) }
    }

    /** 강의실 검색 결과 · 최근 검색 · 강의실 보기의 강의실을 눌렀다: 검색 바에 호수, 시트에 결과 블록, 핀 하나. */
    fun selectResult(room: RoomItem) {
        addRecent(MapCatalogLogic.recentOf(room.building, room.number, _state.value.catalog))
        _state.update {
            it.copy(
                mode = MapMode.Result,
                result = room,
                roomsOpen = false,
                listExpanded = false,
                selected = MapBuilding(room.building, room.latitude, room.longitude, room.url),
                query = room.number,
                search = MapSearchState.Idle,
                camera = nextCamera(room.latitude, room.longitude, MapLogic.RESULT_ZOOM),
            )
        }
        searchRequests.tryEmit("")
    }

    /** 결과 닫기·'전체 건물 보기': 둘러보기로 돌아가 묶음 핀을 다시 계산한다. */
    fun showAllBuildings() {
        focusOnly = false
        _state.update { it.copy(mode = MapMode.Browse, result = null, selected = null, query = "", search = MapSearchState.Idle) }
        searchRequests.tryEmit("")
        fetchBuildings()
    }

    /** 내 위치 버튼: 위치를 얻었으면 그곳으로(줌은 그대로), 얻지 못했으면(권한 없음·신호 없음) 캠퍼스 중심으로 옮긴다. */
    fun showMyLocation(location: GeoPoint?) {
        if (location == null) {
            val target = MapLogic.recenterTarget(null)
            _state.update { it.copy(camera = nextCamera(target.latitude, target.longitude, target.zoom)) }
        } else {
            _state.update { it.copy(userLocation = location, camera = nextCamera(location.latitude, location.longitude, null)) }
        }
    }

    fun setListExpanded(expanded: Boolean) {
        _state.update { if (it.listExpanded == expanded || it.mode != MapMode.Browse) it else it.copy(listExpanded = expanded) }
    }

    // ───────────── 안내 시트 ─────────────

    fun openGuide() {
        val current = _state.value
        if (MapCatalogLogic.selectionInfo(current.selected, current.catalog).guideUrl == null) return
        _state.update { it.copy(guideOpen = true) }
    }

    fun closeGuide() {
        _state.update { it.copy(guideOpen = false) }
    }

    // ───────────── 강의실 보기 시트 ─────────────

    fun openRooms() {
        val current = _state.value
        if (!MapCatalogLogic.selectionInfo(current.selected, current.catalog).roomsEnabled) return
        _state.update { it.copy(roomsOpen = true) }
    }

    fun closeRooms() {
        _state.update { it.copy(roomsOpen = false) }
    }

    // ───────────── 최근 검색 ─────────────

    /** 건물 목록에서 찾지 못한 것(null)은 남기지 않는다. 디버그 픽스처에서는 저장하지 않고 화면에만 반영한다. */
    private fun addRecent(recent: MapRecent?) {
        if (recent == null) return
        if (isFixture) {
            _state.update { it.copy(recents = MapCatalogLogic.addRecent(it.recents, recent)) }
            return
        }
        viewModelScope.launch {
            userPreferencesRepository.updateMapRecentSearches { text ->
                MapCatalogLogic.encodeRecents(MapCatalogLogic.addRecent(MapCatalogLogic.decodeRecents(text), recent))
            }
        }
    }

    /** '전체 삭제'. */
    fun clearRecents() {
        if (isFixture) {
            _state.update { it.copy(recents = emptyList()) }
            return
        }
        viewModelScope.launch { userPreferencesRepository.clearMapRecentSearches() }
    }

    /** 지도가 카메라 요청을 실행했다. 화면을 다시 만들 때 같은 요청이 되풀이되지 않게 비운다. */
    fun consumeCamera(id: Long) {
        _state.update { if (it.camera?.id == id) it.copy(camera = null) else it }
    }

    private fun nextCamera(latitude: Double, longitude: Double, zoom: Double?): CameraRequest {
        cameraSeq += 1
        return CameraRequest(cameraSeq, latitude, longitude, zoom)
    }
}
