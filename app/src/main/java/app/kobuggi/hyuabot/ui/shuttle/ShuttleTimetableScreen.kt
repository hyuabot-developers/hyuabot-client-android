package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.bus.BusErrorBlock
import app.kobuggi.hyuabot.ui.bus.BusFoldButton
import app.kobuggi.hyuabot.ui.bus.BusIcons
import app.kobuggi.hyuabot.ui.bus.BusSegmentedRow
import app.kobuggi.hyuabot.ui.bus.clock
import app.kobuggi.hyuabot.ui.bus.isLargeFont
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

/** 시간표 화면의 동작. [onTabBounds] · [onRouteBounds]는 코치마크가 가리킬 위치다. */
internal data class ShuttleTimetableActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onApply: (ShuttleTimetableQuery) -> Unit = {},
    val onTabBounds: (Rect) -> Unit = {},
    val onRouteBounds: (Rect) -> Unit = {},
)

/** 시간표 화면이 열어 두는 시트. */
internal sealed interface ShuttleTimetableSheet {
    data object Filter : ShuttleTimetableSheet

    data class Via(val cell: ShuttleTimetableCell) : ShuttleTimetableSheet
}

private enum class TimetableItem { Route, Caption, Segments, Fold, Hour, Skeleton, Message }

/**
 * 셔틀 시간표(DevShuttle5): 경로 버튼(큰 제목) · 기간 캡션 · 요일 세그먼트 · 히어로 · 지난 셔틀 접기 · 시 블록 격자.
 * 데이터는 조건이 바뀔 때만 받고, 지금 시각은 화면이 보이는 동안 60초마다 갱신한다(디버그 고정 화면은 [liveClock]=false).
 *
 * @param initialSheet 디버그 고정 화면이 처음부터 열어 둘 시트.
 * @param initialTab 디버그 고정 화면이 처음부터 골라 둘 요일(기본은 오늘 · 그 날짜의 요일).
 */
