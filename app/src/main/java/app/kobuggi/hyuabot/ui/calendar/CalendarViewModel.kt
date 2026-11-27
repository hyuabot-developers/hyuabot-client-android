package app.kobuggi.hyuabot.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.CalendarPageQuery
import app.kobuggi.hyuabot.CalendarPageVersionQuery
import app.kobuggi.hyuabot.service.database.AppDatabase
import app.kobuggi.hyuabot.service.database.entity.Event
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.util.QueryError
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 화면이 그리는 모든 값. [month]는 이동 가능한 범위 안으로 맞춘 값이고,
 * [events]는 숨긴 분류까지 모두 담은 전체 일정이다 (분류 칩과 달 범위가 전체 일정을 기준으로 하기 때문).
 */
data class CalendarUiState(
    val month: YearMonth,
    val selected: LocalDate? = null,
    val hidden: Set<Int> = emptySet(),
    val events: List<CalendarEvent> = emptyList(),
    val isLoading: Boolean = false,
    val error: QueryError? = null,
    val today: LocalDate = CalendarLayoutLogic.today(),
    val firstDayOfWeek: DayOfWeek = DayOfWeek.SUNDAY,
) {
    val range: ClosedRange<YearMonth>? get() = CalendarLayoutLogic.monthRange(events)
    val categories: List<CalendarCategoryItem> get() = CalendarLayoutLogic.categoryItems(events)
    val visibleEvents: List<CalendarEvent> get() = CalendarLayoutLogic.visibleEvents(events, hidden)
    val canGoPrevious: Boolean get() = range?.let { month > it.start } ?: false
    val canGoNext: Boolean get() = range?.let { month < it.endInclusive } ?: false
}

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val database: AppDatabase,
) : ViewModel() {
    /** 사용자가 고른 값. [month]가 null이면 아직 고르지 않은 것이라 오늘이 속한 달을 쓴다. */
    private data class Local(
        val month: YearMonth? = null,
        val selected: LocalDate? = null,
        val hidden: Set<Int> = emptySet(),
        val isLoading: Boolean = true,
        val error: QueryError? = null,
    )

    private val local = MutableStateFlow(Local())
    private val fixture = MutableStateFlow<CalendarFixtureData?>(null)
    private var started = false
    private val firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    val state: StateFlow<CalendarUiState> = combine(
        database.calendarDao().getAll().map { list -> list.map(::toCalendarEvent) },
        local,
        fixture,
    ) { stored, local, fixture ->
        val events = fixture?.events ?: stored
        val today = fixture?.today ?: CalendarLayoutLogic.today()
        val range = CalendarLayoutLogic.monthRange(events)
        CalendarUiState(
            month = CalendarLayoutLogic.clampMonth(local.month ?: YearMonth.from(today), range),
            selected = local.selected,
            hidden = local.hidden,
            events = events,
            isLoading = local.isLoading,
            error = local.error,
            today = today,
            firstDayOfWeek = firstDayOfWeek,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CalendarUiState(month = YearMonth.from(CalendarLayoutLogic.today()), isLoading = true, firstDayOfWeek = firstDayOfWeek),
    )

    /** 화면에 처음 들어올 때 한 번만 호출한다. 디버그 픽스처가 있으면 네트워크 없이 그 상태를 그대로 보여 준다. */
    fun start(fixtureQuery: String? = null, debug: Boolean = false) {
        if (started) return
        started = true
        if (debug && fixtureQuery != null) {
            val data = CalendarFixture.parse(fixtureQuery)
            fixture.value = data
            local.value = Local(
                month = data.month,
                selected = data.selected,
                hidden = data.hidden,
                isLoading = data.loading,
                error = if (data.error) QueryError.SERVER_ERROR else null,
            )
        } else {
            fetchCalendarVersion()
        }
    }

    fun selectDate(date: LocalDate) {
        local.update { it.copy(selected = if (it.selected == date) null else date) }
    }

    fun clearSelection() {
        local.update { it.copy(selected = null) }
    }

    /** 달을 옮기면 선택이 풀린다. 범위를 벗어나는 이동은 무시한다. */
    fun moveMonth(delta: Int) {
        val current = state.value
        val target = current.month.plusMonths(delta.toLong())
        if (CalendarLayoutLogic.clampMonth(target, current.range) != target) return
        local.update { it.copy(month = target, selected = null) }
    }

    /** 이번 달(Asia/Seoul)로 돌아오고 선택을 푼다. */
    fun goToday() {
        local.update { it.copy(month = null, selected = null) }
    }

    fun toggleCategory(id: Int) {
        val all = state.value.categories.map { it.id }
        local.update { it.copy(hidden = CalendarLayoutLogic.toggledHidden(it.hidden, id, all)) }
    }

    fun retry() {
        if (fixture.value != null) return
        local.update { it.copy(isLoading = true, error = null) }
        fetchCalendarVersion()
    }

    private fun fetchCalendarVersion() {
        local.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val response = apolloClient.query(CalendarPageVersionQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute()
            if (response.data == null || response.exception != null) {
                finish(QueryError.SERVER_ERROR)
            } else if (response.data?.calendar != null) {
                val localVersion = userPreferencesRepository.calendarVersion.first()
                val serverVersion = response.data?.calendar?.version
                val localizedVersion = localizedVersion(serverVersion)
                if (localVersion != localizedVersion || database.calendarDao().count() == 0) {
                    fetchEvents()
                } else {
                    finish(null)
                }
            } else {
                finish(QueryError.UNKNOWN_ERROR)
            }
        }
    }

    private suspend fun fetchEvents() {
        val dao = database.calendarDao()
        val response = apolloClient.query(CalendarPageQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute()
        if (response.data == null || response.exception != null) {
            finish(QueryError.SERVER_ERROR)
        } else if (response.data?.calendar != null) {
            dao.deleteAll()
            response.data?.calendar?.let { calendar ->
                val events = withContext(Dispatchers.Default) {
                    calendar.categories.flatMap { category ->
                        category.events.map {
                            Event(
                                eventID = it.seq,
                                title = it.title,
                                description = it.description,
                                startDate = it.start.toString(),
                                endDate = it.end.toString(),
                                category = category.name,
                                categoryID = category.seq,
                            )
                        }
                    }
                }
                dao.insertAll(*events.toTypedArray())
                translateEventsInCache(events)
                calendar.version.let { version -> userPreferencesRepository.setCalendarVersion(localizedVersion(version)) }
            }
            finish(null)
        } else {
            finish(QueryError.UNKNOWN_ERROR)
        }
    }

    private fun finish(error: QueryError?) {
        local.update { it.copy(isLoading = false, error = error) }
    }

    private suspend fun translateEventsInCache(events: List<Event>) {
        val translatedEvents = withContext(Dispatchers.Default) {
            events.map {
                it.copy(
                    title = DynamicTextTranslator.translateForCurrentAppLocale(it.title),
                    description = DynamicTextTranslator.translateForCurrentAppLocale(it.description),
                )
            }
        }
        database.calendarDao().insertAll(*translatedEvents.toTypedArray())
    }

    private fun localizedVersion(version: String?): String {
        return "${version.orEmpty()}:${DynamicTextTranslator.currentAppLanguageTag()}"
    }

    private fun toCalendarEvent(event: Event) = CalendarEvent(
        id = event.eventID,
        title = event.title,
        start = CalendarLayoutLogic.parseDate(event.startDate),
        end = CalendarLayoutLogic.parseDate(event.endDate),
        categoryID = event.categoryID,
        categoryName = event.category,
    )
}
