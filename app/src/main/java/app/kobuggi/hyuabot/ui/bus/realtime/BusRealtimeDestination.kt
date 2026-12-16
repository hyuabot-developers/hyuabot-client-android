package app.kobuggi.hyuabot.ui.bus.realtime

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.os.bundleOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.ui.bus.BusActions
import app.kobuggi.hyuabot.ui.bus.BusApproachSheet
import app.kobuggi.hyuabot.ui.bus.BusApproachSheetViewModel
import app.kobuggi.hyuabot.ui.bus.BusDepartureLogSheet
import app.kobuggi.hyuabot.ui.bus.BusDepartureLogViewModel
import app.kobuggi.hyuabot.ui.bus.BusFixture
import app.kobuggi.hyuabot.ui.bus.BusHelpSheet
import app.kobuggi.hyuabot.ui.bus.BusLocationGroup
import app.kobuggi.hyuabot.ui.bus.BusNoticeSheet
import app.kobuggi.hyuabot.ui.bus.BusScreen
import app.kobuggi.hyuabot.ui.bus.BusSectionSpec
import app.kobuggi.hyuabot.ui.bus.BusSettingsSheet
import app.kobuggi.hyuabot.ui.bus.BusStopSheet
import app.kobuggi.hyuabot.ui.bus.BusStopSheetViewModel
import app.kobuggi.hyuabot.ui.bus.BusViewModel
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.navigation.BusTimetableRoute
import app.kobuggi.hyuabot.ui.navigation.InquiryRoute
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.kobuggi.hyuabot.ui.common.compose.rememberAutoRefresh

/** 열려 있는 시트. 같은 종류가 둘 열리지 않는다. */
private sealed interface BusOpenSheet {
    data object Settings : BusOpenSheet

    data object Help : BusOpenSheet

    data class Notice(val url: String) : BusOpenSheet

    data class Stop(val spec: BusSectionSpec) : BusOpenSheet

    data class Log(val spec: BusSectionSpec) : BusOpenSheet

    /** 버스 위치: 카드의 정류장 + 누른 행의 노선. */
    data class Approach(val spec: BusSectionSpec, val routeId: Int, val routeName: String) : BusOpenSheet
}

private const val TAG = "BusRealtimeDestination"
private const val POLL_MILLIS = 15_000L
private const val APPROACH_POLL_MILLIS = 30_000L
private const val LOCATION_MAX_AGE_MILLIS = 60_000L
private const val SWITCH_HYSTERESIS_METERS = 75f

/** 위치 그룹 결정 상태. 화면에 다시 들어올 때마다 초기화한다. */
private class LocationState {
    var hasPlacedGroup = false
    var lastLocation: Location? = null
}

private fun Context.findMainActivity(): MainActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is MainActivity) return current
        current = current.baseContext
    }
    return null
}

/**
 * 버스 탭. 화면은 [BusScreen]이 그리고 이 함수는 호스트(15초 갱신 · 위치 · 이동 · 시트 · 코치마크 · 로그)만 맡는다.
 * [fixtureName]은 디버그 전용 고정 화면(`state=...`).
 */
