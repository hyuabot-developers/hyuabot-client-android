package app.kobuggi.hyuabot.ui.bus

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.SettingsScaffold
import app.kobuggi.hyuabot.ui.common.compose.hyuabotFilterChipColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** 시간표 화면의 동작. */
data class BusTimetableActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

private enum class TimetableItem { Segments, Chips, Fold, Hour, Skeleton, Message }

/**
 * 버스 시간표: 뒤로 + 큰 제목(정류장) · 요일 세그먼트 · 노선 칩 · 지난 버스 접기 · 시간대 격자.
 * 데이터는 열 때 한 번만 받고, 지금 시각은 60초마다 갱신한다.
 */
@Composable
fun BusTimetableScreen(
    state: BusTimetableUiState,
    stopId: Int,
    routeNames: List<String>,
    holidays: Set<LocalDate>,
    actions: BusTimetableActions,
    modifier: Modifier = Modifier,
    initialNow: LocalDateTime = LocalDateTime.now(),
) {
    var now by remember { mutableStateOf(initialNow) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            now = LocalDateTime.now()
        }
    }
    val ready = (state as? BusTimetableUiState.Ready)?.model
    val items = ready?.items.orEmpty()
    val tabs = remember(items) { BusDisplayLogic.dayTabs(items) }
    val today = BusDisplayLogic.today(now, tabs, holidays)
    var picked by rememberSaveable { mutableStateOf<BusTimetableDay?>(null) }
    val day = picked?.takeIf { it in tabs } ?: today
    var routeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val availableRoutes = ready?.routeNames.orEmpty()
    val activeFilter = routeFilter?.takeIf { it in availableRoutes }
    val firstRoute = (availableRoutes.firstOrNull() ?: routeNames.firstOrNull()).orEmpty()
    val theme = busThemeOf(activeFilter ?: firstRoute)
    val colors = theme.colors()
    val segmentTone = if (theme == BusTheme.Red) HyuabotSegmentTone.BusRed else HyuabotSegmentTone.BusGreen

    val entries = remember(items, day, activeFilter) { BusDisplayLogic.entries(items, day, activeFilter) }
    val isToday = day == today
    val nowMinutes = BusDisplayLogic.serviceMinutes(now.toLocalTime())
    val layout = remember(entries, isToday, nowMinutes, expanded) { BusDisplayLogic.layout(entries, isToday, nowMinutes, expanded) }
    val columns = if (isLargeFont()) 3 else 4
    val stopName = busStopName(stopId)

    SettingsScaffold(
        title = stopName,
        onBack = actions.onBack,
        modifier = modifier,
        backDescription = stringResource(R.string.bus_timetable_back_a11y),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 40.dp),
        ) {
            item(key = "segments", contentType = TimetableItem.Segments) {
                val counts = tabs.associateWith { BusDisplayLogic.entries(items, it, activeFilter).size }
                BusSegmentedRow(
                    items = tabs,
                    selected = day,
                    onSelect = {
                        picked = it
                        expanded = false
                    },
                    labelOf = { stringResource(it.labelRes()) },
                    groupLabel = stringResource(R.string.bus_segment_group),
                    enabled = ready != null,
                    descriptionOf = { tab ->
                        val count = counts[tab] ?: 0
                        if (ready == null) {
                            null
                        } else if (count == 0) {
                            stringResource(R.string.bus_timetable_day_none_a11y, stringResource(tab.labelRes()))
                        } else {
                            stringResource(R.string.bus_timetable_day_a11y, stringResource(tab.labelRes()), count)
                        }
                    },
                    label = { tab, text -> DayLabel(text, if (ready == null) null else counts[tab] ?: 0, tab == day) },
                    tone = segmentTone,
                )
            }
            when {
                state is BusTimetableUiState.Failed -> item(key = "error", contentType = TimetableItem.Message) {
                    BusErrorBlock(
                        stringResource(R.string.bus_timetable_error_title),
                        stringResource(R.string.bus_error_body),
                        stringResource(R.string.bus_retry),
                        actions.onRetry,
                    )
                }
                ready == null -> item(key = "skeleton", contentType = TimetableItem.Skeleton) { TimetableSkeleton() }
                items.isEmpty() -> item(key = "none", contentType = TimetableItem.Message) {
                    TimetableMessage(
                        stringResource(R.string.bus_timetable_none_title, routeNames.joinToString("·")),
                        stringResource(R.string.bus_timetable_none_body),
                    )
                }
                else -> {
                    if (availableRoutes.size > 1) {
                        item(key = "chips", contentType = TimetableItem.Chips) {
                            RouteChips(availableRoutes, activeFilter, segmentTone) {
                                routeFilter = it
                                expanded = false
                            }
                        }
                    }
                    if (entries.isEmpty()) {
                        item(key = "no-service", contentType = TimetableItem.Message) {
                            TimetableMessage(
                                stringResource(R.string.bus_timetable_no_service_title, stringResource(day.labelRes())),
                                stringResource(R.string.bus_timetable_no_service_body),
                            )
                        }
                    } else {
                        if (layout.hiddenPastCount > 0 || (isToday && expanded)) {
                            item(key = "fold", contentType = TimetableItem.Fold) {
                                Box(Modifier.fillMaxWidth().padding(top = 4.dp).animateContentSize(), contentAlignment = Alignment.Center) {
                                    BusFoldButton(
                                        text = if (expanded) {
                                            stringResource(R.string.bus_timetable_fold_hide)
                                        } else {
                                            stringResource(R.string.bus_timetable_fold_show, layout.hiddenPastCount)
                                        },
                                        expanded = expanded,
                                        color = colors.text,
                                        onClick = { expanded = !expanded },
                                    )
                                }
                            }
                        }
                        items(layout.groups, key = { it.hour }, contentType = { TimetableItem.Hour }) { group ->
                            Column {
                                if (group !== layout.groups.first()) {
                                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                HourBlock(
                                    group = group,
                                    columns = columns,
                                    theme = theme,
                                    stopId = stopId,
                                    topGap = if (group === layout.groups.first()) (if (layout.hiddenPastCount > 0 || expanded) 4.dp else 16.dp) else 12.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun BusTimetableDay.labelRes(): Int = when (this) {
    BusTimetableDay.Weekdays -> R.string.bus_timetable_weekdays
    BusTimetableDay.Saturday -> R.string.bus_timetable_saturday
    BusTimetableDay.Sunday -> R.string.bus_timetable_sunday
    BusTimetableDay.Weekends -> R.string.bus_timetable_weekends
}

/** 요일 칸 라벨: '평일' 14/20 B + 6 + '36회' 12/16 Regular. 0회는 '없음'. */
@Composable
private fun DayLabel(text: String, count: Int?, selected: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = BUS_TNUM),
            maxLines = 1,
            softWrap = false,
        )
        if (count != null) {
            Text(
                if (count == 0) stringResource(R.string.bus_timetable_count_none) else stringResource(R.string.bus_timetable_count, count),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = BUS_TNUM),
                color = LocalContentColor.current.copy(alpha = if (selected) 1f else 0.8f),
                maxLines = 2,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
}

/** 노선 필터 칩: '전체' + '%s번'. 연락처 화면과 같은 칩(높이 32 · 터치 44 · 테두리 없음 · 가로 스크롤). */
@Composable
private fun RouteChips(routes: List<String>, selected: String?, tone: HyuabotSegmentTone, onSelect: (String?) -> Unit) {
    val group = stringResource(R.string.bus_timetable_route_group)
    val options = listOf<String?>(null) + routes
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 44.dp) {
        LazyRow(
            modifier = Modifier
                .padding(top = 8.dp)
                .height(44.dp)
                .semantics { contentDescription = group },
            contentPadding = PaddingValues(horizontal = BusGutter),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(options, key = { it ?: "all" }) { route ->
                val label = route?.let { stringResource(R.string.bus_timetable_route_chip, it) } ?: stringResource(R.string.bus_timetable_route_all)
                FilterChip(
                    selected = route == selected,
                    onClick = { onSelect(route) },
                    label = { Text(label, style = ChipStyle, maxLines = 1) },
                    modifier = Modifier.heightIn(min = 32.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = hyuabotFilterChipColors(tone),
                    border = null,
                )
            }
        }
    }
}

private val ChipStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = BUS_TNUM)

/** 시 블록: 시 열(폭 44) + 칸 격자(칸 사이 6). 04:00 이전은 '00시' + '자정 이후'. */
@Composable
private fun HourBlock(group: BusTimetableHourGroup, columns: Int, theme: BusTheme, stopId: Int, topGap: androidx.compose.ui.unit.Dp) {
    val scheme = MaterialTheme.colorScheme
    val colors = theme.colors()
    val afterMidnight = group.hour >= 24
    val displayHour = group.hour % 24
    val description = stringResource(
        if (afterMidnight) R.string.bus_timetable_hour_midnight_a11y else R.string.bus_timetable_hour_a11y,
        displayHour,
    )
    val hasNext = group.rows.any { it.state is BusTimetableState.Next }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = BusGutter, end = BusGutter, top = topGap, bottom = 12.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.widthIn(min = 44.dp).padding(top = 16.dp)) {
            Text(
                stringResource(R.string.bus_timetable_hour, displayHour),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = BUS_TNUM),
                color = if (hasNext) colors.text else scheme.onSurface,
                maxLines = 1,
            )
            if (afterMidnight) {
                Text(
                    stringResource(R.string.bus_timetable_midnight),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            group.rows.chunked(columns).forEach { rowCells ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowCells.forEach { cell -> TimetableCell(cell, stopId, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TimetableCell(row: BusTimetableRow, stopId: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val entry = row.entry
    val theme = busThemeOf(entry.route)
    val colors = theme.colors()
    val state = row.state
    val isNext = state is BusTimetableState.Next
    val isPast = state is BusTimetableState.Past
    val shape = RoundedCornerShape(12.dp)
    val surface = when {
        isNext -> Modifier.background(colors.hero, shape)
        isPast -> Modifier.border(BorderStroke(1.dp, scheme.outlineVariant), shape)
        else -> Modifier.background(scheme.surfaceContainerLow, shape)
    }
    val parts = StringBuilder(stringResource(R.string.bus_timetable_cell_a11y, entry.time.clock(), entry.route))
    if (state is BusTimetableState.Next) {
        // 기점이 아닌 정류장의 시각은 기점 기준이라 'N분 후'를 말하지 않는다.
        parts.append(
            if (BusDisplayLogic.isOriginStop(stopId, entry.route)) {
                stringResource(R.string.bus_timetable_cell_next_a11y, state.minutesUntil)
            } else {
                stringResource(R.string.bus_timetable_cell_next_only_a11y)
            },
        )
    }
    if (isPast) parts.append(stringResource(R.string.bus_timetable_cell_past_a11y))
    if (entry.isLast) parts.append(stringResource(R.string.bus_timetable_cell_last_a11y))
    if (entry.isFirst) parts.append(stringResource(R.string.bus_timetable_cell_first_a11y))
    val description = parts.toString()
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .then(surface)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "%02d".format(entry.minutes % 60),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFeatureSettings = BUS_TNUM,
                fontWeight = if (isPast) FontWeight.Normal else FontWeight.Bold,
            ),
            color = when {
                isNext -> colors.onHero
                isPast -> scheme.onSurfaceVariant
                else -> scheme.onSurface
            },
            maxLines = 1,
        )
        Text(
            entry.route,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                lineHeight = 16.sp,
            ),
            color = if (isNext) colors.heroSub else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TimetableMessage(title: String, body: String) {
    app.kobuggi.hyuabot.ui.common.compose.MessageBlock(
        icon = BusIcons.CalendarX,
        title = title,
        body = body,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 56.dp),
    )
}

/** 스켈레톤: 시 블록 5개 · 시 36×20 r6 + 칸 52 r12 ×4. */
@Composable
private fun TimetableSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    val color = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier.padding(start = BusGutter, end = BusGutter, top = 16.dp).skeletonPulse(pulse),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 16.dp).size(width = 36.dp, height = 20.dp).clip(RoundedCornerShape(6.dp)).background(color))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(color)) }
                }
            }
        }
    }
}