@Composable
internal fun ShuttleTimetableScreen(
    state: ShuttleTimetableUiState,
    query: ShuttleTimetableQuery,
    actions: ShuttleTimetableActions,
    modifier: Modifier = Modifier,
    initialNow: LocalDateTime = CampusTime.now().toLocalDateTime(),
    liveClock: Boolean = true,
    initialSheet: ShuttleTimetableSheet? = null,
    initialTab: ShuttleDayTab? = null,
) {
    var now by remember { mutableStateOf(initialNow) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, liveClock) {
        if (!liveClock) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = CampusTime.now().toLocalDateTime()
                delay(60_000)
            }
        }
    }
    var sheet by remember { mutableStateOf(initialSheet) }
    val ready = state as? ShuttleTimetableUiState.Ready
    val serviceDay = ShuttleDisplayLogic.serviceDate(now)
    val defaultTab = ShuttleTimetableLogic.tabOf(ready?.day ?: query.date ?: serviceDay, ready?.holiday == true)
    var picked by rememberSaveable(query.stop, query.direction, query.period, query.date) { mutableStateOf(initialTab) }
    var expanded by rememberSaveable(query.stop, query.direction, query.period, query.date) { mutableStateOf(false) }
    val tab = picked ?: defaultTab
    val isToday = ready != null && ready.day == serviceDay && tab == defaultTab
    val allItems = ready?.items.orEmpty()
    val tabItems = remember(allItems, tab) { ShuttleTimetableLogic.itemsOf(allItems, tab) }
    val nowSeconds = ShuttleDisplayLogic.serviceSeconds(now.toLocalTime())
    val layout = remember(tabItems, isToday, nowSeconds / 60, expanded, query.stop, query.direction) {
        ShuttleTimetableLogic.layout(query.stop, query.direction, tabItems, if (isToday) nowSeconds else null, expanded)
    }
    val columns = if (isLargeFont()) 3 else 4
    val routeTitle = shuttleRouteTitle(query.stop, query.direction)
    val caption = captionOf(state)
    val listState = rememberLazyListState()
    val collapsed by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 120 } }
    ReportBarCollapsed(collapsed)
    val scheme = MaterialTheme.colorScheme
    val barColor by animateColorAsState(if (collapsed) scheme.surfaceContainer else scheme.surface, label = "timetableBar")

    Box(modifier.fillMaxSize().background(scheme.surface)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 64.dp, bottom = 40.dp),
        ) {
            item(key = "route", contentType = TimetableItem.Route) {
                RouteButton(routeTitle, caption, actions.onRouteBounds) {
                    AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_OPEN_FILTER)
                    sheet = ShuttleTimetableSheet.Filter
                }
            }
            item(key = "caption", contentType = TimetableItem.Caption) {
                Text(
                    caption,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = ShuttleGutter, end = ShuttleGutter, top = 2.dp).heightIn(min = 18.dp),
                )
            }
            item(key = "segments", contentType = TimetableItem.Segments) {
                val counts = ShuttleDayTab.entries.associateWith { ShuttleTimetableLogic.itemsOf(allItems, it).size }
                BusSegmentedRow(
                    items = ShuttleDayTab.entries,
                    selected = tab,
                    onSelect = {
                        picked = it
                        expanded = false
                    },
                    labelOf = { stringResource(it.labelRes()) },
                    groupLabel = stringResource(R.string.shuttle_c_tt_day_group),
                    enabled = ready != null,
                    descriptionOf = { day ->
                        val count = counts[day] ?: 0
                        when {
                            ready == null -> null
                            count == 0 -> stringResource(R.string.shuttle_c_tt_day_none_a11y, stringResource(day.labelRes()))
                            else -> stringResource(R.string.shuttle_c_tt_day_a11y, stringResource(day.labelRes()), count)
                        }
                    },
                    label = { day, text -> DayLabel(text, if (ready == null) null else counts[day] ?: 0, day == tab) },
                    onBounds = actions.onTabBounds,
                    tone = HyuabotSegmentTone.Brand,
                )
            }
            when {
                state is ShuttleTimetableUiState.Failed -> item(key = "error", contentType = TimetableItem.Message) {
                    BusErrorBlock(
                        stringResource(R.string.shuttle_c_tt_error_title),
                        stringResource(R.string.shuttle_c_error_body),
                        stringResource(R.string.shuttle_c_retry),
                        actions.onRetry,
                    )
                }
                state is ShuttleTimetableUiState.NoPeriod -> item(key = "no-period", contentType = TimetableItem.Message) {
                    val date = state.date.format(DateTimeFormatter.ofPattern("M/d", Locale.getDefault()))
                    TimetableMessage(
                        stringResource(R.string.shuttle_c_tt_no_period_title, date),
                        stringResource(R.string.shuttle_c_tt_no_period_body),
                        stringResource(R.string.shuttle_c_tt_no_period_action),
                    ) { sheet = ShuttleTimetableSheet.Filter }
                }
                ready == null -> item(key = "skeleton", contentType = TimetableItem.Skeleton) { TimetableSkeleton() }
                tabItems.isEmpty() -> item(key = "no-service", contentType = TimetableItem.Message) {
                    val weekend = tab == ShuttleDayTab.Weekend
                    val direction = query.direction.arrivalName()
                    TimetableMessage(
                        stringResource(if (weekend) R.string.shuttle_c_tt_none_weekend_title else R.string.shuttle_c_tt_none_weekday_title, direction),
                        stringResource(if (weekend) R.string.shuttle_c_tt_none_weekend_body else R.string.shuttle_c_tt_none_weekday_body),
                        stringResource(if (weekend) R.string.shuttle_c_tt_none_weekend_action else R.string.shuttle_c_tt_none_weekday_action),
                    ) {
                        picked = if (weekend) ShuttleDayTab.Weekday else ShuttleDayTab.Weekend
                        expanded = false
                    }
                }
                else -> {
                    if (layout.canFold) {
                        item(key = "fold", contentType = TimetableItem.Fold) {
                            Box(Modifier.fillMaxWidth().padding(top = 8.dp).animateContentSize(), contentAlignment = Alignment.Center) {
                                BusFoldButton(
                                    text = if (expanded) {
                                        stringResource(R.string.shuttle_c_tt_fold_hide)
                                    } else {
                                        stringResource(R.string.shuttle_c_tt_fold_show, layout.hiddenPastCount)
                                    },
                                    expanded = expanded,
                                    color = scheme.primary,
                                    onClick = { expanded = !expanded },
                                )
                            }
                        }
                    }
                    items(layout.groups, key = { it.hour }, contentType = { TimetableItem.Hour }) { group ->
                        Column {
                            if (group !== layout.groups.first()) HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
                            ShuttleHourBlock(
                                group = group,
                                columns = columns,
                                topGap = if (group === layout.groups.first()) (if (layout.canFold) 4.dp else 16.dp) else 12.dp,
                                onCell = {
                                    AnalyticsManager.logSelect(AnalyticsItem.SHUTTLE_SELECT_VIA_ROW)
                                    sheet = ShuttleTimetableSheet.Via(it)
                                },
                            )
                        }
                    }
                }
            }
        }
        TimetableAppBar(barColor, collapsed, routeTitle, actions.onBack)
    }

    when (val open = sheet) {
        null -> Unit
        ShuttleTimetableSheet.Filter -> ShuttleTimetableFilterSheet(
            query = query,
            currentPeriodType = ready?.periodType,
            onApply = actions.onApply,
            onDismiss = { sheet = null },
        )
        is ShuttleTimetableSheet.Via -> ShuttleViaSheet(
            spec = ShuttleViaSpec(
                chip = open.cell.chip,
                boardingStopId = query.stop.id,
                destinationStopId = query.direction.endStopId ?: open.cell.item.stops.lastOrNull()?.stop,
                stops = open.cell.item.stops,
                alarm = null,
            ),
            onAlarm = {},
            onDismiss = { sheet = null },
        )
    }
}

