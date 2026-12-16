package app.kobuggi.hyuabot.ui.bus.alternative

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.BusCardRadius
import app.kobuggi.hyuabot.ui.bus.BusGutter
import app.kobuggi.hyuabot.ui.bus.busBadgeBackground
import app.kobuggi.hyuabot.ui.common.compose.Godo
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** 카드가 그릴 값. [base]: 경로의 분이 세어지는 시각(받은 시각). */
@Immutable
data class BusAlternativeCardModel(val options: List<BusAlternativeOption>, val base: LocalDateTime)

/** 표지판 치수(iOS BusAlternativeSignView.Metric). */
private object Sign {
    val bar = 8.dp
    val tip = 6.dp
    val gap = 2.dp

    /** 출발 막대 너비. 높이는 경로마다 bar 높이 칸을 gap 간격으로 쌓는다. */
    val originWidth = 6.dp
    /** 목적지 칸의 최대 너비와 화살표 끝과의 간격. 실제 너비는 글자에 맞춰 줄여 좌우 여백을 맞춘다. */
    val destinationWidth = 56.dp
    val destinationGap = 6.dp
    val badgeHeight = 20.dp
    val barTop = 26.dp
    val labelLine = 15.dp
    val laneHeight = barTop + bar + 5.dp + labelLine * 2 + 1.dp
    val laneSpacing = 14.dp

    /** 출발 막대와 경로 사이 S자 곡선의 가로 길이. */
    val sweep = 58.dp
}

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

private fun clock(base: LocalDateTime, minutes: Int): String = base.plusMinutes(minutes.toLong()).format(clockFormat)

private val line2Color = Color(0xFF00A84D)
private val line4Color = Color(0xFF00A4E3)
private val suinColor = Color(0xFFFABE00)
private val shuttleColor = Color(0xFFD1001C)

