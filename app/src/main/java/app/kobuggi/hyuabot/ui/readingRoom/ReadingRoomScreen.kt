package app.kobuggi.hyuabot.ui.readingRoom

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshController
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFab
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFabClearance
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.HyuabotPullToRefresh
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.LocalTopBarNestedScroll
import app.kobuggi.hyuabot.ui.common.compose.fullLine
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 코치마크가 가리키는 자리. 화면이 위치를 알려 주면 Fragment가 같은 자리에 보이지 않는 뷰를 놓는다. */
enum class ReadingRoomAnchor { List, Bell, Alarm }

data class ReadingRoomActions(
    val onBack: () -> Unit,
    val onRefresh: () -> Unit,
    val onRetry: () -> Unit,
    val onBell: (Int) -> Unit,
    val onAlarm: (Int) -> Unit,
    val onCancelAlarm: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onSheetPrimary: () -> Unit,
    val onSheetSecondary: () -> Unit,
    val onSheetDismiss: () -> Unit,
    val onMessageShown: () -> Unit,
    val onAnchor: (ReadingRoomAnchor, Rect) -> Unit = { _, _ -> },
)

/** 보드 수치 (dp). 4dp 그리드를 따르되 보드가 정한 값(1 · 10 · 19 · 12.5)은 그대로 둔다. */
private object RoomDimens {
    // 캠퍼스의 다른 화면(학사일정 · 연락처)과 같은 좌우 여백.
    val Gutter = 20.dp
    // 카드 사이 · 첫 카드 위 간격은 다른 화면처럼 16.
    val CardGap = 16.dp
    val Touch = 48.dp
    val BarRow = 64.dp
    val Header = 52.dp
    val CardRadius = 16.dp
    val HeadIcon = 40.dp
    val ButtonRadius = 24.dp
    val RowMin = 44.dp
    val BellCircle = 36.dp
    val BellEnd = 10.dp
    val BarHeight = 6.dp
    val SnackbarBottom = 40.dp
    const val SNACKBAR_MILLIS = 2400L
    const val LARGE_FONT_SCALE = 1.3f
    const val DISABLED_ALPHA = 0.4f
}

