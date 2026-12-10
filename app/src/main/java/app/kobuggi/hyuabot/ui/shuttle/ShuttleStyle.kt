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

    /** 상단바 날씨(lucide sun · cloud-sun · cloud-moon · cloud · cloud-rain · cloud-hail · cloud-snow). 맑은 밤은 [Moon]. */
    val Sun = lineIcon(
        "ShuttleSun", 2.2f,
        "M16 12a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z", "M12 2v2", "M12 20v2", "m4.93 4.93 1.41 1.41", "m17.66 17.66 1.41 1.41",
        "M2 12h2", "M20 12h2", "m6.34 17.66-1.41 1.41", "m19.07 4.93-1.41 1.41",
    )
    val CloudSun = lineIcon(
        "ShuttleCloudSun", 2.2f,
        "M12 2v2", "m4.93 4.93 1.41 1.41", "M20 12h2", "m19.07 4.93-1.41 1.41", "M15.947 12.65a4 4 0 0 0-5.925-4.128",
        "M13 22H7a5 5 0 1 1 4.9-6H13a3 3 0 0 1 0 6Z",
    )
    val CloudMoon = lineIcon(
        "ShuttleCloudMoon", 2.2f,
        "M13 16a3 3 0 0 1 0 6H7a5 5 0 1 1 4.9-6z",
        "M18.376 14.512a6 6 0 0 0 3.461-4.127c.148-.625-.659-.97-1.248-.714a4 4 0 0 1-5.259-5.26c.255-.589-.09-1.395-.716-1.248a6 6 0 0 0-4.594 5.36",
    )
    val Cloud = lineIcon("ShuttleCloud", 2.2f, "M17.5 19H9a7 7 0 1 1 6.71-9h1.79a4.5 4.5 0 1 1 0 9Z")
    val CloudRain = lineIcon("ShuttleCloudRain", 2.2f, "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242", "M16 14v6", "M8 14v6", "M12 16v6")
    val CloudSleet = lineIcon(
        "ShuttleCloudSleet", 2.2f,
        "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242", "M16 14v2", "M8 14v2", "M16 20h.01", "M8 20h.01", "M12 16v2", "M12 22h.01",
    )
    val CloudSnow = lineIcon(
        "ShuttleCloudSnow", 2.2f,
        "M4 14.899A7 7 0 1 1 15.71 8h1.79a4.5 4.5 0 0 1 2.5 8.242", "M8 15h.01", "M8 19h.01", "M12 17h.01", "M12 21h.01", "M16 15h.01", "M16 19h.01",
    )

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