@Composable
fun BusRealtimeDestination(
    fixtureName: String = "",
    onOpenTimetable: (BusTimetableRoute) -> Unit,
    onOpenInquiry: (InquiryRoute) -> Unit,
) {
    val viewModel = hiltViewModel<BusViewModel>()
    val stopSheetViewModel = hiltViewModel<BusStopSheetViewModel>()
    val logSheetViewModel = hiltViewModel<BusDepartureLogViewModel>()
    val approachSheetViewModel = hiltViewModel<BusApproachSheetViewModel>()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val liveAlternative by viewModel.alternative.collectAsStateWithLifecycle()
    val liveLayout by viewModel.layout.collectAsStateWithLifecycle()
    val liveTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val showSecondaryEta by viewModel.showSecondaryEta.collectAsStateWithLifecycle()
    val seoulTarget by viewModel.seoulTarget.collectAsStateWithLifecycle()
    // Debug only: hyuabot://debug/bus?state=default|seoul|suwon|campus|artist|gangnam|late|loading|error|settings|stop|log|help|approach.
    val fixture = remember { BusFixture.stateName(bundleOf("busFixture" to fixtureName))?.let(BusFixture::realtime) }
    var fixtureTab by remember { mutableStateOf(fixture?.tab) }
    var sheet by remember {
        mutableStateOf<BusOpenSheet?>(
            fixture?.sheet?.let { kind ->
                val spec = fixture.layout.sections(fixture.tab).first()
                when (kind) {
                    BusFixture.Sheet.Settings -> BusOpenSheet.Settings
                    BusFixture.Sheet.Help -> BusOpenSheet.Help
                    BusFixture.Sheet.Stop -> BusOpenSheet.Stop(spec)
                    BusFixture.Sheet.Log -> BusOpenSheet.Log(spec)
                    BusFixture.Sheet.Approach -> BusFixture.approachTarget(spec).let { (id, name) -> BusOpenSheet.Approach(spec, id, name) }
                }
            },
        )
    }

    // 보이는 동안(STARTED)만 15초마다 갱신한다. 화면을 떠나면 반복이 멈추고, 돌아오면 바로 한 번 받는다.
    // 당겨서 새로고침 · 다시 시도 · FAB도 이 반복을 거쳐 받고 카운트다운을 처음부터 다시 잰다.
    val autoRefresh = rememberAutoRefresh(POLL_MILLIS, enabled = fixture == null) { manual ->
        if (manual) viewModel.manualFetch() else viewModel.fetch()
    }

    // 위치 → 위치 그룹. 돌아올 때마다 다시 잡는다.
    val locationState = remember { LocationState() }
    if (fixture == null) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            locationState.hasPlacedGroup = false
            locationState.lastLocation = null
            scope.launch {
                withFrameNanos { }
                resolveLocationGroup(context, lifecycleOwner.lifecycle, locationState, viewModel)
            }
        }
    }

    val anchors = rememberCoachmarkAnchors(1)
    ShowCoachmarkOnce(Coachmarks.BUS) {
        listOf(
            CoachmarkStep({ anchors.views[0] }, R.string.coachmark_bus_tab_title, R.string.coachmark_bus_tab_desc),
            CoachmarkStep({ null }, R.string.coachmark_bus_log_title, R.string.coachmark_bus_log_desc, centered = true),
        )
    }
    Box(Modifier.fillMaxSize()) {
        CoachmarkAnchorLayer(anchors)
        val onSegmentBounds = { bounds: Rect -> anchors.place(0, bounds) }
        val actions = remember(viewModel, autoRefresh) {
            BusActions(
                onSelectTab = { tab -> if (fixture == null) viewModel.selectTab(tab) else fixtureTab = tab },
                onSettings = { sheet = BusOpenSheet.Settings },
                onStopInfo = { spec ->
                    stopSheetViewModel.load(spec.stopId, spec.routeIds)
                    sheet = BusOpenSheet.Stop(spec)
                },
                onTimetable = { spec ->
                    AnalyticsManager.logSelect(AnalyticsItem.BUS_SHOW_ENTIRE_TIMETABLE)
                    val ids = spec.routeIds
                    onOpenTimetable(
                        BusTimetableRoute(
                            stopID = spec.stopId,
                            firstRouteID = ids.getOrElse(0) { 0 },
                            secondRouteID = ids.getOrElse(1) { 0 },
                            thirdRouteID = ids.getOrElse(2) { 0 },
                        ),
                    )
                },
                onLog = { spec ->
                    AnalyticsManager.logSelect(AnalyticsItem.BUS_SHOW_DEPARTURE_LOG)
                    logSheetViewModel.load(spec.stopId, spec.routeIds)
                    sheet = BusOpenSheet.Log(spec)
                },
                onArrival = { spec, routeId, routeName ->
                    if (fixture == null) approachSheetViewModel.load(routeId, spec.stopId)
                    sheet = BusOpenSheet.Approach(spec, routeId, routeName)
                },
                onRefresh = { autoRefresh.requestRefresh() },
                onRetry = { autoRefresh.requestRefresh(ignoreGap = true) },
                onNotice = { url ->
                    AnalyticsManager.logSelect(AnalyticsItem.NOTICE_OPEN)
                    sheet = BusOpenSheet.Notice(url)
                },
                onSegmentBounds = onSegmentBounds,
            )
        }
        BusScreen(
            state = fixture?.state ?: liveState,
            layout = fixture?.layout ?: liveLayout,
            selectedTab = if (fixture != null) fixtureTab ?: fixture.tab else liveTab,
            isRefreshing = fixture == null && isRefreshing,
            actions = actions,
            autoRefresh = autoRefresh.takeIf { fixture == null },
            // 고정 화면(fixture)은 네트워크에 따라 카드가 생기거나 사라지지 않게 대체 경로를 그리지 않는다.
            alternative = liveAlternative.takeIf { fixture == null },
        )
    }

    val close = { sheet = null }
    when (val open = sheet) {
        null -> Unit
        BusOpenSheet.Settings -> BusSettingsSheet(
            showSecondaryEta = showSecondaryEta,
            seoulTarget = seoulTarget,
            onShowSecondaryEta = viewModel::setShowSecondaryEta,
            onSeoulTarget = viewModel::setSeoulTarget,
            onHelp = {
                AnalyticsManager.logSelect(AnalyticsItem.BUS_OPEN_HELP)
                sheet = BusOpenSheet.Help
            },
            onInquiry = {
                sheet = null
                onOpenInquiry(InquiryRoute(entryScreen = "bus", entryScreenName = resources.getString(R.string.tabbar_bus)))
            },
            onDismiss = close,
        )
        BusOpenSheet.Help -> BusHelpSheet(onDismiss = close)
        is BusOpenSheet.Notice -> BusNoticeSheet(open.url, onDismiss = close)
        is BusOpenSheet.Stop -> {
            val stopState by stopSheetViewModel.state.collectAsStateWithLifecycle()
            BusStopSheet(
                spec = open.spec,
                state = if (fixture != null) BusFixture.stopSheet() else stopState,
                onRetry = { stopSheetViewModel.load(open.spec.stopId, open.spec.routeIds, force = true) },
                onDismiss = close,
            )
        }
        is BusOpenSheet.Log -> {
            val logState by logSheetViewModel.state.collectAsStateWithLifecycle()
            BusDepartureLogSheet(
                spec = open.spec,
                state = if (fixture != null) BusFixture.logSheet() else logState,
                onRetry = { logSheetViewModel.load(open.spec.stopId, open.spec.routeIds) },
                onDismiss = close,
            )
        }
        is BusOpenSheet.Approach -> {
            val approachState by approachSheetViewModel.state.collectAsStateWithLifecycle()
            if (fixture == null) {
                // 시트가 열려 있고 화면이 보이는 동안만 30초마다 뒤에서 다시 받는다. 시트를 닫으면 이 효과와 함께 멈춘다.
                // 화면에 돌아오면 마지막으로 받은 지 30초가 넘었을 때 바로 한 번 받고 나서 주기를 시작한다.
                LaunchedEffect(open.routeId, open.spec.stopId) {
                    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        approachSheetViewModel.refreshIfStale(open.routeId, open.spec.stopId)
                        while (true) {
                            delay(APPROACH_POLL_MILLIS)
                            approachSheetViewModel.load(open.routeId, open.spec.stopId, silent = true)
                        }
                    }
                }
            }
            BusApproachSheet(
                routeName = open.routeName,
                stopId = open.spec.stopId,
                state = if (fixture != null) BusFixture.approachSheet() else approachState,
                onRetry = { approachSheetViewModel.load(open.routeId, open.spec.stopId) },
                onDismiss = close,
            )
        }
    }
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun isFresh(location: Location): Boolean {
    val ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
    return ageMillis in 0..LOCATION_MAX_AGE_MILLIS
}

