package app.kobuggi.hyuabot.ui.cafeteria

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportSnapshot
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportException
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportFailure
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportRepository
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReports
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaRepository
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.service.time.MealPeriod
import com.apollographql.cache.normalized.FetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CafeteriaLoad {
    data object Loading : CafeteriaLoad

    data class Ready(val sources: List<CafeteriaSource>) : CafeteriaLoad

    data object Failed : CafeteriaLoad
}

/** 제보를 보낸 뒤 화면이 한 번 알릴 결과. */
enum class CafeteriaReportEvent { Sent, Withdrawn, MenuChanged, RateLimited, Failed }

/** 학식 화면이 그리는 값 전부. 카드 · 빈 상태 · 공유 문구는 [CafeteriaDisplayLogic]이 여기서 계산한다. */
data class CafeteriaUiState(
    val date: LocalDate,
    val today: LocalDate,
    val meal: MealPeriod,
    val load: CafeteriaLoad,
    /** 오늘 0시부터 지난 분. 상태 배지(운영 중 · 곧 마감)를 계산하는 기준이다. */
    val nowMinutes: Int,
    /** 고른 날의 메뉴 제보. 고른 날이 제보 날짜(오늘)가 아니면 비어 있다. */
    val reports: Map<CafeteriaMenuReportTarget, CafeteriaMenuReportSnapshot> = emptyMap(),
) {
    val isToday: Boolean get() = date == today
}

