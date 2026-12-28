package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.clock
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse

// 실시간 화면 히어로(DevShuttle2 · 3)와 그 스켈레톤.

/**
 * 히어로: 아직 다니는 방면(최대 3, 출발 순서는 '다음 셔틀' 1칸)의 다음 편. 큰 값은 설정에 따라 남은 시간 또는 출발 시각 하나다.
 * 큰 글꼴은 칸을 세로로 쌓는다. 접근성은 요약 한 줄만 읽는다.
 */
@Composable
internal fun ShuttleHero(cells: List<ShuttleHeroCell>, showDeparture: Boolean, modifier: Modifier = Modifier, topGap: Dp = 4.dp) {
    if (cells.isEmpty()) return
    val colors = heroColors()
    val large = isLargeFont()
    val description = stringResource(R.string.shuttle_c_hero_a11y, cells.map { cell -> heroCellDescription(cell) }.joinToString(". "))
    Column(
        modifier = modifier
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = topGap)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalHyuabotColors.current.brandDeep)
            .padding(20.dp)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        if (large) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
                    ShuttleHeroCellView(cell, cells.size, showDeparture, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(Modifier.height(IntrinsicSize.Min).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                cells.forEachIndexed { index, cell ->
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(colors.divider))
                    ShuttleHeroCellView(cell, cells.size, showDeparture, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun heroCellDescription(cell: ShuttleHeroCell): String {
    val row = cell.row
    val direction = cell.direction?.displayName().orEmpty()
    val remaining = if (row.minutes == 0) {
        stringResource(R.string.shuttle_c_soon)
    } else {
        stringResource(R.string.shuttle_c_after_minutes, row.minutes)
    }
    return stringResource(R.string.shuttle_c_item_a11y, direction, heroRouteText(row), row.trip.time.clock(), remaining).trim()
}

/** 노선 이름. 임시 편이면 "직행 · 임시". */
@Composable
private fun heroRouteText(row: ShuttleRow): String {
    val route = row.chip.label.text()
    return if (row.trip.temporary) "$route · ${stringResource(R.string.shuttle_c_flag_temporary)}" else route
}

@Composable
private fun ShuttleHeroCellView(cell: ShuttleHeroCell, count: Int, showDeparture: Boolean, modifier: Modifier = Modifier) {
    val colors = heroColors()
    val typography = MaterialTheme.typography
    val large = isLargeFont()
    // 정류장이 바뀌어 칸 수가 달라져도 크기가 같도록 숫자 · 시각은 가장 작은 쪽(3칸 기준)으로 고정한다.
    val row = cell.row
    val label = when {
        cell.direction == null -> stringResource(R.string.shuttle_c_hero_next)
        count == 1 -> stringResource(R.string.shuttle_c_direction_header, cell.direction.displayName())
        else -> cell.direction.displayName()
    }
    // 남은 시간(큰 값)이 칸 높이의 한가운데에 오고, 목적지는 맨 위, 노선 칩은 값 바로 밑에 붙는다.
    Layout(
        modifier = modifier,
        content = {
            Text(
                label,
                style = typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = colors.sub,
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            val bigSize = 32.sp
            val bigStyle = tnum(typography.headlineMedium).copy(fontSize = bigSize, lineHeight = 40.sp, letterSpacing = (-0.5).sp)
            Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    showDeparture -> Text(row.trip.time.clock(), style = bigStyle, color = colors.ink, maxLines = 1)
                    // 출발 행과 같이 1분 이상 남았으면 숫자로, 1분도 안 남았을 때만 '곧 출발'.
                    row.minutes == 0 -> ShuttleFitText(stringResource(R.string.shuttle_c_soon), bigStyle, colors.ink)
                    else -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(row.minutes.toString(), style = bigStyle, color = colors.ink, maxLines = 1, modifier = Modifier.alignByBaseline())
                        Text(
                            stringResource(R.string.shuttle_c_minutes_unit),
                            style = typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),
                            color = colors.ink,
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                    }
                }
            }
            Box { ShuttleFlag(heroRouteText(row), fill = Color.White.copy(alpha = 0.2f), ink = Color.White) }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val labelBox = measurables[0].measure(loose)
        val valueBox = measurables[1].measure(loose)
        val chipBox = measurables[2].measure(loose)
        val labelGap = 6.dp.roundToPx()
        val chipGap = 8.dp.roundToPx()
        val chipLift = 4.dp.roundToPx()
        val half = maxOf(
            labelBox.height + labelGap + valueBox.height / 2,
            valueBox.height / 2 + chipBox.height + chipGap - chipLift,
            constraints.minHeight / 2,
        )
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(labelBox.width, valueBox.width, chipBox.width)
        layout(width, half * 2) {
            labelBox.placeRelative(0, 0)
            valueBox.placeRelative(0, half - valueBox.height / 2)
            chipBox.placeRelative(0, half + valueBox.height / 2 + chipGap - chipLift)
        }
    }
}

/** 히어로 스켈레톤: separator r20 · 높이 196. */
@Composable
internal fun ShuttleHeroSkeleton() {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600)
    Box(
        modifier = Modifier
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = 16.dp)
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
            .skeletonPulse(pulse),
    )
}

/** 줄바꿈 없이 다 들어갈 때까지 글자 크기를 줄이는 글자('곧 출발'이 좁은 칸에서 잘리지 않게). */
@Composable
internal fun ShuttleFitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    minSize: Float = 12f,
    maxLines: Int = 1,
) {
    var size by remember(text, style) { mutableStateOf(style.fontSize) }
    Text(
        text,
        style = style.copy(fontSize = size),
        color = color,
        maxLines = maxLines,
        softWrap = false,
        modifier = modifier,
        onTextLayout = { if (it.didOverflowWidth && size.value > minSize) size = (size.value - 1f).sp },
    )
}
