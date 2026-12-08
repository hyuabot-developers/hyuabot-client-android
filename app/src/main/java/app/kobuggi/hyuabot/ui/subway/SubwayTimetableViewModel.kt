package app.kobuggi.hyuabot.ui.subway

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.SubwayRealtimePageQuery
import app.kobuggi.hyuabot.SubwayTimetablePageQuery
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.type.SubwayStationInput
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SubwayTimetableLoad {
    data object Loading : SubwayTimetableLoad

    data object Failed : SubwayTimetableLoad

    data class Ready(val weekdays: List<SubwayDeparture>, val weekends: List<SubwayDeparture>) : SubwayTimetableLoad
}

/**
 * 전철 시간표 화면 상태. [today]는 운행일(04시 전은 전날) 요일이다. [delays](열차번호 → 지연 분)는 보이는 동안 15초마다 받는
 * 실시간 도착에서 오고, 갱신할 때 [now] · [today]도 함께 새로 잡는다. 요일을 바꾸면 접기를 초기화한다.
 */
data class SubwayTimetableUiState(
    val line: SubwayLine,
    val heading: SubwayHeading,
    val now: LocalDateTime,
    val today: SubwayDayType,
    val day: SubwayDayType = today,
    val expanded: Boolean = false,
    val load: SubwayTimetableLoad = SubwayTimetableLoad.Loading,
    val delays: Map<String, Int> = emptyMap(),
) {
    val merged: Boolean get() = SubwayDisplayLogic.isMerged(line, heading)
}

@HiltViewModel
class SubwayTimetableViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private var _state: MutableStateFlow<SubwayTimetableUiState>? = null
    private var readOnlyState: StateFlow<SubwayTimetableUiState>? = null

    /** 같은 객체를 돌려줘야 collectAsStateWithLifecycle이 재구성마다 다시 시작하지 않는다. */
    val state: StateFlow<SubwayTimetableUiState>
        get() = readOnlyState ?: checkNotNull(_state) { "start() must be called first" }.asStateFlow().also { readOnlyState = it }

    /** 같은 화면에서 다시 불러도 처음 한 번만 시작한다(회전 · 복귀). */
    fun start(stationID: String, heading: String, now: LocalDateTime = LocalDateTime.now()) {
        if (_state != null) return
        val line = if (stationID == SubwayDisplayLogic.SUIN_STATION_ID) SubwayLine.Suin else SubwayLine.Line4
        val direction = if (heading == SubwayHeading.Down.api) SubwayHeading.Down else SubwayHeading.Up
        _state = MutableStateFlow(SubwayTimetableUiState(line, direction, now, SubwayDayType.serviceDay(now)))
        load()
    }

    /** 디버그 고정 화면: 네트워크 없이 주어진 상태로 시작한다. */
    fun startFixture(fixture: SubwayTimetableUiState) {
        if (_state == null) _state = MutableStateFlow(fixture)
    }

    fun load() {
        val flow = _state ?: return
        flow.update { it.copy(load = SubwayTimetableLoad.Loading) }
        val current = flow.value
        viewModelScope.launch {
            val primary = async { fetchRows(SubwayDisplayLogic.timetableStation(current.line), current.heading) }
            val suin = if (current.merged) async { fetchRows(SubwayDisplayLogic.SUIN_STATION_ID, SubwayHeading.Down) } else null
            val primaryRows = primary.await()
            val suinRows = suin?.await()
            if (primaryRows == null || (current.merged && suinRows == null)) {
                flow.update { it.copy(load = SubwayTimetableLoad.Failed) }
                return@launch
            }
            fun lineDepartures(rows: List<SubwayTimetablePageQuery.Timetable>, line: SubwayLine, day: SubwayDayType) =
                SubwayDisplayLogic.departuresWithTrainNumbers(
                    rows.filter { it.weekday == day.api }.map { SubwayTimetableInput(it.time, it.terminal.name, it.trainNumber) },
                    line,
                )

            fun departures(day: SubwayDayType): List<SubwayDeparture> {
                val primaryList = lineDepartures(primaryRows, current.line, day)
                if (!current.merged) return primaryList
                return SubwayDisplayLogic.merged(listOf(primaryList, lineDepartures(suinRows.orEmpty(), SubwayLine.Suin, day)))
            }
            flow.update { it.copy(load = SubwayTimetableLoad.Ready(departures(SubwayDayType.Weekdays), departures(SubwayDayType.Weekends))) }
        }
    }

    /**
     * 늦은 열차를 새로 받는다(화면이 보이는 동안 15초마다). 실패하면 오래된 지연을 지우고, 시계와 운행일(04시 경계)은 계속 움직인다.
     * 바뀐 것이 없으면 상태를 그대로 둔다.
     */
    suspend fun refreshDelays() {
        val flow = _state ?: return
        val current = flow.value
        val delays = fetchDelays(current)
        val now = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES)
        val today = SubwayDayType.serviceDay(now)
        flow.update {
            val rolled = today != it.today
            it.copy(
                now = now,
                today = today,
                day = if (rolled && it.day == it.today) today else it.day,
                expanded = if (rolled && it.day == it.today) false else it.expanded,
                delays = delays ?: emptyMap(),
            )
        }
    }

    /** 열차번호 → 지연 분. 한대앞 역 방면(합쳐 보기면 수인분당선 하행도)의 실시간 도착만 쓴다. 받지 못하면 null. */
    private suspend fun fetchDelays(current: SubwayTimetableUiState): Map<String, Int>? {
        fun key(station: String, heading: SubwayHeading) = SubwayStationInput(
            stationID = station,
            direction = listOf(heading.api),
            weekdays = listOf(current.today.api),
            limit = Optional.present(DELAY_QUERY_LIMIT),
        )
        val keys = listOf(key(SubwayDisplayLogic.timetableStation(current.line), current.heading)) +
            if (current.merged) listOf(key(SubwayDisplayLogic.SUIN_STATION_ID, SubwayHeading.Down)) else emptyList()
        val response = try {
            apolloClient.query(SubwayRealtimePageQuery(keys = keys, language = DynamicTextTranslator.currentAppLanguageTag()))
                .fetchPolicy(FetchPolicy.NetworkOnly).execute()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        val stations = response.data?.subway
        if (response.exception != null || stations == null) return null
        val delays = mutableMapOf<String, Int>()
        stations.flatMap { it.arrival }.flatMap { it.entries }.forEach { entry ->
            val number = entry.trainNumber
            val delay = entry.delayMinutes
            if (entry.isRealtime && number != null && delay != null) delays[number] = delay
        }
        return delays
    }

    fun selectDay(day: SubwayDayType) {
        _state?.update { it.copy(day = day, expanded = false) }
    }

    fun expand() {
        _state?.update { it.copy(expanded = true) }
    }

    private suspend fun fetchRows(station: String, heading: SubwayHeading): List<SubwayTimetablePageQuery.Timetable>? {
        val response = try {
            apolloClient.query(SubwayTimetablePageQuery(station, listOf(heading.api), DynamicTextTranslator.currentAppLanguageTag()))
                .fetchPolicy(FetchPolicy.NetworkOnly).execute()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        if (response.exception != null) return null
        return response.data?.subway?.firstOrNull()?.timetable
    }

    private companion object {
        const val DELAY_QUERY_LIMIT = 10
    }
}