/** 열람실: 큰 제목 → (알림이 켜져 있으면) 이용 종료 알림 카드 → 좌석 목록 카드 → 안내 문구 → (꺼져 있으면) 알림 카드. 결과는 Snackbar로 알린다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingRoomScreen(state: ReadingRoomUiState, actions: ReadingRoomActions, autoRefresh: AutoRefreshController? = null) {
    val scheme = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val message = state.message?.let { messageText(it, state) }
    LaunchedEffect(state.message) {
        if (message != null) {
            // SnackbarDuration은 4초라 보드의 2.4초에 맞추려면 직접 기다렸다가 닫는다.
            val timer = launch {
                delay(RoomDimens.SNACKBAR_MILLIS)
                snackbar.currentSnackbarData?.dismiss()
            }
            snackbar.showSnackbar(message, duration = SnackbarDuration.Indefinite)
            timer.cancel()
            actions.onMessageShown()
        }
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val headerPx = with(LocalDensity.current) { RoomDimens.Header.toPx() }
    SideEffect { scrollBehavior.state.heightOffsetLimit = -headerPx }
    Scaffold(
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { RoomTopBar(onBack = actions.onBack, scrollBehavior = scrollBehavior) },
        floatingActionButton = {
            // 하단 탭이 없는 화면이라 스낵바처럼 내비게이션 바 위로 올린다. 위에 탭 · 칩이 없어 기본 브랜드 색을 쓴다.
            if (autoRefresh != null) {
                AutoRefreshFab(autoRefresh, HyuabotSegmentTone.Brand, onClick = actions.onRefresh, modifier = Modifier.navigationBarsPadding())
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                // FAB가 있으면 Scaffold가 스낵바를 FAB(이미 내비게이션 바 위) 위에 놓으므로 아래 여백을 더하지 않는다.
                modifier = if (autoRefresh != null) {
                    Modifier.padding(horizontal = RoomDimens.Gutter)
                } else {
                    Modifier
                        .navigationBarsPadding()
                        .padding(start = RoomDimens.Gutter, end = RoomDimens.Gutter, bottom = RoomDimens.SnackbarBottom)
                },
            ) { data -> RoomSnackbar(data) }
        },
    ) { padding ->
        CompositionLocalProvider(LocalTopBarNestedScroll provides scrollBehavior.nestedScrollConnection) {
            HyuabotPullToRefresh(
                isRefreshing = state.load == ReadingRoomLoad.Refresh,
                onRefresh = actions.onRefresh,
                loadingLabel = stringResource(R.string.commuter_loading_a11y),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                RoomBody(state, actions, fabClearance = autoRefresh != null)
            }
        }
    }
    state.sheet?.let { sheet -> PermissionSheet(sheet, state, actions) }
}

// ───────────────────────── 앱 바 ─────────────────────────

/**
 * 줄 64(뒤로 48 · 왼쪽 4 · 오른쪽 16) + 큰 제목 머리 52. 스크롤하면 머리가 접히고 줄에 제목 22/28이 왼쪽 56에 나타난다.
 * 접히면 바탕이 surfaceContainer 단색(블러 · 헤어라인 없음).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomTopBar(onBack: () -> Unit, scrollBehavior: TopAppBarScrollBehavior) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(R.string.campus_reading_room_title)
    val fraction = scrollBehavior.state.collapsedFraction.coerceIn(0f, 1f)
    ReportBarCollapsed(fraction > 0.5f)
    Column(modifier = Modifier.fillMaxWidth().background(lerp(scheme.surface, scheme.surfaceContainer, fraction))) {
        Box(
            modifier = Modifier.fillMaxWidth().height(RoomDimens.BarRow).padding(start = 4.dp, end = RoomDimens.Gutter),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge.fullLine(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(start = 52.dp)
                    .graphicsLayer { alpha = fraction }
                    .clearAndSetSemantics {},
            )
            IconButton(onClick = onBack) {
                Icon(RoomIcons.Back, contentDescription = stringResource(R.string.reading_room_back))
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val shown = (placeable.height + scrollBehavior.state.heightOffset.roundToInt()).coerceIn(0, placeable.height)
                    layout(placeable.width, shown) { placeable.place(0, shown - placeable.height) }
                },
        ) {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge.fullLine(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(RoomDimens.Header)
                    .padding(start = RoomDimens.Gutter, end = RoomDimens.Gutter, top = 1.dp)
                    .graphicsLayer { alpha = 1f - fraction }
                    .semantics { heading() },
            )
        }
    }
}

// ───────────────────────── 본문 ─────────────────────────

@Composable
private fun RoomBody(state: ReadingRoomUiState, actions: ReadingRoomActions, fabClearance: Boolean = false) {
    val bottom = (if (fabClearance) AutoRefreshFabClearance else RoomDimens.SnackbarBottom) +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bigText = LocalDensity.current.fontScale >= RoomDimens.LARGE_FONT_SCALE
    val rowBounds = remember { mutableMapOf<Int, Rect>() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottom),
    ) {
        // 좌석 현황이 주인공: 이용 종료 알림 카드는 알림이 켜져 있을 때만 위에, 아니면 목록 아래에 둔다.
        val alarmOnTop = state.alarm != null
        if (alarmOnTop) {
            item(key = "alarm") {
                AlarmCard(state, actions, modifier = Modifier.padding(horizontal = RoomDimens.Gutter).padding(top = 1.dp))
            }
        }
        when {
            state.load == ReadingRoomLoad.First -> item(key = "skeleton") { RoomSkeleton() }
            state.failed -> item(key = "error") { RoomError(onRetry = actions.onRetry) }
            else -> {
                items(state.rooms, key = { it.seq }) { room ->
                    val index = state.rooms.indexOfFirst { it.seq == room.seq }
                    RoomRow(
                        room = room,
                        index = index,
                        last = index == state.rooms.lastIndex,
                        on = room.seq in state.subscribed,
                        // 이미 켠 알림은 권한이 꺼져 있어도 끌 수 있다(토픽 구독 해제는 권한이 필요 없다).
                        enabled = room.seq in state.subscribed || !state.notificationsDenied,
                        bigText = bigText,
                        onBell = { actions.onBell(room.seq) },
                        onBellBounds = if (index == 0) ({ actions.onAnchor(ReadingRoomAnchor.Bell, it) }) else null,
                        onRowBounds = { bounds ->
                            rowBounds[room.seq] = bounds
                            val top = rowBounds.values.minOf { it.top }
                            val bottomY = rowBounds.values.maxOf { it.bottom }
                            actions.onAnchor(ReadingRoomAnchor.List, Rect(bounds.left, top, bounds.right, bottomY))
                        },
                        modifier = Modifier
                            .padding(horizontal = RoomDimens.Gutter)
                            .padding(top = if (index == 0) RoomDimens.CardGap else 0.dp),
                    )
                }
                if (state.rooms.isNotEmpty()) {
                    item(key = "footnote") {
                        Text(
                            stringResource(R.string.reading_room_notice),
                            style = MaterialTheme.typography.bodySmall
                                .copy(fontSize = 12.5.sp, lineHeight = 18.sp)
                                .fullLine(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp),
                        )
                    }
                }
            }
        }
        if (!alarmOnTop) {
            item(key = "alarm") {
                AlarmCard(state, actions, modifier = Modifier.padding(horizontal = RoomDimens.Gutter).padding(top = RoomDimens.CardGap))
            }
        }
    }
}

// ───────────────────────── 이용 종료 알림 카드 ─────────────────────────

/** 카드 r16 · 패딩 16 · Column(16): 머리(원 40 + 제목 · 설명) → [권한 꺼짐 줄] → 3·4시간 버튼 또는 켜짐 패널. */
@Composable
private fun AlarmCard(state: ReadingRoomUiState, actions: ReadingRoomActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val brand = LocalHyuabotColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { actions.onAnchor(ReadingRoomAnchor.Alarm, it.boundsInRoot()) }
            .clip(RoundedCornerShape(RoomDimens.CardRadius))
            .background(scheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier.size(RoomDimens.HeadIcon).clip(CircleShape).background(brand.brandTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(RoomIcons.Timer, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.reading_room_alarm_title),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp).fullLine(),
                )
                Text(
                    stringResource(R.string.reading_room_alarm_subtitle),
                    style = MaterialTheme.typography.bodySmall.fullLine(),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (state.notificationsDenied) DeniedLine(onOpenSettings = actions.onOpenSettings)
        val alarm = state.alarm
        if (alarm == null) {
            AlarmButtons(enabled = !state.notificationsDenied, onPick = actions.onAlarm)
        } else {
            AlarmPanel(alarm, onCancel = actions.onCancelAlarm)
        }
    }
}

