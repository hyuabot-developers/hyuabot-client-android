package app.kobuggi.hyuabot.ui.subway

import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.timetableBottomPadding
import app.kobuggi.hyuabot.ui.common.compose.SettingsScaffold
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentHeight
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding

/** 전철 시간표 화면의 동작. */
data class SubwayTimetableActions(
    val onBack: () -> Unit = {},
    val onSelectDay: (SubwayDayType) -> Unit = {},
    val onExpand: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

private enum class TimetableItem { Segments, Legend, Fold, Hour, Skeleton, Error }

/**
 * 전철 시간표: 뒤로 + 큰 제목(방면) · 요일 세그먼트 · (합쳐 보기면) 범례 · 지난 열차 접기 · 시간대 격자.
 * 시간표는 열 때 한 번만 받고, 늦은 열차(지연)만 보이는 동안 20초마다 받는다. 당겨서 새로고침은 없다.
 */
@Composable
fun SubwayTimetableScreen(state: SubwayTimetableUiState, actions: SubwayTimetableActions, modifier: Modifier = Modifier) {
    val title = stringResource(subwayDirectionRes(state.line, state.heading))
    val ready = state.load as? SubwayTimetableLoad.Ready
    val departures = ready?.let { if (state.day == SubwayDayType.Weekdays) it.weekdays else it.weekends }
    // 오늘 요일에서만 다음 열차 · 접기 · 지연을 둔다. 지금 시각은 지연을 새로 받을 때 함께 갱신된다.
    val nowMinutes = if (state.day == state.today) SubwayDisplayLogic.nowMinutes(state.now) else null
    val layout = remember(departures, nowMinutes, state.expanded, state.delays) {
        departures?.let { SubwayDisplayLogic.timetableLayout(it, nowMinutes, state.expanded, state.delays) }
    }
    val lineName = stringResource(if (state.merged) R.string.subway_line_name_merged else state.line.nameRes)
    val dayName = stringResource(state.day.labelRes)
    val gridLabel = stringResource(R.string.subway_timetable_grid_a11y, lineName, title, dayName)
    val columns = if (isLargeFont()) 3 else 4

    SettingsScaffold(
        title = title,
        onBack = actions.onBack,
        modifier = modifier,
        backDescription = stringResource(R.string.subway_back_a11y),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).semantics { contentDescription = gridLabel },
            contentPadding = PaddingValues(bottom = timetableBottomPadding()),
        ) {
            item(key = "segments", contentType = TimetableItem.Segments) {
                SubwayDaySegmentedRow(
                    state.day,
                    tone = if (state.line == SubwayLine.Suin) HyuabotSegmentTone.Suin else HyuabotSegmentTone.Line4,
                    enabled = state.load !is SubwayTimetableLoad.Loading,
                    onSelect = actions.onSelectDay,
                )
            }
            when {
                state.load is SubwayTimetableLoad.Failed -> item(key = "error", contentType = TimetableItem.Error) {
                    SubwayErrorBlock(stringResource(R.string.subway_timetable_error_title), actions.onRetry)
                }
                layout == null -> item(key = "skeleton", contentType = TimetableItem.Skeleton) { SubwayTimetableSkeleton() }
                else -> {
                    if (state.merged) item(key = "legend", contentType = TimetableItem.Legend) { SubwayLegend() }
                    if (layout.hiddenPastCount > 0) item(key = "fold", contentType = TimetableItem.Fold) {
                        SubwayFoldButton(layout.hiddenPastCount, state.line, actions.onExpand)
                    }
                    items(layout.blocks, key = { it.hour }, contentType = { TimetableItem.Hour }) { block ->
                        Column {
                            if (block !== layout.blocks.first()) {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            val first = block === layout.blocks.first()
                            HourBlockRow(block, columns, state.merged, topGap = if (first && layout.hiddenPastCount > 0) 4.dp else 12.dp)
                        }
                    }
                }
            }
        }
    }
}

private val SubwayDayType.labelRes: Int
    get() = if (this == SubwayDayType.Weekdays) R.string.subway_timetable_weekdays else R.string.subway_timetable_weekends

