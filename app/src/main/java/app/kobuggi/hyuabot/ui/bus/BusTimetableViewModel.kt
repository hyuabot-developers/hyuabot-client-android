package app.kobuggi.hyuabot.ui.bus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.BusTimetablePageQuery
import app.kobuggi.hyuabot.type.BusRouteStopInput
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 시간표 화면이 그릴 값. 데이터는 한 번만 받고, 요일 · 노선 · 접기는 화면이 [BusDisplayLogic]으로 계산한다. */
data class BusTimetableModel(val items: List<BusTimetableItem>) {
    /** 이름순 노선들. 노선 칩이 쓴다. */
    val routeNames: List<String> = items.map { it.route }.distinct().sorted()
}

sealed interface BusTimetableUiState {
    data object Loading : BusTimetableUiState

    data object Failed : BusTimetableUiState

    data class Ready(val model: BusTimetableModel) : BusTimetableUiState
}

@HiltViewModel
class BusTimetableViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val holidayCalendar: BusHolidayCalendar,
) : ViewModel() {
    private val _state = MutableStateFlow<BusTimetableUiState>(BusTimetableUiState.Loading)
    val state: StateFlow<BusTimetableUiState> = _state.asStateFlow()

    /** 공휴일은 일요일 시간표를 쓴다. 받기 전에는 빈 집합이다. */
    val holidays: StateFlow<Set<java.time.LocalDate>> = holidayCalendar.holidays

    private var loadedFor: Pair<Int, List<Int>>? = null

    /** 같은 정류장 · 노선으로는 한 번만 받는다. [force]는 다시 시도. */
    fun load(stopId: Int, routeIds: List<Int>, force: Boolean = false) {
        val target = stopId to routeIds
        if (!force && loadedFor == target && _state.value is BusTimetableUiState.Ready) return
        loadedFor = target
        _state.value = BusTimetableUiState.Loading
        viewModelScope.launch {
            launch { holidayCalendar.refreshIfNeeded(java.time.LocalDateTime.now()) }
            val response = try {
                apolloClient.query(BusTimetablePageQuery(routeIds.map { BusRouteStopInput(route = it, stop = stopId) }))
                    .fetchPolicy(FetchPolicy.CacheFirst).execute()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            val data = response?.data
            _state.value = if (data != null && response.exception == null) {
                BusTimetableUiState.Ready(
                    BusTimetableModel(
                        data.bus.flatMap { bus -> bus.timetable.map { BusTimetableItem(bus.route.name, it.weekday, it.time) } },
                    ),
                )
            } else {
                BusTimetableUiState.Failed
            }
        }
    }
}