/** 알림 권한이 꺼져 있을 때: 문구(왼쪽 4) + 설정 열기 (보이는 높이 44 · 터치 48). */
@Composable
private fun DeniedLine(onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.reading_room_denied_title),
            style = MaterialTheme.typography.bodyMediumLarge.fullLine(),
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onOpenSettings,
            modifier = Modifier.heightIn(min = RoomDimens.RowMin),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
        ) {
            Text(stringResource(R.string.reading_room_sheet_open_settings), style = MaterialTheme.typography.titleSmall.fullLine())
        }
    }
}

/** 3시간 · 4시간 이용: 1:1 · 간격 8 · 최소 높이 48 · r24. 권한이 꺼져 있으면 비활성(보드 불투명도 0.4). */
@Composable
private fun AlarmButtons(enabled: Boolean, onPick: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(3 to R.string.reading_room_alarm_3_hour, 4 to R.string.reading_room_alarm_4_hour).forEach { (hours, label) ->
            FilledTonalButton(
                onClick = { onPick(hours) },
                enabled = enabled,
                modifier = Modifier.weight(1f).heightIn(min = RoomDimens.Touch),
                shape = RoundedCornerShape(RoomDimens.ButtonRadius),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                    disabledContainerColor = scheme.primaryContainer.copy(alpha = RoomDimens.DISABLED_ALPHA),
                    disabledContentColor = scheme.onPrimaryContainer.copy(alpha = RoomDimens.DISABLED_ALPHA),
                ),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall.fullLine(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 켜짐 패널: r12 · 패딩 12/12/12/16 · 시각 24/30 B + ' 에 알림' 14 R · 상세 13/18 · 알림 취소(보이는 44 · 터치 48). */
@Composable
private fun AlarmPanel(alarm: ReadingRoomAlarm, onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val time = ReadingRoomLogic.clock(alarm.at)
    val line = stringResource(R.string.reading_room_alarm_at, time)
    val styled = remember(line, time) { highlightTime(line, time) }
    val end = ReadingRoomLogic.clock(ReadingRoomLogic.endAt(alarm.at))
    val detail = if (alarm.hours > 0) {
        stringResource(R.string.reading_room_alarm_detail_hours, alarm.hours, end)
    } else {
        stringResource(R.string.reading_room_alarm_detail_end, end)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LocalHyuabotColors.current.brandTint)
            .padding(start = 16.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                styled,
                style = MaterialTheme.typography.bodyMedium
                    .copy(lineHeight = 30.sp, fontFeatureSettings = "tnum")
                    .fullLine(),
                color = scheme.primary,
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum").fullLine(),
                color = scheme.onSurfaceVariant,
            )
        }
        Button(
            onClick = onCancel,
            modifier = Modifier.heightIn(min = RoomDimens.RowMin),
            shape = RoundedCornerShape(22.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = scheme.surfaceContainerLow,
                contentColor = colorResource(R.color.reading_room_full),
            ),
        ) {
            Text(stringResource(R.string.reading_room_alarm_cancel), style = MaterialTheme.typography.labelLarge.fullLine())
        }
    }
}

/** 문장 안의 시각만 24 굵게 키운다. 어순이 언어마다 달라 시각의 위치를 찾아서 꾸민다. */
private fun highlightTime(line: String, time: String): AnnotatedString = buildAnnotatedString {
    val at = line.indexOf(time)
    if (at < 0) {
        append(line)
        return@buildAnnotatedString
    }
    append(line.substring(0, at))
    withStyle(SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)) { append(time) }
    append(line.substring(at + time.length))
}

