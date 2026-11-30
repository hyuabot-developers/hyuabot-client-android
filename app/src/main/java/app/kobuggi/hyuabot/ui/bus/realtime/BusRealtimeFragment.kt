package app.kobuggi.hyuabot.ui.bus.realtime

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import app.kobuggi.hyuabot.ui.bus.BusActions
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
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.BusRoute
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay

/** 열려 있는 시트. 같은 종류가 둘 열리지 않는다. */
private sealed interface OpenSheet {
    data object Settings : OpenSheet

    data object Help : OpenSheet

    data class Notice(val url: String) : OpenSheet

    data class Stop(val spec: BusSectionSpec) : OpenSheet

    data class Log(val spec: BusSectionSpec) : OpenSheet
}

/** 버스 탭. 화면은 [BusScreen]이 그리고 Fragment는 호스트(15초 갱신 · 위치 · 이동 · 시트 · 코치마크 · 로그)만 맡는다. */
@AndroidEntryPoint
class BusRealtimeFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<BusViewModel>()
    private val stopSheetViewModel by viewModels<BusStopSheetViewModel>()
    private val logSheetViewModel by viewModels<BusDepartureLogViewModel>()

    /** Compose 세그먼트 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var segmentAnchor: View? = null
    private var hasPlacedGroup = false
    private var lastLocation: Location? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val anchor = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        segmentAnchor = anchor
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { BusContent() } }
        }
        val root = FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(anchor, FrameLayout.LayoutParams(0, 0))
        }
        showCoachmarkOnce(userPreferencesRepository, Coachmarks.BUS) {
            listOf(
                CoachmarkStep({ segmentAnchor }, R.string.coachmark_bus_tab_title, R.string.coachmark_bus_tab_desc),
                CoachmarkStep({ null }, R.string.coachmark_bus_log_title, R.string.coachmark_bus_log_desc, centered = true),
            )
        }
        return root
    }

    @Composable
    private fun BusContent() {
        val liveState by viewModel.state.collectAsStateWithLifecycle()
        val liveLayout by viewModel.layout.collectAsStateWithLifecycle()
        val liveTab by viewModel.selectedTab.collectAsStateWithLifecycle()
        val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
        val showSecondaryEta by viewModel.showSecondaryEta.collectAsStateWithLifecycle()
        val seoulTarget by viewModel.seoulTarget.collectAsStateWithLifecycle()
        val locationOverride by viewModel.locationOverride.collectAsStateWithLifecycle()
        // Debug only: hyuabot://debug/bus?state=default|seoul|suwon|campus|artist|gangnam|late|loading|error|settings|stop|log|help.
        val fixture = remember { BusFixture.stateName(arguments)?.let(BusFixture::realtime) }
        var fixtureTab by remember { mutableStateOf(fixture?.tab) }
        var sheet by remember {
            mutableStateOf<OpenSheet?>(
                fixture?.sheet?.let { kind ->
                    val spec = fixture.layout.sections(fixture.tab).first()
                    when (kind) {
                        BusFixture.Sheet.Settings -> OpenSheet.Settings
                        BusFixture.Sheet.Help -> OpenSheet.Help
                        BusFixture.Sheet.Stop -> OpenSheet.Stop(spec)
                        BusFixture.Sheet.Log -> OpenSheet.Log(spec)
                    }
                },
            )
        }
        if (fixture == null) {
            // 보이는 동안(STARTED)만 15초마다 갱신한다. 화면을 떠나면 반복이 멈추고, 돌아오면 바로 한 번 받는다.
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        viewModel.fetch()
                        delay(POLL_MILLIS)
                    }
                }
            }
        }
        // 직접 지정을 '자동'으로 되돌리면 GPS로 다시 정한다.
        LaunchedEffect(locationOverride) {
            if (fixture == null && locationOverride == BusViewModel.LOCATION_AUTO && isResumed) {
                hasPlacedGroup = false
                lastLocation = null
                resolveLocationGroup(LocationServices.getFusedLocationProviderClient(requireActivity()))
            }
        }
        val actions = remember(viewModel) {
            BusActions(
                onSelectTab = { tab -> if (fixture == null) viewModel.selectTab(tab) else fixtureTab = tab },
                onSettings = { sheet = OpenSheet.Settings },
                onStopInfo = { spec ->
                    stopSheetViewModel.load(spec.stopId, spec.routeIds)
                    sheet = OpenSheet.Stop(spec)
                },
                onTimetable = ::openTimetable,
                onLog = { spec ->
                    AnalyticsManager.logSelect(AnalyticsItem.BUS_SHOW_DEPARTURE_LOG)
                    logSheetViewModel.load(spec.stopId, spec.routeIds)
                    sheet = OpenSheet.Log(spec)
                },
                onRefresh = viewModel::refresh,
                onRetry = viewModel::refresh,
                onNotice = { url ->
                    AnalyticsManager.logSelect(AnalyticsItem.NOTICE_OPEN)
                    sheet = OpenSheet.Notice(url)
                },
                onSegmentBounds = ::placeAnchor,
            )
        }
        BusScreen(
            state = fixture?.state ?: liveState,
            layout = fixture?.layout ?: liveLayout,
            selectedTab = if (fixture != null) fixtureTab ?: fixture.tab else liveTab,
            isRefreshing = fixture == null && isRefreshing,
            actions = actions,
        )
        val close = { sheet = null }
        when (val open = sheet) {
            null -> Unit
            OpenSheet.Settings -> BusSettingsSheet(
                showSecondaryEta = showSecondaryEta,
                seoulTarget = seoulTarget,
                onShowSecondaryEta = viewModel::setShowSecondaryEta,
                onSeoulTarget = viewModel::setSeoulTarget,
                locationOverride = locationOverride,
                onLocationOverride = viewModel::setLocationOverride,
                onHelp = {
                    AnalyticsManager.logSelect(AnalyticsItem.BUS_OPEN_HELP)
                    sheet = OpenSheet.Help
                },
                onInquiry = {
                    sheet = null
                    AppNavigator.navigate(
                        R.id.inquiryChatFragment,
                        bundleOf("entryScreen" to "bus", "entryScreenName" to getString(R.string.tabbar_bus)),
                        from = BusRoute::class,
                    )
                },
                onDismiss = close,
            )
            OpenSheet.Help -> BusHelpSheet(onDismiss = close)
            is OpenSheet.Notice -> BusNoticeSheet(open.url, onDismiss = close)
            is OpenSheet.Stop -> {
                val stopState by stopSheetViewModel.state.collectAsStateWithLifecycle()
                BusStopSheet(
                    spec = open.spec,
                    state = if (fixture != null) BusFixture.stopSheet() else stopState,
                    onRetry = { stopSheetViewModel.load(open.spec.stopId, open.spec.routeIds, force = true) },
                    onDismiss = close,
                )
            }
            is OpenSheet.Log -> {
                val logState by logSheetViewModel.state.collectAsStateWithLifecycle()
                BusDepartureLogSheet(
                    spec = open.spec,
                    state = if (fixture != null) BusFixture.logSheet() else logState,
                    onRetry = { logSheetViewModel.load(open.spec.stopId, open.spec.routeIds) },
                    onDismiss = close,
                )
            }
        }
    }

    private fun openTimetable(spec: BusSectionSpec) {
        AnalyticsManager.logSelect(AnalyticsItem.BUS_SHOW_ENTIRE_TIMETABLE)
        val ids = spec.routeIds
        val args = bundleOf(
            "stopID" to spec.stopId,
            "firstRouteID" to ids.getOrElse(0) { 0 },
            "secondRouteID" to ids.getOrElse(1) { 0 },
            "thirdRouteID" to ids.getOrElse(2) { 0 },
        )
        AppNavigator.navigate(R.id.busTimetableFragment, args, from = BusRoute::class)
    }

    private fun placeAnchor(bounds: Rect) {
        segmentAnchor?.placeAt(bounds)
    }

    // ───────────────────────── 위치 → 위치 그룹 ─────────────────────────

    override fun onResume() {
        super.onResume()
        hasPlacedGroup = false
        lastLocation = null
        if (BusFixture.stateName(arguments) == null && viewModel.locationOverride.value == BusViewModel.LOCATION_AUTO) {
            view?.post { if (isAdded && view != null) resolveLocationGroup(LocationServices.getFusedLocationProviderClient(requireActivity())) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveLocationGroup(client: FusedLocationProviderClient) {
        if (!hasLocationPermission()) {
            (activity as? MainActivity)?.requestForegroundLocationPermission {
                if (isAdded) resolveLocationGroup(LocationServices.getFusedLocationProviderClient(requireActivity()))
            }
            return
        }

        fun apply(location: Location) {
            if (hasPlacedGroup && (lastLocation?.distanceTo(location) ?: Float.MAX_VALUE) < SWITCH_HYSTERESIS_METERS) return
            hasPlacedGroup = true
            lastLocation = Location(location)
            viewModel.setLocationGroup(BusLocationGroup.resolve(location.latitude, location.longitude))
        }

        fun fromLastLocation() {
            client.lastLocation
                .addOnSuccessListener { location -> if (location != null && isFresh(location)) apply(location) }
                .addOnFailureListener { Log.e(TAG, "Failed to read last location", it) }
        }

        // Debug-only emulator support: a mock provider location wins so location-driven layouts can be exercised.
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
        segmentAnchor = null
        super.onDestroyView()
    }

    private companion object {
        const val TAG = "BusRealtimeFragment"
        const val POLL_MILLIS = 15_000L
        const val LOCATION_MAX_AGE_MILLIS = 60_000L
        const val SWITCH_HYSTERESIS_METERS = 75f
    }
}
