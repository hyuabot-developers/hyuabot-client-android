package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * 페이지별 세그먼트 색: 트랙 면 · 선택 칸 면 · 선택 글자 · 비선택 글자. 라이트 · 다크 값은 [HyuabotSegmentPalettes].
 * 트랙은 비선택 칸 면과 같은 색이어야 칸 사이 1dp 이음새가 보이지 않는다.
 */
@Immutable
data class HyuabotSegmentPalette(
    val track: Color,
    val selected: Color,
    val onSelected: Color,
    val inactiveInk: Color,
)

/** 페이지 색조: 브랜드 남색(통학버스 · 학식 · 기본) · 버스 초록/빨강 · 4호선 · 수인분당선. */
enum class HyuabotSegmentTone { Brand, BusGreen, BusRed, Line4, Suin }

private fun palette(track: Long, selected: Long, onSelected: Long, inactiveInk: Long) =
    HyuabotSegmentPalette(Color(track), Color(selected), Color(onSelected), Color(inactiveInk))

object HyuabotSegmentPalettes {
    fun of(tone: HyuabotSegmentTone, dark: Boolean): HyuabotSegmentPalette = if (dark) {
        when (tone) {
            HyuabotSegmentTone.Brand -> palette(0xFF1D2A3A, 0xFF7FB2E5, 0xFF0B1A2A, 0xFFB4C4D6)
            HyuabotSegmentTone.BusGreen -> palette(0xFF1B2C25, 0xFF33CC99, 0xFF0B0F14, 0xFFA9C4B8)
            HyuabotSegmentTone.BusRed -> palette(0xFF301E1E, 0xFFFF8A80, 0xFF3A0A07, 0xFFD8B4B1)
            HyuabotSegmentTone.Line4 -> palette(0xFF1B2B35, 0xFF4FB8E6, 0xFF00263A, 0xFFA9C0CC)
            HyuabotSegmentTone.Suin -> palette(0xFF2D2813, 0xFFFABE00, 0xFF3D2A00, 0xFFCDBF8E)
        }
    } else {
        when (tone) {
            HyuabotSegmentTone.Brand -> palette(0xFFE3EBF4, 0xFF0E4A84, 0xFFFFFFFF, 0xFF3F5368)
            HyuabotSegmentTone.BusGreen -> palette(0xFFE3EFE9, 0xFF007A52, 0xFFFFFFFF, 0xFF3F5A4E)
            HyuabotSegmentTone.BusRed -> palette(0xFFF5E6E5, 0xFFB71C1C, 0xFFFFFFFF, 0xFF6B4443)
            HyuabotSegmentTone.Line4 -> palette(0xFFE0EEF5, 0xFF0078A8, 0xFFFFFFFF, 0xFF3B5766)
            HyuabotSegmentTone.Suin -> palette(0xFFF6EED3, 0xFF3D2A00, 0xFFFABE00, 0xFF5E5030)
        }
    }
}

@Composable
fun hyuabotSegmentPalette(tone: HyuabotSegmentTone): HyuabotSegmentPalette =
    HyuabotSegmentPalettes.of(tone, isSystemInDarkTheme())

/**
 * 면 기반 SegmentedButton 색: 트랙 = 페이지 색조의 옅은 면, 선택 칸 = 페이지 색, 테두리와 칸 사이 선은 없다(투명).
 * 비활성(불러오는 중)에는 선택 칸도 트랙 면이 되고, 행 전체는 호출부가 alpha 0.5로 흐린다.
 */
@Composable
fun hyuabotSegmentedButtonColors(tone: HyuabotSegmentTone = HyuabotSegmentTone.Brand): SegmentedButtonColors {
    val p = hyuabotSegmentPalette(tone)
    return SegmentedButtonDefaults.colors(
        activeContainerColor = p.selected,
        activeContentColor = p.onSelected,
        activeBorderColor = Color.Transparent,
        inactiveContainerColor = p.track,
        inactiveContentColor = p.inactiveInk,
        inactiveBorderColor = Color.Transparent,
        disabledActiveContainerColor = p.track,
        disabledActiveContentColor = p.inactiveInk,
        disabledActiveBorderColor = Color.Transparent,
        disabledInactiveContainerColor = p.track,
        disabledInactiveContentColor = p.inactiveInk,
        disabledInactiveBorderColor = Color.Transparent,
    )
}

/** 세그먼트 행 뒤에 트랙 면을 깐다. 칸 사이 1dp 이음새에 비치는 바탕을 비선택 칸과 같은 색 알약으로 채운다. */
@Composable
fun Modifier.hyuabotSegmentTrack(tone: HyuabotSegmentTone = HyuabotSegmentTone.Brand): Modifier =
    background(hyuabotSegmentPalette(tone).track, CircleShape)

/**
 * 면 기반 FilterChip 색: 세그먼트와 같은 팔레트. 비선택 = 트랙 면 + 비선택 글자, 선택 = 선택 면 + 선택 글자.
 * 테두리는 호출부에서 `border = null`.
 */
@Composable
fun hyuabotFilterChipColors(tone: HyuabotSegmentTone = HyuabotSegmentTone.Brand): SelectableChipColors {
    val p = hyuabotSegmentPalette(tone)
    return FilterChipDefaults.filterChipColors(
        containerColor = p.track,
        labelColor = p.inactiveInk,
        selectedContainerColor = p.selected,
        selectedLabelColor = p.onSelected,
    )
}

/** 세그먼트 칸 높이 42(트랙 포함). 큰 글꼴에서는 호출부가 `heightIn(min = HyuabotSegmentHeight)`로 늘린다. */
val HyuabotSegmentHeight = 42.dp

/** 모든 칸을 알약 모양으로 둬서, 선택 칸 · 눌림 물결 · 포커스 표시가 트랙 모서리를 따라 둥글게 그려진다. */
val HyuabotSegmentShape = CircleShape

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