@HiltViewModel
class CafeteriaViewModel internal constructor(
    private val repository: CafeteriaRepository,
    private val reportRepository: CafeteriaReportRepository,
    private val preferences: UserPreferencesRepository,
    private val now: () -> ZonedDateTime,
) : ViewModel() {
    @Inject
    constructor(repository: CafeteriaRepository, reportRepository: CafeteriaReportRepository, preferences: UserPreferencesRepository) :
        this(repository, reportRepository, preferences, { CampusTime.now() })

    private val clock = MutableStateFlow(now())
    private val date = MutableStateFlow(clock.value.toLocalDate())
    private val meal = MutableStateFlow(MealPeriod.current(clock.value.toLocalTime()))
    private val reload = MutableStateFlow(0)
    private val reportReload = MutableStateFlow(0)
    private val reports = MutableStateFlow<CafeteriaReports?>(null)
    private val reportEvents = Channel<CafeteriaReportEvent>(Channel.BUFFERED)

    /** 제보를 보낸 결과. 화면이 한 번씩 받아 알린다. */
    val events: Flow<CafeteriaReportEvent> = reportEvents.receiveAsFlow()

    /**
     * 제보를 보낼 때와 그 답을 반영할 때 늘린다. 그 사이에 걸친 제보 받기는 반영 전 상태를 들고 올 수 있으므로 버리고,
     * 반영이 끝난 뒤 다시 받는다.
     */
    private val reportGeneration = AtomicInteger(0)
    private var started = false

    private val campusID: Flow<Int> = preferences.campusID.map { if (it == 0) ERICA_CAMPUS_ID else it }.distinctUntilChanged()

    /** 날짜·캠퍼스별 마지막 성공 값. 다시 고르거나 재조회할 때 로딩 대신 바로 보여 주고, 앞뒤 날짜를 미리 채워 둔다. */
    private val lastReady = ConcurrentHashMap<Pair<LocalDate, Int>, CafeteriaLoad.Ready>()

    /** 날짜·캠퍼스별로 메뉴를 서버에서 마지막으로 확인한 시각. 사진은 그날 식사 직전에 올라오므로 오늘 메뉴는 다시 받아야 한다. */
    private val checkedAt = ConcurrentHashMap<Pair<LocalDate, Int>, ZonedDateTime>()

    /** 화면이 마지막으로 받은 날짜·캠퍼스. */
    private var shownKey: Pair<LocalDate, Int>? = null

    private fun isStaleToday(key: Pair<LocalDate, Int>): Boolean =
        key.first == now().toLocalDate() && CafeteriaDisplayLogic.shouldRefreshMenus(checkedAt[key], now())

    /** 어느 날짜의 결과인지 함께 실어, 화면이 새 날짜에 이전 날짜 메뉴를 잠깐이라도 짝지어 그리지 않게 한다. */
    private data class DatedLoad(val date: LocalDate, val load: CafeteriaLoad)

    /**
     * 날짜나 캠퍼스가 바뀌면 이전 요청(과 미리 받기)은 취소된다. 캐시가 있으면 먼저 그것을 보여 주고 다시 받아 바꾼다.
     * 오늘 메뉴를 확인한 지 오래됐으면 캐시에 있는 것을 먼저 보여 준 뒤 서버에서 다시 받는다.
     * 받은 뒤에는 앞뒤 하루와 오늘(정보 시트 기준)을 미리 받아, 바로 옆 날짜로 옮길 때 스켈레톤이 뜨지 않게 한다.
     */
    private val load: Flow<DatedLoad> = combine(date, campusID, reload) { date, campus, _ -> date to campus }
        .flatMapLatest { (date, campus) ->
            flow {
                val key = date to campus
                shownKey = key
                emit(DatedLoad(date, lastReady[key] ?: CafeteriaLoad.Loading))
                val result = if (isStaleToday(key)) {
                    val cached = fetch(date, campus, FetchPolicy.CacheOnly)?.also { emit(DatedLoad(date, it)) }
                    fetch(date, campus, FetchPolicy.NetworkOnly) ?: cached
                } else {
                    fetch(date, campus)
                }
                emit(DatedLoad(date, result ?: lastReady[key] ?: CafeteriaLoad.Failed))
                if (result != null) prefetch(campus, listOf(date.minusDays(1), date.plusDays(1), clock.value.toLocalDate()))
            }
        }
        .onEach(::applyPendingMealPick)

    /** 시각으로 고른 식사를 메뉴가 받아진 뒤 한 번만 메뉴가 있는 식사로 고쳐 잡을 날짜. 사용자가 식사를 직접 고르면 비운다. */
    private var pendingMealPick: LocalDate? = null

    private fun applyPendingMealPick(dated: DatedLoad) {
        val ready = dated.load as? CafeteriaLoad.Ready ?: return
        if (pendingMealPick != dated.date) return
        pendingMealPick = null
        meal.value = CafeteriaDisplayLogic.defaultMeal(meal.value, CafeteriaDisplayLogic.counts(ready.sources))
    }

    /** 자정을 넘기면 바뀐다. 내일을 미리 골라 둔 채 자정을 넘기면 그때 제보를 받는다. */
    private val today: Flow<LocalDate> = clock.map { it.toLocalDate() }.distinctUntilChanged()

    /** 고른 날이 오늘이면 제보를 받는다. 못 받으면 있던 값을 그대로 둔다(메뉴는 제보 없이 그린다). */
    private val reportLoad: Flow<Unit> = combine(date, campusID, today, reportReload) { date, campus, today, _ -> Triple(date, campus, today) }
        .flatMapLatest { (date, campus, today) ->
            flow {
                if (date == today) {
                    val generation = reportGeneration.get()
                    val fetched = reportRepository.fetchReports(campus)
                    when {
                        fetched == null -> Unit
                        generation == reportGeneration.get() -> reports.value = fetched
                        // 보내는 중이거나 막 반영한 제보와 겹쳤다: 이 값은 버리고 다시 받는다.
                        else -> refreshReports()
                    }
                }
                emit(Unit)
            }
        }
        .onStart { emit(Unit) }

    val state: StateFlow<CafeteriaUiState> = combine(load, meal, clock, reports, reportLoad) { dated, meal, now, reports, _ ->
        val shown = reports?.takeIf { it.date == dated.date }?.reports.orEmpty()
        CafeteriaUiState(dated.date, now.toLocalDate(), meal, dated.load, now.minutesOfDay(), shown)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CafeteriaUiState(date.value, date.value, meal.value, CafeteriaLoad.Loading, clock.value.minutesOfDay()),
    )

    /** 받아서 [lastReady]에 넣는다. 실패하면 null. */
    private suspend fun fetch(date: LocalDate, campus: Int, policy: FetchPolicy = FetchPolicy.CacheFirst): CafeteriaLoad.Ready? {
        if (policy == FetchPolicy.NetworkOnly) checkedAt[date to campus] = now()
        return repository.fetchCafeterias(date, campus, policy).getOrNull()
            ?.let { list -> CafeteriaLoad.Ready(list.map { it.toSource() }) }
            ?.also { lastReady[date to campus] = it }
    }

    /** 아직 없는 날짜만 함께 받는다. 실패는 조용히 넘긴다(그 날짜로 옮기면 다시 받는다). */
    private suspend fun prefetch(campus: Int, dates: List<LocalDate>) = coroutineScope {
        dates.distinct().filterNot { lastReady.containsKey(it to campus) }.map { async { fetch(it, campus) } }.awaitAll()
    }

    /**
     * 화면에 처음 들어올 때 한 번만 부른다. 외부 진입(`tab=breakfast|lunch|dinner`)이면 그 식사를 오늘 날짜로 열고,
     * 아니면 시각에 맞는 식사를 고른다(20시 이후는 내일 조식).
     */
    fun start(tab: String?) {
        if (started) return
        started = true
        val current = now()
        clock.value = current
        val external = MEAL_BY_TAB[tab]
        if (external != null) {
            date.value = current.toLocalDate()
            meal.value = external
        } else {
            val selection = MealPeriod.screenDefault(current)
            date.value = selection.date
            meal.value = selection.meal
            pendingMealPick = selection.date
        }
    }

    /** 날짜를 바꾸면 식사도 지금 시각 기준으로 다시 고른다. */
    fun select(newDate: LocalDate) {
        pendingMealPick = newDate
        date.value = newDate
        meal.value = MealPeriod.screenDefault(now()).meal
    }

    fun goToday() = select(clock.value.toLocalDate())

    fun selectMeal(newMeal: MealPeriod) {
        pendingMealPick = null
        meal.value = newMeal
    }

    fun retry() = reload.update { it + 1 }

    /** 화면이 다시 보일 때 부른다. 고른 날이 오늘일 때만 실제로 받는다. */
    fun refreshReports() = reportReload.update { it + 1 }

    /** 제보하거나([withdraw]면) 내 제보를 거둔다. 성공하면 그 행만 바꾸고, 결과는 [events]로 알린다. */
    fun sendReport(kind: CafeteriaReportKind, target: CafeteriaMenuReportTarget, withdraw: Boolean) {
        reportGeneration.incrementAndGet()
        viewModelScope.launch {
            val result = reportRepository.send(kind, target, withdraw)
            val snapshot = result.getOrNull()
            val event = if (snapshot != null) {
                val current = reports.value
                if (current != null && current.date == clock.value.toLocalDate()) {
                    reportGeneration.incrementAndGet()
                    reports.value = current.copy(reports = current.reports + (target to snapshot))
                } else {
                    refreshReports()
                }
                if (withdraw) CafeteriaReportEvent.Withdrawn else CafeteriaReportEvent.Sent
            } else {
                when ((result.exceptionOrNull() as? CafeteriaReportException)?.failure) {
                    CafeteriaReportFailure.MenuNotFound -> {
                        // 캐시해 둔 뒤 메뉴가 바뀌었다: 오늘 메뉴를 네트워크로 다시 받아 지난 행을 없앤다.
                        reloadTodayFromNetwork()
                        refreshReports()
                        CafeteriaReportEvent.MenuChanged
                    }
                    CafeteriaReportFailure.RateLimited -> CafeteriaReportEvent.RateLimited
                    else -> CafeteriaReportEvent.Failed
                }
            }
            reportEvents.send(event)
        }
    }

    /** 오늘 메뉴를 캐시 없이 다시 받는다. 지금 오늘을 보고 있으면 화면도 다시 그린다(다른 날을 보고 있으면 돌아올 때 쓴다). */
    private suspend fun reloadTodayFromNetwork() {
        val campus = campusID.first()
        val today = clock.value.toLocalDate()
        lastReady.remove(today to campus)
        fetch(today, campus, FetchPolicy.NetworkOnly)
        if (date.value == today) retry()
    }

    /** 화면이 보이는 동안 매 분 부른다. 배지가 지금 시각을 따라가고, 자정을 넘기면 '오늘'도 바뀐다. 오래된 오늘 메뉴는 다시 받는다. */
    fun tick() {
        clock.value = now()
        // 아직 받지 못한 날은 처음 받기나 다시 시도가 맡는다.
        val key = shownKey ?: return
        if (key.first == date.value && lastReady.containsKey(key) && isStaleToday(key)) retry()
    }

    /** 식당 정보 시트는 고른 날짜와 상관없이 오늘 기준이다. 이미 받아 둔 값이 있으면 다시 받지 않는다. 받지 못하면 null. */
    suspend fun todaySources(): List<CafeteriaSource>? {
        val campus = campusID.first()
        val today = clock.value.toLocalDate()
        return (lastReady[today to campus] ?: fetch(today, campus))?.sources
    }

    private fun ZonedDateTime.minutesOfDay() = hour * 60 + minute

    private companion object {
        const val ERICA_CAMPUS_ID = 2
        val MEAL_BY_TAB = mapOf("breakfast" to MealPeriod.BREAKFAST, "lunch" to MealPeriod.LUNCH, "dinner" to MealPeriod.DINNER)
    }
}
