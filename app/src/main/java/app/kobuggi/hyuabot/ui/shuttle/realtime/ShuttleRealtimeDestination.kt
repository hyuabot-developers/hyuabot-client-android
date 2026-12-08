package app.kobuggi.hyuabot.ui.shuttle.realtime

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.ui.bus.BusNoticeSheet
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.findActivity
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.navigation.BusRoute
import app.kobuggi.hyuabot.ui.navigation.InquiryRoute
import app.kobuggi.hyuabot.ui.navigation.NavigationBarAnchor
import app.kobuggi.hyuabot.ui.navigation.ShuttleTimetableRoute
import app.kobuggi.hyuabot.ui.shuttle.OpenSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleAlarmSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleAltStopSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDirection
import app.kobuggi.hyuabot.ui.shuttle.ShuttleFixture
import app.kobuggi.hyuabot.ui.shuttle.ShuttleHelpSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleScreen
import app.kobuggi.hyuabot.ui.shuttle.ShuttleSettingsActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleSettingsSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStateSavers
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStop
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStopSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleViaSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleViewModel
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch
import app.kobuggi.hyuabot.ui.common.compose.rememberAutoRefresh

private const val TAG = "ShuttleRealtimeDestination"
private const val POLL_MILLIS = 10_000L
private const val LOCATION_MAX_AGE_MILLIS = 60_000L

/**
 * 셔틀 탭. 화면은 [ShuttleScreen]이 그리고 이 Destination은 호스트(10초 갱신 · presence · 위치 → 처음 정류장 · 딥링크 · 이동 · 시트 · 코치마크)만 맡는다.
 *
 * [stop]/[to]는 딥링크 인자, [fixture]는 디버그 전용 픽스처 이름이다.
 */
