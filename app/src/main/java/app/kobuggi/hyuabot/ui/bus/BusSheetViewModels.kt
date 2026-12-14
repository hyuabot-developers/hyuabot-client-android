package app.kobuggi.hyuabot.ui.bus

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.BusApproachSheetQuery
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
import kotlinx.coroutines.Job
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

/**
 * 버스 위치 시트: 노선 하나 · 정류장 하나의 접근 버스. 30초 갱신은 시트가 열린 동안 화면이 [load]를 다시 부르고,
 * 화면에 다시 돌아오면 [refreshIfStale]로 바로 한 번 받는다. [fetch]는 실패하면 null, [clock]은 밀리초(단조 증가).
 */
@HiltViewModel
class BusApproachSheetViewModel internal constructor(
    private val fetch: suspend (routeId: Int, stopId: Int) -> BusApproachSheetModel?,
    private val clock: () -> Long,
) : ViewModel() {
    @Inject
    constructor(apolloClient: ApolloClient) : this({ routeId, stopId -> fetchBusApproach(apolloClient, routeId, stopId) }, SystemClock::elapsedRealtime)

    private val _state = MutableStateFlow<BusSheetState<BusApproachSheetModel>>(BusSheetState.Loading)
    val state: StateFlow<BusSheetState<BusApproachSheetModel>> = _state.asStateFlow()

    private var loadedFor: Pair<Int, Int>? = null
    private var lastSuccessAt: Long? = null
    private var job: Job? = null

    /**
     * [silent]이면 같은 대상의 지금 화면(값 · 오류)을 두고 뒤에서 다시 받는다. 성공하면 값으로 바꾸고, 실패하면
     * 마지막 성공이 [STALE_MILLIS]보다 오래됐을 때만 오류로 바꾼다(그 전에는 그대로 둔다).
     * 대상이 바뀌거나 [silent]가 아니면 로딩부터 다시 보인다.
     */
    fun load(routeId: Int, stopId: Int, silent: Boolean = false) {
        val target = routeId to stopId
        if (loadedFor != target) lastSuccessAt = null
        val keep = silent && loadedFor == target && _state.value !is BusSheetState.Loading
        loadedFor = target
        if (!keep) _state.value = BusSheetState.Loading
        job?.cancel()
        job = viewModelScope.launch {
            val model = fetch(routeId, stopId)
            if (model != null) {
                lastSuccessAt = clock()
                _state.value = BusSheetState.Ready(model)
            } else if (!keep || isOlderThan(STALE_MILLIS)) {
                _state.value = BusSheetState.Failed
            }
        }
    }

    /** 화면에 돌아왔을 때: 받는 중이 아니고 마지막 성공이 [REFRESH_MILLIS]보다 오래됐으면(또는 대상이 다르면) 바로 뒤에서 받는다. */
    fun refreshIfStale(routeId: Int, stopId: Int) {
        if (job?.isActive == true && loadedFor == routeId to stopId) return
        if (loadedFor != routeId to stopId || isOlderThan(REFRESH_MILLIS)) load(routeId, stopId, silent = true)
    }

    private fun isOlderThan(millis: Long): Boolean = lastSuccessAt?.let { clock() - it >= millis } ?: true

    companion object {
        const val REFRESH_MILLIS = 30_000L
        const val STALE_MILLIS = 90_000L
    }
}

/** 접근 버스 한 번 받기. 네트워크 · 응답 오류면 null. */
private suspend fun fetchBusApproach(apolloClient: ApolloClient, routeId: Int, stopId: Int): BusApproachSheetModel? {
    val response = try {
        apolloClient.query(BusApproachSheetQuery(listOf(BusRouteStopInput(route = routeId, stop = stopId))))
            .fetchPolicy(FetchPolicy.NetworkOnly).execute()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    if (response == null || response.exception != null) return null
    return busApproachModelOf(response.data?.bus?.firstOrNull())
}

/** 응답 한 건 → 시트 값. 응답이 없으면 null(오류 화면). [BusApproachSheetQuery.Bus.approach]가 null이면 빈 목록(버스 없음). */
internal fun busApproachModelOf(bus: BusApproachSheetQuery.Bus?): BusApproachSheetModel? {
    bus ?: return null
    return BusApproachSheetModel(
        stopName = bus.stop.name,
        stations = bus.approach.orEmpty().map { station ->
            BusApproachStation(
                sequence = station.sequence,
                name = station.name,
                vehicles = station.vehicles.map { BusApproachVehicle(BusApproachLogic.seatsOf(it.seats)) },
            )
        },
    )
}
