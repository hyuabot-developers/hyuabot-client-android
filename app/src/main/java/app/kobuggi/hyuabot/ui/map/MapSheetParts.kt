package app.kobuggi.hyuabot.ui.map

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.animationsEnabled
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.service.translation.DynamicTextTranslator
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors

/** 지도 시트 안의 글자 모양 (Godo). */
internal object MapType {
    @Composable
    fun rowTitle(): TextStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)

    @Composable
    fun caption(): TextStyle = MaterialTheme.typography.bodySmall

    @Composable
    fun sectionHeader(): TextStyle = sectionHeaderStyle()
}

/** 브랜드 색을 옅게 깐 바탕 (타일·선택 행): DevTokens brandTint (#E7EFF8 / 브랜드 16%). */
@Composable
internal fun brandTint(): Color = LocalHyuabotColors.current.brandTint

/** 시안의 음수 margin: [end]·[top]만큼 레이아웃에서는 덜 차지하고 그 자리까지 그린다. */
internal fun Modifier.negativeMargin(end: Dp = 0.dp, top: Dp = 0.dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val endPx = end.roundToPx()
    val topPx = top.roundToPx()
    layout(placeable.width - endPx, placeable.height - topPx) { placeable.place(0, -topPx) }
}

/** 검색 바 오른쪽 지우기: 채운 원([fill]) 위에 x([cross], 선 2). 18dp. */
@Composable
internal fun ClearGlyph(fill: Color, cross: Color, description: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val unit = size.minDimension / 24f
        drawCircle(fill, radius = 10f * unit, center = Offset(12f * unit, 12f * unit))
        val stroke = 2f * unit
        drawLine(cross, Offset(9f * unit, 9f * unit), Offset(15f * unit, 15f * unit), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(cross, Offset(15f * unit, 9f * unit), Offset(9f * unit, 15f * unit), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** 검색 바 스피너: 16 · 호 선 2.5(24 격자 기준) · 1초에 한 바퀴. 애니메이션을 끄면 멈춘다. */
@Composable
internal fun MapSpinner(color: Color, modifier: Modifier = Modifier) {
    val still = !animationsEnabled()
    val angle = if (still) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "map-spinner")
        val value by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "angle")
        value
    }
    Canvas(modifier = modifier) {
        val unit = size.minDimension / 24f
        rotate(angle) {
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(3f * unit, 3f * unit),
                size = Size(18f * unit, 18f * unit),
                style = Stroke(width = 2.5f * unit, cap = StrokeCap.Round),
            )
        }
    }
}

/** 건물·강의실 이름을 앱 언어로 번역해 보여 준다. 번역이 도착하기 전에는 원문(또는 캐시된 번역)을 쓴다. */
@Composable
internal fun rememberTranslated(text: String): String {
    if (LocalInspectionMode.current) return text
    val resources = LocalResources.current
    var value by remember(text) { mutableStateOf(DynamicTextTranslator.cachedOrOriginal(resources, text)) }
    DisposableEffect(text) {
        DynamicTextTranslator.translateText(resources, text) { value = it }
        onDispose { }
    }
    return value
}

/** 호수 글자. 앱 언어에 맞춰 '304호' · 'Room 304'. */
@Composable
internal fun roomNumberText(number: String): String = stringResource(R.string.map_room_number_format, number)

@Composable
internal fun roomTitleText(room: RoomItem): String =
    MapLogic.roomTitle(roomNumberText(room.number), room.number, rememberTranslated(room.name))

/** 타일 32 r9: 건물·문 아이콘 18. 선택하면 brand 칠 + 반대색 글리프. */
@Composable
internal fun RowTile(icon: ImageVector, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(if (selected) scheme.primary else brandTint()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) scheme.onPrimary else scheme.primary, modifier = Modifier.size(18.dp))
    }
}

/**
 * 목록·검색 결과 한 행: 최소 56 · 좌우 20 · 타일과 12 간격 · 위 테두리는 x 64부터(첫 행·선택 행 없음).
 * 이름 1줄 · [subtitle]이 있으면 그 아래 13/18.
 */
@Composable
internal fun MapRow(
    title: String,
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    selected: Boolean = false,
    divider: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val line = scheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(if (selected) brandTint() else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (selected) this.selected = true
            }
            .padding(start = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.heightIn(min = 56.dp), contentAlignment = Alignment.Center) { RowTile(icon, selected) }
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp)
                .padding(end = 20.dp)
                .drawBehind { if (divider) drawLine(line, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Text(title, style = MapType.rowTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = MapType.caption(), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 목록 머리: 왼쪽 제목, 오른쪽 'n곳'. 위 8 · 좌우 20 · 아래 6. */
@Composable
internal fun MapSectionHeader(title: String, count: Int?, modifier: Modifier = Modifier, topPadding: Dp = 8.dp) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MapType.sectionHeader(), color = color, modifier = Modifier.weight(1f).semantics { heading() })
        if (count != null) {
            Text(
                stringResource(R.string.map_count_format, count),
                style = MapType.sectionHeader().copy(fontFeatureSettings = "tnum"),
                color = color,
            )
        }
    }
}

/** 최근 검색 머리: 왼쪽 제목, 오른쪽 '전체 삭제'(누르는 곳 40, 오른쪽 −12). 위 8 · 좌우 20. */
@Composable
internal fun MapRecentHeader(onClear: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val clearLabel = stringResource(R.string.map_recent_clear_a11y)
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.map_recent_title),
            style = MapType.sectionHeader(),
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(
            onClick = onClear,
            modifier = Modifier.negativeMargin(end = 12.dp).heightIn(min = 40.dp).semantics { contentDescription = clearLabel },
            shape = RoundedCornerShape(20.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text(stringResource(R.string.map_recent_clear), style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 1)
        }
    }
}