// ───────────────────────── 좌석 목록 ─────────────────────────

/**
 * 목록 카드의 한 행: 패딩 위아래 12 · 왼쪽 16, 첫 줄(이름 · 층 / 좌석 수 / 벨) 최소 44 · 간격 12, 아래에 잔여 막대 6.
 * 첫 행 말고는 위에 구분선(카드 안 x 16부터 오른쪽 끝까지). 카드 모서리는 첫 행 위 · 마지막 행 아래만 둥글다.
 */
@Composable
private fun RoomRow(
    room: ReadingRoomItem,
    index: Int,
    last: Boolean,
    on: Boolean,
    enabled: Boolean,
    bigText: Boolean,
    onBell: () -> Unit,
    onBellBounds: ((Rect) -> Unit)?,
    onRowBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val label = readingRoomLabel(room)
    val (name, floor) = ReadingRoomLogic.splitName(label)
    val level = ReadingRoomLogic.level(room.available, room.active)
    val color = levelColor(level)
    val rowDescription = stringResource(
        R.string.reading_room_row_accessibility,
        label,
        ReadingRoomLogic.shownAvailable(room.available),
        room.active,
        stringResource(levelNameRes(level)),
    )
    val bellDescription = stringResource(if (on) R.string.reading_room_bell_off_a11y else R.string.reading_room_bell_on_a11y, label)
    val separator = scheme.outlineVariant
    val corner = RoomDimens.CardRadius
    val shape = RoundedCornerShape(
        topStart = if (index == 0) corner else 0.dp,
        topEnd = if (index == 0) corner else 0.dp,
        bottomStart = if (last) corner else 0.dp,
        bottomEnd = if (last) corner else 0.dp,
    )
    // 잔여 좌석이 주인공: 숫자는 혼잡도 색 19 B, 전체 좌석은 작은 회색 '/ 312석'으로 붙인다.
    val total = stringResource(R.string.reading_room_seat_total, room.active)
    val totalStyle = MaterialTheme.typography.bodySmall.toSpanStyle().copy(color = scheme.onSurfaceVariant, fontFeatureSettings = "tnum")
    val count = buildAnnotatedString {
        append(ReadingRoomLogic.shownAvailable(room.available).toString())
        withStyle(totalStyle) { append(" $total") }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { onRowBounds(it.boundsInRoot()) }
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .drawBehind {
                if (index > 0) {
                    drawRect(separator, topLeft = Offset(16.dp.toPx(), 0f), size = Size(size.width - 16.dp.toPx(), 1.dp.toPx()))
                }
            }
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.heightIn(min = RoomDimens.RowMin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val info = Modifier.weight(1f).clearAndSetSemantics { contentDescription = rowDescription }
            if (bigText) {
                Column(modifier = info) {
                    NameAndFloor(name, floor, maxLines = 2)
                    Text(count, style = seatCountStyle(), color = color, maxLines = 1)
                }
            } else {
                Row(modifier = info, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NameAndFloor(name, floor, maxLines = 1, modifier = Modifier.weight(1f))
                    Text(
                        count,
                        style = seatCountStyle().copy(textAlign = TextAlign.End),
                        color = color,
                        maxLines = 1,
                        modifier = Modifier.widthIn(min = 40.dp).trailingOverlap(4.dp),
                    )
                }
            }
            BellToggle(on, enabled, bellDescription, onBell, onBellBounds, modifier = Modifier.padding(end = RoomDimens.BellEnd))
        }
        Box(
            modifier = Modifier
                .padding(top = 4.dp, end = 16.dp)
                .fillMaxWidth()
                .height(RoomDimens.BarHeight)
                .clip(RoundedCornerShape(3.dp))
                .background(scheme.outlineVariant)
                .clearAndSetSemantics {},
        ) {
            Box(
                Modifier
                    .fillMaxWidth(ReadingRoomLogic.availability(room.available, room.active))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
            )
        }
    }
}

