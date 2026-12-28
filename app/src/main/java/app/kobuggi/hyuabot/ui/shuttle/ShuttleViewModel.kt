package app.kobuggi.hyuabot.ui.shuttle

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.ShuttleRealtimePageQuery
import app.kobuggi.hyuabot.service.ShuttlePresenceService
import app.kobuggi.hyuabot.service.alarm.ShuttleAlarmService
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.shuttle.ShuttleRepository
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.type.BusRouteStopInput
import app.kobuggi.hyuabot.type.ShuttleLimitInput
import app.kobuggi.hyuabot.type.ShuttleStopInput
import app.kobuggi.hyuabot.type.SubwayStationInput
import app.kobuggi.hyuabot.ui.home.HomeSubwayTransferDestination
import app.kobuggi.hyuabot.ui.shuttle.initialstop.ShuttleGeoCoordinate
import app.kobuggi.hyuabot.ui.shuttle.initialstop.ShuttleInitialStopResolver
import app.kobuggi.hyuabot.ui.shuttle.initialstop.ShuttleInitialStopRuleCandidate
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleAlternativeDisplayMode
import app.kobuggi.hyuabot.ui.shuttle.realtime.ShuttleRequestSelection
import app.kobuggi.hyuabot.util.TransitRow
import app.kobuggi.hyuabot.util.buildShuttleConnectionRows
import app.kobuggi.hyuabot.util.currentShuttleWeekday
import app.kobuggi.hyuabot.util.shuttleBusLogReferenceDates
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDateTime
import java.util.Locale
import javax.inject.Inject
import kotlin.math.sqrt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 화면이 보는 대상: 정류장, 또는 즐겨찾기 탭이면 [favorites](비어 있지 않음). */
private data class ShuttleView(val stop: ShuttleStop, val favorites: List<ShuttleFavorite>?)

/** 위치로 정류장을 고를 때 쓰는 정류장 좌표. */
private data class ShuttleStopPoint(val stop: ShuttleStop, val latitude: Double, val longitude: Double)

/** 갈아타기 계산에 쓰는 응답 원본. 방면 묶음 항목을 (정류장, 방면, seq)로 찾는다. */
private data class ShuttleTransferPayload(
    val data: ShuttleRealtimePageQuery.Data,
    val entries: Map<Triple<String, String, Int>, ShuttleRealtimePageQuery.Entry>,
)

// data class: 같은 응답을 다시 받으면 feedState가 같은 값이라 화면 상태가 다시 나가지 않는다(Apollo 모델도 data class).
private data class ShuttleFeed(
    val stops: Map<ShuttleStop, ShuttleStopFeed>,
    val alts: Map<ShuttleAltSlot, List<ShuttleAltRow>>,
    /** 서버가 운행일을 운휴(`holiday.type == "halt"`)로 알려 줬는가. */
    val halted: Boolean,
    val notices: List<ShuttleNotice>,
    /** 응답 원본 그대로. 만료 · 밤낮은 화면 상태를 만들 때(매 틱) 판단한다. */
    val weather: ShuttleRealtimePageQuery.HomeWeather?,
    val locations: Map<String, ShuttleLatLng>,
    val transfer: ShuttleTransferPayload,
)

private sealed interface FeedState {
    data object Loading : FeedState

    data object Failed : FeedState

    data class Loaded(val feed: ShuttleFeed, val stale: Boolean) : FeedState
}

/** 방면 묶음 항목의 Apollo 원본으로 갈아타기 행을 만든다(기존 [buildShuttleConnectionRows]). 한대앞 · 예술인 방면만 보인다. */
private data class ApolloTransferSource(
    private val payload: ShuttleTransferPayload,
    private val settings: ShuttleSettings,
) : ShuttleTransferSource {
    override fun rows(context: Context, row: ShuttleRow): List<TransitRow> {
        val direction = row.direction ?: return emptyList()
        if (direction != ShuttleDirection.Station && direction != ShuttleDirection.Terminal) return emptyList()
        val entry = payload.entries[Triple(row.stop.id, direction.key, row.trip.seq)] ?: return emptyList()
        return buildShuttleConnectionRows(
            context, row.stop.id, direction.key, entry, payload.data,
            settings.showBus, settings.showSubway, settings.subwayDestination,
        )
    }
}