private fun ShuttleDayTab.labelRes(): Int = when (this) {
    ShuttleDayTab.Weekday -> R.string.shuttle_c_tt_weekdays
    ShuttleDayTab.Weekend -> R.string.shuttle_c_tt_weekends
}

@Composable
private fun captionOf(state: ShuttleTimetableUiState): String {
    val dateFormat = DateTimeFormatter.ofPattern("M/d(E)", Locale.getDefault())
    return when (state) {
        ShuttleTimetableUiState.Loading, ShuttleTimetableUiState.Failed -> ""
        is ShuttleTimetableUiState.NoPeriod -> stringResource(R.string.shuttle_c_tt_caption_none, state.date.format(dateFormat))
        is ShuttleTimetableUiState.Ready -> {
            val period = stringResource(
                when (state.periodType) {
                    "semester" -> R.string.shuttle_period_semester
                    "vacation_session" -> R.string.shuttle_period_vacation_session
                    "vacation" -> R.string.shuttle_period_vacation
                    else -> R.string.shuttle_period
                },
            )
            if (state.showDate) {
                stringResource(R.string.shuttle_c_tt_caption_date, period, state.day.format(dateFormat))
            } else {
                stringResource(R.string.shuttle_c_tt_caption, period)
            }
        }
    }
}

// ───────────────────────── 앱 바 · 경로 ─────────────────────────

/** 앱 바 64: 뒤로 48 + (접히면) 경로 22/28 B. 접히면 surfaceContainer 단색. */
@Composable
private fun TimetableAppBar(color: Color, collapsed: Boolean, route: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .background(color)
            .padding(start = 4.dp, end = 16.dp)
            .semantics { isTraversalGroup = true; traversalIndex = -1f },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(HyuabotIcons.Back, contentDescription = stringResource(R.string.shuttle_c_tt_back_a11y), modifier = Modifier.size(24.dp))
        }
        if (collapsed) {
            Text(
                route,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }
    }
}

/** 경로 버튼(큰 제목): 최소 44 · '기숙사 → 한대앞' 30/36 B + 원 28(ExpandMore). 누르면 조건 시트. */
@Composable
private fun RouteButton(route: String, caption: String, onBounds: (Rect) -> Unit, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.shuttle_c_tt_route_a11y, route, caption).trim().trimEnd(',')
    Row(
        modifier = Modifier
            .padding(start = ShuttleGutter - 12.dp, end = 12.dp)
            .minimumInteractiveComponentSize()
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .onGloballyPositioned { onBounds(it.boundsInRoot()) }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            route,
            style = MaterialTheme.typography.headlineMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(Modifier.size(28.dp).clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(HyuabotIcons.ExpandMore, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(16.dp))
        }
    }
}