/** 평일 · 주말·공휴일 세그먼트: 2등분, 글자만. 불러오는 동안에는 누를 수 없고 흐려진다. */
@Composable
private fun SubwayDaySegmentedRow(selected: SubwayDayType, tone: HyuabotSegmentTone, enabled: Boolean, onSelect: (SubwayDayType) -> Unit) {
    val colors = hyuabotSegmentedButtonColors(tone)
    val large = isLargeFont()
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack(tone),
        space = (-1).dp,
    ) {
        SubwayDayType.entries.forEach { day ->
            SegmentedButton(
                selected = day == selected,
                onClick = { onSelect(day) },
                shape = HyuabotSegmentShape,
                modifier = if (large) Modifier.heightIn(min = HyuabotSegmentHeight) else Modifier.height(HyuabotSegmentHeight),
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = { HyuabotSegmentLabel(stringResource(day.labelRes)) },
            )
        }
    }
}

/** 합쳐 보기 범례: 점 6 + 6 + '4호선' · 12 · 점 6 + 6 + '수인분당선' 13/18 B. 점은 접근성에서 숨기고 노선 이름은 읽는다. */
@Composable
private fun SubwayLegend() {
    Row(
        modifier = Modifier.padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SubwayLine.entries.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(line.dotColor))
                Text(
                    stringResource(line.nameRes),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 접기 버튼: 높이 44 · 좌우 20 · r22 · 15/20 B 노선 글자색 + 아래 꺾쇠. 누르면 지난 열차를 펼치고 사라진다. */
@Composable
private fun SubwayFoldButton(hiddenCount: Int, line: SubwayLine, onExpand: () -> Unit) {
    val ink = line.ink()
    // 버스·셔틀 시간표와 같은 간격: 구분 선택 아래 8, 버튼 아래 첫 시간대까지 4.
    Box(Modifier.fillMaxWidth().padding(top = 8.dp).animateContentSize(), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClick = onExpand)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.subway_timetable_fold, hiddenCount),
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                maxLines = 2,
            )
            Icon(HyuabotIcons.ExpandMore, contentDescription = null, tint = ink, modifier = Modifier.size(14.dp))
        }
    }
}

