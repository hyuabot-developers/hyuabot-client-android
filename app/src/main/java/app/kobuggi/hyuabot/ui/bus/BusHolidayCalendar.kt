package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.PublicHolidayQuery
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

/** [start]~[end] 사이 공휴일. 실패하면 예외를 던진다. */
fun interface BusHolidayFetcher {
    suspend fun fetch(start: LocalDate, end: LocalDate): List<LocalDate>
}

/**
 * 노선버스는 공휴일에 일요일 시간표를 쓴다(iOS BusHolidayCalendar). 하루에 한 번만 받고, 실패하면 5분 뒤에 다시 시도한다.
 * 받기 전에는 빈 집합이라 평일 · 토 · 일 구분만 쓴다. 폴링은 이 로딩을 기다리지 않는다.
 */
@Singleton
class BusHolidayCalendar(private val fetcher: BusHolidayFetcher) {
    @Inject
    constructor(apolloClient: ApolloClient) : this(ApolloBusHolidayFetcher(apolloClient))

    private val _holidays = MutableStateFlow<Set<LocalDate>>(emptySet())
    val holidays: StateFlow<Set<LocalDate>> = _holidays.asStateFlow()

    private var loadedDay: LocalDate? = null
    private var lastFailureAt: LocalDateTime? = null
    private val loading = Mutex()

    /** 오늘 값이 아직 없고 로딩 중이 아니며 재시도 간격이 지났을 때만 받는다. 값이 바뀌었으면 true. */
    suspend fun refreshIfNeeded(now: LocalDateTime): Boolean {
        val today = now.toLocalDate()
        if (loadedDay == today) return false
        lastFailureAt?.let { if (Duration.between(it, now).seconds < RETRY_INTERVAL_SECONDS) return false }
        if (!loading.tryLock()) return false
        try {
            val list = fetcher.fetch(today.minusDays(LOOKBACK_DAYS), today.plusDays(1)).toSet()
            val changed = list != _holidays.value
            _holidays.value = list
            loadedDay = today
            lastFailureAt = null
            return changed
        } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            lastFailureAt = now
            return false
        } finally {
            loading.unlock()
        }
    }

    companion object {
        const val LOOKBACK_DAYS = 36L
        const val RETRY_INTERVAL_SECONDS = 300L
    }
}

internal class ApolloBusHolidayFetcher(private val apolloClient: ApolloClient) : BusHolidayFetcher {
    override suspend fun fetch(start: LocalDate, end: LocalDate): List<LocalDate> {
        val response = apolloClient.query(PublicHolidayQuery(start = start, end = end))
            .fetchPolicy(FetchPolicy.NetworkOnly).execute()
        val data = response.data
        if (response.exception != null || data == null) error("public holidays failed")
        return data.publicHolidays
    }
}
