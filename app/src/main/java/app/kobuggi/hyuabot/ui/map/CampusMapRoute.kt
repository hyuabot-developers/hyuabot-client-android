package app.kobuggi.hyuabot.ui.map

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import app.kobuggi.hyuabot.util.AnalyticsScreen
import kotlinx.coroutines.launch

/**
 * 캠퍼스 지도 화면의 진입점: [MapViewModel] + 네이버 지도를 묶어 [CampusMapScreen]을 그린다.
 * 이동은 [onBack] 하나뿐이다. 상태 표시줄 아이콘은 [onStatusBarAppearance]로 호스트에 알린다
 * (앱 바가 surfaceContainer 단색이라 기본 규칙과 같다: 라이트 테마 → 어두운 아이콘 `true` / 다크 테마 → 밝은 아이콘 `false`).
 */
@Composable
fun CampusMapRoute(
    viewModel: MapViewModel,
    indoorViewModel: IndoorViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onStatusBarAppearance: (lightStatusBars: Boolean) -> Unit = {},
    onAnchor: (MapAnchor, Rect) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val indoorState by indoorViewModel.state.collectAsStateWithLifecycle()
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
    val actions = remember(viewModel, indoorViewModel, onBack, onAnchor) {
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
            onSelectSearchBuilding = { viewModel.selectBuilding(it, moveCamera = true, fromSearch = true) },
            onSelectResult = {
                AnalyticsManager.logSelect(AnalyticsItem.MAP_SELECT_SEARCH_RESULT, type = AnalyticsContentType.LIST_ITEM, name = it.name)
                viewModel.selectResult(it)
            },
            // A room from the recent searches or a building's room list is not a search result: its own item, no name.
            onSelectRecentRoom = {
                AnalyticsManager.logSelect(AnalyticsItem.MAP_SELECT_RECENT_ROOM, type = AnalyticsContentType.LIST_ITEM)
                viewModel.selectResult(it)
            },
            onSelectBuildingRoom = {
                AnalyticsManager.logSelect(
                    AnalyticsItem.MAP_SELECT_BUILDING_ROOM,
                    type = AnalyticsContentType.LIST_ITEM,
                )
                viewModel.selectResult(it)
            },
            onDeselect = viewModel::deselect,
            onShowAll = viewModel::showAllBuildings,
            onOpenGuide = viewModel::openGuide,
            onCloseGuide = viewModel::closeGuide,
            onOpenRooms = viewModel::openRooms,
            onCloseRooms = viewModel::closeRooms,
            onClearRecents = viewModel::clearRecents,
            onListExpanded = viewModel::setListExpanded,
            // Analytics for the indoor map and the route carry the building's id only, never a room.
            onOpenIndoor = { building, room ->
                indoorViewModel.openBuilding(building, room) { id ->
                    AnalyticsManager.logSelect(AnalyticsItem.MAP_OPEN_INDOOR, destinationId = id)
                }
            },
            onOpenDirections = {
                AnalyticsManager.logSelect(AnalyticsItem.MAP_OPEN_ROUTE)
                // The building, or the room, selected on the map becomes the destination.
                val current = viewModel.state.value
                indoorViewModel.openDirectionsTo(
                    MapCatalogLogic.find(current.selected, current.catalog),
                    current.result?.takeIf { current.mode == MapMode.Result }?.number,
                )
            },
            onAnchor = onAnchor,
        )
    }
    val plan = remember(state.buildings, state.selected, state.result) {
        MapLogic.markerPlan(state.buildings, state.selected, state.result) { number ->
            resources.getString(R.string.map_room_number_format, number)
        }
    }
    // The route screen has a map of its own for the outdoor leg. Two map surfaces in one window have no certain order,
    // so the campus map is taken away while the route screen covers it; it comes back at the camera it was left at.
    val routeOpen = indoorState.directions != null
    CampusMapScreen(state = state, actions = actions, modifier = modifier, indoor = indoorState.campus) { topPaddingDp, bottomPaddingDp ->
        if (!routeOpen) {
            CampusNaverMap(
                plan = plan,
                camera = state.camera,
                userLocation = state.userLocation,
                initialCamera = viewModel.lastCamera,
                topPaddingDp = topPaddingDp,
                bottomPaddingDp = bottomPaddingDp,
                onMarkerClick = { key ->
                    val building = state.buildings.firstOrNull { it.name == key }
                        ?: state.selected?.takeIf { it.name == key }
                    if (building != null) viewModel.selectBuilding(building, moveCamera = false)
                },
                onCameraIdle = { viewModel.onCameraIdle(it.north, it.south, it.west, it.east, it.camera) },
                onCameraConsumed = viewModel::consumeCamera,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    // The screens and the found route are logged when they happen: not again when the screen is rebuilt (a rotation).
    LaunchedEffect(indoorViewModel) {
        indoorViewModel.events.collect { event ->
            when (event) {
                is IndoorEvent.IndoorShown -> AnalyticsManager.logScreen(AnalyticsScreen.MAP_INDOOR)
                IndoorEvent.RouteShown -> AnalyticsManager.logScreen(AnalyticsScreen.MAP_ROUTE)
                // The destination's building id only.
                is IndoorEvent.RouteFound ->
                    AnalyticsManager.logSelect(AnalyticsItem.MAP_ROUTE_FOUND, destinationId = event.destination)
            }
        }
    }

    // The indoor map and the route screen lie over the campus map; the route screen lies over the indoor map.
    indoorState.viewer?.let { viewer ->
        val viewerActions = remember(indoorViewModel, viewer.building.id) {
            IndoorMapActions(
                onBack = indoorViewModel::closeViewer,
                onSelectFloor = indoorViewModel::selectFloor,
                onSelectRoom = indoorViewModel::selectRoom,
                onRouteTo = {
                    AnalyticsManager.logSelect(AnalyticsItem.MAP_INDOOR_ROUTE_TO, destinationId = viewer.building.id)
                    indoorViewModel.routeWithSelectedRoom(RouteSide.To)
                },
                onRouteFrom = {
                    AnalyticsManager.logSelect(AnalyticsItem.MAP_INDOOR_ROUTE_FROM, destinationId = viewer.building.id)
                    indoorViewModel.routeWithSelectedRoom(RouteSide.From)
                },
            )
        }
        IndoorMapScreen(state = viewer, actions = viewerActions)
    }
    indoorState.directions?.let { directions ->
        val directionsActions = remember(indoorViewModel) {
            DirectionsActions(
                onBack = indoorViewModel::closeDirections,
                onPick = indoorViewModel::pick,
                onQueryChange = indoorViewModel::setQuery,
                onChoose = indoorViewModel::choose,
                onSwap = indoorViewModel::swap,
            )
        }
        DirectionsScreen(
            state = directions,
            campus = indoorState.campus,
            campusLoaded = indoorState.campusLoaded,
            catalog = indoorState.catalog ?: state.catalog,
            actions = directionsActions,
        )
    }
}