@SuppressLint("MissingPermission")
private fun resolveLocationGroup(
    context: Context,
    lifecycle: Lifecycle,
    state: LocationState,
    viewModel: BusViewModel,
) {
    if (lifecycle.currentState == Lifecycle.State.DESTROYED) return
    if (!hasLocationPermission(context)) {
        context.findMainActivity()?.requestForegroundLocationPermission {
            if (lifecycle.currentState != Lifecycle.State.DESTROYED) {
                resolveLocationGroup(context, lifecycle, state, viewModel)
            }
        }
        return
    }
    val client: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)

    fun apply(location: Location) {
        if (state.hasPlacedGroup && (state.lastLocation?.distanceTo(location) ?: Float.MAX_VALUE) < SWITCH_HYSTERESIS_METERS) return
        state.hasPlacedGroup = true
        state.lastLocation = Location(location)
        viewModel.setLocationGroup(BusLocationGroup.resolve(location.latitude, location.longitude))
    }

    fun fromLastLocation() {
        client.lastLocation
            .addOnSuccessListener { location -> if (location != null && isFresh(location)) apply(location) }
            .addOnFailureListener { Log.e(TAG, "Failed to read last location", it) }
    }

    // Debug-only emulator support: a mock provider location wins so location-driven layouts can be exercised.
    val locationManager = context.getSystemService(LocationManager::class.java)
    val mockLocation = if (!BuildConfig.DEBUG) {
        null
    } else {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused").mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }.filter { LocationCompat.isMock(it) }.maxByOrNull { it.elapsedRealtimeNanos }
    }
    if (mockLocation != null) {
        apply(mockLocation)
        return
    }
    val tokenSource = CancellationTokenSource()
    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
        .addOnSuccessListener { location -> if (location != null) apply(location) else fromLastLocation() }
        .addOnFailureListener {
            Log.e(TAG, "Failed to get current location", it)
            fromLastLocation()
        }
}
