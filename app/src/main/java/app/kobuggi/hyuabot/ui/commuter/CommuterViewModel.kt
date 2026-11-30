package app.kobuggi.hyuabot.ui.commuter

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kobuggi.hyuabot.CommuterBusPageQuery
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import app.kobuggi.hyuabot.ui.map.MapLocation
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CommuterLoad { Idle, First, Refresh }

data class CommuterUiState(
    val load: CommuterLoad = CommuterLoad.First,
    val failed: Boolean = false,
    val routes: List<CommuterRoute> = emptyList(),
    val context: CommuterServiceContext? = null,
    val selection: CommuterSelection = CommuterSelection(),
    /** 위치 권한이 허용돼 있는지. false면 위치 꺼짐 안내를 보여 준다(운행일만). */
    val locationGranted: Boolean = false,
    /** 디버그 픽스처가 열어 둔 지도 시트 정류장. */
    val sheetStop: CommuterStop? = null,
) {
    val model: CommuterScreenModel? =
        if (context != null && routes.isNotEmpty()) CommuterLogic.makeModel(routes, context, selection) else null
    val hasContext: Boolean get() = context != null
}

@HiltViewModel
class CommuterViewModel @Inject constructor(
    private val apolloClient: ApolloClient,
    @ApplicationContext private val appContext: Context,
) : ViewModel() {
    private val clock: Clock = Clock.system(CommuterLogic.ZONE)
    private val _state = MutableStateFlow(CommuterUiState())
    val state: StateFlow<CommuterUiState> = _state.asStateFlow()
    private var loadJob: Job? = null
    private var locationJob: Job? = null
    private var lastLocation: GeoPoint? = null
    private var fixture: CommuterFixture? = null

    /** 픽스처가 있으면 네트워크·위치·시계를 쓰지 않는다 (디버그 빌드 전용). */
    fun start(fixtureQuery: String?, isDebug: Boolean) {
        if (_state.value.hasContext || loadJob?.isActive == true || fixture != null) return
        if (isDebug && fixtureQuery != null) {
            val f = CommuterFixture.parse(fixtureQuery).also { fixture = it }
            val sheetStop = f.sheetIndex?.let { i ->
                val model = CommuterLogic.makeModel(f.routes, f.context, f.selection)
                f.routes.firstOrNull { it.name == model.selectedRouteName }?.stops?.getOrNull(i)
            }
            _state.value = when {
                f.error -> CommuterUiState(load = CommuterLoad.Idle, failed = true)
                f.loading == "first" -> CommuterUiState(load = CommuterLoad.First)
                else -> CommuterUiState(
                    load = if (f.loading == "refresh") CommuterLoad.Refresh else CommuterLoad.Idle,
                    routes = f.routes, context = f.context, selection = f.selection, sheetStop = sheetStop,
                    locationGranted = f.location != null,
                )
            }
            return
        }
        load()
    }

    fun load(refresh: Boolean = false) {
        fixture = null
        if (loadJob?.isActive == true) return
        _state.update {
            it.copy(load = if (refresh && it.hasContext) CommuterLoad.Refresh else CommuterLoad.First, failed = false)
        }
        // 위치(최대 4초)는 따로 받는다: 첫 정류장 기준으로 먼저 그리고, 위치가 오면 가까운 정류장으로 바꾼다.
        requestLocation()
        loadJob = viewModelScope.launch {
            val now = ZonedDateTime.now(clock)
            val today = now.toLocalDate()
            // 캠퍼스 허브가 오늘 이미 받아 둔 응답이 메모리 캐시에 있으면 바로 그리고, 네트워크로 조용히 갱신한다.
            val cached = if (!_state.value.hasContext) fetch(today, FetchPolicy.CacheOnly) else null
            if (cached != null) show(cached, now)
            val data = fetch(today, FetchPolicy.NetworkOnly)
            when {
                data != null -> show(data, now)
                cached != null -> Unit // 캐시로 그린 내용을 오류 화면으로 바꾸지 않는다
                else -> _state.update { it.copy(load = CommuterLoad.Idle, failed = true) }
            }
        }
    }

    private suspend fun fetch(date: LocalDate, policy: FetchPolicy): CommuterBusPageQuery.Data? {
        val page = try {
            apolloClient.query(CommuterBusPageQuery(date)).fetchPolicy(policy).execute()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        return page.data?.takeIf { page.exception == null }
    }

    private fun show(data: CommuterBusPageQuery.Data, now: ZonedDateTime) {
        val context = CommuterServiceContext(
            date = now.toLocalDate(),
            nowMinutes = now.hour * 60 + now.minute,
            periodType = data.shuttle.period?.type,
            holidayType = data.shuttle.holiday?.type,
            userLocation = lastLocation,
        )
        val routes = data.toRoutes(korean = Locale.getDefault().language == "ko")
        _state.update {
            it.copy(load = CommuterLoad.Idle, failed = false, routes = routes, context = context, locationGranted = hasLocationPermission())
        }
    }

    /** 화면이 보이는 동안 60초마다, 그리고 다시 앞으로 올 때 부른다. 날짜가 바뀌면 다시 불러온다. */
    fun tick() {
        if (fixture != null) return
        val granted = hasLocationPermission()
        if (granted != _state.value.locationGranted) {
            _state.update { it.copy(locationGranted = granted) }
            // 설정에서 권한을 켜고 돌아오면 위치를 다시 받는다.
            if (granted) refreshLocation()
        }
        val context = _state.value.context ?: return
        val now = ZonedDateTime.now(clock)
        if (now.toLocalDate() != context.date) {
            load()
        } else {
            val minutes = now.hour * 60 + now.minute
            if (minutes != context.nowMinutes) _state.update { it.copy(context = context.copy(nowMinutes = minutes)) }
        }
    }

    /** 위치 권한을 막 허용받았을 때: 위치만 다시 받아 강조를 갱신한다. */
    fun refreshLocation() {
        if (fixture != null) return
        requestLocation()
    }

    /** 위치를 받으면 기억해 두고(이후 불러오기에도 쓴다), 이미 그린 내용이 있으면 바로 반영한다. */
    private fun requestLocation() {
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            val point = MapLocation.current(appContext) ?: return@launch
            lastLocation = point
            _state.update { s -> s.context?.let { s.copy(context = it.copy(userLocation = point), locationGranted = true) } ?: s }
        }
    }

    fun selectRoute(name: String) = _state.update { it.copy(selection = CommuterSelection(name)) }

    fun resetToNearest() = _state.update { it.copy(selection = CommuterSelection()) }

    fun expand() = _state.update { it.copy(selection = it.selection.copy(expanded = true)) }

    fun closeSheet() = _state.update { it.copy(sheetStop = null) }

    fun openSheet(stop: CommuterStop) = _state.update { it.copy(sheetStop = stop) }

    private fun hasLocationPermission() = MapLocation.hasPermission(appContext)
}