/** 이름 16/22 B(1줄 말줄임, 큰 글꼴 2줄) + 층 13 R. 기준선을 맞추고 간격은 6. */
@Composable
private fun NameAndFloor(name: String, floor: String, maxLines: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp).fullLine(),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
        )
        if (floor.isNotEmpty()) {
            Text(
                floor,
                style = MaterialTheme.typography.bodySmall.fullLine(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
    }
}

@Composable
private fun seatCountStyle(): TextStyle =
    MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 24.sp, fontFeatureSettings = "tnum").fullLine()

/** 벨: 터치 48 · 원 36 · 벨 16 선 2.2. 켜짐 = 같은 모양 채운 벨 + brandTint. 권한이 꺼져 있으면 비활성(불투명도 0.4). */
@Composable
private fun BellToggle(
    on: Boolean,
    enabled: Boolean,
    description: String,
    onToggle: () -> Unit,
    onBounds: ((Rect) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    IconToggleButton(
        checked = on,
        onCheckedChange = { onToggle() },
        enabled = enabled,
        modifier = modifier
            .size(RoomDimens.Touch)
            .let { if (onBounds != null) it.onGloballyPositioned { c -> onBounds(c.boundsInRoot()) } else it }
            .semantics {
                role = Role.Switch
                contentDescription = description
            },
    ) {
        Box(
            modifier = Modifier
                .size(RoomDimens.BellCircle)
                .alpha(if (enabled) 1f else RoomDimens.DISABLED_ALPHA)
                .clip(CircleShape)
                .background(if (on) LocalHyuabotColors.current.brandTint else scheme.outlineVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (on) RoomIcons.BellFilled else RoomIcons.Bell,
                contentDescription = null,
                tint = if (on) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** 오른쪽 이웃과 [overlap]만큼 겹친다 (CSS 음수 오른쪽 여백). */
private fun Modifier.trailingOverlap(overlap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout((placeable.width - overlap.roundToPx()).coerceAtLeast(0), placeable.height) { placeable.place(0, 0) }
}

// ───────────────────────── 스켈레톤 · 오류 ─────────────────────────

/** 같은 행 4개: 이름 막대 14 r6(62/48/70/55%) · 보조 12 r6 45% · 숫자 48×28 r8 · 원 36 · 막대 6. 색은 separator. */
@Composable
private fun RoomSkeleton() {
    val scheme = MaterialTheme.colorScheme
    val loading = stringResource(R.string.commuter_loading_a11y)
    // 움직임 줄이기를 켜면 멈춘다.
    val pulse = rememberSkeletonPulse(durationMillis = 800)
    val block = scheme.outlineVariant
    val widths = listOf(0.62f, 0.48f, 0.70f, 0.55f)
    Column(
        modifier = Modifier
            .padding(start = RoomDimens.Gutter, end = RoomDimens.Gutter, top = RoomDimens.CardGap)
            .fillMaxWidth()
            .skeletonPulse(pulse)
            .clip(RoundedCornerShape(RoomDimens.CardRadius))
            .background(scheme.surfaceContainerLow)
            .clearAndSetSemantics { contentDescription = loading },
    ) {
        widths.forEachIndexed { index, width ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (index > 0) {
                            drawRect(block, topLeft = Offset(16.dp.toPx(), 0f), size = Size(size.width - 16.dp.toPx(), 1.dp.toPx()))
                        }
                    }
                    .padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
            ) {
                Row(modifier = Modifier.heightIn(min = RoomDimens.RowMin), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(width).height(14.dp).clip(RoundedCornerShape(6.dp)).background(block))
                        Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(block))
                    }
                    Box(Modifier.padding(start = 12.dp).size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(8.dp)).background(block))
                    Box(Modifier.padding(horizontal = 16.dp).size(RoomDimens.BellCircle).clip(CircleShape).background(block))
                }
                Box(
                    Modifier
                        .padding(top = 4.dp, end = 16.dp)
                        .fillMaxWidth()
                        .height(RoomDimens.BarHeight)
                        .clip(RoundedCornerShape(3.dp))
                        .background(block),
                )
            }
        }
    }
}

