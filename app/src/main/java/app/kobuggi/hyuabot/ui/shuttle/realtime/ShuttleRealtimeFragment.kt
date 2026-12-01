package app.kobuggi.hyuabot.ui.shuttle.realtime

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.core.location.LocationCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.MainActivity
import app.kobuggi.hyuabot.ui.bus.BusNoticeSheet
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.NavigationBarAnchor
import app.kobuggi.hyuabot.ui.navigation.ShuttleRoute
import app.kobuggi.hyuabot.ui.shuttle.OpenSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStateSavers
import app.kobuggi.hyuabot.ui.shuttle.ShuttleActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleAlarmSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleAltStopSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDirection
import app.kobuggi.hyuabot.ui.shuttle.ShuttleFixture
import app.kobuggi.hyuabot.ui.shuttle.ShuttleHelpSheet
import app.kobuggi.hyuabot.ui.shuttle.ShuttleScreen
import app.kobuggi.hyuabot.ui.shuttle.ShuttleSettingsActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleSettingsSheet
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
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 셔틀 탭. 화면은 [ShuttleScreen]이 그리고 Fragment는 호스트(10초 갱신 · presence · 위치 → 처음 정류장 · 딥링크 · 이동 · 시트 · 코치마크)만 맡는다.
 *
 * 코치마크는 새 화면에 앵커가 남은 단계(내비게이션 바 · 정류장 칩 · 위젯)만 보여 준다.
 * 행 · 노선도 · 다른 교통편 단계는 Compose 앵커가 없어 뺐다(필요하면 [placeAnchor]처럼 앵커를 더해 되살린다).
 */
