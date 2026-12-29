package app.kobuggi.hyuabot.ui.map

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import kotlinx.coroutines.delay

/** 코치마크가 가리키는 자리: 시트 위 검색 바, 검색 바와 시트 사이의 지도. */
enum class MapAnchor { Search, Map }

/** 지도 화면이 밖으로 알리는 동작. 화면 이동은 [onBack]뿐이고 NavController는 쓰지 않는다. */
data class MapActions(
    val onBack: () -> Unit = {},
    val onRecenter: () -> Unit = {},
    val onSearchFocus: () -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onCancelSearch: () -> Unit = {},
    val onClearQuery: () -> Unit = {},
    val onRetrySearch: () -> Unit = {},
    val onSelectBuilding: (MapBuilding) -> Unit = {},
    /** 검색 결과 · 최근 검색에서 건물을 골랐다(최근 검색에 남는다). */
    val onSelectSearchBuilding: (MapBuilding) -> Unit = {},
    val onSelectResult: (RoomItem) -> Unit = {},
    /** A room chosen from the recent searches: shown as a search result is, but not one. */
    val onSelectRecentRoom: (RoomItem) -> Unit = {},
    /** A room chosen from a building's room list. */
    val onSelectBuildingRoom: (RoomItem) -> Unit = {},
    val onDeselect: () -> Unit = {},
    val onShowAll: () -> Unit = {},
    val onOpenGuide: () -> Unit = {},
    val onCloseGuide: () -> Unit = {},
    val onOpenRooms: () -> Unit = {},
    val onCloseRooms: () -> Unit = {},
    val onClearRecents: () -> Unit = {},
    val onListExpanded: (Boolean) -> Unit = {},
    /** Open the indoor map of a building; with a room number, on that room (nothing happens when it is not on the drawings). */
    val onOpenIndoor: (CatalogBuilding, String?) -> Unit = { _, _ -> },
    /** The route action of the app bar. */
    val onOpenDirections: () -> Unit = {},
    val onAnchor: (MapAnchor, Rect) -> Unit = { _, _ -> },
)