/** 공통 오류 화면: 위 16 + 72 · 좌우 20 + 32 · 아이콘 48 → 16 → 제목 17/22 B → 4 → 설명 15/20 → 20 → 다시 시도 40. */
@Composable
private fun RoomError(onRetry: () -> Unit) {
    MessageBlock(
        illustration = R.drawable.mascot_error,
        title = stringResource(R.string.reading_room_error_title),
        body = stringResource(R.string.reading_room_error_body),
        actionLabel = stringResource(R.string.reading_room_retry),
        onAction = onRetry,
        fullLine = true,
        modifier = Modifier
            .padding(start = RoomDimens.Gutter + 32.dp, end = RoomDimens.Gutter + 32.dp, top = RoomDimens.CardGap + 72.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

// ───────────────────────── Snackbar ─────────────────────────

/** r4 · 최소 높이 48 · 아이콘 없음 · inverseSurface. 아래에서 12 올라오며 0.22초 동안 나타난다. */
@Composable
private fun RoomSnackbar(data: SnackbarData) {
    val progress = remember(data) { Animatable(0f) }
    LaunchedEffect(data) { progress.animateTo(1f, tween(220, easing = EaseOut)) }
    val rise = with(LocalDensity.current) { 12.dp.toPx() }
    Snackbar(
        snackbarData = data,
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * rise
        },
    )
}

// ───────────────────────── 권한 안내 시트 ─────────────────────────

/** 공통 시트: 위 모서리 28 · 핸들 32×4 위 16 · 머리 56 · 본문 패딩 4/20/34 · 바탕 surfaceContainer · 안쪽 묶음 sheetCard r16. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PermissionSheet(sheet: ReadingRoomSheet, state: ReadingRoomUiState, actions: ReadingRoomActions) {
    val scheme = MaterialTheme.colorScheme
    val what = when (val job = state.job) {
        is ReadingRoomJob.Bell -> stringResource(
            R.string.reading_room_what_bell,
            state.rooms.firstOrNull { it.seq == job.seq }?.let { readingRoomLabel(it) }.orEmpty(),
        )
        is ReadingRoomJob.Alarm -> stringResource(R.string.reading_room_what_alarm, job.hours)
        null -> stringResource(R.string.reading_room_what_alarm, 3)
    }
    val content = when (sheet) {
        ReadingRoomSheet.Perm -> SheetContent(
            title = stringResource(R.string.reading_room_perm_title),
            body = stringResource(R.string.reading_room_perm_body, what),
            steps = listOf(stringResource(R.string.reading_room_perm_step1), stringResource(R.string.reading_room_perm_step2)),
            primary = stringResource(R.string.reading_room_perm_allow),
            secondary = stringResource(R.string.reading_room_perm_later),
            external = false,
        )
        ReadingRoomSheet.Denied -> SheetContent(
            title = stringResource(R.string.reading_room_denied_title),
            body = stringResource(R.string.reading_room_denied_body, what),
            steps = listOf(stringResource(R.string.reading_room_denied_step1), stringResource(R.string.reading_room_denied_step2)),
            primary = stringResource(R.string.reading_room_sheet_open_settings),
            secondary = stringResource(R.string.reading_room_sheet_close),
            external = true,
        )
        ReadingRoomSheet.Exact -> SheetContent(
            title = stringResource(R.string.reading_room_exact_title),
            body = stringResource(R.string.reading_room_exact_body),
            steps = listOf(stringResource(R.string.reading_room_exact_step1), stringResource(R.string.reading_room_exact_step2, what)),
            primary = stringResource(R.string.reading_room_sheet_open_settings),
            secondary = stringResource(R.string.reading_room_sheet_cancel),
            external = true,
        )
    }
    val phrase = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)
    ModalBottomSheet(
        onDismissRequest = actions.onSheetDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 16.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(scheme.outline),
            )
        },
    ) {
        Row(modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 12.dp)) {
            Text(
                content.title,
                style = MaterialTheme.typography.sheetTitle.fullLine(),
                modifier = Modifier.weight(1f).padding(top = 18.dp).semantics { heading() },
            )
            IconButton(onClick = actions.onSheetDismiss, modifier = Modifier.align(Alignment.CenterVertically)) {
                Icon(
                    HyuabotIcons.Close,
                    contentDescription = stringResource(R.string.reading_room_sheet_close),
                    tint = scheme.onSurfaceVariant,
                )
            }
        }
        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 34.dp)) {
            Text(
                content.body,
                style = MaterialTheme.typography.bodyMedium.copy(lineBreak = phrase),
                color = scheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(RoomDimens.CardRadius))
                    .background(LocalHyuabotColors.current.sheetCard),
            ) {
                content.steps.forEachIndexed { index, text -> SheetStepRow(index + 1, text, divider = index > 0) }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = actions.onSheetSecondary,
                    modifier = Modifier.weight(1f).heightIn(min = RoomDimens.Touch),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, scheme.outline),
                ) {
                    Text(content.secondary, style = MaterialTheme.typography.titleSmall.fullLine(), maxLines = 1)
                }
                FilledTonalButton(
                    onClick = actions.onSheetPrimary,
                    modifier = Modifier.weight(1f).heightIn(min = RoomDimens.Touch),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    ),
                ) {
                    if (content.external) {
                        Icon(HyuabotIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        content.primary,
                        style = MaterialTheme.typography.titleSmall.fullLine(),
                        maxLines = 1,
                        modifier = Modifier.padding(start = if (content.external) 8.dp else 0.dp),
                    )
                }
            }
        }
    }
}

private data class SheetContent(
    val title: String,
    val body: String,
    val steps: List<String>,
    val primary: String,
    val secondary: String,
    val external: Boolean,
)

/** 단계 행: 최소 56 · 번호 원 24(brandTint) · 간격 16 · 구분선 1dp outlineVariant. */
@Composable
private fun SheetStepRow(number: Int, text: String, divider: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val separator = scheme.outlineVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind { if (divider) drawRect(separator, size = Size(size.width, 1.dp.toPx())) }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier.size(24.dp).clip(CircleShape).background(LocalHyuabotColors.current.brandTint),
            contentAlignment = Alignment.Center,
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = scheme.primary)
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Paragraph.copy(wordBreak = LineBreak.WordBreak.Phrase)),
            modifier = Modifier.weight(1f),
        )
    }
}