/** 검색 중 스켈레톤: 머리 '검색 중…' + 5행 (막대 폭 56/44/64/48/40%). */
@Composable
internal fun MapSearchSkeleton() {
    val bar = MaterialTheme.colorScheme.outlineVariant
    val alpha = rememberSkeletonPulse(durationMillis = 1400)
    val label = stringResource(R.string.map_searching)
    Column(modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = label }) {
        MapSectionHeader(title = label, count = null, topPadding = 16.dp)
        listOf(0.56f, 0.44f, 0.64f, 0.48f, 0.40f).forEachIndexed { index, width ->
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp).skeletonPulse(alpha),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(bar))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .padding(end = 20.dp)
                        .drawBehind {
                            if (index > 0) drawLine(bar, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
                        }
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    Box(modifier = Modifier.fillMaxWidth(width).height(14.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                    Box(modifier = Modifier.fillMaxWidth(0.28f).height(10.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                }
            }
        }
    }
}

/** 결과 없음 · 검색 실패 · 안내 실패: 아이콘 48 · 16 · 제목 17/22 B · 8 · 본문 15/20 · 24 · 외곽선 버튼 40. */
@Composable
internal fun MapMessageBlock(
    @DrawableRes illustration: Int,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 32.dp,
    topPadding: Dp = 40.dp,
    bottomPadding: Dp = 0.dp,
) {
    MessageBlock(
        illustration = illustration,
        title = title,
        body = body,
        actionLabel = actionLabel,
        onAction = onAction,
        bodyGap = 8.dp,
        actionGap = 24.dp,
        modifier = modifier.padding(start = horizontalPadding, end = horizontalPadding, top = topPadding, bottom = bottomPadding),
    )
}

/**
 * 선택 블록(건물·결과). 머리: 타일 40 · 제목 18/24 B(최대 2줄) · 캡션 13/18(건물은 없음) · 닫기 X(48, 위 −4 · 오른쪽 −12).
 * [roomsVisible]이 아니면(건물이 아닌 핀) 건물은 '건물 안내 보기' 한 줄, 결과는 '전체 건물 보기' + '건물 안내 보기' 두 열이다.
 * [roomsVisible]이면 '강의실 보기'가 채운 버튼이 되고 '건물 안내 보기'는 외곽선 버튼이 된다: 건물은 안내 + 강의실 두 열,
 * 결과는 강의실 한 줄 아래에 전체 건물 + 안내 두 열. [noInfo]면 버튼 대신 안내 글 한 줄을 둔다.
 */
@Composable
internal fun MapSelectionBlock(
    title: String,
    caption: String?,
    icon: ImageVector,
    closeDescription: String,
    guideEnabled: Boolean,
    showAllButton: Boolean,
    onClose: () -> Unit,
    onShowAll: () -> Unit,
    onGuide: () -> Unit,
    modifier: Modifier = Modifier,
    roomsVisible: Boolean = false,
    roomsEnabled: Boolean = false,
    noInfo: Boolean = false,
    onRooms: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(brandTint()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (caption != null) {
                    Text(caption, style = MapType.caption(), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.Top).negativeMargin(end = 12.dp, top = 4.dp).size(48.dp)) {
                Icon(HyuabotIcons.Close, contentDescription = closeDescription, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
            }
        }
        val guideLabel = stringResource(R.string.map_guide_open)
        val showAllLabel = stringResource(R.string.map_show_all)
        when {
            noInfo -> {
                Text(stringResource(R.string.map_no_indoor_info), style = MapType.caption(), color = scheme.onSurfaceVariant)
                if (showAllButton) SelectionOutlinedButton(showAllLabel, onShowAll, Modifier.fillMaxWidth())
            }
            !roomsVisible -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showAllButton) SelectionOutlinedButton(showAllLabel, onShowAll, Modifier.weight(1f))
                SelectionFilledButton(guideLabel, HyuabotIcons.Description, guideEnabled, onGuide, Modifier.weight(1f))
            }
            showAllButton -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectionFilledButton(stringResource(R.string.map_rooms_open), HyuabotIcons.DoorFront, roomsEnabled, onRooms, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SelectionOutlinedButton(showAllLabel, onShowAll, Modifier.weight(1f))
                    SelectionOutlinedButton(guideLabel, onGuide, Modifier.weight(1f), enabled = guideEnabled)
                }
            }
            else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SelectionOutlinedButton(guideLabel, onGuide, Modifier.weight(1f), enabled = guideEnabled)
                SelectionFilledButton(stringResource(R.string.map_rooms_open), HyuabotIcons.DoorFront, roomsEnabled, onRooms, Modifier.weight(1f))
            }
        }
    }
}

/** 선택 블록의 외곽선 버튼: 최소 40 · r20 · 테두리 outline · brand 글자. */
@Composable
private fun SelectionOutlinedButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) scheme.outline else scheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) scheme.primary else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 선택 블록의 채운 버튼: 최소 44 · r22 · 아이콘 18 + 글자. 꺼지면 outlineVariant 면. */
@Composable
private fun SelectionFilledButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
            disabledContainerColor = scheme.outlineVariant,
            disabledContentColor = scheme.onSurfaceVariant,
        ),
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
