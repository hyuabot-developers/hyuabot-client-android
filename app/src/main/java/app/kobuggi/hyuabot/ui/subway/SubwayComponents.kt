package app.kobuggi.hyuabot.ui.subway

import app.kobuggi.hyuabot.ui.shuttle.ShuttleCardLink
import app.kobuggi.hyuabot.ui.common.compose.CardEmptyLine
import app.kobuggi.hyuabot.ui.common.compose.HeroWordText
import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// ───────────────────────── 글자 · 접근성 문장 ─────────────────────────

@Composable
private fun positionText(position: SubwayPosition): String = stringResource(
    when (position.kind) {
        SubwayPositionKind.Entering -> R.string.subway_position_entering
        SubwayPositionKind.Arrived -> R.string.subway_position_arrived
        SubwayPositionKind.Departed -> R.string.subway_position_departed
    },
    position.location,
)

/** 행 · 히어로 칸 부제: 실시간이면 위치(없으면 없음), 시간표 기준이면 '시간표 기준'. */
@Composable
private fun subtitleText(row: SubwayArrivalRow): String? = when {
    !row.isRealtime -> stringResource(R.string.subway_scheduled)
    row.position != null -> positionText(row.position)
    else -> null
}

/** '3101행 곧 도착, 중앙 출발, 막차' 같은 한 문장(보드 aria-label). */
@Composable
private fun rowA11y(row: SubwayArrivalRow): String {
    val destination = stringResource(R.string.subway_destination, row.destination)
    val minutes = if (row.isSoon) stringResource(R.string.subway_soon_arrival) else stringResource(R.string.subway_minutes_value, row.minutes)
    val subtitle = subtitleText(row)?.let { ", $it" }.orEmpty()
    val last = if (row.isLast) ", " + stringResource(R.string.subway_last) else ""
    val delay = row.delayMinutes?.let { ", " + stringResource(R.string.subway_delay_a11y, it) }.orEmpty()
    // 합쳐진 목록은 노선 점이 없으므로 노선 이름을 문장 앞에 붙인다.
    val linePrefix = row.line?.let { stringResource(it.nameRes) + " " }.orEmpty()
    return "$linePrefix$destination $minutes$subtitle$last$delay"
}

// ───────────────────────── 배지 ─────────────────────────

/** 노선 배지: 높이 22 · 완전 둥금 · 최소 폭 22, 한 글자는 좌우 0, 두 글자는 좌우 6. */
@Composable
private fun SubwayBadge(text: String, background: Color, ink: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 22.dp)
            .widthIn(min = 22.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .padding(horizontal = if (text.length > 1) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun SubwayLineBadge(line: SubwayLine, modifier: Modifier = Modifier) =
    SubwayBadge(stringResource(line.badgeRes), line.badgeBackground, line.badgeInk, modifier)

/** 카드 행 막차 배지: 최소 22 · 좌우 8 · r11 · 12/22 B · 화면 바탕 + destructive 글자. */
@Composable
private fun SubwayCardLastBadge() {
    Box(
        modifier = Modifier
            .heightIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.subway_last),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.error,
            maxLines = 1,
        )
    }
}

/** 카드 행 지연 배지: 높이 22 · 좌우 8 · r11 · 12/22 B · 주황 바탕. 막차 배지 뒤에 놓인다. */
@Composable
private fun SubwayDelayBadge(minutes: Int) {
    Box(
        modifier = Modifier
            .heightIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(SubwayDelayColors.badgeBackground())
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.subway_delay_badge, minutes),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = SubwayDelayColors.badgeInk(),
            maxLines = 1,
        )
    }
}

/** 히어로 안 지연 배지: 높이 20 · 좌우 7 · r10 · 흰 바탕 + 짙은 주황 글자(다크도 같음). */
@Composable
private fun SubwayHeroDelayBadge(minutes: Int) {
    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SubwayColors.White)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.subway_delay_badge, minutes),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
            color = SubwayDelayColors.HeroInk,
            maxLines = 1,
        )
    }
}

/** 히어로 안 막차 배지: 높이 20 · 좌우 7 · r10 · 12/20 B · 흰 바탕 + #D70015 (다크도 같음). */
@Composable
private fun SubwayHeroLastBadge() {
    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(SubwayColors.White)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.subway_last),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 20.sp),
            color = SubwayColors.HeroLastInk,
            maxLines = 1,
        )
    }
}

// ───────────────────────── 히어로 ─────────────────────────

