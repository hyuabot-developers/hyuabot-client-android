package app.kobuggi.hyuabot.ui.map

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import kotlinx.coroutines.launch

/**
 * 캠퍼스 지도 화면의 진입점: [MapViewModel] + 네이버 지도를 묶어 [CampusMapScreen]을 그린다.
 * 이동은 [onBack] 하나뿐이다. 상태 표시줄 아이콘은 [onStatusBarAppearance]로 호스트에 알린다
 * (앱 바가 surfaceContainer 단색이라 기본 규칙과 같다: 라이트 테마 → 어두운 아이콘 `true` / 다크 테마 → 밝은 아이콘 `false`).
 */
@Composable
fun CampusMapRoute(
    viewModel: MapViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onStatusBarAppearance: (lightStatusBars: Boolean) -> Unit = {},
    onAnchor: (MapAnchor, Rect) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dark = isSystemInDarkTheme()
    DisposableEffect(dark) {
        onStatusBarAppearance(!dark)
        onDispose { }
    }
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val locate = remember(viewModel, context) {
        {
            scope.launch {
                val point = MapLocation.current(context)
                if (point == null) Toast.makeText(context, R.string.map_current_location_error, Toast.LENGTH_SHORT).show()
                viewModel.showMyLocation(point)
            }
            Unit
        }
    }
    val currentLocate by rememberUpdatedState(locate)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // 거부해도 캠퍼스 중심으로는 옮겨 준다.
        if (result.values.any { it }) {
            currentLocate()
        } else {
            Toast.makeText(context, R.string.map_location_permission_denied, Toast.LENGTH_SHORT).show()
            viewModel.showMyLocation(null)
        }
    }
    val actions = remember(viewModel, onBack, onAnchor) {
        MapActions(
            onBack = onBack,
            onRecenter = {
                AnalyticsManager.logSelect(AnalyticsItem.MAP_RECENTER)
                if (MapLocation.hasPermission(context)) currentLocate() else permissionLauncher.launch(MapLocation.permissions)
            },
            onSearchFocus = viewModel::onSearchFocus,
            onQueryChange = viewModel::onQueryChange,
            onCancelSearch = viewModel::cancelSearch,
            onClearQuery = viewModel::clearQuery,
            onRetrySearch = viewModel::retrySearch,
            onSelectBuilding = { viewModel.selectBuilding(it, moveCamera = true) },
            onSelectResult = {
                AnalyticsManager.logSelect(AnalyticsItem.MAP_SELECT_SEARCH_RESULT, type = AnalyticsContentType.LIST_ITEM, name = it.name)
                viewModel.selectResult(it)
            },
            onDeselect = viewModel::deselect,
            onShowAll = viewModel::showAllBuildings,
            onOpenGuide = viewModel::openGuide,
            onCloseGuide = viewModel::closeGuide,
            onListExpanded = viewModel::setListExpanded,
            onAnchor = onAnchor,
        )
    }
    val plan = remember(state.buildings, state.selected, state.result) {
        MapLogic.markerPlan(state.buildings, state.selected, state.result) { number ->
            resources.getString(R.string.map_room_number_format, number)
        }
    }
    CampusMapScreen(state = state, actions = actions, modifier = modifier) { topPaddingDp, bottomPaddingDp ->
        CampusNaverMap(
            plan = plan,
            camera = state.camera,
            userLocation = state.userLocation,
            initialCamera = viewModel.lastCamera,
            topPaddingDp = topPaddingDp,
            bottomPaddingDp = bottomPaddingDp,
            onMarkerClick = { key ->
                val building = state.buildings.firstOrNull { it.name == key } ?: state.selected?.takeIf { it.name == key }
                if (building != null) viewModel.selectBuilding(building, moveCamera = false)
            },
            onCameraIdle = { viewModel.onCameraIdle(it.north, it.south, it.west, it.east, it.camera) },
            onCameraConsumed = viewModel::consumeCamera,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