/** 시 블록: 시 열(폭 44) + 칸 격자. 다음 열차가 있는 시는 그 열차 노선의 글자색, 자정 이후 블록은 00시로 보인다. */
@Composable
private fun HourBlockRow(block: SubwayHourBlock, columns: Int, merged: Boolean, topGap: Dp = 12.dp) {
    val scheme = MaterialTheme.colorScheme
    val afterMidnight = SubwayDisplayLogic.isAfterMidnight(block.hour)
    val displayHour = block.hour % 24
    val description = stringResource(
        if (afterMidnight) R.string.subway_timetable_hour_midnight_a11y else R.string.subway_timetable_hour_a11y,
        displayHour,
    )
    val nextLine = block.cells.firstOrNull { it.isNext }?.line
    val hourColor = nextLine?.ink() ?: scheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SubwayGutter, end = SubwayGutter, top = topGap, bottom = 12.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.widthIn(min = 44.dp).padding(top = 16.dp)) {
            Text(
                stringResource(R.string.subway_timetable_hour, displayHour),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = SUBWAY_TNUM),
                color = hourColor,
                maxLines = 1,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            block.cells.chunked(columns).forEach { rowCells ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowCells.forEach { cell ->
                        TimetableCellBox(cell, merged, Modifier.weight(1f).fillMaxHeight())
                    }
                    repeat(columns - rowCells.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 칸 접근성: '14:09 진접행, 다음 열차 7분 후' · '23:58 인천행, 막차' · 합쳐 보기는 노선 이름을 붙인다. */
@Composable
private fun cellA11y(cell: SubwayTimetableCell, merged: Boolean): String {
    val time = "%02d:%02d".format(cell.hour % 24, cell.minute)
    val linePrefix = if (merged) stringResource(cell.line.nameRes) + " " else ""
    val destination = stringResource(R.string.subway_destination, cell.destination)
    val past = if (cell.isPast) ", " + stringResource(R.string.subway_a11y_past) else ""
    val delay = cell.delay?.let {
        ", " + stringResource(R.string.subway_a11y_timetable_cell_delay, it.minutes, "%02d:%02d".format(it.scheduledHour % 24, it.scheduledMinute))
    }.orEmpty()
    val next = cell.minutesUntil?.let { ", " + stringResource(R.string.subway_a11y_timetable_cell_next, it) }.orEmpty()
    val last = if (cell.isLast) ", " + stringResource(R.string.subway_last) else ""
    val first = if (cell.isFirst) ", " + stringResource(R.string.subway_first) else ""
    return "$time $linePrefix$destination$past$delay$next$last$first"
}

/** 열차 1편 칸: 최소 높이 52 · 패딩 6/10 · r12. 다음 열차는 노선색 채움, 펼친 지난 칸은 투명 + 안쪽선. */
@Composable
private fun TimetableCellBox(cell: SubwayTimetableCell, merged: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val description = cellA11y(cell, merged)
    // 다음 열차 칸은 요일 칩과 같은 바탕 · 글자색 한 쌍이다.
    val nextBackground = cell.line.nextFill()
    val nextInk = cell.line.nextInk()
    val shape = RoundedCornerShape(12.dp)
    val surface = when {
        cell.isNext -> Modifier.background(nextBackground, shape)
        cell.isPast -> Modifier.border(BorderStroke(1.dp, scheme.outlineVariant), shape)
        else -> Modifier.background(scheme.surfaceContainerLow, shape)
    }
    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .then(surface)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.Center,
    ) {
        val minuteStyle = MaterialTheme.typography.titleMedium.copy(
            fontFeatureSettings = SUBWAY_TNUM,
            fontWeight = if (cell.isPast) FontWeight.Normal else FontWeight.Bold,
        )
        val minuteColor = when {
            cell.isNext -> nextInk
            cell.isPast -> scheme.onSurfaceVariant
            else -> scheme.onSurface
        }
        val delay = cell.delay
        if (delay == null) {
            Text("%02d".format(cell.minute), style = minuteStyle, color = minuteColor, maxLines = 1)
        } else {
            // 늦은 열차: 예정 시각 취소선(같은 시간대면 분만, 시간대가 바뀌면 시:분) + 예상 분. 칸은 이미 예상 시간대에 있다.
            val struck = if (delay.scheduledHour != cell.hour) {
                "%02d:%02d".format(delay.scheduledHour % 24, delay.scheduledMinute)
            } else {
                "%02d".format(delay.scheduledMinute)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    struck,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = SUBWAY_TNUM,
                        textDecoration = TextDecoration.LineThrough,
                    ),
                    color = if (cell.isNext) nextInk.copy(alpha = 0.75f) else scheme.onSurfaceVariant,
                    maxLines = 1,
                    // 좁은 칸에서는 취소선 글자가 먼저 줄어 예상 분이 잘리지 않게 한다.
                    overflow = TextOverflow.Clip,
                    modifier = Modifier.weight(1f, fill = false).alignByBaseline(),
                )
                Text(
                    "%02d".format(cell.minute),
                    style = minuteStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (cell.isNext) nextInk else SubwayDelayColors.badgeInk(),
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (merged) {
                Box(
                    Modifier
                        .size(6.dp)
                        .then(if (cell.isNext) Modifier.border(1.5.dp, SubwayColors.White, CircleShape) else Modifier)
                        .clip(CircleShape)
                        .background(cell.line.dotColor),
                )
            }
            // 칸이 좁아 '행'을 붙이면 뒤가 잘린다. 목적지 이름만 보인다(접근성 설명에는 '행'이 남는다).
            Text(
                cell.destination,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (cell.isNext) FontWeight.Bold else FontWeight.Normal,
                ),
                color = if (cell.isNext) nextInk else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 스켈레톤: 시 블록 5개 · 블록 사이 16 · 위 16 · 좌우 20 · 시 44×20 + 칸 52 r12 ×4. */
@Composable
private fun SubwayTimetableSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    val color = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier.padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp).skeletonPulse(pulse),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(5) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 16.dp).size(width = 44.dp, height = 20.dp).clip(RoundedCornerShape(6.dp)).background(color))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(12.dp)).background(color)) }
                }
            }
        }
    }
}