// ───────────────────────── 이름 · 색 · 문구 ─────────────────────────

private fun nameRes(seq: Int): Int? = when (seq) {
    1 -> R.string.reading_room_1
    53 -> R.string.reading_room_53
    54 -> R.string.reading_room_54
    55 -> R.string.reading_room_55
    56 -> R.string.reading_room_56
    61 -> R.string.reading_room_61
    63 -> R.string.reading_room_63
    131 -> R.string.reading_room_131
    132 -> R.string.reading_room_132
    else -> null
}

/** 앱 문자열(reading_room_<seq>)을 먼저 쓰고, 모르는 열람실은 서버가 준 이름을 쓴다. */
@Composable
private fun readingRoomLabel(room: ReadingRoomItem): String = nameRes(room.seq)?.let { stringResource(it) } ?: room.name

private fun levelNameRes(level: SeatLevel): Int = when (level) {
    SeatLevel.Good -> R.string.reading_room_level_good
    SeatLevel.Mid -> R.string.reading_room_level_mid
    SeatLevel.Busy -> R.string.reading_room_level_busy
    SeatLevel.Full -> R.string.reading_room_level_full
}

/** 좌석 수 글자 · 잔여 막대 색 (surface 위 4.5:1 이상). 색만으로 전하지 않도록 행 설명에 혼잡도 이름을 넣는다. */
@Composable
private fun levelColor(level: SeatLevel): Color = colorResource(
    when (level) {
        SeatLevel.Good -> R.color.reading_room_good
        SeatLevel.Mid -> R.color.reading_room_mid
        SeatLevel.Busy -> R.color.reading_room_busy
        SeatLevel.Full -> R.color.reading_room_full
    },
)

