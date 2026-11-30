package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * 면 기반 SegmentedButton 색 (개발 규격 · 2026-11-30 결정).
 *
 * 트랙 = surfaceContainerHigh, 선택 칸 = primaryContainer, 테두리와 칸 사이 선은 없다(투명).
 * 비활성(불러오는 중)에도 트랙 면은 그대로 두고, 행 전체는 호출부가 alpha 0.5로 흐린다.
 */
@Composable
fun hyuabotSegmentedButtonColors(): SegmentedButtonColors {
    val scheme = MaterialTheme.colorScheme
    val track = scheme.surfaceContainerHigh
    return SegmentedButtonDefaults.colors(
        activeContainerColor = scheme.primaryContainer,
        activeContentColor = scheme.onPrimaryContainer,
        activeBorderColor = Color.Transparent,
        inactiveContainerColor = track,
        inactiveContentColor = scheme.onSurface,
        inactiveBorderColor = Color.Transparent,
        disabledActiveContainerColor = track,
        disabledActiveContentColor = scheme.onSurface,
        disabledActiveBorderColor = Color.Transparent,
        disabledInactiveContainerColor = track,
        disabledInactiveContentColor = scheme.onSurface,
        disabledInactiveBorderColor = Color.Transparent,
    )
}

/**
 * 세그먼트 행 뒤에 트랙 면을 깐다. 칸 테두리가 투명이라 칸 사이 1dp 자리에 화면 바탕이 비치므로
 * 행 전체를 같은 surfaceContainerHigh 알약으로 채워 이음새를 없앤다.
 */
@Composable
fun Modifier.hyuabotSegmentTrack(): Modifier = background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)

/**
 * 면 기반 FilterChip 색: 비선택 = surfaceContainerHigh 면 + onSurfaceVariant 글자,
 * 선택 = primaryContainer + onPrimaryContainer. 테두리는 호출부에서 `border = null`.
 */
@Composable
fun hyuabotFilterChipColors(): SelectableChipColors {
    val scheme = MaterialTheme.colorScheme
    return FilterChipDefaults.filterChipColors(
        containerColor = scheme.surfaceContainerHigh,
        labelColor = scheme.onSurfaceVariant,
        selectedContainerColor = scheme.primaryContainer,
        selectedLabelColor = scheme.onPrimaryContainer,
    )
}

/** 세그먼트 칸 높이 42(트랙 포함). 큰 글꼴에서는 호출부가 `heightIn(min = HyuabotSegmentHeight)`로 늘린다. */
val HyuabotSegmentHeight = 42.dp

/** 세그먼트 칸 안쪽 여백: 좌우 4(통학버스 노선 칸 기준). */
val HyuabotSegmentPadding = PaddingValues(horizontal = 4.dp)

/**
 * 세그먼트 칸 라벨(통학버스 노선 칸 기준): 체크 아이콘 없이 글자만, labelLarge · 숫자 고정폭 · 가운데 · 2줄까지.
 * 아이콘 자리는 호출부에서 `icon = {}`로 비운다.
 */
@Composable
fun HyuabotSegmentLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
        maxLines = 2,
        textAlign = TextAlign.Center,
    )
}