private val AppBarRow = 64.dp
private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * 캠퍼스 지도 화면. 전체 화면 지도 위에 앱 바와 검색 바를 맨 위에 담은 하단 시트를 얹는다.
 * [map]은 지도 자리: 앱 바와 시트가 가리는 만큼(dp)을 받는다. 미리보기·테스트에서는 비워 둔다.
 * [statusBarInset]은 앱 바 위쪽에 더할 상태 표시줄 높이이고, 기본값은 실제 인셋이다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusMapScreen(
    state: MapUiState,
    actions: MapActions,
    modifier: Modifier = Modifier,
    statusBarInset: Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
    /** The bundled indoor data's building list. Null (not read, or a preview) leaves the screen as it is without indoor maps. */
    indoor: IndoorCampus? = null,
    map: @Composable (topPaddingDp: Float, bottomPaddingDp: Float) -> Unit = { _, _ -> },
) {
    val scheme = MaterialTheme.colorScheme
    val appBarHeight = statusBarInset + AppBarRow
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val searching = state.mode == MapMode.Searching
    val selection = state.mode == MapMode.Building || state.mode == MapMode.Result

    val target = when {
        searching -> SheetValue.Expanded
        state.mode == MapMode.Browse && state.listExpanded -> SheetValue.Expanded
        else -> SheetValue.PartiallyExpanded
    }
    val sheetState = rememberStandardBottomSheetState(initialValue = target, skipHiddenState = true)
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val currentMode by rememberUpdatedState(state.mode)
    val currentOnListExpanded by rememberUpdatedState(actions.onListExpanded)
    // 선택 모드에서는 시트 내용 높이가 엿보기 높이와 같아 시트가 '펼침'으로 기록될 수 있다.
    // 모드가 바뀔 때도 목표 단계를 다시 맞춰, 선택을 닫으면 원래 단계(작은 목록·펼친 목록)로 돌아가게 한다.
    LaunchedEffect(target, state.mode) {
        if (target == SheetValue.Expanded) sheetState.expand() else sheetState.partialExpand()
    }
    LaunchedEffect(sheetState) {
        snapshotFlow { sheetState.currentValue }.collect { value ->
            if (currentMode == MapMode.Browse) currentOnListExpanded(value == SheetValue.Expanded)
        }
    }
    LaunchedEffect(state.mode) {
        if (state.mode != MapMode.Searching) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    BackHandler(enabled = state.mode != MapMode.Browse) {
        when (state.mode) {
            MapMode.Searching -> actions.onCancelSearch()
            MapMode.Result -> actions.onShowAll()
            else -> actions.onDeselect()
        }
    }

    var selectionHeightPx by remember { mutableIntStateOf(0) }
    val collapsed = MapLogic.COLLAPSED_SHEET_DP.dp
    val selectionHeight = with(density) { selectionHeightPx.toDp() }
    val peek by animateDpAsState(if (selection && selectionHeightPx > 0) selectionHeight else collapsed, label = "peek")
    var barBottomPx by remember { mutableFloatStateOf(0f) }
    var sheetBounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(barBottomPx, sheetBounds) {
        val sheet = sheetBounds ?: return@LaunchedEffect
        if (barBottomPx > 0f && sheet.top > barBottomPx) {
            actions.onAnchor(MapAnchor.Map, Rect(sheet.left, barBottomPx, sheet.right, sheet.top))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(scheme.surface)) {
        val expandedHeight = MapLogic.expandedSheetHeight(maxHeight.value, appBarHeight.value).dp
        BottomSheetScaffold(
            scaffoldState = scaffoldState,
            sheetPeekHeight = peek,
            sheetShape = SheetShape,
            sheetContainerColor = scheme.surfaceContainer,
            sheetContentColor = scheme.onSurface,
            sheetShadowElevation = 12.dp,
            sheetTonalElevation = 0.dp,
            sheetDragHandle = null,
            sheetSwipeEnabled = !selection && !searching,
            containerColor = scheme.surface,
            sheetContent = {
                // 시트 높이는 늘 펼친 높이로 둔다. 선택 패널 높이를 시트 높이로 쓰면 엿보기·펼침 앵커가 겹쳐
                // 시트 오프셋이 초기화되지 않은 채 배치되며 BottomSheetScaffold가 죽는다(requireOffset).
                // 선택 모드의 엿보기 높이는 안쪽 열(손잡이 + 검색 + 선택 패널)만 잰다.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(expandedHeight)
                        .onGloballyPositioned { sheetBounds = it.boundsInRoot() },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (selection) Modifier.onSizeChanged { selectionHeightPx = it.height } else Modifier.weight(1f)),
                    ) {
                        SheetHandle(
                            expanded = sheetState.currentValue == SheetValue.Expanded || searching,
                            enabled = !selection,
                            onClick = { if (searching) actions.onCancelSearch() else actions.onListExpanded(!state.listExpanded) },
                        )
                        SearchRow(state, actions, onBounds = { actions.onAnchor(MapAnchor.Search, it) })
                        if (selection) {
                            SelectionPanel(state, actions)
                        } else {
                            SheetBody(state, actions, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
        ) {
            map((appBarHeight).value, collapsed.value)
        }
        MapAppBar(
            statusBarInset = statusBarInset,
            onBack = actions.onBack,
            onRecenter = actions.onRecenter,
            onDirections = actions.onOpenDirections,
            modifier = Modifier.onGloballyPositioned { barBottomPx = it.boundsInRoot().bottom },
        )
    }

    val guideUrl = remember(state.selected, state.catalog) { MapCatalogLogic.selectionInfo(state.selected, state.catalog).guideUrl }
    if (state.guideOpen && guideUrl != null) {
        BuildingGuideSheet(title = rememberTranslated(state.selected?.name.orEmpty()), url = guideUrl, onClose = actions.onCloseGuide)
    }
    val roomsBuilding = remember(state.selected, state.catalog) { MapCatalogLogic.find(state.selected, state.catalog) }
    if (state.roomsOpen && roomsBuilding != null && roomsBuilding.rooms.isNotEmpty()) {
        val hasIndoor = remember(roomsBuilding, indoor) { IndoorLogic.campusBuilding(roomsBuilding, indoor)?.indoor == true }
        BuildingRoomsSheet(
            building = roomsBuilding,
            // 강의실 결과에서 열었으면 그 강의실의 층에서 시작하고 그 행을 고른 모양으로 보여 준다.
            selectedNumber = state.result?.takeIf { state.mode == MapMode.Result && it.building == roomsBuilding.name }?.number,
            onSelect = { room ->
                actions.onSelectBuildingRoom(room)
                // A building with drawings also opens its indoor map on the room, when the room is on them.
                if (hasIndoor) actions.onOpenIndoor(roomsBuilding, room.number)
            },
            onClose = actions.onCloseRooms,
            onOpenIndoor = if (hasIndoor) {
                {
                    actions.onCloseRooms()
                    actions.onOpenIndoor(roomsBuilding, null)
                }
            } else {
                null
            },
        )
    }
}

// ───────────────────────── 앱 바 ─────────────────────────

/** 접힌 모양 고정 앱 바: 상태 표시줄 + 줄 64 · surfaceContainer 단색. 오른쪽 버튼은 내 위치로 이동한다. */
@Composable
private fun MapAppBar(statusBarInset: Dp, onBack: () -> Unit, onRecenter: () -> Unit, onDirections: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val centerLabel = stringResource(R.string.map_my_location)
    Surface(modifier = modifier.fillMaxWidth(), color = scheme.surfaceContainer, contentColor = scheme.onSurface) {
        Column {
            Box(modifier = Modifier.fillMaxWidth().height(statusBarInset))
            Row(
                modifier = Modifier.fillMaxWidth().height(AppBarRow).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(HyuabotIcons.ArrowBack, contentDescription = stringResource(R.string.map_back), modifier = Modifier.size(24.dp))
                }
                Text(
                    stringResource(R.string.menu_map),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onClick = onDirections, modifier = Modifier.size(48.dp)) {
                    Icon(
                        HyuabotIcons.Route,
                        contentDescription = stringResource(R.string.directions_title),
                        tint = scheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onRecenter, modifier = Modifier.size(48.dp)) {
                    Icon(HyuabotIcons.MyLocation, contentDescription = centerLabel, tint = scheme.primary, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

// ───────────────────────── 시트: 핸들 · 검색 바 ─────────────────────────

/** 보이는 핸들은 32×4, 누르는 곳은 64×48. 탭하면 작은 ↔ 큰 단계. */
@Composable
private fun SheetHandle(expanded: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (expanded) R.string.map_sheet_collapse else R.string.map_sheet_expand)
    Box(modifier = Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 48.dp)
                .then(
                    if (enabled) {
                        Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outline),
            )
        }
    }
}

/** 검색 바 줄: 검색 바(56 · r28) + 검색 중에만 '취소'. 좌우 20 · 아래 8. */
@Composable
private fun SearchRow(state: MapUiState, actions: MapActions, onBounds: (Rect) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val searching = state.mode == MapMode.Searching
    var text by remember { mutableStateOf(state.query) }
    LaunchedEffect(state.query) { if (text != state.query) text = state.query }
    val label = stringResource(R.string.map_search_label)
    val focusRequester = remember { FocusRequester() }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(scheme.surfaceContainerHigh)
                .onGloballyPositioned { onBounds(it.boundsInRoot()) }
                .padding(start = 16.dp, end = if (text.isNotEmpty() || (state.loadingBuildings && !searching)) 4.dp else 16.dp),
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
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (it.isFocused) actions.onSearchFocus() }
                    .semantics { contentDescription = label },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                }),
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
            when {
                text.isNotEmpty() -> IconButton(onClick = actions.onClearQuery, modifier = Modifier.size(48.dp)) {
                    ClearGlyph(
                        fill = scheme.onSurfaceVariant,
                        cross = scheme.background,
                        description = stringResource(R.string.map_search_clear),
                        modifier = Modifier.size(18.dp),
                    )
                }
                state.loadingBuildings && !searching -> {
                    val loading = stringResource(R.string.map_search_loading_a11y)
                    Box(modifier = Modifier.size(48.dp).semantics { contentDescription = loading }, contentAlignment = Alignment.Center) {
                        MapSpinner(color = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
                else -> Unit
            }
        }
        if (searching) {
            TextButton(
                onClick = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    actions.onCancelSearch()
                },
                modifier = Modifier.negativeMargin(end = 12.dp).heightIn(min = 40.dp),
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Text(stringResource(R.string.map_cancel), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1)
            }
        }
    }
}

// ───────────────────────── 시트 본문 ─────────────────────────

@Composable
private fun SheetBody(state: MapUiState, actions: MapActions, modifier: Modifier = Modifier) {
    val bottom = mapSheetBottomPadding()
    val contentPadding = PaddingValues(bottom = bottom)
    if (state.mode == MapMode.Searching) {
        SearchBody(state, actions, modifier, contentPadding)
    } else {
        BuildingList(state, actions, modifier, contentPadding)
    }
}

/** 지도에 보이는 건물 목록. 마커의 TalkBack 대체 경로이므로 목록만으로 건물을 고를 수 있다. */
@Composable
private fun BuildingList(state: MapUiState, actions: MapActions, modifier: Modifier, contentPadding: PaddingValues) {
    val selectedName = state.selected?.name
    LazyColumn(modifier = modifier.fillMaxWidth(), contentPadding = contentPadding) {
        item(key = "header") { MapSectionHeader(stringResource(R.string.map_list_title), state.buildings.size) }
        items(state.buildings, key = { it.name }) { building ->
            val index = state.buildings.indexOf(building)
            val on = building.name == selectedName
            val previousOn = index > 0 && state.buildings[index - 1].name == selectedName
            val name = rememberTranslated(building.name)
            MapRow(
                title = name,
                icon = HyuabotIcons.CorporateFare,
                description = if (on) stringResource(R.string.map_row_selected, name) else name,
                selected = on,
                divider = index > 0 && !on && !previousOn,
                onClick = { actions.onSelectBuilding(building) },
            )
        }
    }
}

/** 검색 중 본문: 빈 검색어는 최근 검색(없으면 빈 패널), 불러오는 중은 스켈레톤, 실패·없음은 안내, 있으면 건물·강의실 섹션. */
@Composable
private fun SearchBody(state: MapUiState, actions: MapActions, modifier: Modifier, contentPadding: PaddingValues) {
    val keyboard = LocalSoftwareKeyboardController.current
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val padding = PaddingValues(bottom = maxOf(contentPadding.calculateBottomPadding(), imeBottom))
    // 결과를 스크롤하기 시작하면 키보드를 내려 결과가 가려지지 않게 한다.
    val dismissKeyboard = remember(keyboard) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y != 0f) keyboard?.hide()
                return Offset.Zero
            }
        }
    }
    val recents = remember(state.recents, state.catalog) { MapCatalogLogic.resolveRecents(state.recents, state.catalog) }
    LazyColumn(modifier = modifier.fillMaxWidth().nestedScroll(dismissKeyboard), contentPadding = padding) {
        if (!MapLogic.isSearchVisible(state.query)) {
            recentSection(recents, actions)
            return@LazyColumn
        }
        when (val search = state.search) {
            MapSearchState.Idle -> Unit
            MapSearchState.Loading -> item(key = "skeleton") { MapSearchSkeleton() }
            MapSearchState.Failed -> item(key = "failed") {
                MapMessageBlock(
                    illustration = R.drawable.mascot_error,
                    title = stringResource(R.string.map_search_failed_title),
                    body = stringResource(R.string.map_search_failed_body),
                    actionLabel = stringResource(R.string.map_search_failed_action),
                    onAction = actions.onRetrySearch,
                )
            }
            is MapSearchState.Done -> {
                val results = search.results
                if (results.isEmpty) {
                    item(key = "empty") {
                        MapMessageBlock(
                            illustration = R.drawable.mascot_empty,
                            title = stringResource(R.string.map_empty_title),
                            body = stringResource(R.string.map_empty_body, state.query.trim()),
                            actionLabel = stringResource(R.string.map_search_clear),
                            onAction = actions.onClearQuery,
                        )
                    }
                } else {
                    resultSections(results, actions)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.resultSections(results: MapSearchResults, actions: MapActions) {
    item(key = "summary") {
        val summary = stringResource(R.string.map_results_summary, results.buildings.size, results.roomCount)
        // 기기 안 검색은 글자마다 결과가 바뀐다. 입력이 멈춘 뒤에만 읽어 준다(서버 검색의 대기 시간과 같다).
        val announced by produceState(initialValue = "", summary) {
            delay(MapLogic.SEARCH_DEBOUNCE_MS)
            value = summary
        }
        Box(modifier = Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = announced })
    }
    if (results.buildings.isNotEmpty()) {
        item(key = "h-buildings") { MapSectionHeader(stringResource(R.string.map_section_building), results.buildings.size, topPadding = 16.dp) }
        items(results.buildings, key = { "b-${it.name}" }) { building ->
            val name = rememberTranslated(building.name)
            MapRow(
                title = name,
                icon = HyuabotIcons.CorporateFare,
                description = stringResource(R.string.map_result_building_a11y, name),
                divider = results.buildings.first() != building,
                onClick = { actions.onSelectSearchBuilding(building) },
            )
        }
    }
    if (results.rooms.isNotEmpty()) {
        item(key = "h-rooms") { MapSectionHeader(stringResource(R.string.map_section_room), results.roomCount, topPadding = 16.dp) }
        items(results.rooms, key = { "r-${it.building}-${it.number}-${it.name}" }) { room ->
            val title = roomTitleText(room)
            val building = rememberTranslated(room.building)
            MapRow(
                title = title,
                subtitle = building,
                icon = HyuabotIcons.DoorFront,
                description = stringResource(R.string.map_result_room_a11y, "$building $title"),
                divider = results.rooms.first() != room,
                onClick = { actions.onSelectResult(room) },
            )
        }
    }
}

/** 최근 검색: 건물 · 강의실 행은 검색 결과와 같고, 누르면 같은 검색 결과를 고른 것과 같다. 없으면 아무것도 두지 않는다. */
private fun androidx.compose.foundation.lazy.LazyListScope.recentSection(recents: List<MapRecentItem>, actions: MapActions) {
    if (recents.isEmpty()) return
    item(key = "h-recents") { MapRecentHeader(onClear = actions.onClearRecents) }
    items(
        recents,
        key = {
            when (it) {
                is MapRecentItem.Building -> "rb-${it.building.name}"
                is MapRecentItem.Room -> "rr-${it.room.building}-${it.room.number}"
            }
        },
    ) { recent ->
        val divider = recents.first() != recent
        when (recent) {
            is MapRecentItem.Building -> {
                val name = rememberTranslated(recent.building.name)
                MapRow(
                    title = name,
                    icon = HyuabotIcons.CorporateFare,
                    description = stringResource(R.string.map_result_building_a11y, name),
                    divider = divider,
                    onClick = { actions.onSelectSearchBuilding(recent.building) },
                )
            }
            is MapRecentItem.Room -> {
                val title = roomTitleText(recent.room)
                val building = rememberTranslated(recent.room.building)
                MapRow(
                    title = title,
                    subtitle = building,
                    icon = HyuabotIcons.DoorFront,
                    description = stringResource(R.string.map_result_room_a11y, "$building $title"),
                    divider = divider,
                    onClick = { actions.onSelectRecentRoom(recent.room) },
                )
            }
        }
    }
}

// ───────────────────────── 시트: 선택 블록 ─────────────────────────

/** 건물·결과를 골랐을 때: 목록은 숨기고 엿보기 높이는 내용 높이다 (위 8 · 좌우 20 · 아래 [mapSheetBottomPadding]). */
@Composable
private fun SelectionPanel(state: MapUiState, actions: MapActions) {
    val bottom = mapSheetBottomPadding()
    val modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = bottom)
    val result = state.result
    val info = remember(state.selected, state.catalog) { MapCatalogLogic.selectionInfo(state.selected, state.catalog) }
    val guideEnabled = info.guideUrl != null
    if (state.mode == MapMode.Result && result != null) {
        MapSelectionBlock(
            title = roomTitleText(result),
            caption = rememberTranslated(result.building),
            icon = HyuabotIcons.DoorFront,
            closeDescription = stringResource(R.string.map_show_all),
            guideEnabled = guideEnabled,
            showAllButton = true,
            onClose = actions.onShowAll,
            onShowAll = actions.onShowAll,
            onGuide = actions.onOpenGuide,
            modifier = modifier,
            roomsVisible = info.roomsVisible,
            roomsEnabled = info.roomsEnabled,
            noInfo = info.noInfo,
            onRooms = actions.onOpenRooms,
        )
    } else {
        MapSelectionBlock(
            title = rememberTranslated(state.selected?.name.orEmpty()),
            caption = null,
            icon = HyuabotIcons.CorporateFare,
            closeDescription = stringResource(R.string.map_deselect),
            guideEnabled = guideEnabled,
            showAllButton = false,
            onClose = actions.onDeselect,
            onShowAll = actions.onShowAll,
            onGuide = actions.onOpenGuide,
            modifier = modifier,
            roomsVisible = info.roomsVisible,
            roomsEnabled = info.roomsEnabled,
            noInfo = info.noInfo,
            onRooms = actions.onOpenRooms,
        )
    }
}

/** 시트 아래 여백: 제스처 내비에선 iOS와 같은 34, 3버튼 내비(48)에선 바 위로 12를 더 띄운다. */
@Composable
private fun mapSheetBottomPadding(): Dp = maxOf(34.dp, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp)
