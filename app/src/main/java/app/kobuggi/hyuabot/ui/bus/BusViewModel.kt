package app.kobuggi.hyuabot.ui.bus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.BusRealtimePageQuery
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.type.BusRouteStopInput
import app.kobuggi.hyuabot.ui.bus.alternative.BusAlternativeCardModel
import app.kobuggi.hyuabot.ui.bus.alternative.BusAlternativeRouteLoader
import app.kobuggi.hyuabot.ui.bus.alternative.BusAlternativeScenario
import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

data class BusNotice(val title: String, val url: String)

data class BusTabModel(val cards: List<BusCardModel>, val hero: List<BusHeroEntry>)

/**
 * 실시간 화면이 그릴 값. 세 탭을 한 번에 계산해 두어 탭을 바꿀 때 다시 받지 않는다.
 * 받은 시각은 담지 않는다: 15초 갱신이 같은 도착 정보를 주면 같은 값이라 화면을 다시 그리지 않는다.
 */
data class BusScreenModel(
    val tabs: Map<BusTab, BusTabModel>,
    val notices: List<BusNotice>,
) {
    fun tab(tab: BusTab): BusTabModel = tabs.getValue(tab)
}

sealed interface BusUiState {
    data object Loading : BusUiState

    /** 데이터를 한 번도 받지 못했을 때만. 받아 둔 값이 있으면 그대로 두고 다음 갱신을 기다린다. */
    data object Failed : BusUiState

    data class Ready(val model: BusScreenModel) : BusUiState
}

