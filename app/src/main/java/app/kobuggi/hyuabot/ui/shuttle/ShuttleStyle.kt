package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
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

/** 노선 이름 · 시내버스 배지 글자(bodyLarge B · tnum). 배지 너비 측정도 같은 값을 써야 행끼리 x가 맞는다. */
@Composable
internal fun shuttleRouteLabelStyle(): TextStyle = tnum(MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Bold)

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

/** 시내버스 배지 색(흰 글자): 일반 #00875A · 간선 #0068B7. */
internal fun ShuttleAltTone.color(): Color = when (this) {
    ShuttleAltTone.General -> Color(0xFF00875A)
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

/** 셔틀 보드의 24 격자 선 아이콘(lucide)과 새로 만든 모양. */
private fun lineIcon(name: String, stroke: Float, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { data ->
            addPath(
                pathData = addPathNodes(data),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

internal object ShuttleIcons {
    /** 모든 정류장 버튼. */
    val ListBullet = lineIcon(
        "ShuttleListBullet", 2.4f,
        "M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01",
    )

    /** 끝난 방면의 달. */
    val Moon = lineIcon("ShuttleMoon", 2.2f, "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z")

    /** 막차 플래그의 느낌표 원. */
    val ErrorOutline = lineIcon(
        "ShuttleErrorOutline", 2.4f,
        "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z", "M12 8v4", "M12 16h.01",
    )

    /** 탑승 위치 확인: 경고 삼각형 느낌표. */
    val Warning = lineIcon(
        "ShuttleWarning", 2.4f,
        "m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3Z", "M12 9v4", "M12 17h.01",
    )
}
