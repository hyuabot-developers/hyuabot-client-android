package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 셔틀 화면 · 시트가 함께 쓰는 색과 치수 (DevShuttle1).

internal val ShuttleGutter = 20.dp
internal val ShuttleCardRadius = 16.dp
private const val SHUTTLE_TNUM = "tnum"

/** [style]에 고정폭 숫자(tnum)를 켠다. */
internal fun tnum(style: TextStyle) = style.copy(fontFeatureSettings = SHUTTLE_TNUM)

/** 노선 이름 · 시내버스 배지 글자(titleMedium 17/22 B · tnum). 배지 너비 측정도 같은 값을 써야 행끼리 x가 맞는다. */
@Composable
internal fun shuttleRouteLabelStyle(): TextStyle = tnum(MaterialTheme.typography.titleMedium)

/** 행 오른쪽 큰 값(남은 분 · 출발 시각): 20/24 B · tnum. */
@Composable
internal fun shuttleRowValueStyle(): TextStyle =
    tnum(MaterialTheme.typography.bodyLarge).copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)

/** 노선 칩 색(라이트 · 다크 같음) + 흰 글자. */
internal fun ShuttleChipKind.color(): Color = when (this) {
    ShuttleChipKind.Direct -> Color(0xFFD1001C)
    ShuttleChipKind.Circular -> Color(0xFF1D4ED8)
    ShuttleChipKind.Jungang -> Color(0xFF15803D)
    ShuttleChipKind.Terminal -> Color(0xFFC2410C)
    ShuttleChipKind.Fallback -> Color(0xFF5B6472)
}

/** 면 위(시간표 칸)에 글자로 쓸 노선 색: 라이트는 칩 색 그대로, 다크는 밝게 올린 값. */
@Composable
internal fun ShuttleChipKind.inkColor(): Color {
    if (!isSystemInDarkTheme()) return color()
    return when (this) {
        ShuttleChipKind.Direct -> Color(0xFFFF7A7A)
        ShuttleChipKind.Circular -> Color(0xFF8AB4FF)
        ShuttleChipKind.Jungang -> Color(0xFF5BD48A)
        ShuttleChipKind.Terminal -> Color(0xFFFF9F6B)
        ShuttleChipKind.Fallback -> Color(0xFFA1A1A8)
    }
}

/** 시내버스 배지 색(흰 글자): 일반 #007A52(버스 탭과 같은 값, 밝은 바탕 글자색으로도 4.5:1 이상) · 간선 #0068B7. */
internal fun ShuttleAltTone.color(): Color = when (this) {
    ShuttleAltTone.General -> Color(0xFF007A52)
    ShuttleAltTone.Trunk -> Color(0xFF0068B7)
}

/** 면 위에 글자로 쓰는 시내버스 배지 색: 다크에서만 밝게 올린다. */
@Composable
internal fun ShuttleAltTone.inkColor(): Color {
    if (!isSystemInDarkTheme()) return color()
    return when (this) {
        ShuttleAltTone.General -> Color(0xFF2FCB94)
        ShuttleAltTone.Trunk -> Color(0xFF5AAEF0)
    }
}

/** 플래그(막차 · 탑승 위치 확인)의 바탕과 글자. */
@Immutable
internal data class ShuttleFlagColors(val fill: Color, val text: Color)

@Composable
internal fun lastRunFlagColors(): ShuttleFlagColors =
    if (isSystemInDarkTheme()) {
        ShuttleFlagColors(Color(0xFFFF453A).copy(alpha = 0.18f), Color(0xFFFF8A80))
    } else {
        ShuttleFlagColors(Color(0xFFFDECEC), Color(0xFFB3001A))
    }

/** 탑승 위치 확인 플래그 · 알림 권한 배너(warnFill / warnText). */
@Composable
internal fun warnFlagColors(): ShuttleFlagColors =
    if (isSystemInDarkTheme()) {
        ShuttleFlagColors(Color(0xFFFF9F2E).copy(alpha = 0.16f), Color(0xFFFFB259))
    } else {
        ShuttleFlagColors(Color(0xFFFFF1E6), Color(0xFF9A3412))
    }

/** presence 점 색: 여유 · 보통 · 혼잡. */
@Composable
internal fun ShuttlePresenceLevel.dotColor(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        ShuttlePresenceLevel.Relaxed -> if (dark) Color(0xFF4ADE80) else Color(0xFF15803D)
        ShuttlePresenceLevel.Normal -> if (dark) Color(0xFFFBBF24) else Color(0xFFB45309)
        ShuttlePresenceLevel.Crowded -> if (dark) Color(0xFFF87171) else Color(0xFFB91C1C)
    }
}

/** 히어로(brandDeep) 위 글자 · 선 색. */
@Immutable
internal data class ShuttleHeroColors(val ink: Color, val sub: Color, val divider: Color)

@Composable
internal fun heroColors(): ShuttleHeroColors {
    val dark = isSystemInDarkTheme()
    return ShuttleHeroColors(
        ink = Color.White,
        sub = Color.White.copy(alpha = if (dark) 0.78f else 0.82f),
        divider = Color.White.copy(alpha = if (dark) 0.24f else 0.32f),
    )
}