@HiltViewModel
class BusViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val preferences: UserPreferencesRepository,
    private val holidayCalendar: BusHolidayCalendar,
) : ViewModel() {
    private val _state = MutableStateFlow<BusUiState>(BusUiState.Loading)
    val state: StateFlow<BusUiState> = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _showSecondaryEta = MutableStateFlow(true)
    val showSecondaryEta: StateFlow<Boolean> = _showSecondaryEta.asStateFlow()

    private val _seoulTarget = MutableStateFlow(BusSeoulTargetStop.GANGNAM)
    val seoulTarget: StateFlow<BusSeoulTargetStop> = _seoulTarget.asStateFlow()

    private val _locationGroup = MutableStateFlow<BusLocationGroup?>(lastLocationGroup)
    val locationGroup: StateFlow<BusLocationGroup?> = _locationGroup.asStateFlow()

    /** 위치 그룹 · 서울 목적지에 따른 카드 배치. */
    val layout: StateFlow<BusRealtimeLayout> = combine(_locationGroup, _seoulTarget) { group, target ->
        BusRealtimeLayout.forGroup(group, target)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, BusRealtimeLayout.forGroup(null, BusSeoulTargetStop.GANGNAM))

    private val _selectedTab = MutableStateFlow(lastSelectedTab)
    val selectedTab: StateFlow<BusTab> = _selectedTab.asStateFlow()

    /** 위치 그룹 · 탭에 맞는 대체 경로 카드. 시나리오가 없거나 갈 수 있는 경로가 없으면 null. */
    private val _alternative = MutableStateFlow<BusAlternativeCardModel?>(null)
    val alternative: StateFlow<BusAlternativeCardModel?> = _alternative.asStateFlow()
    private var alternativeScenario: BusAlternativeScenario? = null

    /** 마지막으로 받으려 한 시각(30초 간격). 실패하면 지워 다음 갱신 때 다시 받는다. */
    private var alternativeAttemptAt: LocalDateTime? = null
    private var alternativeGeneration = 0

    companion object {
        // 시간표 등으로 나갔다 돌아와도 탭 · 위치 그룹이 유지되도록 프로세스 동안만 기억한다.
        private var lastSelectedTab: BusTab = BusTab.City
        private var lastLocationGroup: BusLocationGroup? = null
        private const val ALTERNATIVE_INTERVAL_SECONDS = 30L
    }

    private var loadedKey: Triple<BusRealtimeLayout, Boolean, String>? = null
    private var requestGeneration = 0
    private var lastAppliedGeneration = 0

    init {
        viewModelScope.launch {
            preferences.getShowBusSecondaryEta().collect { show ->
                if (_showSecondaryEta.value != show) {
                    _showSecondaryEta.value = show
                    refetchIfLoaded()
                }
            }
        }
        viewModelScope.launch {
            preferences.getBusSeoulTargetStop().collect { value ->
                val target = BusSeoulTargetStop.from(value)
                if (_seoulTarget.value != target) {
                    _seoulTarget.value = target
                    refetchIfLoaded()
                }
            }
        }
    }

    fun selectTab(tab: BusTab) {
        _selectedTab.value = tab
        lastSelectedTab = tab
        if (requestGeneration > 0) refreshAlternatives()
    }

    /** 위치로 구한 그룹을 적용한다. 그룹이 바뀌면 그 그룹의 기본 탭으로 옮기고 다시 받는다. */
    fun setLocationGroup(group: BusLocationGroup?) {
        applyLocationGroup(group)
    }

    private fun applyLocationGroup(group: BusLocationGroup?) {
        if (_locationGroup.value == group) return
        _locationGroup.value = group
        lastLocationGroup = group
        _selectedTab.value = BusRealtimeLayout.forGroup(group, _seoulTarget.value).defaultTab
        lastSelectedTab = _selectedTab.value
        refetchIfLoaded()
    }

    fun setShowSecondaryEta(show: Boolean) {
        _showSecondaryEta.value = show
        viewModelScope.launch { preferences.setShowBusSecondaryEta(show) }
        refetchIfLoaded()
    }

    fun setSeoulTarget(target: BusSeoulTargetStop) {
        _seoulTarget.value = target
        viewModelScope.launch { preferences.setBusSeoulTargetStop(target.value) }
        refetchIfLoaded()
    }

    private fun refetchIfLoaded() {
        if (requestGeneration == 0) return
        // 위치 그룹이나 서울 목적지가 바뀌면 이전 시나리오의 대체 경로 카드를 페이지 응답 전에 바로 내린다.
        refreshAlternatives()
        viewModelScope.launch { fetch() }
    }

    /** 대체 경로를 30초에 한 번까지 받는다. 시나리오가 바뀌면 바로 비우고 다시 받는다. */
    private fun refreshAlternatives() {
        val scenario = BusAlternativeScenario.resolve(_locationGroup.value, _selectedTab.value, _seoulTarget.value)
        if (scenario != alternativeScenario) {
            alternativeScenario = scenario
            alternativeAttemptAt = null
            alternativeGeneration++
            _alternative.value = null
        }
        if (scenario == null) return
        val now = CampusTime.now().toLocalDateTime()
        val attemptAt = alternativeAttemptAt
        if (attemptAt != null && Duration.between(attemptAt, now).seconds < ALTERNATIVE_INTERVAL_SECONDS) return
        alternativeAttemptAt = now
        val generation = ++alternativeGeneration
        val language = DynamicTextTranslator.currentAppLanguageTag()
        viewModelScope.launch {
            val options = BusAlternativeRouteLoader.fetch(apolloClient, scenario, language, now)
            if (generation != alternativeGeneration || scenario != alternativeScenario) return@launch
            if (options == null) {
                // 간격을 기다리지 않고 다음 갱신 때 다시 받는다.
                alternativeAttemptAt = null
                return@launch
            }
            // 경로의 분은 받은 시각부터 세므로 그 시각과 함께 둔다.
            _alternative.value = if (options.isEmpty()) null else BusAlternativeCardModel(options, now)
        }
    }

    /** 화면이 보이는 동안 주기적으로 부른다. 늦게 온 이전 응답 · 입력이 바뀐 응답은 버린다. */
    suspend fun fetch() {
        val now = LocalDateTime.now()
        val language = if (DynamicTextTranslator.currentAppLanguageTag().startsWith("ko")) "KOREAN" else "ENGLISH"
        val generation = ++requestGeneration
        val layout = BusRealtimeLayout.forGroup(_locationGroup.value, _seoulTarget.value)
        val showSecondary = _showSecondaryEta.value
        viewModelScope.launch { if (holidayCalendar.refreshIfNeeded(now)) fetch() }
        val holidays = holidayCalendar.holidays.value
        val input = busInput(layout, showSecondary, BusDisplayLogic.logRequestDates(now, holidays))
        val key = Triple(layout, showSecondary, language)
        // 이미 내용이 있으면 그대로 두고 새로 받은 뒤 바꾼다(설정을 바꿀 때 목록이 깜빡이거나 스크롤이 튀지 않게).
        if (key != loadedKey && _state.value is BusUiState.Failed) _state.value = BusUiState.Loading
        val response = try {
            apolloClient.query(BusRealtimePageQuery(language, input))
                .fetchPolicy(FetchPolicy.NetworkOnly).doNotStore(true).execute()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        refreshAlternatives()
        val stale = generation <= lastAppliedGeneration || layout != BusRealtimeLayout.forGroup(_locationGroup.value, _seoulTarget.value) || showSecondary != _showSecondaryEta.value
        if (stale) return
        val data = response?.data
        if (data != null && response.exception == null) {
            lastAppliedGeneration = generation
            loadedKey = key
            val model = buildModel(layout, data.bus, data.notices.flatMap { it.notices }, showSecondary, now, holidays)
            _state.value = BusUiState.Ready(model)
        } else if (_state.value !is BusUiState.Ready) {
            _state.value = BusUiState.Failed
        }
    }

    /** 당겨서 새로고침 · 다시 시도 · 새로고침 FAB. 화면의 갱신 반복(AutoRefreshController)이 수동 요청을 받으면 부른다. */
    suspend fun manualFetch() {
        if (_state.value is BusUiState.Failed) _state.value = BusUiState.Loading
        _isRefreshing.value = true
        try {
            fetch()
        } finally {
            _isRefreshing.value = false
        }
    }

    internal fun buildModel(
        layout: BusRealtimeLayout,
        buses: List<BusRealtimePageQuery.Bus>,
        notices: List<BusRealtimePageQuery.Notice1>,
        showSecondary: Boolean,
        now: LocalDateTime,
        holidays: Set<LocalDate>,
    ): BusScreenModel {
        fun feed(bus: BusRealtimePageQuery.Bus) = BusRouteFeed(
            routeId = bus.route.seq,
            routeName = bus.route.name,
            arrivals = bus.arrival.map {
                BusLiveArrival(
                    isRealtime = it.isRealtime,
                    stops = it.stops,
                    seats = it.seats,
                    minutes = it.minutes,
                    time = it.time,
                    arrivalTime = it.arrivalTime,
                    travelMinutes = it.destinationTravelMinutes.associate { travel -> travel.destinationStopId to travel.minutes },
                )
            },
            logs = bus.log.map { BusLogEntry(it.date, it.time) },
            dispatchIntervals = bus.minimumDispatchIntervals.associate { it.weekday to it.minutes },
        )
        val tabs = BusTab.entries.associateWith { tab ->
            val cards = layout.sections(tab).map { spec ->
                val feeds = buses.filter { it.stop.seq == spec.stopId && it.route.seq in spec.routeIds }.map(::feed)
                BusCardModel(spec, BusDisplayLogic.cardRows(spec, feeds, showSecondary, now, holidays, BusDisplayLogic.rowLimit(tab)))
            }
            BusTabModel(cards, BusDisplayLogic.heroEntries(cards))
        }
        return BusScreenModel(tabs, notices.map { BusNotice(it.title, it.url) })
    }

    internal fun busInput(layout: BusRealtimeLayout, showSecondary: Boolean, dates: List<LocalDate>): List<BusRouteStopInput> {
        val seen = mutableSetOf<Pair<Int, Int>>()
        return layout.allSections.flatMap { spec ->
            spec.routeIds.filter { seen.add(it to spec.stopId) }.map { route ->
                val destinations = listOfNotNull(spec.destinationStopId)
                BusRouteStopInput(
                    route = route,
                    stop = spec.stopId,
                    destinationStops = if (showSecondary && destinations.isNotEmpty()) Optional.present(destinations) else Optional.Absent,
                    limit = Optional.present(BusDisplayLogic.DEFAULT_ROW_LIMIT),
                    dates = Optional.present(dates),
                )
            }
        }
    }
}
