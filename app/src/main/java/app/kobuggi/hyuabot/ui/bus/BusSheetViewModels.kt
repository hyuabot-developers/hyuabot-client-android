package app.kobuggi.hyuabot.ui.bus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.BusDepartureLogDialogQuery
import app.kobuggi.hyuabot.BusStopDialogQuery
import app.kobuggi.hyuabot.type.BusRouteStopInput
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 시트 데이터의 공통 상태. */
sealed interface BusSheetState<out T> {
    data object Loading : BusSheetState<Nothing>

    data object Failed : BusSheetState<Nothing>

    data class Ready<T>(val value: T) : BusSheetState<T>
}

/** 방향 하나의 첫차 · 막차. [terminalName]은 종점 정류장 이름. */
data class BusRunningEntry(val first: LocalTime, val last: LocalTime, val terminalName: String)

/** 노선 운행사. [telephone]은 서버 값 그대로(비어 있을 수 있다). */
data class BusRouteCompany(val name: String, val telephone: String)

data class BusRouteRunning(
    val routeName: String,
    val up: BusRunningEntry,
    val down: BusRunningEntry,
    /** 서버 노선 유형 코드 · 이름. 코드를 모르면 화면이 [typeName]을 쓴다. */
    val typeCode: String = "",
    val typeName: String = "",
    val company: BusRouteCompany? = null,
)

data class BusStopSheetModel(
    val stopName: String,
    val latitude: Double,
    val longitude: Double,
    /** 노선 이름순. */
    val routes: List<BusRouteRunning>,
)

@HiltViewModel
class BusStopSheetViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private val _state = MutableStateFlow<BusSheetState<BusStopSheetModel>>(BusSheetState.Loading)
    val state: StateFlow<BusSheetState<BusStopSheetModel>> = _state.asStateFlow()

    private var loadedFor: Pair<Int, List<Int>>? = null
    private var job: kotlinx.coroutines.Job? = null

    fun load(stopId: Int, routeIds: List<Int>, force: Boolean = false) {
        val target = stopId to routeIds
        if (!force && loadedFor == target && _state.value is BusSheetState.Ready) return
        loadedFor = target
        _state.value = BusSheetState.Loading
        job?.cancel()
        job = viewModelScope.launch {
            val response = try {
                apolloClient.query(BusStopDialogQuery(routeIds.map { BusRouteStopInput(route = it, stop = stopId) }))
                    .fetchPolicy(FetchPolicy.NetworkOnly).execute()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val buses = response?.data?.bus
            val stop = buses?.firstOrNull()?.stop
            _state.value = if (buses != null && stop != null && response.exception == null) {
                BusSheetState.Ready(
                    BusStopSheetModel(
                        stopName = stop.name,
                        latitude = stop.latitude,
                        longitude = stop.longitude,
                        routes = buses.map { bus ->
                            val running = bus.route.runningTime
                            BusRouteRunning(
                                routeName = bus.route.name,
                                up = BusRunningEntry(running.up.first, running.up.last, running.up.terminal.name),
                                down = BusRunningEntry(running.down.first, running.down.last, running.down.terminal.name),
                                typeCode = bus.route.type.code,
                                typeName = bus.route.type.name,
                                company = busRouteCompanyOf(bus.route.company.name, bus.route.company.telephone),
                            )
                        }.sortedBy { it.routeName },
                    ),
                )
            } else {
                BusSheetState.Failed
            }
        }
    }
}

/** 출발 기록 시트가 받아 둔 날짜별 기록. 접기 · 다음 시각은 [BusDisplayLogic.departureLogs]로 계산한다. */
data class BusDepartureLogModel(val dates: List<LocalDate>, val columns: List<List<LocalTime>>)

@HiltViewModel
class BusDepartureLogViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private val _state = MutableStateFlow<BusSheetState<BusDepartureLogModel>>(BusSheetState.Loading)
    val state: StateFlow<BusSheetState<BusDepartureLogModel>> = _state.asStateFlow()

    private var job: kotlinx.coroutines.Job? = null

    fun load(stopId: Int, routeIds: List<Int>, today: LocalDate = LocalDate.now()) {
        val dates = BusDisplayLogic.logColumnDates(today)
        _state.value = BusSheetState.Loading
        job?.cancel()
        job = viewModelScope.launch {
            val response = try {
                apolloClient.query(
                    BusDepartureLogDialogQuery(
                        routeIds.map { BusRouteStopInput(route = it, stop = stopId, dates = Optional.present(dates)) },
                    ),
                ).fetchPolicy(FetchPolicy.NetworkOnly).execute()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val buses = response?.data?.bus
            _state.value = if (buses != null && response.exception == null) {
                val logs = buses.flatMap { it.log }
                BusSheetState.Ready(
                    BusDepartureLogModel(dates, dates.map { date -> logs.filter { it.date == date }.map { it.time }.sorted() }),
                )
            } else {
                BusSheetState.Failed
            }
        }
    }
}
