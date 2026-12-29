package app.kobuggi.hyuabot.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.hyuabotFilterChipColors

/** What the indoor map screen tells its host. */
data class IndoorMapActions(
    val onBack: () -> Unit = {},
    val onSelectFloor: (Int) -> Unit = {},
    val onSelectRoom: (RoomSpot?) -> Unit = {},
    val onRouteTo: () -> Unit = {},
    val onRouteFrom: () -> Unit = {},
)

/**
 * The indoor map of one building, over the campus map: a bar with the building's name, the floor chips, the floor drawing
 * and, at the bottom, the selected room with the route actions (or a hint when no room is selected).
 */
@Composable
fun IndoorMapScreen(state: IndoorViewerState, actions: IndoorMapActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val floors = remember(state.building) { IndoorLogic.sortedFloors(state.building) }
    val floor = floors.firstOrNull { it.index == state.floor } ?: floors.firstOrNull()
    val name = rememberTranslated(state.building.name)
    BackHandler(onBack = actions.onBack)
    Surface(modifier = modifier.fillMaxSize(), color = scheme.surface, contentColor = scheme.onSurface) {
        Column(modifier = Modifier.fillMaxSize()) {
            IndoorTopBar(title = name, subtitle = floor?.let { floorText(it.short) }, onBack = actions.onBack)
            if (floors.size > 1) {
                IndoorFloorChips(floors = floors, selected = floor?.index, onSelect = actions.onSelectFloor)
            }
            if (floor != null) {
                val selected = state.selected?.takeIf { it.floor == floor.index }
                IndoorFloorView(
                    floor = floor,
                    description = stringResource(R.string.indoor_plan_a11y, name, floorText(floor.short)),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    selected = selected,
                    focus = selected?.let { spot ->
                        floor.spaces.getOrNull(spot.space)?.polygon?.map { FloorPoint(it[0], it[1]) }.orEmpty() + FloorPoint(spot.room.x, spot.room.y)
                    }.orEmpty(),
                    // The view moves to the room only when the screen is opened on it or a room is chosen from outside
                    // (the key changes), never on a tap: a tap keeps the zoom and the place.
                    focusKey = state.focus,
                    extent = remember(state.building) { IndoorLogic.extent(state.building) },
                    onTap = actions.onSelectRoom,
                )
            } else {
                Box(modifier = Modifier.weight(1f))
            }
            IndoorRoomPanel(name, floor, state.selected, actions)
        }
    }
}

/** The bar of the indoor map and route screens: back, a title and an optional line below it. */
@Composable
internal fun IndoorTopBar(title: String, subtitle: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = modifier.fillMaxWidth(), color = scheme.surfaceContainer, contentColor = scheme.onSurface) {
        Row(
            modifier = Modifier.statusBarsPadding().fillMaxWidth().heightIn(min = 64.dp)
                .padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(HyuabotIcons.ArrowBack, contentDescription = stringResource(R.string.indoor_back), modifier = Modifier.size(24.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (subtitle != null) {
                    Text(subtitle, style = MapType.caption(), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Floor chips with each floor's short label (B1, 1F, 2F …), lowest floor first. */
@Composable
private fun IndoorFloorChips(floors: List<IndoorFloor>, selected: Int?, onSelect: (Int) -> Unit) {
    val label = stringResource(R.string.map_floor_select_a11y)
    val position = floors.indexOfFirst { it.index == selected }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (position - 1).coerceAtLeast(0))
    // The selected floor's chip is brought into sight when it is not.
    LaunchedEffect(position) {
        val shown = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == position }
        val end = list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding
        val whole = shown != null && shown.offset >= 0 && shown.offset + shown.size <= end
        if (position >= 0 && !whole) list.animateScrollToItem((position - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = list,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).semantics { contentDescription = label },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(floors, key = { it.index }) { floor ->
            val name = floorText(floor.short)
            FilterChip(
                selected = floor.index == selected,
                onClick = { onSelect(floor.index) },
                label = { Text(floor.short, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), maxLines = 1) },
                modifier = Modifier.heightIn(min = 32.dp).semantics { contentDescription = name },
                shape = RoundedCornerShape(8.dp),
                colors = hyuabotFilterChipColors(),
                border = null,
            )
        }
    }
}

/** The bottom panel: the selected room's number and name with the route actions, or a hint. */
@Composable
private fun IndoorRoomPanel(buildingName: String, floor: IndoorFloor?, selected: RoomSpot?, actions: IndoorMapActions) {
    val scheme = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxWidth(), color = scheme.surfaceContainer, contentColor = scheme.onSurface, shadowElevation = 8.dp) {
        Column(
            modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (selected == null) {
                Text(stringResource(R.string.indoor_tap_hint), style = MapType.caption(), color = scheme.onSurfaceVariant)
                return@Column
            }
            val title = MapLogic.roomTitle(roomNumberText(selected.room.number), selected.room.number, rememberTranslated(selected.room.name))
            val caption = listOfNotNull(buildingName, floor?.let { floorText(it.short) }).joinToString(" · ")
            Row(
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(brandTint()),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(HyuabotIcons.DoorFront, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(caption, style = MapType.caption(), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IndoorOutlinedButton(stringResource(R.string.indoor_route_from), actions.onRouteFrom, Modifier.weight(1f))
                IndoorFilledButton(stringResource(R.string.indoor_route_to), HyuabotIcons.Route, actions.onRouteTo, Modifier.weight(1f))
            }
        }
    }
}

/** The same outlined button as the map's selection block: at least 40 high, fully rounded, brand text. */
@Composable
internal fun IndoorOutlinedButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, scheme.outline),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The same filled button as the map's selection block: at least 44 high, an icon and a label. */
@Composable
internal fun IndoorFilledButton(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/** A floor's name in the app's language, from its short label: 'B1' is 'Basement 1', '3F' is 'Floor 3', others as written. */
@Composable
internal fun floorText(short: String): String = when (val label = IndoorLogic.floorLabel(short)) {
    is FloorLabel.Basement -> stringResource(R.string.indoor_floor_basement_format, label.level)
    is FloorLabel.Level -> stringResource(R.string.map_floor_format, label.level)
    is FloorLabel.Raw -> label.text
}
