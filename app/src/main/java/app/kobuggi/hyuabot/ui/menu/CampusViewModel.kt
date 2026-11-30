package app.kobuggi.hyuabot.ui.menu

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.CalendarPageQuery
import app.kobuggi.hyuabot.CommuterBusPageQuery
import app.kobuggi.hyuabot.service.database.AppDatabase
import app.kobuggi.hyuabot.service.database.entity.Event
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.ui.calendar.CalendarEvent
import app.kobuggi.hyuabot.ui.calendar.CalendarLayoutLogic
import app.kobuggi.hyuabot.ui.commuter.CommuterLogic
import app.kobuggi.hyuabot.ui.commuter.CommuterRoute
import app.kobuggi.hyuabot.ui.commuter.CommuterServiceContext
import app.kobuggi.hyuabot.ui.commuter.GeoPoint
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.ZonedDateTime
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 캠퍼스 허브가 그리는 값 전부. [hero]와 [showsEventCard]는 [CampusLogic]이 정한다. */
data class CampusUiState(
    val campusID: Int = CampusLogic.ERICA_CAMPUS_ID,
    val hero: CampusHero = CampusHero.Loading,
    val events: List<CampusEvent> = emptyList(),
    val showsEventCard: Boolean = false,
)

@HiltViewModel
class CampusViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    private val database: AppDatabase,
    private val preferences: UserPreferencesRepository,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    private data class Commuter(
        val load: CommuterLoadState = CommuterLoadState.Loading,
        val routes: List<CommuterRoute> = emptyList(),
        val context: CommuterServiceContext? = null,
    )

    private val clock: Clock = Clock.system(CommuterLogic.ZONE)
    private val commuter = MutableStateFlow(Commuter())
    private val minute = MutableStateFlow(nowMinute())
    private var loadJob: Job? = null
    private var started = false

    val state: StateFlow<CampusUiState> = combine(
        preferences.campusID,
        database.calendarDao().getAll().map { list -> list.map(::toCalendarEvent) },
        commuter,
        minute,
    ) { campusID, stored, commuter, now ->
        val hasCommuter = CampusLogic.hasCommuter(campusID)
        val events = CampusLogic.upcomingEvents(stored, now.toLocalDate())
        val hero = commuter.context
            ?.takeIf { hasCommuter }
            ?.let { CampusLogic.commuterHero(commuter.routes, it.copy(date = now.toLocalDate(), nowMinutes = now.hour * 60 + now.minute)) }
        val resolved = CampusLogic.hero(hasCommuter, commuter.load, hero, events)
        CampusUiState(campusID, resolved, events, CampusLogic.showsEventCard(resolved, hasCommuter, events))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CampusUiState())

    /** 화면에 처음 들어올 때 한 번만 부른다. */
    fun start() {
        if (started) return
        started = true
        load()
        viewModelScope.launch { fillEventCacheIfEmpty() }
    }

    fun retry() = load()

    /** 화면이 보이는 동안 매 분, 그리고 다시 앞으로 올 때 부른다. 날짜가 바뀌면 통학버스 정보를 다시 받는다. */
    fun tick() {
        val now = nowMinute()
        val previous = minute.value
        minute.value = now
        if (now.toLocalDate() != previous.toLocalDate() && commuter.value.load == CommuterLoadState.Ready) load()
    }

    private fun nowMinute(): ZonedDateTime = ZonedDateTime.now(clock).withSecond(0).withNano(0)

    private fun load() {
        if (loadJob?.isActive == true) return
        commuter.update { it.copy(load = if (it.context == null) CommuterLoadState.Loading else it.load) }
        loadJob = viewModelScope.launch {
            val now = ZonedDateTime.now(clock)
            val location = async { currentLocation() }
            val page = try {
                apolloClient.query(CommuterBusPageQuery(now.toLocalDate())).fetchPolicy(FetchPolicy.NetworkOnly).execute()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val data = page?.data
            if (data == null || page.exception != null) {
                location.cancel()
                commuter.update { it.copy(load = CommuterLoadState.Failed) }
                return@launch
            }
            val korean = Locale.getDefault().language == "ko"
            val routes = CommuterLogic.routes(
                data.commute.map { r ->
                    CommuterLogic.CommuteInput(
                        r.name, r.description.korean, r.description.english,
                        r.timetable.map { t ->
                            CommuterLogic.EntryInput(
                                t.name, t.order, t.time.toString(), t.stop?.name, t.stop?.description, t.stop?.latitude, t.stop?.longitude,
                            )
                        },
                    )
                },
                korean,
            )
            val period = data.shuttle.period
            val context = CommuterServiceContext(
                date = now.toLocalDate(),
                nowMinutes = now.hour * 60 + now.minute,
                periodType = period?.type,
                periodEndDay = period?.end?.let(CommuterLogic::periodBoundaryDay),
                holidayType = data.shuttle.holiday?.type,
                userLocation = null,
            )
            // 위치(최대 4초)를 기다리지 않고 첫 정류장 기준으로 먼저 그린 뒤, 위치가 오면 가까운 정류장으로 바꾼다.
            commuter.value = Commuter(CommuterLoadState.Ready, routes, context)
            minute.value = nowMinute()
            val here = location.await() ?: return@launch
            commuter.update { it.copy(context = it.context?.copy(userLocation = here)) }
        }
    }

    /** 학사일정 화면을 아직 한 번도 열지 않아 캐시가 비어 있을 때만 내려받는다(이후 갱신은 학사일정 화면이 맡는다). */
    private suspend fun fillEventCacheIfEmpty() {
        val dao = database.calendarDao()
        if (dao.count() > 0) return
        val response = try {
            apolloClient.query(CalendarPageQuery()).fetchPolicy(FetchPolicy.NetworkOnly).execute()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        val calendar = response.data?.calendar ?: return
        if (response.exception != null) return
        val events = withContext(Dispatchers.Default) {
            calendar.categories.flatMap { category ->
                category.events.map {
                    Event(
                        eventID = it.seq,
                        title = DynamicTextTranslator.translateForCurrentAppLocale(it.title),
                        description = DynamicTextTranslator.translateForCurrentAppLocale(it.description),
                        startDate = it.start.toString(),
                        endDate = it.end.toString(),
                        category = category.name,
                        categoryID = category.seq,
                    )
                }
            }
        }
        dao.insertAll(*events.toTypedArray())
    }

    private fun toCalendarEvent(event: Event) = CalendarEvent(
        id = event.eventID,
        title = event.title,
        start = CalendarLayoutLogic.parseDate(event.startDate),
        end = CalendarLayoutLogic.parseDate(event.endDate),
        categoryID = event.categoryID,
        categoryName = event.category,
    )

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): GeoPoint? {
        val granted = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
            ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!granted) return null
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        return withTimeoutOrNull(4_000) {
            suspendCancellableCoroutine { continuation ->
                val source = CancellationTokenSource()
                continuation.invokeOnCancellation { source.cancel() }
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, source.token)
                    .addOnSuccessListener { continuation.resume(it?.let { l -> GeoPoint(l.latitude, l.longitude) }) }
                    .addOnFailureListener { continuation.resume(null) }
            }
        }
    }
}