@Composable
fun ShuttleRealtimeDestination(
    stop: String = "",
    to: String = "",
    fixture: String = "",
    onOpenTimetable: (ShuttleTimetableRoute) -> Unit,
    onOpenInquiry: (InquiryRoute) -> Unit,
    onOpenBus: (BusRoute) -> Unit,
) {
    val viewModel: ShuttleViewModel = hiltViewModel()
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val fixtureName = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
    // Debug only: hyuabot://debug/shuttle?fixture=default|expand|diagram|shuttlecock|time|station|stationexpand|inbound|evening|late|one|soon|lateoff|halt|weekend|stale|loading|error|settings|stop|via|alarm|alt|help.
    val fixtureData = remember(fixtureName) { fixtureName?.let(ShuttleFixture::realtime) }
    val active = remember { AtomicBoolean(true) }
    DisposableEffect(Unit) { onDispose { active.set(false) } }

    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val liveStop by viewModel.selectedStop.collectAsStateWithLifecycle()
    val liveMode by viewModel.locationMode.collectAsStateWithLifecycle()
    val livePresence by viewModel.presence.collectAsStateWithLifecycle()
    val liveSettings by viewModel.settings.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val focusDirection by viewModel.focusDirection.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoritesMode by viewModel.favoritesMode.collectAsStateWithLifecycle()
    // 읽지 않고 State째 넘긴다: 틱마다 펼친 패널만 다시 그린다.
    val stateRuns = viewModel.stateRuns.collectAsStateWithLifecycle()
    var sheet by rememberSaveable(stateSaver = ShuttleStateSavers.OpenSheetSaver) { mutableStateOf<OpenSheet?>(fixtureData?.sheet) }
    val anchors = rememberCoachmarkAnchors(1)
    val toastText = stringResource(R.string.shuttle_realtime_toast)

    // 보이는 동안(STARTED)만 10초마다 갱신한다. 화면을 떠나면 멈추고, 돌아오면 바로 한 번 받는다.
    // 당겨서 새로고침 · 다시 시도 · FAB도 이 반복을 거쳐 받고 카운트다운을 처음부터 다시 잰다.
    val autoRefresh = rememberAutoRefresh(POLL_MILLIS, enabled = fixtureName == null) { manual ->
        if (manual) viewModel.manualFetch() else viewModel.fetch()
    }
    if (fixtureName == null) {
        // 보이는 동안(STARTED)만 presence를 보낸다. 화면을 떠나면 멈춘다. (10초 갱신은 위 autoRefresh가 맡는다.)
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.trackPresence()
            }
        }
        LaunchedEffect(Unit) {
            if (stop.isNotEmpty()) viewModel.openDeepLink(stop, to)
        }
        ShowCoachmarkOnce(Coachmarks.SHUTTLE) {
            listOf(
                CoachmarkStep({ NavigationBarAnchor.view }, R.string.coachmark_shuttle_nav_title, R.string.coachmark_shuttle_nav_desc),
                CoachmarkStep({ anchors.views[0] }, R.string.coachmark_shuttle_tab_title, R.string.coachmark_shuttle_tab_desc),
                CoachmarkStep({ null }, R.string.coachmark_shuttle_widget_title, R.string.coachmark_shuttle_widget_desc, centered = true),
            )
        }
        LaunchedEffect(Unit) {
            val now = LocalDateTime.now()
            // 평일 10시 전에는 셔틀콕 운행 안내를 한 번 띄운다.
            if (now.dayOfWeek.value in 1..5 && now.hour < 10) {
                Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
            }
        }
        // 위치 → 처음 정류장(화면에 돌아올 때마다 다시 확인한다. 딥링크로 정류장을 지정했으면 하지 않는다).
        if (stop.isEmpty()) {
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                view.post { if (active.get()) resolveLocation(context, viewModel, active) }
            }
        }
    }

    val openTimetable = { shuttleStop: ShuttleStop, direction: ShuttleDirection ->
        AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SHOW_ENTIRE_TIMETABLE)
        onOpenTimetable(ShuttleTimetableRoute(from = shuttleStop.id, to = direction.key))
    }
    val actions = remember(viewModel, autoRefresh) {
        ShuttleActions(
            onSelectStop = { selected -> if (fixtureName == null) viewModel.selectStop(selected) },
            onSettings = { sheet = OpenSheet.Settings },
            onStopInfo = { spec ->
                AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SHOW_STOP_MODAL)
                sheet = OpenSheet.Stop(spec)
            },
            onNearest = {
                if (fixtureName == null) {
                    viewModel.returnToNearest()
                    resolveLocation(context, viewModel, active)
                }
            },
            onTimetable = openTimetable,
            onVia = { spec ->
                AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SELECT_VIA_ROW)
                sheet = OpenSheet.Via(spec)
            },
            onAlarm = { spec -> sheet = OpenSheet.Alarm(spec) },
            onAltStop = { spec -> sheet = OpenSheet.AltStop(spec) },
            onRefresh = { autoRefresh.requestRefresh() },
            onRetry = { autoRefresh.requestRefresh(ignoreGap = true) },
            onNotice = { url ->
                AnalyticsManager.logSelect(AnalyticsItem.NOTICE_OPEN)
                sheet = OpenSheet.Notice(url)
            },
            onFocusConsumed = viewModel::consumeFocus,
            onChipBounds = { anchors.place(0, it) },
            onSelectFavorites = { if (fixtureName == null) viewModel.selectFavorites() },
            onToggleFavorite = { shuttleStop, direction -> if (fixtureName == null) viewModel.toggleFavorite(shuttleStop, direction) },
        )
    }
    val settings = fixtureData?.settings ?: liveSettings
    Box(Modifier.fillMaxSize()) {
        ShuttleScreen(
            state = fixtureData?.state ?: liveState,
            selectedStop = fixtureData?.stop ?: liveStop,
            locationMode = fixtureData?.locationMode ?: liveMode,
            presence = if (fixtureData != null) fixtureData.presence else livePresence,
            settings = settings,
            isRefreshing = fixtureData == null && isRefreshing,
            actions = actions,
            focusDirection = if (fixtureData == null) focusDirection else null,
            initialExpandedKey = fixtureData?.expandedKey,
            initialDiagram = fixtureData?.diagram.orEmpty(),
            favorites = if (fixtureData == null) favorites else emptyList(),
            favoritesMode = fixtureData == null && favoritesMode,
            stateRuns = stateRuns,
            autoRefresh = autoRefresh.takeIf { fixtureName == null },
        )
        CoachmarkAnchorLayer(anchors)
    }
    val close = { sheet = null }
    when (val open = sheet) {
        null -> Unit
        OpenSheet.Settings -> ShuttleSettingsSheet(
            settings = settings,
            actions = ShuttleSettingsActions(
                onOrderMode = viewModel::setOrderMode,
                onShowDeparture = viewModel::setShowDeparture,
                onShowPresence = viewModel::setShowPresence,
                onShowSubway = viewModel::setShowSubway,
                onShowBus = viewModel::setShowBus,
                onSubwayDestination = viewModel::setSubwayDestination,
                onShowAlt = viewModel::setShowAlt,
            ),
            onHelp = {
                AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_OPEN_HELP)
                sheet = OpenSheet.Help
            },
            onInquiry = {
                sheet = null
                onOpenInquiry(InquiryRoute(entryScreen = "shuttle", entryScreenName = resources.getString(R.string.tabbar_shuttle)))
            },
            onDismiss = close,
        )
        OpenSheet.Help -> ShuttleHelpSheet(onDismiss = close)
        is OpenSheet.Notice -> BusNoticeSheet(open.url, onDismiss = close)
        is OpenSheet.Stop -> ShuttleStopSheet(
            spec = open.spec,
            onTimetable = { direction ->
                sheet = null
                openTimetable(open.spec.stop, direction)
            },
            onDismiss = close,
        )
        is OpenSheet.Via -> ShuttleViaSheet(
            spec = open.spec,
            onAlarm = { spec -> sheet = OpenSheet.Alarm(spec) },
            onDismiss = close,
        )
        is OpenSheet.Alarm -> ShuttleAlarmSheet(
            spec = open.spec,
            onAlarmChanged = viewModel::refreshAlarm,
            onDismiss = close,
        )
        is OpenSheet.AltStop -> ShuttleAltStopSheet(
            spec = open.spec,
            onOpenBus = {
                sheet = null
                onOpenBus(BusRoute())
            },
            onDismiss = close,
        )
    }
}