@Composable
private fun messageText(message: ReadingRoomMessage, state: ReadingRoomUiState): String {
    val resources = LocalResources.current
    return when (message) {
        is ReadingRoomMessage.Subscribed -> {
            val label = state.rooms.firstOrNull { it.seq == message.seq }?.let { room ->
                nameRes(room.seq)?.let { resources.getString(it) } ?: room.name
            }.orEmpty()
            resources.getString(if (message.on) R.string.reading_room_snack_subscribed else R.string.reading_room_snack_unsubscribed, label)
        }
        is ReadingRoomMessage.SubscribeFailed ->
            resources.getString(if (message.on) R.string.reading_room_noti_on_error else R.string.reading_room_noti_off_error)
        is ReadingRoomMessage.AlarmScheduled -> resources.getString(R.string.reading_room_snack_alarm_scheduled, ReadingRoomLogic.clock(message.at))
        ReadingRoomMessage.AlarmCancelled -> resources.getString(R.string.reading_room_snack_alarm_cancelled)
        ReadingRoomMessage.PermissionDenied -> resources.getString(R.string.reading_room_noti_denied)
    }
}

// ───────────────────────── 아이콘 (보드 SVG 24 격자 선 아이콘) ─────────────────────────

private object RoomIcons {
    private fun line(name: String, width: Float, vararg paths: Pair<String, Boolean>): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { (data, filled) ->
                addPath(
                    pathData = addPathNodes(data),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Back = line("RoomBack", 2f, "M19 12H5" to false, "M12 19 5 12 12 5" to false)
    val Timer = line("RoomTimer", 2.2f, "M20 13a8 8 0 1 1 -16 0 8 8 0 0 1 16 0" to false, "M12 9v4l2.5 2.5M9 2h6" to false)
    val Bell = line(
        "RoomBell",
        2.2f,
        "M6 8a6 6 0 1 1 12 0c0 7 3 9 3 9H3s3-2 3-9" to false,
        "M10.3 21a1.94 1.94 0 0 0 3.4 0" to false,
    )
    val BellFilled = line(
        "RoomBellFilled",
        2.2f,
        "M6 8a6 6 0 1 1 12 0c0 7 3 9 3 9H3s3-2 3-9" to true,
        "M10.3 21a1.94 1.94 0 0 0 3.4 0" to true,
    )
    val WifiOff = line(
        "RoomWifiOff",
        1.75f,
        "M12 20h.01" to false,
        "M8.5 16.43a5 5 0 0 1 7 0" to false,
        "M5 12.86a10 10 0 0 1 5.17-2.69" to false,
        "M19 12.86a10 10 0 0 0-2.01-1.52" to false,
        "M2 8.82a15 15 0 0 1 4.18-2.65" to false,
        "M22 8.82a15 15 0 0 0-11.29-3.76" to false,
        "m2 2 20 20" to false,
    )
}