@Composable
private fun BusAlternativeMode.fill(): Color = when (this) {
    BusAlternativeMode.Shuttle -> shuttleColor
    is BusAlternativeMode.Bus -> busBadgeBackground(name)
    BusAlternativeMode.Line4 -> line4Color
    BusAlternativeMode.SuinBundang -> suinColor
    BusAlternativeMode.Line2 -> line2Color
    BusAlternativeMode.Walk -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** 배지 글자색. 수인분당 노랑에는 어두운 글자. */
private fun BusAlternativeMode.ink(): Color = if (this == BusAlternativeMode.SuinBundang) Color(0xFF1A1A1A) else Color.White

@Composable
private fun BusAlternativeMode.title(): String = when (this) {
    BusAlternativeMode.Shuttle -> stringResource(R.string.bus_alternative_mode_shuttle)
    is BusAlternativeMode.Bus -> name
    BusAlternativeMode.Line4 -> stringResource(R.string.bus_alternative_mode_line4)
    BusAlternativeMode.SuinBundang -> stringResource(R.string.bus_alternative_mode_suin)
    BusAlternativeMode.Line2 -> stringResource(R.string.bus_alternative_mode_line2)
    BusAlternativeMode.Walk -> stringResource(R.string.bus_alternative_mode_walk)
}

@Composable
private fun BusAlternativePlace.title(): String = when (this) {
    BusAlternativePlace.Shuttlecock -> stringResource(R.string.bus_alternative_place_shuttlecock)
    BusAlternativePlace.Dormitory -> stringResource(R.string.bus_alternative_place_dormitory)
    BusAlternativePlace.Kitech -> stringResource(R.string.bus_alternative_place_kitech)
    BusAlternativePlace.Convention -> stringResource(R.string.bus_alternative_place_convention)
    BusAlternativePlace.Handae -> stringResource(R.string.bus_alternative_place_handae)
    BusAlternativePlace.Sangnoksu -> stringResource(R.string.bus_alternative_place_sangnoksu)
    BusAlternativePlace.Sadang -> stringResource(R.string.bus_alternative_place_sadang)
    BusAlternativePlace.HanyangEntrance -> stringResource(R.string.bus_alternative_place_hanyang_entrance)
    BusAlternativePlace.SuwonStation -> stringResource(R.string.bus_alternative_place_suwon)
    is BusAlternativePlace.Seoul -> stringResource(stop.titleRes)
}

/**
 * 고속도로 노선 안내 표지판 모양의 대체 경로 카드. 출발 막대 하나에서 경로마다 S자로 갈라져 나가고,
 * 모든 경로는 같은 길이를 구간 수로 나눠 색 화살표 막대로 그린다(위에 수단 배지, 아래에 타는 곳과 시각).
 * 끝에는 목적지와 도착 시각을 선과 세로 가운데를 맞춰 둔다.
 */
@Composable
fun BusAlternativeCard(model: BusAlternativeCardModel, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.bus_alternative_a11y_card)
    Box(
        modifier = modifier
            .padding(start = BusGutter, end = BusGutter, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(BusCardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .semantics { contentDescription = description }
            .padding(16.dp),
    ) {
        BusAlternativeSign(model.options, model.base)
    }
}

@Composable
private fun BusAlternativeSign(options: List<BusAlternativeOption>, base: LocalDateTime) {
    if (options.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val count = options.size
    val height = Sign.laneHeight * count + Sign.laneSpacing * (count - 1)
    // 표지판은 치수가 고정이라 글자도 기본 크기를 유지한다(글자 크기 설정과 무관). 화면 읽기는 경로마다 전체를 읽는다.
    val fontScale = LocalDensity.current.fontScale
    val fills = options.map { option -> option.legs.map { it.mode.fill() } }
    val originColor = scheme.onSurface
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val destinationTexts = options.flatMap { listOf(it.destination.title(), clock(base, it.arrive)) }
    val destinationTextWidth = remember(destinationTexts, fontScale, density) {
        val style = TextStyle(fontFamily = Godo, fontWeight = FontWeight.Bold, fontSize = fixedSp(12f, fontScale))
        with(density) {
            destinationTexts.maxOf { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }.toDp()
        }.coerceAtMost(Sign.destinationWidth) + 1.dp
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
        val width = maxWidth
        val laneStart = Sign.originWidth + Sign.sweep
        val laneEnd = width - destinationTextWidth - Sign.destinationGap
        val span = laneEnd - laneStart
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .drawBehind { drawSign(options, fills, originColor, laneStart.toPx(), laneEnd.toPx()) },
        )
        options.forEachIndexed { index, option ->
            val top = laneTop(index)
            val mid = top + Sign.barTop + Sign.bar / 2
            val labelTop = top + Sign.barTop + Sign.bar + 5.dp
            val legWidth = span / option.legs.size
            val arrival = clock(base, option.arrive)
            val laneDescription = laneDescription(option, arrival)
            Box(
                Modifier
                    .offset(y = top)
                    .fillMaxWidth()
                    .height(Sign.laneHeight)
                    .clearAndSetSemantics { contentDescription = laneDescription },
            )
            option.legs.forEachIndexed { legIndex, leg ->
                val x0 = laneStart + legWidth * legIndex
                val textX = if (legIndex == 0) x0 else x0 + Sign.tip
                val textWidth = (x0 + legWidth - textX - 4.dp).coerceAtLeast(0.dp)
                ModeBadge(leg.mode, Modifier.offset(x = textX, y = top).widthIn(max = textWidth))
                SignText(leg.from.title(), bold = true, scheme.onSurface, fontScale, Modifier.offset(textX, labelTop).width(textWidth))
                SignText(
                    clock(base, leg.depart), bold = false,
                    color = if (leg.isRealtime) scheme.primary else scheme.onSurfaceVariant,
                    fontScale = fontScale,
                    modifier = Modifier.offset(textX, labelTop + Sign.labelLine + 1.dp).width(textWidth),
                )
            }
            // 목적지 위, 도착 시각 아래. 두 줄을 묶어 선과 세로 가운데를 맞춘다.
            val destX = laneEnd + Sign.destinationGap
            val destWidth = width - destX
            val blockTop = mid - (Sign.labelLine * 2 + 1.dp) / 2
            SignText(option.destination.title(), bold = true, scheme.onSurface, fontScale, Modifier.offset(destX, blockTop).width(destWidth))
            SignText(
                arrival, bold = true, scheme.onSurface, fontScale,
                Modifier.offset(destX, blockTop + Sign.labelLine + 1.dp).width(destWidth),
            )
        }
    }
}

private fun laneTop(index: Int): Dp = (Sign.laneHeight + Sign.laneSpacing) * index

@Composable
private fun laneDescription(option: BusAlternativeOption, arrival: String): String {
    val via = option.legs.map { it.mode.title() }.joinToString(", ")
    val depart = if (option.depart <= 1) {
        stringResource(R.string.bus_alternative_depart_now)
    } else {
        stringResource(R.string.bus_alternative_depart_in, option.depart)
    }
    return listOf(option.destination.title(), stringResource(R.string.bus_alternative_a11y_option, via, arrival), depart)
        .joinToString(", ")
}

private fun fixedSp(size: Float, fontScale: Float): TextUnit = (size / fontScale).sp

@Composable
private fun SignText(text: String, bold: Boolean, color: Color, fontScale: Float, modifier: Modifier = Modifier) {
    val size = 12f
    BasicText(
        text = text,
        modifier = modifier.height(Sign.labelLine).clearAndSetSemantics {},
        style = TextStyle(
            fontFamily = Godo,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontSize = fixedSp(size, fontScale),
            lineHeight = fixedSp(Sign.labelLine.value, fontScale),
            color = color,
            fontFeatureSettings = if (bold) null else "tnum",
        ),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(
            minFontSize = fixedSp(size * 0.7f, fontScale),
            maxFontSize = fixedSp(size, fontScale),
            stepSize = fixedSp(0.5f, fontScale),
        ),
    )
}

@Composable
private fun ModeBadge(mode: BusAlternativeMode, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    val size = 11f
    Box(
        modifier = modifier
            .clearAndSetSemantics {}
            .height(Sign.badgeHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(mode.fill())
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = mode.title(),
            style = TextStyle(
                fontFamily = Godo,
                fontWeight = FontWeight.Bold,
                fontSize = fixedSp(size, fontScale),
                color = mode.ink(),
                textAlign = TextAlign.Center,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(
                minFontSize = fixedSp(size * 0.6f, fontScale),
                maxFontSize = fixedSp(size, fontScale),
                stepSize = fixedSp(0.5f, fontScale),
            ),
        )
    }
}

// ───────────────────────── 그리기 ─────────────────────────

private fun DrawScope.drawSign(
    options: List<BusAlternativeOption>,
    fills: List<List<Color>>,
    originColor: Color,
    laneStart: Float,
    laneEnd: Float,
) {
    val bar = Sign.bar.toPx()
    val gap = Sign.gap.toPx()
    val tip = Sign.tip.toPx()
    val originWidth = Sign.originWidth.toPx()
    fun barMid(index: Int) = laneTop(index).toPx() + Sign.barTop.toPx() + bar / 2
    val count = options.size
    val center = (barMid(0) + barMid(count - 1)) / 2

    // 출발 막대의 칸마다 경로 첫 구간 색이 S자로 갈라져 나간다. 모든 곡선이 같은 x 조절점을 쓰고 양 끝 순서가 같아 겹치지 않는다.
    options.forEachIndexed { index, option ->
        val mode = option.legs.firstOrNull()?.mode ?: return@forEachIndexed
        val startY = center + (index - (count - 1) / 2f) * (bar + gap)
        val start = Offset(originWidth - 1, startY)
        val end = Offset(laneStart + 1, barMid(index))
        val half = (end.x - start.x) / 2
        val path = Path().apply {
            moveTo(start.x, start.y)
            cubicTo(start.x + half, start.y, end.x - half, end.y, end.x, end.y)
        }
        drawPath(
            path,
            fills[index][0],
            style = Stroke(
                width = bar,
                cap = StrokeCap.Butt,
                pathEffect = if (mode == BusAlternativeMode.Walk) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null,
            ),
        )
    }
    val originHeight = count * bar + (count - 1) * gap + 4.dp.toPx()
    drawRoundRect(
        originColor,
        topLeft = Offset(0f, center - originHeight / 2),
        size = Size(originWidth, originHeight),
        cornerRadius = CornerRadius(originWidth / 2),
    )

    options.forEachIndexed { index, option ->
        val mid = barMid(index)
        val legWidth = (laneEnd - laneStart) / option.legs.size
        option.legs.forEachIndexed { legIndex, leg ->
            val x0 = laneStart + legIndex * legWidth
            drawLeg(
                x0 = if (legIndex == 0) x0 else x0 + gap,
                x1 = x0 + legWidth,
                mid = mid,
                notched = legIndex > 0,
                color = fills[index][legIndex],
                dashed = leg.mode == BusAlternativeMode.Walk,
                bar = bar,
                tip = tip,
            )
        }
    }
}

/** 한 구간: 높이가 정확히 bar인 막대, 오른쪽 끝은 뾰족하고(위아래 돌출 없음) 왼쪽 끝은 앞 구간 끝을 받도록 파인다. 도보는 점선. */
private fun DrawScope.drawLeg(x0: Float, x1: Float, mid: Float, notched: Boolean, color: Color, dashed: Boolean, bar: Float, tip: Float) {
    val half = bar / 2
    val path = Path()
    if (dashed) {
        val dash = 5.dp.toPx()
        val step = 8.dp.toPx()
        var x = x0
        while (x < x1 - tip - 2) {
            path.addRect(Rect(x, mid - half, x + minOf(dash, x1 - tip - 2 - x), mid + half))
            x += step
        }
        path.moveTo(x1 - tip - 1, mid - half)
        path.lineTo(x1, mid)
        path.lineTo(x1 - tip - 1, mid + half)
        path.close()
    } else {
        path.moveTo(x0, mid - half)
        path.lineTo(x1 - tip, mid - half)
        path.lineTo(x1, mid)
        path.lineTo(x1 - tip, mid + half)
        path.lineTo(x0, mid + half)
        if (notched) path.lineTo(x0 + tip, mid)
        path.close()
    }
    drawPath(path, color)
}