// ───────────────────────── 위치 → 처음 정류장 ─────────────────────────

private fun resolveLocation(context: Context, viewModel: ShuttleViewModel, active: AtomicBoolean) {
    val activity = context.findActivity()
    if (!hasLocationPermission(context)) {
        (activity as? MainActivity)?.requestForegroundLocationPermission {
            if (active.get()) resolveLocation(context, viewModel, active)
        }
        return
    }
    activity ?: return
    resolveLocationWithPermission(context, LocationServices.getFusedLocationProviderClient(activity), viewModel)
}

@SuppressLint("MissingPermission")
private fun resolveLocationWithPermission(context: Context, client: FusedLocationProviderClient, viewModel: ShuttleViewModel) {
    fun apply(location: Location) = viewModel.onLocation(location.latitude, location.longitude)

    fun fromLastLocation() {
        client.lastLocation
            .addOnSuccessListener { location -> if (location != null && isFresh(location)) apply(location) }
            .addOnFailureListener { Log.e(TAG, "Failed to read last location", it) }
    }

    // Debug-only emulator support: a mock provider location wins so location-driven stops can be exercised.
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

private fun isFresh(location: Location): Boolean {
    val ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
    return ageMillis in 0..LOCATION_MAX_AGE_MILLIS
}

private fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