/** 요일 칸 라벨: '평일' 14/20 B + 6 + '88회' 12/16. 0편은 '없음'. */
@Composable
private fun DayLabel(text: String, count: Int?, selected: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = tnum(MaterialTheme.typography.labelLarge),
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Text(
                if (count == 0) stringResource(R.string.shuttle_c_tt_count_none) else stringResource(R.string.shuttle_c_tt_count, count),
                style = tnum(MaterialTheme.typography.labelMedium),
                color = LocalContentColor.current.copy(alpha = if (selected) 1f else 0.8f),
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

// ───────────────────────── 시 블록 ─────────────────────────

/** 시 블록(ShuttleHourBlock): 시 열(폭 44) + 칸 격자(간격 6). 04:00 이전은 '00시' + '자정 이후'. */
@Composable
internal fun ShuttleHourBlock(group: ShuttleHourGroup, columns: Int, topGap: Dp, onCell: (ShuttleTimetableCell) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(
        if (group.afterMidnight) R.string.shuttle_c_tt_hour_midnight_a11y else R.string.shuttle_c_tt_hour_a11y,
        group.displayHour,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = topGap, bottom = 12.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.widthIn(min = 44.dp).padding(top = 16.dp)) {
            Text(
                stringResource(R.string.shuttle_c_tt_hour, group.displayHour),
                style = tnum(MaterialTheme.typography.titleSmall),
                color = if (group.hasNext) scheme.primary else scheme.onSurface,
                maxLines = 1,
            )
            if (group.afterMidnight) {
                Text(stringResource(R.string.shuttle_c_tt_midnight), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            group.cells.chunked(columns).forEach { rowCells ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowCells.forEach { cell -> ShuttleTimetableCellView(cell, { onCell(cell) }, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 칸: 최소 52 · r12 · 패딩 6/10 · 분 17/22 B + 노선 12/16 B. 다음 셔틀은 hero 면, 펼친 지난 칸은 안쪽 테두리. */
@Composable
private fun ShuttleTimetableCellView(cell: ShuttleTimetableCell, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val state = cell.state
    val isNext = state is ShuttleCellState.Next
    val isPast = state is ShuttleCellState.Past
    val shape = RoundedCornerShape(12.dp)
    val surface = when {
        isNext -> Modifier.background(LocalHyuabotColors.current.brandDeep, shape)
        isPast -> Modifier.border(BorderStroke(1.dp, scheme.outlineVariant), shape)
        else -> Modifier.background(scheme.surfaceContainerLow, shape)
    }
    val label = cell.chip.label.text()
    val parts = StringBuilder(stringResource(R.string.shuttle_c_tt_cell_a11y, cell.item.time.clock(), label))
    if (state is ShuttleCellState.Next) {
        parts.append(
            if (state.minutesUntil <= 1) {
                stringResource(R.string.shuttle_c_tt_cell_soon_a11y)
            } else {
                stringResource(R.string.shuttle_c_tt_cell_next_a11y, state.minutesUntil)
            },
        )
    }
    if (cell.isFirst) parts.append(stringResource(R.string.shuttle_c_tt_cell_first_a11y))
    if (cell.isLast) parts.append(stringResource(R.string.shuttle_c_tt_cell_last_a11y))
    parts.append(stringResource(R.string.shuttle_c_tt_cell_hint_a11y))
    if (isPast) parts.append(stringResource(R.string.shuttle_c_tt_cell_past_a11y))
    val description = parts.toString()
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(shape)
            .then(surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        Text(
            "%02d".format(cell.item.time.minute),
            style = tnum(MaterialTheme.typography.titleMedium).copy(fontWeight = if (isPast) FontWeight.Normal else FontWeight.Bold),
            color = when {
                isNext -> heroColors().ink
                isPast -> scheme.onSurfaceVariant
                else -> scheme.onSurface
            },
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = when {
                isNext -> heroColors().ink
                isPast -> scheme.onSurfaceVariant
                else -> cell.chip.kind.inkColor()
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ───────────────────────── 빈 상태 · 로딩 ─────────────────────────

@Composable
private fun TimetableMessage(title: String, body: String, action: String, onAction: () -> Unit) {
    MessageBlock(
        icon = BusIcons.CalendarX,
        title = title,
        body = body,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 56.dp),
        actionLabel = action,
        onAction = onAction,
    )
}

/** 스켈레톤: 시 블록 5개(시 32×20 r6 + 칸 52 r12 ×4). 1.6초 깜빡임. */
@Composable
private fun TimetableSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    val color = MaterialTheme.colorScheme.outlineVariant
    Column(modifier = Modifier.skeletonPulse(pulse)) {
        Column(
            modifier = Modifier.padding(start = ShuttleGutter, end = ShuttleGutter, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            repeat(5) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.padding(top = 16.dp).size(width = 32.dp, height = 20.dp).clip(RoundedCornerShape(6.dp)).background(color))
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(4) { Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(color)) }
                    }
                }
            }
        }
    }
}
