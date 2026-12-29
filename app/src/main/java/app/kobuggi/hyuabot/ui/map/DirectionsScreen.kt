package app.kobuggi.hyuabot.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import com.naver.maps.geometry.LatLng
import com.naver.maps.geometry.LatLngBounds
import com.naver.maps.map.CameraUpdate
import com.naver.maps.map.MapView
import com.naver.maps.map.NaverMap
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.PolylineOverlay
import kotlin.math.roundToInt

/** What the route screen tells its host. */
data class DirectionsActions(
    val onBack: () -> Unit = {},
    val onPick: (RouteSide?) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onChoose: (RouteEnd) -> Unit = {},
    val onSwap: () -> Unit = {},
)

/**
 * The route screen, over the campus map: the two ends, the walk's length with a rough walking time, and the walk
 * between the two buildings drawn on the map. Only the walk outdoors is shown: a room at an end is written in its field
 * but counts as its building. While an end is being picked the place picker takes the screen's place.
 *
 * [map] draws a [RouteMap]; the default is the Naver map, which tests replace.
 */
@Composable
fun DirectionsScreen(
    state: DirectionsState,
    campus: IndoorCampus?,
    campusLoaded: Boolean,
    catalog: List<CatalogBuilding>?,
    actions: DirectionsActions,
    modifier: Modifier = Modifier,
    map: @Composable (RouteMap, attribution: String, Modifier) -> Unit = { route, attribution, mapModifier ->
        RouteNaverMap(route, attribution, mapModifier)
    },
) {
    val scheme = MaterialTheme.colorScheme
    val picking = state.picking
    BackHandler { if (picking != null) actions.onPick(null) else actions.onBack() }
    Surface(modifier = modifier.fillMaxSize(), color = scheme.surface, contentColor = scheme.onSurface) {
        when {
            campus == null -> Column(modifier = Modifier.fillMaxSize()) {
                IndoorTopBar(stringResource(R.string.directions_title), null, actions.onBack)
                // The bundled files are still being read, or could not be read.
                if (campusLoaded) DirectionsNote(stringResource(R.string.directions_unavailable))
            }
            picking != null -> PlacePicker(picking, state.query, campus, catalog, actions)
            else -> Column(modifier = Modifier.fillMaxSize()) {
                IndoorTopBar(stringResource(R.string.directions_title), null, actions.onBack)
                RouteEnds(state, actions)
                when (val outcome = state.outcome) {
                    RouteOutcome.Idle -> DirectionsNote(stringResource(R.string.directions_hint))
                    RouteOutcome.Loading -> Box(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                        MapSpinner(color = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                    }
                    RouteOutcome.None -> DirectionsNote(stringResource(R.string.directions_none_title), stringResource(R.string.directions_none_body))
                    is RouteOutcome.Found -> {
                        val from = state.from?.place
                        val to = state.to?.place
                        if (from != null && to != null) {
                            val route = remember(from, to, outcome.result, campus) {
                                IndoorLogic.routeMap(from, to, outcome.result, campus)
                            }
                            RouteResult(route, campus, map, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── the two ends ─────────────────────────

@Composable
private fun RouteEnds(state: DirectionsState, actions: DirectionsActions) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxWidth(), color = scheme.surfaceContainer, contentColor = scheme.onSurface) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteEndField(stringResource(R.string.directions_from), stringResource(R.string.directions_pick_from), state.from) {
                    actions.onPick(RouteSide.From)
                }
                RouteEndField(stringResource(R.string.directions_to), stringResource(R.string.directions_pick_to), state.to) {
                    actions.onPick(RouteSide.To)
                }
            }
            IconButton(onClick = actions.onSwap, modifier = Modifier.size(48.dp)) {
                Icon(
                    HyuabotIcons.UnfoldMore,
                    contentDescription = stringResource(R.string.directions_swap),
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** One end: a short label ('From') and the chosen place, or a prompt to choose one. Tapping opens the picker. */
@Composable
private fun RouteEndField(label: String, prompt: String, end: RouteEnd?, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val value = end?.let { routeEndText(it) }
    val description = stringResource(R.string.directions_change_a11y, label, value ?: prompt)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1)
        Text(
            value ?: prompt,
            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
            color = if (value != null) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** '제3공학관 301호 강의실', or the building's name alone. */
@Composable
private fun routeEndText(end: RouteEnd): String {
    val building = rememberTranslated(end.buildingName)
    val number = end.roomNumber ?: return building
    val name = rememberTranslated(end.roomName.orEmpty())
    return "$building ${MapLogic.roomTitle(roomNumberText(number), number, name)}"
}

@Composable
private fun DirectionsNote(title: String, body: String? = null) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 40.dp).semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}

// ───────────────────────── the result ─────────────────────────

/** The walk's length and time, or the note that there is nothing to walk, and the map below. */
@Composable
private fun RouteResult(
    route: RouteMap,
    campus: IndoorCampus,
    map: @Composable (RouteMap, String, Modifier) -> Unit,
    modifier: Modifier,
) {
    val summary = when (route) {
        is RouteMap.Walk ->
            stringResource(R.string.directions_summary, route.metres.roundToInt(), IndoorLogic.walkMinutes(route.metres))
        is RouteMap.Same -> stringResource(R.string.directions_same_building)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            summary,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        // The outdoor paths come from OpenStreetMap: the credit stays on the map wherever a walk is drawn.
        val attribution = if (route is RouteMap.Walk) campus.attribution else ""
        // A building whose door is not known has nothing to show on the map.
        if (route !is RouteMap.Same || route.door != null) {
            val box = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().semantics { contentDescription = summary }
            Box(modifier = box) {
                map(route, attribution, Modifier.fillMaxSize())
            }
        }
    }
}

// ───────────────────────── the walk on the map ─────────────────────────

/**
 * A [RouteMap] on the Naver map, drawn on the device (no route API): the walk as a line with a marker at each of its
 * ends, or one marker at the building's door. The map starts on the whole walk, or on the door, and can be moved and
 * zoomed. [attribution] credits the source of the outdoor paths and stays on the map.
 */
@Composable
private fun RouteNaverMap(route: RouteMap, attribution: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val density = LocalDensity.current.density
    val mapView = remember { MapView(context) }
    var naverMap by remember { mutableStateOf<NaverMap?>(null) }
    val line = scheme.primary.toArgb()
    val startLabel = stringResource(R.string.directions_from)
    val endLabel = stringResource(R.string.directions_to)
    MapViewLifecycle(mapView)
    Box(modifier = modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
        if (attribution.isNotEmpty()) {
            Text(
                attribution,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(scheme.surface.copy(alpha = 0.8f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
    LaunchedEffect(mapView) { mapView.getMapAsync { naverMap = it } }
    DisposableEffect(naverMap, dark) {
        naverMap?.let { map ->
            map.uiSettings.apply {
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                isZoomControlEnabled = false
                isCompassEnabled = false
                isScaleBarEnabled = false
                isLocationButtonEnabled = false
            }
            map.mapType = NaverMap.MapType.Basic
            map.isNightModeEnabled = dark
        }
        onDispose { }
    }
    DisposableEffect(naverMap, route, line) {
        val map = naverMap
        var path: PolylineOverlay? = null
        val markers = ArrayList<Marker>()
        fun mark(point: RoutePoint, label: String?) {
            markers += Marker().apply {
                position = LatLng(point.latitude, point.longitude)
                if (label != null) captionText = label
                // The map's own labels give way to the markers' captions.
                isHideCollidedSymbols = true
                this.map = map
            }
        }
        if (map != null) {
            when (route) {
                is RouteMap.Walk -> {
                    val coords = route.line.map { LatLng(it.latitude, it.longitude) }
                    // A polyline needs two points: a walk of one point shows its markers only.
                    if (coords.size >= 2) {
                        path = PolylineOverlay().apply {
                            this.coords = coords
                            color = line
                            width = (5 * density).toInt()
                            capType = PolylineOverlay.LineCap.Round
                            joinType = PolylineOverlay.LineJoin.Round
                            this.map = map
                        }
                    }
                    // The markers stand at the ends of the line: the doors the walk uses.
                    mark(route.start, startLabel)
                    mark(route.end, endLabel)
                    val bounds = LatLngBounds.Builder().apply { coords.forEach { include(it) } }.build()
                    map.moveCamera(CameraUpdate.fitBounds(bounds, (ROUTE_PADDING_DP * density).toInt()))
                }
                is RouteMap.Same -> route.door?.let { door ->
                    mark(door, null)
                    map.moveCamera(CameraUpdate.scrollAndZoomTo(LatLng(door.latitude, door.longitude), DOOR_ZOOM))
                }
            }
        }
        onDispose {
            path?.map = null
            markers.forEach { it.map = null }
        }
    }
}

/** The room kept around the walk, in dp: a marker and its caption stand at each end. */
private const val ROUTE_PADDING_DP = 64

/** The zoom a building's door is shown at when there is nothing to walk. */
private const val DOOR_ZOOM = 17.0

// ───────────────────────── the place picker ─────────────────────────

/**
 * Chooses one end of the route with the map's own on-device search: buildings, and their rooms when the server's catalog
 * is at hand. Without a search word every building is listed.
 */
@Composable
private fun PlacePicker(side: RouteSide, query: String, campus: IndoorCampus, catalog: List<CatalogBuilding>?, actions: DirectionsActions) {
    val scheme = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val places = remember(catalog, campus) { IndoorLogic.routeCatalog(catalog, campus) }
    val results = remember(query, places) { if (MapLogic.isSearchVisible(query)) MapCatalogLogic.search(query, places) else null }
    val focusRequester = remember { FocusRequester() }
    var text by remember { mutableStateOf(query) }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val title = stringResource(if (side == RouteSide.From) R.string.directions_pick_from else R.string.directions_pick_to)
    val bottom = maxOf(
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp,
        WindowInsets.ime.asPaddingValues().calculateBottomPadding(),
    )
    Column(modifier = Modifier.fillMaxSize()) {
        IndoorTopBar(title, null, onBack = { actions.onPick(null) })
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(scheme.surfaceContainer)
                .padding(start = 20.dp, end = 20.dp, bottom = 12.dp)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(HyuabotIcons.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            BasicTextField(
                value = text,
                onValueChange = {
                    text = it
                    actions.onQueryChange(it)
                },
                modifier = Modifier.weight(1f).focusRequester(focusRequester).semantics { contentDescription = title },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                stringResource(R.string.map_search_placeholder),
                                style = MaterialTheme.typography.bodyLarge,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = bottom)) {
            val buildings = results?.buildings?.mapNotNull { found -> places.firstOrNull { it.name == found.name } } ?: places
            if (results != null && results.isEmpty) {
                item(key = "empty") { DirectionsNote(stringResource(R.string.map_empty_title)) }
            }
            if (buildings.isNotEmpty()) {
                item(key = "h-buildings") { MapSectionHeader(stringResource(R.string.map_section_building), buildings.size, topPadding = 16.dp) }
                items(buildings, key = { "b-${it.key}" }) { building ->
                    val name = rememberTranslated(building.name)
                    MapRow(
                        title = name,
                        icon = HyuabotIcons.CorporateFare,
                        description = name,
                        divider = buildings.first() != building,
                        onClick = { actions.onChoose(IndoorLogic.routeEnd(building)) },
                    )
                }
            }
            val rooms = results?.rooms.orEmpty()
            if (rooms.isNotEmpty()) {
                item(key = "h-rooms") { MapSectionHeader(stringResource(R.string.map_section_room), results?.roomCount, topPadding = 16.dp) }
                items(rooms, key = { "r-${it.building}-${it.number}-${it.name}" }) { room ->
                    val title = roomTitleText(room)
                    val building = rememberTranslated(room.building)
                    MapRow(
                        title = title,
                        subtitle = building,
                        icon = HyuabotIcons.DoorFront,
                        description = "$building $title",
                        divider = rooms.first() != room,
                        onClick = {
                            places.firstOrNull { it.name == room.building }?.let { place ->
                                actions.onChoose(IndoorLogic.routeEnd(place, CatalogRoom(room.name, room.number)))
                            }
                        },
                    )
                }
            }
        }
    }
}
