package app.kobuggi.hyuabot.ui.commuter

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import kotlinx.coroutines.delay

private const val CLOCK_INTERVAL_MS = 60_000L

/** 통학버스: 노선별 시간표와 버스 위치(시간표 보간), 내 근처 정류장 강조, 지도 앱으로 길찾기. */
@Composable
fun CommuterDestination(
    onBack: () -> Unit,
    fixture: String = "",
    viewModel: CommuterViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val fixtureQuery = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }

    LaunchedEffect(viewModel) { viewModel.start(fixtureQuery, BuildConfig.DEBUG) }

    // 화면이 보이는 동안 60초마다, 다시 앞으로 올 때(STARTED 진입)도 같은 처리를 한다.
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.tick()
            while (true) {
                delay(CLOCK_INTERVAL_MS)
                viewModel.tick()
            }
        }
    }

    // 위치 권한은 처음 들어올 때 한 번만 요청한다. 허용하면 위치만 다시 받는다. 거부해도 안내 문구는 없다.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) viewModel.refreshLocation()
    }
    LaunchedEffect(viewModel) {
        // 디버그 픽스처는 위치를 쓰지 않으므로 권한도 묻지 않는다. 앱을 통틀어 한 번만 묻는다(iOS .notDetermined와 같음).
        val prefs = context.getSharedPreferences("commuter", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("location_asked", false) && fixtureQuery == null) {
            prefs.edit { putBoolean("location_asked", true) }
            if (!hasLocationPermission(context)) {
                permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
            }
        }
    }

    val actions = remember(viewModel, onBack) {
        CommuterActions(
            onBack = onBack,
            onRoute = {
                AnalyticsManager.logSelect(AnalyticsItem.COMMUTER_SELECT_ROUTE, name = it)
                viewModel.selectRoute(it)
            },
            onReset = {
                AnalyticsManager.logSelect(AnalyticsItem.COMMUTER_RESET_NEAREST)
                viewModel.resetToNearest()
            },
            onExpand = {
                AnalyticsManager.logSelect(AnalyticsItem.COMMUTER_EXPAND_STOPS)
                viewModel.expand()
            },
            onRetry = { viewModel.load() },
            onRefresh = { viewModel.load(refresh = true) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri())
                runCatching { context.startActivity(intent) }
            },
            onOpenMap = viewModel::openSheet,
            onCloseSheet = viewModel::closeSheet,
        )
    }
    CommuterScreen(state, actions)
}

private fun hasLocationPermission(context: Context) =
    listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION).any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