@AndroidEntryPoint
class ShuttleRealtimeFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<ShuttleViewModel>()

    /** Compose 정류장 칩 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var chipAnchor: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val anchor = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        chipAnchor = anchor
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { ShuttleContent() } }
        }
        val root = FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(anchor, FrameLayout.LayoutParams(0, 0))
        }
        if (ShuttleFixture.name(arguments) == null) {
            showCoachmarkOnce(userPreferencesRepository, Coachmarks.SHUTTLE) {
                listOf(
                    CoachmarkStep({ NavigationBarAnchor.view }, R.string.coachmark_shuttle_nav_title, R.string.coachmark_shuttle_nav_desc),
                    CoachmarkStep({ chipAnchor }, R.string.coachmark_shuttle_tab_title, R.string.coachmark_shuttle_tab_desc),
                    CoachmarkStep({ null }, R.string.coachmark_shuttle_widget_title, R.string.coachmark_shuttle_widget_desc, centered = true),
                )
            }
            val now = LocalDateTime.now()
            // 평일 10시 전에는 셔틀콕 운행 안내를 한 번 띄운다.
            if (now.dayOfWeek.value in 1..5 && now.hour < 10) {
                Toast.makeText(ctx, getString(R.string.shuttle_realtime_toast), Toast.LENGTH_SHORT).show()
            }
        }
        return root
    }

    @Composable
    private fun ShuttleContent() {
        val liveState by viewModel.state.collectAsStateWithLifecycle()
        val liveStop by viewModel.selectedStop.collectAsStateWithLifecycle()
        val liveMode by viewModel.locationMode.collectAsStateWithLifecycle()
        val livePresence by viewModel.presence.collectAsStateWithLifecycle()
        val liveSettings by viewModel.settings.collectAsStateWithLifecycle()
        val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
        val focusDirection by viewModel.focusDirection.collectAsStateWithLifecycle()
        // Debug only: hyuabot://debug/shuttle?fixture=default|expand|diagram|shuttlecock|time|station|stationexpand|inbound|evening|late|halt|weekend|stale|loading|error|settings|stop|via|alarm|alt|help.
        val fixture = remember { ShuttleFixture.name(arguments)?.let(ShuttleFixture::realtime) }
        var sheet by rememberSaveable(stateSaver = ShuttleStateSavers.OpenSheetSaver) { mutableStateOf<OpenSheet?>(fixture?.sheet) }
        if (fixture == null) {
            // 보이는 동안(STARTED)만 10초마다 갱신하고 presence를 보낸다. 화면을 떠나면 모두 멈추고, 돌아오면 바로 한 번 받는다.
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    launch {
                        while (true) {
                            viewModel.fetch()
                            delay(POLL_MILLIS)
                        }
                    }
                    launch { viewModel.trackPresence() }
                }
            }
            LaunchedEffect(Unit) {
                val stop = arguments?.getString("stop").orEmpty()
                if (stop.isNotEmpty()) viewModel.openDeepLink(stop, arguments?.getString("to"))
            }
        }
        val actions = remember(viewModel) {
            ShuttleActions(
                onSelectStop = { stop -> if (fixture == null) viewModel.selectStop(stop) },
                onSettings = { sheet = OpenSheet.Settings },
                onStopInfo = { spec ->
                    AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SHOW_STOP_MODAL)
                    sheet = OpenSheet.Stop(spec)
                },
                onNearest = {
                    if (fixture == null) {
                        viewModel.returnToNearest()
                        resolveLocation(LocationServices.getFusedLocationProviderClient(requireActivity()))
                    }
                },
                onTimetable = ::openTimetable,
                onVia = { spec ->
                    AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SELECT_VIA_ROW)
                    sheet = OpenSheet.Via(spec)
                },
                onAlarm = { spec -> sheet = OpenSheet.Alarm(spec) },
                onAltStop = { spec -> sheet = OpenSheet.AltStop(spec) },
                onRefresh = viewModel::refresh,
                onRetry = viewModel::refresh,
                onNotice = { url ->
                    AnalyticsManager.logSelect(AnalyticsItem.NOTICE_OPEN)
                    sheet = OpenSheet.Notice(url)
                },
                onFocusConsumed = viewModel::consumeFocus,
                onChipBounds = ::placeAnchor,
            )
        }
        val settings = fixture?.settings ?: liveSettings
        ShuttleScreen(
            state = fixture?.state ?: liveState,
            selectedStop = fixture?.stop ?: liveStop,
            locationMode = fixture?.locationMode ?: liveMode,
            presence = if (fixture != null) fixture.presence else livePresence,
            settings = settings,
            isRefreshing = fixture == null && isRefreshing,
            actions = actions,
            focusDirection = if (fixture == null) focusDirection else null,
            initialExpandedKey = fixture?.expandedKey,
            initialDiagram = fixture?.diagram.orEmpty(),
        )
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
                    AppNavigator.navigate(
                        R.id.inquiryChatFragment,
                        bundleOf("entryScreen" to "shuttle", "entryScreenName" to getString(R.string.tabbar_shuttle)),
                        from = ShuttleRoute::class,
                    )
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
                    AppNavigator.navigate(R.id.busRealtimeFragment, Bundle(), from = ShuttleRoute::class)
                },
                onDismiss = close,
            )
        }
    }

    private fun openTimetable(stop: ShuttleStop, direction: ShuttleDirection) {
        AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SHOW_ENTIRE_TIMETABLE)
        AppNavigator.navigate(
            R.id.shuttleTimetableFragment,
            bundleOf("from" to stop.id, "to" to direction.key),
            from = ShuttleRoute::class,
        )
    }

    private fun placeAnchor(bounds: Rect) {
        chipAnchor?.placeAt(bounds)
    }

    // ───────────────────────── 위치 → 처음 정류장 ─────────────────────────

    override fun onResume() {
        super.onResume()
        if (ShuttleFixture.name(arguments) == null && arguments?.getString("stop").isNullOrEmpty()) {
            view?.post { if (isAdded && view != null) resolveLocation(LocationServices.getFusedLocationProviderClient(requireActivity())) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveLocation(client: FusedLocationProviderClient) {
        if (!hasLocationPermission()) {
            (activity as? MainActivity)?.requestForegroundLocationPermission {
                if (isAdded) resolveLocation(LocationServices.getFusedLocationProviderClient(requireActivity()))
            }
            return
        }

        fun apply(location: Location) = viewModel.onLocation(location.latitude, location.longitude)

        fun fromLastLocation() {
            client.lastLocation
                .addOnSuccessListener { location -> if (location != null && isFresh(location)) apply(location) }
                .addOnFailureListener { Log.e(TAG, "Failed to read last location", it) }
        }

        // Debug-only emulator support: a mock provider location wins so location-driven stops can be exercised.
        val locationManager = requireContext().getSystemService(LocationManager::class.java)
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

    private fun hasLocationPermission(): Boolean {
        val context = context ?: return false
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    override fun onDestroyView() {
        chipAnchor = null
        super.onDestroyView()
    }

    private companion object {
        const val TAG = "ShuttleRealtimeFragment"
        const val POLL_MILLIS = 10_000L
        const val LOCATION_MAX_AGE_MILLIS = 60_000L
    }
}