/**
 * 셔틀 탭 상태. 하루치 응답을 받아 두고, 선택한 정류장 · 설정 · 현재 시각이 바뀔 때마다 [ShuttleDisplayLogic]으로 화면 모델을 다시 만든다.
 * 10초 갱신과 presence는 화면이 보이는 동안(STARTED)에만 호스트가 [fetch] · [trackPresence]를 돌린다.
 */
@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
internal class ShuttleViewModel @Inject constructor(
    private val preferences: UserPreferencesRepository,
    private val repository: ShuttleRepository,
    private val presenceService: ShuttlePresenceService,
) : ViewModel() {
    private val _settings = MutableStateFlow(ShuttleSettings())
    val settings: StateFlow<ShuttleSettings> = _settings.asStateFlow()

    private val _selectedStop = MutableStateFlow(lastStop)
    val selectedStop: StateFlow<ShuttleStop> = _selectedStop.asStateFlow()

    private val _locationMode = MutableStateFlow(ShuttleLocationMode.Manual)
    val locationMode: StateFlow<ShuttleLocationMode> = _locationMode.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _presence = MutableStateFlow<ShuttlePresence?>(null)
    val presence: StateFlow<ShuttlePresence?> = _presence.asStateFlow()

    private val _focusDirection = MutableStateFlow<ShuttleDirection?>(null)

    /** 딥링크 `to`로 스크롤해야 할 방면. 화면이 스크롤한 뒤 [consumeFocus]로 지운다. */
    val focusDirection: StateFlow<ShuttleDirection?> = _focusDirection.asStateFlow()

    private val _favorites = MutableStateFlow<List<ShuttleFavorite>>(emptyList())

    /** 저장된 즐겨찾기(정류장 칩 순서). 비어 있지 않으면 정류장 칩 위에 즐겨찾기 탭이 보인다. */
    val favorites: StateFlow<List<ShuttleFavorite>> = _favorites.asStateFlow()

    private val _favoritesMode = MutableStateFlow(lastFavoritesMode == true)

    /** 즐겨찾기 탭을 보고 있는가. 즐겨찾기가 하나라도 있을 때만 true다. */
    val favoritesMode: StateFlow<Boolean> = _favoritesMode.asStateFlow()

    /** 저장된 즐겨찾기를 한 번 읽었는가. 읽기 전에는 화면을 Loading으로 두고 presence도 보내지 않는다(정류장 화면이 잠깐 보였다가 바뀌지 않게). */
    private val favoritesLoaded = MutableStateFlow(false)

    private val feedState = MutableStateFlow<FeedState>(FeedState.Loading)
    private val alarmRevision = MutableStateFlow(0)
    private val tick = flow {
        while (true) {
            emit(CampusTime.now().toLocalDateTime())
            delay(TICK_MILLIS)
        }
    }

    private val view = combine(_selectedStop, _favoritesMode, _favorites, favoritesLoaded) { stop, favoritesMode, favorites, loaded ->
        if (!loaded) null else ShuttleView(stop, favorites.takeIf { favoritesMode && it.isNotEmpty() })
    }

    private val _stateRuns = MutableStateFlow(0L)

    /**
     * 화면 상태를 계산한 횟수(틱 · 폴링 · 설정 변경마다 하나씩). 화면 상태는 같은 표시면 다시 나가지 않으므로,
     * 계산할 때마다 시계로 다시 만들어야 하는 펼친 행의 갈아타기 줄만 이 값을 읽는다(예전에는 계산마다 새 원본이었다).
     */
    val stateRuns: StateFlow<Long> = _stateRuns.asStateFlow()

    val state: StateFlow<ShuttleUiState> = combine(feedState, view, _settings, tick, alarmRevision) { feed, view, settings, now, _ ->
        _stateRuns.update { it + 1 }
        when {
            view == null || feed == FeedState.Loading -> ShuttleUiState.Loading
            feed is FeedState.Loaded -> feed.toReady(view, settings, now)
            else -> ShuttleUiState.Failed
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShuttleUiState.Loading)

    private var requestGeneration = 0
    private var lastAppliedGeneration = 0
    private var loadedKey: Pair<ShuttleRequestSelection, Pair<String, String>>? = null

    private var manualSelection = lastManual
    private var lastFix: ShuttleGeoCoordinate? = null
    private var initialStopRules: List<ShuttleInitialStopRuleCandidate> = emptyList()
    private var stopPoints: List<ShuttleStopPoint> = emptyList()
    private var loadingLocations = false

    init {
        viewModelScope.launch { preferences.getShowShuttleByDestination().collect { update { copy(orderMode = !it) } } }
        viewModelScope.launch { preferences.getShowShuttleDepartureTime().collect { update { copy(showDeparture = it) } } }
        viewModelScope.launch { preferences.getShowShuttlePresence().collect { update { copy(showPresence = it) } } }
        viewModelScope.launch { preferences.getShowHomeSubwayTransfer().collect { update { copy(showSubway = it) } } }
        viewModelScope.launch { preferences.getShowHomeBus50Transfer().collect { update { copy(showBus = it) } } }
        viewModelScope.launch {
            preferences.getHomeSubwayTransferDestination().collect { update { copy(subwayDestination = HomeSubwayTransferDestination.from(it)) } }
        }
        viewModelScope.launch {
            preferences.getShuttleAlternativeDisplayMode().collect {
                update { copy(showAlt = ShuttleAlternativeDisplayMode.from(it) != ShuttleAlternativeDisplayMode.HIDDEN) }
            }
        }
        viewModelScope.launch {
            preferences.getShuttleFavorites().collect { keys -> onFavorites(ShuttleFavorite.list(keys)) }
        }
        loadLocations()
    }

    /**
     * 저장된 즐겨찾기가 바뀌었다. 이 프로세스에서 처음 읽을 때 즐겨찾기가 있으면 즐겨찾기 탭을 기본으로 연다
     * (가장 가까운 정류장보다 먼저). 보고 있던 즐겨찾기를 모두 빼면 정류장 화면으로 돌아간다.
     */
    private fun onFavorites(list: List<ShuttleFavorite>) {
        _favorites.value = list
        if (lastFavoritesMode == null) setFavoritesMode(list.isNotEmpty())
        if (list.isEmpty() && _favoritesMode.value) {
            // 즐겨찾기 탭을 보는 동안 받아 둔 위치를 이제 적용한다(직접 고른 정류장이 없을 때).
            setFavoritesMode(false)
            applyFix()
        }
        favoritesLoaded.value = true
    }

    private fun setFavoritesMode(on: Boolean) {
        _favoritesMode.value = on
        lastFavoritesMode = on
    }

    /** 즐겨찾기 탭을 고른다. */
    fun selectFavorites() {
        if (_favorites.value.isNotEmpty()) setFavoritesMode(true)
    }

    /** 방면 카드 머리의 별: 그 정류장 · 방면을 즐겨찾기에 넣거나 뺀다. */
    fun toggleFavorite(stop: ShuttleStop, direction: ShuttleDirection) {
        val key = ShuttleFavorite(stop, direction).key
        viewModelScope.launch { preferences.toggleShuttleFavorite(key) }
    }

    /** 설정을 바꾼다. 요청 모양이 바뀌면 이미 받은 적이 있을 때 다시 받는다(받기 전이면 첫 요청이 최신 값을 쓴다). */
    private fun update(change: ShuttleSettings.() -> ShuttleSettings) {
        val before = _settings.value
        val after = before.change()
        if (after == before) return
        _settings.value = after
        if (requestGeneration > 0 && selectionOf(before) != selectionOf(after)) viewModelScope.launch { fetch() }
    }

    // ───────────────────────── 설정 쓰기 ─────────────────────────

    fun setOrderMode(orderMode: Boolean) {
        update { copy(orderMode = orderMode) }
        viewModelScope.launch { preferences.setShowShuttleByDestination(!orderMode) }
    }

    fun setShowDeparture(show: Boolean) {
        update { copy(showDeparture = show) }
        viewModelScope.launch { preferences.setShowShuttleDepartureTime(show) }
    }

    fun setShowPresence(show: Boolean) {
        update { copy(showPresence = show) }
        viewModelScope.launch { preferences.setShowShuttlePresence(show) }
    }

    fun setShowSubway(show: Boolean) {
        update { copy(showSubway = show) }
        viewModelScope.launch { preferences.setShowHomeSubwayTransfer(show) }
    }

    fun setShowBus(show: Boolean) {
        update { copy(showBus = show) }
        viewModelScope.launch { preferences.setShowHomeBus50Transfer(show) }
    }

    fun setSubwayDestination(destination: HomeSubwayTransferDestination) {
        update { copy(subwayDestination = destination) }
        viewModelScope.launch { preferences.setHomeSubwayTransferDestination(destination.value) }
    }

    /** 켜면 ALWAYS를 쓴다(기존 AUTOMATIC도 켠 것으로 읽는다). */
    fun setShowAlt(show: Boolean) {
        update { copy(showAlt = show) }
        val mode = if (show) ShuttleAlternativeDisplayMode.ALWAYS else ShuttleAlternativeDisplayMode.HIDDEN
        viewModelScope.launch { preferences.setShuttleAlternativeDisplayMode(mode.value) }
    }

    // ───────────────────────── 정류장 선택 · 위치 ─────────────────────────

    /** 직접 고른다. 위치로 고르는 동작은 [returnToNearest]까지 멈춘다. */
    fun selectStop(stop: ShuttleStop) {
        setFavoritesMode(false)
        manualSelection = true
        lastManual = true
        _locationMode.value = ShuttleLocationMode.Manual
        setStop(stop)
    }

    /** 딥링크로 열었을 때: 정류장을 직접 고른 것으로 보고, `to`가 있으면 그 방면으로 스크롤한다. */
    fun openDeepLink(stopId: String?, to: String?) {
        val stop = ShuttleStop.from(stopId) ?: return
        selectStop(stop)
        _focusDirection.value = ShuttleDirection.fromDeepLink(to)
    }

    fun consumeFocus() {
        _focusDirection.value = null
    }

    /** 위치 줄 버튼: 가장 가까운 정류장으로 돌아간다. 마지막 위치가 있으면 바로 쓰고, 없으면 호스트가 위치를 받아 [onLocation]을 부른다. */
    fun returnToNearest() {
        setFavoritesMode(false)
        manualSelection = false
        lastManual = false
        applyFix()
    }

    /** 위치를 받았다. 직접 고른 정류장이 없고 즐겨찾기 탭을 보고 있지 않을 때만 규칙 폴리곤 → 가장 가까운 정류장 순으로 고른다. */
    fun onLocation(latitude: Double, longitude: Double) {
        lastFix = ShuttleGeoCoordinate(latitude, longitude)
        applyFix()
    }

    private fun applyFix() {
        if (manualSelection || _favoritesMode.value) return
        val fix = lastFix ?: return
        val candidates = stopPoints.filter { it.stop != ShuttleStop.ShuttlecockIn }.ifEmpty { stopPoints }
        if (candidates.isEmpty()) return
        val configured = ShuttleInitialStopResolver.resolve(fix.latitude, fix.longitude, initialStopRules)?.let(ShuttleStop::from)
        val nearest = candidates.minByOrNull {
            val dLat = it.latitude - fix.latitude
            val dLng = it.longitude - fix.longitude
            sqrt(dLat * dLat + dLng * dLng)
        }?.stop
        val target = configured ?: nearest ?: return
        _locationMode.value = ShuttleLocationMode.Nearest
        setStop(target)
    }

    private fun setStop(stop: ShuttleStop) {
        _selectedStop.value = stop
        lastStop = stop
    }

    private fun loadLocations() {
        if (loadingLocations || stopPoints.isNotEmpty()) return
        loadingLocations = true
        viewModelScope.launch {
            try {
                repository.fetchLocations(FetchPolicy.NetworkOnly).getOrNull()?.let { shuttle ->
                    initialStopRules = shuttle.initialStopRules.map { rule ->
                        ShuttleInitialStopRuleCandidate(
                            rule.seq, rule.stopName, rule.priority,
                            rule.polygon.map { ShuttleGeoCoordinate(it.latitude, it.longitude) },
                        )
                    }
                    stopPoints = shuttle.stops.mapNotNull { stop ->
                        ShuttleStop.from(stop.name)?.let { ShuttleStopPoint(it, stop.latitude, stop.longitude) }
                    }
                    applyFix()
                }
            } finally {
                loadingLocations = false
            }
        }
    }

    // ───────────────────────── 받기 ─────────────────────────

    private fun selectionOf(settings: ShuttleSettings) = ShuttleRequestSelection(
        byDestination = !settings.orderMode,
        showBus = settings.showBus,
        showSubway = settings.showSubway,
        subwayDestination = settings.subwayDestination,
        alternatives = if (settings.showAlt) ShuttleAlternativeDisplayMode.ALWAYS else ShuttleAlternativeDisplayMode.HIDDEN,
    )

    /** 화면이 보이는 동안 주기적으로 부른다. 늦게 온 이전 응답 · 설정이 바뀐 뒤의 응답은 버린다. */
    suspend fun fetch() {
        loadLocations()
        val selection = selectionOf(_settings.value)
        val generation = ++requestGeneration
        val language = if (appLanguage() == Locale.KOREAN.language) "KOREAN" else "ENGLISH"
        val subwayLanguage = DynamicTextTranslator.currentAppLanguageTag()
        val key = selection to (language to subwayLanguage)
        // 이미 내용이 있으면 그대로 두고 새로 받은 뒤 바꾼다(설정을 바꿀 때 목록이 깜빡이지 않게).
        if (key != loadedKey && feedState.value == FeedState.Failed) feedState.value = FeedState.Loading
        val result = repository.fetchRealtimePage(
            ShuttleRealtimePageQuery(
                language = language,
                subwayLanguage = subwayLanguage,
                date = Optional.present(ShuttleDisplayLogic.serviceDate(CampusTime.now().toLocalDateTime())),
                shuttleStops = ShuttleStop.entries.map { stop ->
                    ShuttleStopInput(
                        name = stop.id,
                        limit = ShuttleLimitInput(order = Optional.present(DAY_LIMIT), destination = Optional.present(DAY_LIMIT)),
                    )
                },
                subwayKeys = selection.subwayPairs().filter { it.first != "S26" }.map { (station, direction) ->
                    SubwayStationInput(station, listOf(direction), listOf(currentShuttleWeekday()), Optional.present(12))
                },
                subwayTimetableKeys = selection.subwayPairs().filter { it.first == "S26" }.map { (station, direction) ->
                    SubwayStationInput(station, listOf(direction), listOf(currentShuttleWeekday()))
                },
                transferBusInput = if (selection.needsBus) {
                    listOf(
                        BusRouteStopInput(
                            route = 216000075, stop = 216000759, limit = Optional.present(12),
                            dates = Optional.present(shuttleBusLogReferenceDates()),
                        ),
                    )
                } else {
                    emptyList()
                },
                alternativeInput = selection.alternativePairs().map { (route, stop) ->
                    BusRouteStopInput(route = route, stop = stop, limit = Optional.present(ALT_ARRIVALS))
                },
            ),
            FetchPolicy.NetworkOnly,
        )
        if (generation <= lastAppliedGeneration || selection != selectionOf(_settings.value)) return
        val data = result.getOrNull()
        if (data != null) {
            lastAppliedGeneration = generation
            loadedKey = key
            val loaded = FeedState.Loaded(buildFeed(data), stale = false)
            // 같은 응답이면 feedState는 그대로지만, 알림 표시(서비스가 따로 바꾸는 값)는 예전처럼 폴링마다 다시 읽는다.
            if (feedState.value == loaded) alarmRevision.update { it + 1 } else feedState.value = loaded
        } else {
            feedState.update { if (it is FeedState.Loaded) it.copy(stale = true) else FeedState.Failed }
        }
    }

    /** 당겨서 새로고침 · 다시 시도 · 새로고침 FAB. 화면의 갱신 반복(AutoRefreshController)이 수동 요청을 받으면 부른다. */
    suspend fun manualFetch() {
        if (feedState.value == FeedState.Failed) feedState.value = FeedState.Loading
        _isRefreshing.value = true
        try {
            fetch()
        } finally {
            _isRefreshing.value = false
        }
    }

    /** 알림 시트에서 알림을 켜거나 껐다: '알림 켜짐' 플래그를 다시 계산한다. */
    fun refreshAlarm() {
        alarmRevision.update { it + 1 }
    }

    private fun appLanguage(): String =
        AppCompatDelegate.getApplicationLocales().get(0)?.language ?: Locale.getDefault().language

    private fun FeedState.Loaded.toReady(view: ShuttleView, settings: ShuttleSettings, now: LocalDateTime): ShuttleUiState {
        // 즐겨찾기 탭은 선택한 정류장이 응답에 없어도 그린다(모델은 첫 즐겨찾기 정류장으로 대신한다).
        val stopFeed = feed.stops[view.stop] ?: view.favorites?.firstNotNullOfOrNull { feed.stops[it.stop] } ?: return ShuttleUiState.Failed
        val activeKey = ShuttleAlarmService.activeAlarmKey()
        val isAlarmOn = { s: ShuttleStop, trip: ShuttleTrip -> activeKey != null && activeKey == ShuttleAlarmService.buildAlarmKey(s.id, trip.seq) }
        val model = ShuttleDisplayLogic.build(stopFeed, settings, feed.alts, now, feed.halted, isAlarmOn)
        val favoriteCards = view.favorites?.let { ShuttleDisplayLogic.favoriteCards(feed.stops, it, settings, feed.alts, now, feed.halted, isAlarmOn) }
        // 즐겨찾기 정류장이 응답에 하나도 없으면 빈 본문 대신 실패로 보인다.
        if (favoriteCards != null && favoriteCards.isEmpty()) return ShuttleUiState.Failed
        return ShuttleUiState.Ready(
            model = model,
            notices = feed.notices,
            locations = feed.locations,
            // 출발 순서 모드는 갈아타기 데이터를 받지 않으므로 즐겨찾기 카드에도 갈아타기 행이 없다.
            transfer = if (settings.orderMode) null else ApolloTransferSource(feed.transfer, settings),
            isStale = stale,
            favorites = favoriteCards,
            weather = feed.weather?.let {
                ShuttleWeatherLogic.make(
                    expiresAt = it.expiresAt,
                    currentTemperature = it.currentTemperature,
                    currentPrecipitationType = it.currentPrecipitationType,
                    primaryCondition = it.primaryCondition,
                    precipitationStartAt = it.precipitationStartAt,
                    precipitationType = it.precipitationType,
                    now = now.atZone(CampusTime.ZONE),
                )
            },
        )
    }

    // ───────────────────────── 응답 → 모델 ─────────────────────────

    private fun buildFeed(data: ShuttleRealtimePageQuery.Data): ShuttleFeed {
        val entries = HashMap<Triple<String, String, Int>, ShuttleRealtimePageQuery.Entry>()
        val stops = data.shuttle.stops.mapNotNull { apiStop ->
            val stop = ShuttleStop.from(apiStop.name) ?: return@mapNotNull null
            apiStop.timetable.destination.forEach { bucket ->
                bucket.entries.forEach { entries[Triple(apiStop.name, bucket.destination, it.seq)] = it }
            }
            stop to ShuttleStopFeed(
                stop = stop,
                latitude = apiStop.latitude,
                longitude = apiStop.longitude,
                order = apiStop.timetable.order.map { order ->
                    ShuttleTrip(
                        order.seq, order.route.tag, order.route.name, order.time,
                        order.stops.map { ShuttleVia(it.stop, it.time) }, order.temporary,
                    )
                },
                destinations = apiStop.timetable.destination.mapNotNull { bucket ->
                    ShuttleDirection.from(bucket.destination)?.let { direction ->
                        direction to bucket.entries.map { entry ->
                            ShuttleTrip(
                                entry.seq, entry.route.tag, entry.route.name, entry.time,
                                entry.stops.map { ShuttleVia(it.stop, it.time) }, entry.temporary,
                            )
                        }
                    }
                }.toMap(),
            )
        }.toMap()
        return ShuttleFeed(
            stops = stops,
            alts = buildAlts(data.busAlternative, CampusTime.now().toLocalDateTime()),
            halted = data.shuttle.holiday?.type == ShuttleDisplayLogic.HOLIDAY_HALT,
            // 공지는 폴링마다 오지만 같은 내용이면 같은 값(data class)이라 화면이 다시 그려지지 않는다.
            notices = data.notices.flatMap { it.notices }.map { ShuttleNotice(it.title, it.url) },
            weather = data.homeWeather,
            locations = stops.values.associate { it.stop.id to ShuttleLatLng(it.latitude, it.longitude) },
            transfer = ShuttleTransferPayload(data, entries),
        )
    }

    /** (노선 seq, 정류장 seq) 짝으로 다른 교통편 자리를 채운다. 한대앞 → 캠퍼스 자리는 4-1, 10-1 순으로 두 줄이다(iOS station_dormitory). */
    private fun buildAlts(items: List<ShuttleRealtimePageQuery.BusAlternative>, now: LocalDateTime): Map<ShuttleAltSlot, List<ShuttleAltRow>> {
        fun find(route: Int, stop: Int) = items.firstOrNull { it.route.seq == route && it.stop.seq == stop }

        fun row(
            slot: ShuttleAltSlot,
            badge: String,
            tone: ShuttleAltTone,
            label: ShuttleAltLabel,
            item: ShuttleRealtimePageQuery.BusAlternative?,
        ) = item?.let {
            ShuttleAltRow(
                slot, badge, tone, label, it.stop.name, it.stop.latitude, it.stop.longitude,
                it.arrival
                    .mapNotNull { arrival ->
                        ShuttleDisplayLogic.altArrival(arrival.minutes, arrival.stops, arrival.isRealtime, arrival.time, it.minutes, now)
                    }
                    .sortedBy { arrival -> arrival.minutes },
            )
        }

        /** 같은 정류장의 일반 · 심야 노선 중 먼저 오는 쪽. */
        fun best(
            slot: ShuttleAltSlot,
            label: ShuttleAltLabel,
            first: Pair<String, ShuttleRealtimePageQuery.BusAlternative?>,
            second: Pair<String, ShuttleRealtimePageQuery.BusAlternative?>,
        ): ShuttleAltRow? {
            // 시간표 도착도 남은 분을 구한 뒤 비교한다(실시간 분만 보면 시간표뿐인 노선이 늘 밀린다).
            val rows = listOf(first, second).mapNotNull { (badge, item) -> row(slot, badge, ShuttleAltTone.Trunk, label, item) }
            return rows.minWithOrNull(compareBy({ it.next == null }, { it.next?.minutes ?: Int.MAX_VALUE }))
        }

        return listOfNotNull(
            row(ShuttleAltSlot.DormitoryStation, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuToward, find(216000068, 216000383)),
            best(ShuttleAltSlot.Dormitory80, ShuttleAltLabel.TechnoPark, "80A" to find(216000081, 216000028), "N80A" to find(216000101, 216000028)),
            row(ShuttleAltSlot.ShuttlecockStation, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuToward, find(216000068, 216000379)),
            row(ShuttleAltSlot.Shuttlecock62, "62", ShuttleAltTone.General, ShuttleAltLabel.Seonganil, find(216000016, 216000152)),
            row(ShuttleAltSlot.StationCampus, "4-1", ShuttleAltTone.General, ShuttleAltLabel.Dormitory, find(216000049, 216000722)),
            row(ShuttleAltSlot.StationCampus, "10-1", ShuttleAltTone.General, ShuttleAltLabel.SangnoksuFrom, find(216000068, 216000138)),
            best(ShuttleAltSlot.Terminal80, ShuttleAltLabel.Dormitory, "80B" to find(216000082, 216000077), "N80B" to find(216000102, 216000077)),
            row(ShuttleAltSlot.Terminal62, "62", ShuttleAltTone.General, ShuttleAltLabel.Shuttlecock, find(216000016, 216000074)),
            best(ShuttleAltSlot.Jungang80, ShuttleAltLabel.Dormitory, "80B" to find(216000082, 217000140), "N80B" to find(216000102, 217000140)),
            row(ShuttleAltSlot.Jungang62, "62", ShuttleAltTone.General, ShuttleAltLabel.Shuttlecock, find(216000016, 217000264)),
        ).groupBy { it.slot }
    }

    // ───────────────────────── presence ─────────────────────────

    /** 보이는 동안 30초마다 이 정류장을 보고 있다고 알리고 보는 사람 수를 받는다. 정류장 · 설정 · 즐겨찾기 탭이 바뀌면 다시 시작한다. */
    suspend fun trackPresence() {
        // 즐겨찾기 탭은 한 정류장을 보는 게 아니므로 알리지 않는다(보는 사람 수가 부풀지 않게).
        combine(_selectedStop, _settings.map { it.showPresence }.distinctUntilChanged(), _favoritesMode, favoritesLoaded) { stop, show, favorites, loaded ->
            stop to (show && loaded && !favorites)
        }
            .distinctUntilChanged()
            .collectLatest { (stop, show) ->
                _presence.value = null
                if (!show) return@collectLatest
                while (true) {
                    _presence.value = presenceService.heartbeat(stop.id)?.let(::ShuttlePresence)
                    delay(PRESENCE_MILLIS)
                }
            }
    }

    internal companion object {
        private const val TICK_MILLIS = 10_000L
        private const val PRESENCE_MILLIS = 30_000L

        /** 하루 전체를 받아 '오늘 끝남'과 '운행 없음'을 가린다(iOS와 같음). */
        private const val DAY_LIMIT = 1000
        private const val ALT_ARRIVALS = 3

        // 시간표 등으로 나갔다 돌아와도 정류장이 유지되도록 프로세스 동안만 기억한다.
        private var lastStop: ShuttleStop = ShuttleStop.DormitoryOut
        private var lastManual: Boolean = false

        /** 즐겨찾기 탭을 보고 있었는가. null이면 이 프로세스에서 아직 정하지 않았다(첫 즐겨찾기 읽기가 정한다). */
        private var lastFavoritesMode: Boolean? = null

        /** 테스트: 프로세스 기억을 앱을 처음 켠 상태로 되돌린다. */
        @VisibleForTesting
        internal fun resetProcessMemory() {
            lastStop = ShuttleStop.DormitoryOut
            lastManual = false
            lastFavoritesMode = null
        }
    }
}
