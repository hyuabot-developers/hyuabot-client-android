package app.kobuggi.hyuabot.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.hyuabotFilterChipColors
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle

/**
 * 강의실 보기 시트: 건물 안내 시트([BuildingGuideSheet])와 같은 모달 시트 안에 건물의 강의실을 층별로 보여 준다.
 * 머리(이름 · 캡션 '강의실' + '닫기') · 층 칩(층이 하나면 없음) · 고른 층의 강의실 목록. [selectedNumber]가 있으면(강의실 결과에서 열었다)
 * 그 강의실의 층에서 시작해 그 행까지 내려가 고른 모양으로 보여 주고, 없으면 1층(없으면 첫 층)에서 시작한다.
 * 강의실을 누르면 [onSelect]: 검색 결과에서 고른 것과 같다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildingRoomsSheet(
    building: CatalogBuilding,
    selectedNumber: String?,
    onSelect: (RoomItem) -> Unit,
    onClose: () -> Unit,
    /** Opens the building's indoor map. Null for a building without drawings: the sheet is then as it was. */
    onOpenIndoor: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val floors = remember(building) { MapCatalogLogic.floors(building) }
    var floor by rememberSaveable(building.key) { mutableIntStateOf(MapCatalogLogic.initialFloor(floors, selectedNumber)) }
    val rooms = (floors.firstOrNull { it.floor == floor } ?: floors.firstOrNull())?.rooms.orEmpty()
    val screenHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        // 안의 목록이 세로로 스크롤되므로 안내 시트와 같이 시트를 끌어 내리는 제스처는 끈다. 닫기는 '닫기' · 바깥 · 뒤로.
        sheetGesturesEnabled = false,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        scrimColor = Color.Black.copy(alpha = 0.32f),
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        dragHandle = null,
    ) {
        Box(modifier = Modifier.fillMaxWidth().navigationBarsPadding().height((screenHeight - 64.dp).coerceAtLeast(0.dp))) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline),
            )
            Column(modifier = Modifier.fillMaxSize()) {
                // 머리: 안내 시트와 같은 자리에 이름 20/26 B 1줄, 그 아래 캡션 '강의실' 13/18.
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 20.dp, end = if (onOpenIndoor != null) 176.dp else 88.dp, top = 20.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            rememberTranslated(building.name),
                            style = MaterialTheme.typography.sheetTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(stringResource(R.string.map_section_room), style = MapType.caption(), color = scheme.onSurfaceVariant, maxLines = 1)
                    }
                    Row(modifier = Modifier.align(Alignment.TopEnd).padding(top = 18.dp, end = 8.dp)) {
                        if (onOpenIndoor != null) {
                            TextButton(onClick = onOpenIndoor, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                                Text(
                                    stringResource(R.string.indoor_map_open),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = scheme.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                        TextButton(onClick = onClose, shape = RoundedCornerShape(20.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text(stringResource(R.string.close), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        }
                    }
                }
                if (floors.size > 1) {
                    FloorChips(floors = floors, selected = floor, onSelect = { floor = it })
                }
                // 층을 바꾸면 목록을 새로 시작한다: 고른 강의실이 있는 층은 그 행에서, 다른 층은 맨 위에서.
                key(floor) {
                    val selectedIndex = rooms.indexOfFirst { selectedNumber != null && it.number == selectedNumber }
                    LazyColumn(
                        state = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex.coerceAtLeast(0)),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        itemsIndexed(rooms, key = { _, room -> "${room.number}-${room.name}" }) { index, room ->
                            val item = remember(building, room) { building.toItem(room) }
                            val title = roomTitleText(item)
                            val on = index == selectedIndex
                            MapRow(
                                title = title,
                                icon = HyuabotIcons.DoorFront,
                                description = stringResource(if (on) R.string.map_row_selected else R.string.map_result_room_a11y, title),
                                selected = on,
                                divider = index > 0 && !on && index - 1 != selectedIndex,
                                onClick = { onSelect(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 층 칩 줄: 강의실이 있는 층만 층 순서대로(지하 1층 · 1층 · … · M층 · 기타). 가로로 넘기고, 고른 층은 선택 상태로 읽힌다. */
@Composable
private fun FloorChips(floors: List<MapFloorRooms>, selected: Int, onSelect: (Int) -> Unit) {
    val label = stringResource(R.string.map_floor_select_a11y)
    LazyRow(
        // 고른 층이 화면 밖에 있지 않도록 그 앞 칩부터 보여 준다.
        state = rememberLazyListState(initialFirstVisibleItemIndex = (floors.indexOfFirst { it.floor == selected } - 1).coerceAtLeast(0)),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(floors, key = { it.floor }) { item ->
            FilterChip(
                selected = item.floor == selected,
                onClick = { onSelect(item.floor) },
                label = { Text(floorLabel(item.floor), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), maxLines = 1) },
                modifier = Modifier.heightIn(min = 32.dp),
                shape = RoundedCornerShape(8.dp),
                colors = hyuabotFilterChipColors(),
                border = null,
            )
        }
    }
}

/** 층 이름. 앱 언어에 맞춰 '지하 1층' · '3층' · 'M층' · '기타'. */
@Composable
private fun floorLabel(floor: Int): String = when (floor) {
    MapCatalogLogic.FLOOR_BASEMENT -> stringResource(R.string.map_floor_basement)
    MapCatalogLogic.FLOOR_MEZZANINE -> stringResource(R.string.map_floor_mezzanine)
    MapCatalogLogic.FLOOR_OTHER -> stringResource(R.string.map_floor_other)
    else -> stringResource(R.string.map_floor_format, floor)
}
