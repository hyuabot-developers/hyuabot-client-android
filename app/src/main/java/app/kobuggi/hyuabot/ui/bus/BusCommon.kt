package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.ui.common.compose.sheetHandleLabel
import androidx.compose.foundation.layout.statusBarsPadding
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentHeight
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse

// ───────────────────────── 노선 배지 ─────────────────────────

/** 노선 배지: 완전 둥근 알약 · 최소 22 × 22 · 좌우 7(4글자 이상 6) · 12/22 B tnum. 큰 글꼴에서는 높이가 늘어난다. */
@Composable
internal fun BusRouteBadge(name: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 22.dp)
            .widthIn(min = 22.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(busBadgeBackground(name))
            .padding(horizontal = if (name.length >= 4) 6.dp else 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
                fontFeatureSettings = BUS_TNUM,
            ),
            color = BusBadgeInk,
            maxLines = 1,
        )
    }
}

/** 도착 행의 노선 번호: 배지 없이 전철 행선과 같은 titleMedium(17/22 B) 글자, 색만 노선 색. */
@Composable
internal fun BusRouteNumber(name: String, modifier: Modifier = Modifier) {
    Text(
        name,
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = BUS_TNUM),
        color = busThemeOf(name).colors().text,
        maxLines = 1,
        modifier = modifier,
    )
}

/** 히어로 안 배지: 히어로 색 바탕 반전(흰 바탕 + 히어로 색 글자). */
@Composable
internal fun BusHeroBadge(name: String, theme: BusTheme, modifier: Modifier = Modifier) {
    val colors = theme.colors()
    Box(
        modifier = modifier
            .heightIn(min = 22.dp)
            .widthIn(min = 22.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.heroBadgeBackground)
            .padding(horizontal = if (name.length >= 4) 6.dp else 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                lineHeight = 22.sp,
                fontFeatureSettings = BUS_TNUM,
            ),
            color = colors.heroBadgeInk,
            maxLines = 1,
        )
    }
}

// ───────────────────────── 세그먼트 ─────────────────────────

/**
 * 버스 세그먼트(탭 · 요일): 높이 42(칸 40) · 완전 둥금 · 칸 사이 1px. 불러오는 동안 누를 수 없고 흐려진다.
 * 큰 글꼴에서는 라벨 2줄까지 늘어난다. [label]이 없으면 [labelOf] 글자만 그린다.
 */
@Composable
internal fun <T> BusSegmentedRow(
    items: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelOf: @Composable (T) -> String,
    groupLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    descriptionOf: @Composable (T) -> String? = { null },
    label: (@Composable (T, String) -> Unit)? = null,
    onBounds: (Rect) -> Unit = {},
    tone: HyuabotSegmentTone = HyuabotSegmentTone.BusGreen,
) {
    val colors = hyuabotSegmentedButtonColors(tone)
    val large = isLargeFont()
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .padding(start = BusGutter, end = BusGutter, top = 16.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack(tone)
            .semantics { contentDescription = groupLabel }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        space = (-1).dp,
    ) {
        items.forEach { item ->
            val text = labelOf(item)
            val description = descriptionOf(item)
            SegmentedButton(
                selected = item == selected,
                onClick = { onSelect(item) },
                shape = HyuabotSegmentShape,
                modifier = (if (large) Modifier.fillMaxHeight().heightIn(min = HyuabotSegmentHeight) else Modifier.height(HyuabotSegmentHeight))
                    .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = { if (label != null) label(item, text) else HyuabotSegmentLabel(text) },
            )
        }
    }
}

// ───────────────────────── 접기 버튼 ─────────────────────────

/** 접기 버튼: 보이는 44 · r22 · 15/20 B + 6 + 아래 꺾쇠 14(펼치면 180°). 터치 48. */
@Composable
internal fun BusFoldButton(text: String, expanded: Boolean, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val rotation = animateFloatAsState(if (expanded) 180f else 0f, label = "foldChevron")
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp)
            .semantics { stateDescription = text },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 2)
        Icon(
            HyuabotIcons.ExpandMore,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp).rotate(rotation.value),
        )
    }
}

// ───────────────────────── 로딩 · 오류 ─────────────────────────

/** 스켈레톤 행: 높이 64 · 좌우 16 · 왼쪽 막대 14 + 8 + 10 · 오른쪽 44×20. 1.6초 펄스, 행마다 0.08초 지연. */
@Composable
internal fun BusSkeletonRow(index: Int) {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600, startOffsetMillis = index * 80)
    val bar = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp).skeletonPulse(pulse),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(bar.fillMaxWidth(listOf(0.46f, 0.38f, 0.52f)[index % 3]).height(14.dp))
            Box(bar.fillMaxWidth(listOf(0.62f, 0.54f, 0.40f)[index % 3]).height(10.dp))
        }
        Box(bar.size(width = 44.dp, height = 20.dp))
    }
}

/** 데이터를 한 번도 받지 못했을 때: 세그먼트 아래 72에 오류 블록. */
@Composable
internal fun BusErrorBlock(title: String, body: String?, retryLabel: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    MessageBlock(
        illustration = R.drawable.mascot_error,
        title = title,
        body = body,
        actionLabel = retryLabel,
        onAction = onRetry,
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 72.dp),
    )
}

// ───────────────────────── 시트 ─────────────────────────

/**
 * 버스 시트 틀(설정 · 정류장 정보 · 출발 기록 · 도움말): 위 모서리 28 · surfaceContainer · 핸들 32×4 위 16 ·
 * 머리 56(제목 22/28 B + 닫기 48) · 본문 세로 스크롤. 기본은 내용만큼의 높이(화면을 넘으면 스크롤),
 * [fullHeight]면 화면 높이를 다 쓴다. [scrollable]이 false면 본문이 스스로 스크롤한다(웹뷰).
 * [title]이 null이면 머리(제목 · 닫기) 없이 핸들 아래 바로 본문이 온다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BusSheet(
    title: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    fullHeight: Boolean = false,
    scrollable: Boolean = true,
    bodyPadding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // 내용이 긴 시트도 상태 바 아래에서 멈춘다(끌기 손잡이가 상태 바에 들어가지 않게).
        modifier = modifier.statusBarsPadding(),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = {
            Box(
                Modifier
                    .sheetHandleLabel()
                    .padding(top = 16.dp)
                    .size(width = 32.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.outline),
            )
        },
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            modifier = (if (fullHeight) Modifier.fillMaxHeight() else Modifier).fillMaxWidth(),
        ) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 20.dp, end = 12.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.sheetTitle,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            HyuabotIcons.Close,
                            contentDescription = stringResource(R.string.bus_sheet_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f, fill = fullHeight)
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .then(if (bodyPadding) Modifier.padding(start = 20.dp, end = 20.dp, top = if (title != null) 4.dp else 20.dp) else Modifier)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .then(if (bodyPadding) Modifier.padding(bottom = 34.dp) else Modifier),
                content = content,
            )
        }
    }
}

/** 시트 안 묶음 카드: r16 · clip · sheetCard. */
@Composable
internal fun BusSheetCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(BusCardRadius)).background(LocalHyuabotColors.current.sheetCard),
        content = content,
    )
}