/** 노선 탭 위 히어로: 한대앞 한 줄 + 방면별 첫 열차 두 칸(왼쪽 상행 · 오른쪽 하행). 큰 글꼴에서는 칸을 세로로 쌓는다. */
@Composable
internal fun SubwayHero(line: SubwayLine, up: List<SubwayArrivalRow>, down: List<SubwayArrivalRow>) {
    val palette = line.heroPalette
    val upTitle = stringResource(subwayDirectionRes(line, SubwayHeading.Up))
    val downTitle = stringResource(subwayDirectionRes(line, SubwayHeading.Down))
    val endedText = stringResource(R.string.subway_service_ended)
    val station = stringResource(R.string.subway_station_name)
    val upSentence = up.firstOrNull()?.let { rowA11y(it) } ?: endedText
    val downSentence = down.firstOrNull()?.let { rowA11y(it) } ?: endedText
    val description = stringResource(R.string.subway_a11y_hero, "$upTitle $upSentence. $downTitle $downSentence")
    Column(
        modifier = Modifier
            .padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.background)
            .padding(20.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubwayBadge(stringResource(line.badgeRes), palette.badgeBackground, palette.badgeInk)
            Text(
                station,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = palette.sub,
                maxLines = 1,
            )
        }
        if (isLargeFont()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HeroHalf(upTitle, up.firstOrNull(), palette, Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.divider))
                HeroHalf(downTitle, down.firstOrNull(), palette, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth()) {
                HeroHalf(upTitle, up.firstOrNull(), palette, Modifier.weight(1f).padding(end = 16.dp))
                Box(Modifier.width(1.dp).fillMaxHeight().background(palette.divider))
                HeroHalf(downTitle, down.firstOrNull(), palette, Modifier.weight(1f).padding(start = 16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroHalf(title: String, row: SubwayArrivalRow?, palette: SubwayHeroPalette, modifier: Modifier = Modifier) {
    val typography = MaterialTheme.typography
    // 운행이 끝난 쪽은 제목과 '운행 종료'를 가운데로 모은다.
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = if (row == null) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(
            title,
            style = typography.bodySmall.copy(fontWeight = FontWeight.Bold),
            color = palette.sub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (row == null) {
            HeroWordText(stringResource(R.string.subway_service_ended), palette.text)
            return@Column
        }
        val bigColor = if (row.isRealtime) palette.big else palette.faint
        if (row.isSoon) {
            HeroWordText(stringResource(R.string.subway_soon_arrival), bigColor)
        } else {
            Row(Modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.minutes.toString(),
                    style = typography.headlineMedium.copy(
                        fontSize = 40.sp,
                        lineHeight = 48.sp,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = SUBWAY_TNUM,
                    ),
                    color = bigColor,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    stringResource(R.string.subway_minutes_unit),
                    style = typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = bigColor,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        // 행선지 뒤에 [막차][지연]. 한 줄에 안 들어가면(좁은 칸 · 큰 글꼴) 배지가 행선지 아래로 내려간다.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.subway_destination, row.destination),
                style = typography.titleSmall,
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.isLast) SubwayHeroLastBadge()
            row.delayMinutes?.let { SubwayHeroDelayBadge(it) }
        }
        subtitleText(row)?.let {
            Text(it, style = typography.bodySmall, color = palette.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ───────────────────────── 방면 카드 ─────────────────────────

/** 방면 카드 바깥: r16 · 카드색 · clip. 머리와 행은 [content]에서 이어 그린다. */
@Composable
internal fun SubwayCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(SubwayCardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) { content() }
}

/** 카드 머리: 배지 · 방면(제목). 높이 48, 좌우 16, 간격 10. 시간표 링크는 셔틀 · 버스처럼 카드 아래 [SubwayTimetableFooter]가 맡는다. */
@Composable
internal fun SubwayDirectionHeader(line: SubwayLine, heading: SubwayHeading) {
    val direction = stringResource(subwayDirectionRes(line, heading))
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SubwayLineBadge(line)
        Text(
            direction,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 카드 아래 '전체 시간표' 링크(셔틀 · 버스 카드와 같은 자리 · 모양). */
@Composable
internal fun SubwayTimetableFooter(line: SubwayLine, heading: SubwayHeading, onTimetable: () -> Unit) {
    val direction = stringResource(subwayDirectionRes(line, heading))
    ShuttleCardLink(
        text = stringResource(R.string.bus_card_timetable),
        description = stringResource(R.string.subway_timetable_link_a11y, stringResource(line.nameRes), direction),
        onClick = onTimetable,
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

/** 열차 행: 최소 60 · 좌우 16 · 행선지(+막차) 왼쪽, 분 · 부제 오른쪽. 위에 x16부터 구분선. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubwayTrainRow(row: SubwayArrivalRow) {
    val scheme = MaterialTheme.colorScheme
    val description = rowA11y(row)
    val subtitle = subtitleText(row)
    RowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.subway_destination, row.destination),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (row.isLast) SubwayCardLastBadge()
            row.delayMinutes?.let { SubwayDelayBadge(it) }
        }
        Column(
            modifier = Modifier.padding(vertical = 10.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val style = MaterialTheme.typography.bodyLarge
            if (row.isSoon) {
                Text(
                    stringResource(R.string.subway_soon_arrival),
                    // 버스 · 셔틀 행의 값과 같은 20/24 B.
                    style = style.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
                    color = LocalHyuabotColors.current.accentText,
                    maxLines = 1,
                )
            } else {
                Text(
                    stringResource(R.string.subway_minutes_value, row.minutes),
                    style = style.copy(
                        fontSize = 20.sp,
                        lineHeight = 24.sp,
                        fontWeight = if (row.isRealtime) FontWeight.Bold else FontWeight.Normal,
                        fontFeatureSettings = SUBWAY_TNUM,
                    ),
                    color = if (row.isRealtime) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** 빈 행: 위 구분선 + [CardEmptyLine](버스 빈 행과 같음). */
@Composable
internal fun SubwayEmptyRow(text: String) {
    RowDivider()
    CardEmptyLine(text)
}

// ───────────────────────── 빠른 환승 ─────────────────────────

/**
 * 환승 경로 아이콘 34×12: [from] 점 → [from] 선 → 환승 고리 → [to] 선 → [to] 점.
 * 아래 경로 줄의 레일(점 · 선 · 고리)과 같은 모양이라 머리가 줄들의 범례처럼 읽힌다. 장식이라 설명은 붙이지 않는다.
 */
@Composable
private fun SubwayTransferIcon(from: Color, to: Color, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fill = scheme.surfaceContainerLow
    val border = scheme.onSurfaceVariant
    Canvas(modifier.size(width = 34.dp, height = 12.dp)) {
        val u = 1.dp.toPx()
        val cy = 6f * u
        drawLine(from, Offset(4f * u, cy), Offset(14f * u, cy), 2f * u)
        drawLine(to, Offset(20f * u, cy), Offset(30f * u, cy), 2f * u)
        drawCircle(from, 3.5f * u, Offset(4f * u, cy))
        drawCircle(to, 3.5f * u, Offset(30f * u, cy))
        drawTransferNode(fill, border, 17f * u, cy)
    }
}

/** 빠른 환승 카드 머리: 경로 아이콘 · 제목. 높이 48, 좌우 16, 간격 10. */
@Composable
internal fun SubwayTransferHeader(title: String, from: Color, to: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SubwayTransferIcon(from, to)
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private enum class RailNode { Dot, Transfer }

/** 레일 열(12 폭): 가운데 2dp 선을 위 · 아래 반쪽 따로 칠한다. 줄이 이어지면 경로 안에서 선이 끊기지 않는다. */
@Composable
private fun RailColumn(top: Color?, bottom: Color?, node: RailNode, dot: Color) {
    val scheme = MaterialTheme.colorScheme
    val nodeFill = scheme.surfaceContainerLow
    val nodeBorder = scheme.onSurfaceVariant
    Canvas(Modifier.width(12.dp).fillMaxHeight()) {
        val cx = size.width / 2
        val cy = size.height / 2
        val stroke = 2.dp.toPx()
        if (top != null) drawLine(top, Offset(cx, 0f), Offset(cx, cy), stroke)
        if (bottom != null) drawLine(bottom, Offset(cx, cy), Offset(cx, size.height), stroke)
        when (node) {
            RailNode.Dot -> drawCircle(dot, 5.dp.toPx(), Offset(cx, cy))
            RailNode.Transfer -> drawTransferNode(nodeFill, nodeBorder, cx, cy)
        }
    }
}

private fun DrawScope.drawTransferNode(fill: Color, border: Color, cx: Float, cy: Float) {
    drawCircle(fill, 6.dp.toPx(), Offset(cx, cy))
    drawCircle(border, 5.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
}

/** 경로 한 줄(최소 36): 레일 열 + 내용. */
@Composable
private fun RouteLine(
    top: Color?,
    bottom: Color?,
    node: RailNode,
    dot: Color,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RailColumn(top, bottom, node, dot)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { content() }
    }
}

@Composable
private fun LegText(
    destination: String,
    trailing: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 노선은 왼쪽 점 색으로 구분한다. 노선 이름은 접근성 설명에만 둔다.
        Text(
            stringResource(R.string.subway_destination, destination),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

private val ClockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 경로 한 개의 접근성 문장: '4호선 오이도행 5분 후, 오이도 환승 4분 대기, 수인분당선 인천행 14:21 출발'.
 * 첫 열차는 위치가 있으면 '현재 …', 없으면 줄에 보이는 [firstTrailing]을 읽는다.
 */
@Composable
private fun transferRouteA11y(route: SubwayTransferRoute, firstTrailing: String, secondClock: String?): String {
    val first = route.first
    val second = route.second
    val firstLineName = stringResource(first.line.nameRes)
    val firstDestination = stringResource(R.string.subway_destination, first.terminalName)
    val firstA11y = first.position?.let { stringResource(R.string.subway_a11y_current, positionText(it)) } ?: firstTrailing
    val transferA11y = if (second != null) {
        val secondDestination = stringResource(R.string.subway_destination, second.terminalName)
        ", " + stringResource(R.string.subway_a11y_transfer, stringResource(R.string.subway_oido), route.waitMinutes ?: 0) +
            ", ${stringResource(second.line.nameRes)} $secondDestination $secondClock"
    } else {
        ", " + stringResource(R.string.subway_a11y_direct)
    }
    return "$firstLineName $firstDestination $firstA11y$transferA11y"
}

/** 빠른 환승 경로 한 개: 위 구분선 · 첫 열차 줄 → (환승이면) 환승 줄 → 둘째 열차 줄. */
@Composable
internal fun SubwayTransferRouteRow(route: SubwayTransferRoute, loadedAt: LocalDateTime) {
    val scheme = MaterialTheme.colorScheme
    val first = route.first
    val second = route.second
    val firstColor = first.line.railColor
    // 셔틀과 같이 1분 이상 남았으면 숫자로, 1분도 안 남았을 때만 '곧 출발'.
    val soon = first.position == null && first.minutes <= 0
    val firstTrailing = first.position?.let { positionText(it) }
        ?: if (soon) stringResource(R.string.subway_soon_departure) else stringResource(R.string.subway_minutes_after, first.minutes)
    val secondClock = second?.let { stringResource(R.string.subway_departure_clock, loadedAt.plusMinutes(it.minutes.toLong()).format(ClockFormat)) }
    val description = transferRouteA11y(route, firstTrailing, secondClock)
    RowDivider()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        RouteLine(top = null, bottom = if (second != null) firstColor else null, node = RailNode.Dot, dot = firstColor) {
            LegText(first.terminalName) {
                Text(
                    firstTrailing,
                    style = if (first.position != null) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = SUBWAY_TNUM)
                    },
                    color = when {
                        first.position != null -> scheme.onSurfaceVariant
                        soon -> LocalHyuabotColors.current.accentText
                        else -> scheme.onSurface
                    },
                    maxLines = 1,
                )
            }
        }
        if (second != null) {
            val secondColor = second.line.railColor
            RouteLine(top = firstColor, bottom = secondColor, node = RailNode.Transfer, dot = secondColor) {
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.subway_wait_minutes, route.waitMinutes ?: 0),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = SUBWAY_TNUM),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            RouteLine(top = secondColor, bottom = null, node = RailNode.Dot, dot = secondColor) {
                LegText(second.terminalName) {
                    Text(
                        secondClock.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = SUBWAY_TNUM),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ───────────────────────── 로딩 · 오류 ─────────────────────────

/** 스켈레톤 행: 높이 60 · 좌우 16 · 왼쪽 44×20 · 오른쪽 막대 두 줄. 1.6초 펄스, 행마다 0.08초 지연. */
@Composable
internal fun SubwaySkeletonRow(index: Int) {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600, startOffsetMillis = index * 80)
    val bar = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.outlineVariant)
    RowDivider()
    Row(
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp).skeletonPulse(pulse),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(bar.size(width = 44.dp, height = 20.dp))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(bar.fillMaxWidth(listOf(0.46f, 0.38f, 0.52f, 0.42f)[index % 4]).height(14.dp))
            Box(bar.fillMaxWidth(listOf(0.28f, 0.34f, 0.24f, 0.30f)[index % 4]).height(10.dp))
        }
    }
}

/** 히어로 스켈레톤: 높이 194 · r20 · separator 색. */
@Composable
internal fun SubwayHeroSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    Box(
        modifier = Modifier
            .padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp)
            .fillMaxWidth()
            .height(194.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
            .skeletonPulse(pulse),
    )
}

/** 데이터를 한 번도 받지 못했을 때: 세그먼트 아래 72에 오류 블록. TalkBack이 바로 알린다. */
@Composable
internal fun SubwayErrorBlock(title: String, onRetry: () -> Unit) {
    MessageBlock(
        illustration = R.drawable.mascot_error,
        title = title,
        body = stringResource(R.string.subway_error_body),
        actionLabel = stringResource(R.string.subway_retry),
        onAction = onRetry,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}
