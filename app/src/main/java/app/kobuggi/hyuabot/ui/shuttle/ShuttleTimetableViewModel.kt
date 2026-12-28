package app.kobuggi.hyuabot.ui.shuttle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.ShuttleTimetablePageQuery
import app.kobuggi.hyuabot.ShuttleTimetablePeriodQuery
import app.kobuggi.hyuabot.service.time.CampusTime
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 시간표 화면 상태. 데이터는 조건이 바뀔 때만 받고, 요일 · 접기 · 지금 시각은 화면이 [ShuttleTimetableLogic]으로 계산한다. */
internal sealed interface ShuttleTimetableUiState {
    data object Loading : ShuttleTimetableUiState

    data object Failed : ShuttleTimetableUiState

    /** 그 날짜는 학기 · 방학 어느 운행 기간도 아니다. */
    data class NoPeriod(val date: LocalDate) : ShuttleTimetableUiState

    /**
     * @param items 중복을 없앤 두 탭의 편(평일 · 주말 섞여 있다).
     * @param periodType 서버 기간 값(`semester` 등).
     * @param day 기본 탭과 '오늘' 판정에 쓰는 운행일(기간을 직접 고르면 오늘).
     * @param showDate 캡션에 날짜를 붙일지(기간을 직접 고르면 false).
     * @param holiday [day]가 공휴일이라 주말 탭을 쓴다.
     */
    data class Ready(
        val items: List<ShuttleTimetableItem>,
        val periodType: String,
        val day: LocalDate,
        val showDate: Boolean,
        val holiday: Boolean,
    ) : ShuttleTimetableUiState
}

@HiltViewModel
internal class ShuttleTimetableViewModel @Inject constructor(private val apolloClient: ApolloClient) : ViewModel() {
    private val _state = MutableStateFlow<ShuttleTimetableUiState>(ShuttleTimetableUiState.Loading)
    val state: StateFlow<ShuttleTimetableUiState> = _state.asStateFlow()

    private val _query = MutableStateFlow<ShuttleTimetableQuery?>(null)

    /** 지금 보여 주는 조건. [start] 전에는 null. */
    val query: StateFlow<ShuttleTimetableQuery?> = _query.asStateFlow()

    private var job: Job? = null

    /** 화면을 처음 열 때만 받는다(회전 · 복귀로 다시 받지 않는다). */
    fun start(initial: ShuttleTimetableQuery) {
        if (_query.value == null) apply(initial)
    }

    /** 조건 시트의 [시간표 보기]: 조건을 바꾸고 다시 받는다. */
    fun apply(query: ShuttleTimetableQuery) {
        _query.value = query
        load(query)
    }

    fun retry() {
        _query.value?.let(::load)
    }

    private fun load(query: ShuttleTimetableQuery) {
        _state.value = ShuttleTimetableUiState.Loading
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = try {
                fetch(query)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ShuttleTimetableUiState.Failed
            }
        }
    }

    private suspend fun fetch(query: ShuttleTimetableQuery): ShuttleTimetableUiState {
        val today = ShuttleDisplayLogic.serviceDate(CampusTime.now().toLocalDateTime())
        val explicit = query.period.api
        val day = if (query.period == ShuttlePeriodChoice.Date) query.date ?: today else today
        // 기간을 직접 고른 경우 기간은 묻지 않지만, 오늘이 공휴일인지는 기본 탭에 필요해 참고로만 받는다.
        val info = periodInfo(day)
        if (explicit == null && info == null) return ShuttleTimetableUiState.Failed
        val periodType = explicit ?: info?.shuttle?.period?.type ?: return ShuttleTimetableUiState.NoPeriod(day)
        val response = apolloClient.query(
            ShuttleTimetablePageQuery(day, listOf(periodType), query.stop.id, listOf(query.direction.key)),
        ).fetchPolicy(FetchPolicy.CacheFirst).execute()
        val data = response.data
        if (data == null || response.exception != null) return ShuttleTimetableUiState.Failed
        val orders = data.shuttle.stops.firstOrNull()?.timetable?.order.orEmpty()
        val items = ShuttleTimetableLogic.dedupe(
            orders.map { order ->
                ShuttleTimetableItem(
                    order.time, order.weekday, order.route.tag, order.route.name,
                    order.stops.map { ShuttleVia(it.stop, it.time) }, order.temporary,
                )
            },
        )
        return ShuttleTimetableUiState.Ready(
            items = items,
            periodType = periodType,
            day = day,
            showDate = explicit == null,
            holiday = info?.shuttle?.holiday != null,
        )
    }

    /** 그 날짜의 기간 · 공휴일. 받지 못하면 null. */
    private suspend fun periodInfo(date: LocalDate): ShuttleTimetablePeriodQuery.Data? {
        val response = try {
            apolloClient.query(ShuttleTimetablePeriodQuery(date)).fetchPolicy(FetchPolicy.CacheFirst).execute()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        return response.data?.takeIf { response.exception == null }
    }
}
