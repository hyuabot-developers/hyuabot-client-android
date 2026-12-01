package app.kobuggi.hyuabot.ui.shuttle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.ShuttlePeriodQuery
import app.kobuggi.hyuabot.ShuttleStopDialogQuery
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.bus.BusSheetState
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 한 방면의 첫차 · 막차. 그 요일 종류에 편이 없으면 null('운행 안 함'). */
internal data class ShuttleSpan(val first: LocalTime, val last: LocalTime)

internal data class ShuttleDirectionSpans(val direction: ShuttleDirection, val weekday: ShuttleSpan?, val weekend: ShuttleSpan?)

/** 정류장 정보 시트: 방면 카드 순서(실시간 화면 카드와 같음)대로. */
internal data class ShuttleStopSheetModel(val directions: List<ShuttleDirectionSpans>)

/** 첫차 · 막차는 04:00 운행일 순서로 가린다(자정 넘은 막차가 23시대 뒤에 온다). 비었으면 null. */
internal fun shuttleSpanOf(times: List<LocalTime>): ShuttleSpan? {
    if (times.isEmpty()) return null
    val sorted = times.sortedBy { ShuttleDisplayLogic.serviceSeconds(it) }
    return ShuttleSpan(sorted.first(), sorted.last())
}

/**
 * 평일 · 주말 표본 날짜(iOS ShuttleStopInfoVC): 오늘부터 7일 안에서 처음 나오는 평일과 처음 나오는 토 · 일.
 * 서버는 날짜를 준 하루만 답하므로 두 날짜의 기간으로 평일 · 주말 시간표를 따로 받는다.
 */
internal fun shuttleSampleDates(today: LocalDate): Pair<LocalDate?, LocalDate?> {
    val week = (0L until 7L).map { today.plusDays(it) }
    val weekend = { date: LocalDate -> date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY }
    return week.firstOrNull { !weekend(it) } to week.firstOrNull(weekend)
}

/** 정류장 정보 시트의 데이터. 정류장이 바뀌면 다시 받는다. */
@HiltViewModel
internal class ShuttleStopSheetViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private val _state = MutableStateFlow<BusSheetState<ShuttleStopSheetModel>>(BusSheetState.Loading)
    val state: StateFlow<BusSheetState<ShuttleStopSheetModel>> = _state.asStateFlow()

    private var loadedFor: ShuttleStop? = null
    private var job: Job? = null

    fun load(stop: ShuttleStop, force: Boolean = false) {
        if (!force && loadedFor == stop && _state.value is BusSheetState.Ready) return
        loadedFor = stop
        _state.value = BusSheetState.Loading
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = try {
                BusSheetState.Ready(fetch(stop))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                BusSheetState.Failed
            }
        }
    }

    private suspend fun fetch(stop: ShuttleStop): ShuttleStopSheetModel {
        val (weekdaySample, weekendSample) = shuttleSampleDates(ShuttleDisplayLogic.serviceDate(CampusTime.now().toLocalDateTime()))
        val weekdayDestinations = destinationsOn(stop, weekdaySample)
        val weekendDestinations = destinationsOn(stop, weekendSample)
        return ShuttleStopSheetModel(
            stop.directions.map { direction ->
                ShuttleDirectionSpans(
                    direction,
                    weekday = shuttleSpanOf(timesOf(weekdayDestinations, direction, weekday = true)),
                    weekend = shuttleSpanOf(timesOf(weekendDestinations, direction, weekday = false)),
                )
            },
        )
    }

    private fun timesOf(
        destinations: List<ShuttleStopDialogQuery.Destination>,
        direction: ShuttleDirection,
        weekday: Boolean,
    ): List<LocalTime> = destinations.filter { it.destination == direction.key }
        .flatMap { it.entries }
        .filter { it.weekday == weekday }
        .map { it.time }

    /** 그 날짜의 운행 기간으로 받은 방면별 시간표. 날짜가 없거나 운행 기간이 아니면 비어 있다. */
    private suspend fun destinationsOn(stop: ShuttleStop, date: LocalDate?): List<ShuttleStopDialogQuery.Destination> {
        if (date == null) return emptyList()
        val period = apolloClient.query(ShuttlePeriodQuery(date)).fetchPolicy(FetchPolicy.CacheFirst).execute()
        val periodData = period.data
        if (periodData == null || period.exception != null) error("shuttle period failed")
        val type = periodData.shuttle.period?.type ?: return emptyList()
        val response = apolloClient.query(ShuttleStopDialogQuery(stop.id, listOf(type))).fetchPolicy(FetchPolicy.CacheFirst).execute()
        val data = response.data
        if (data == null || response.exception != null) error("shuttle stop failed")
        return data.shuttle.stops.firstOrNull()?.timetable?.destination.orEmpty()
    }
}
