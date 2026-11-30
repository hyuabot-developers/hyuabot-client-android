package app.kobuggi.hyuabot.ui.bus

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

// 버스 화면 · 시간표 · 시트가 함께 쓰는 색과 치수 (DevBus1 · 공통: 버스 색).

internal val BusGutter = 20.dp

/** 세그먼트 · 공지 · 히어로 · 첫 카드 사이의 같은 세로 간격. */
internal val BusSectionGap = 12.dp
internal val BusCardRadius = 16.dp
internal const val BUS_TNUM = "tnum"

/** fontScale이 이 값 이상이면 큰 글자 배치로 바꾼다(DevRules). */
internal const val BUS_LARGE_FONT_SCALE = 1.3f

@Composable
@ReadOnlyComposable
internal fun isLargeFont(): Boolean = LocalConfiguration.current.fontScale >= BUS_LARGE_FONT_SCALE

/** 탭 첫 카드 노선으로 정하는 색 묶음. green = 시내버스 · red = 광역/직행. */
internal enum class BusTheme { Green, Red }

/** 노선 이름이 광역/직행(빨강)인지. iOS BusDisplayLogic.routeColor와 같은 목록이다. */
private val RedRoutes = setOf("3100", "3100N", "3101", "3102", "7070", "9090")

internal fun busThemeOf(routeName: String): BusTheme = if (routeName in RedRoutes) BusTheme.Red else BusTheme.Green

@Immutable
internal data class BusThemeColors(
    val hero: Color,
    val onHero: Color,
    /** 히어로 안 보조 글자(정류장 이름 등). */
    val heroSub: Color,
    /** 히어로 위 흐린 글자(시간표 기준 분). */
    val heroFaint: Color,
    val heroDivider: Color,
    val heroBadgeBackground: Color,
    val heroBadgeInk: Color,
    /** 시간표 접기 버튼 · 다음 버스가 있는 시 라벨. */
    val text: Color,
)

private val White = Color(0xFFFFFFFF)
private val Ink = Color(0xFF0B0F14)

internal fun BusTheme.colors(dark: Boolean): BusThemeColors = when (this) {
    BusTheme.Green -> if (dark) {
        BusThemeColors(
            hero = Color(0xFF33CC99),
            onHero = Ink,
            heroSub = Ink.copy(alpha = 0.8f),
            heroFaint = Ink.copy(alpha = 0.6f),
            heroDivider = Ink.copy(alpha = 0.22f),
            heroBadgeBackground = Ink,
            heroBadgeInk = Color(0xFF33CC99),
            text = Color(0xFF33CC99),
        )
    } else {
        BusThemeColors(
            hero = Color(0xFF00875A),
            onHero = White,
            heroSub = White.copy(alpha = 0.8f),
            heroFaint = White.copy(alpha = 0.7f),
            heroDivider = White.copy(alpha = 0.35f),
            heroBadgeBackground = White,
            heroBadgeInk = Color(0xFF00875A),
            text = Color(0xFF007A52),
        )
    }
    BusTheme.Red -> if (dark) {
        BusThemeColors(
            hero = Color(0xFFB3261E),
            onHero = White,
            heroSub = White.copy(alpha = 0.8f),
            heroFaint = White.copy(alpha = 0.7f),
            heroDivider = White.copy(alpha = 0.32f),
            heroBadgeBackground = White,
            heroBadgeInk = Color(0xFFB3261E),
            text = Color(0xFFFF453A),
        )
    } else {
        BusThemeColors(
            hero = Color(0xFFB71C1C),
            onHero = White,
            heroSub = White.copy(alpha = 0.8f),
            heroFaint = White.copy(alpha = 0.7f),
            heroDivider = White.copy(alpha = 0.35f),
            heroBadgeBackground = White,
            heroBadgeInk = Color(0xFFB71C1C),
            text = Color(0xFFC8000F),
        )
    }
}

@Composable
internal fun BusTheme.colors(): BusThemeColors = colors(isSystemInDarkTheme())

/** 노선 이름 배지 색(라이트 · 다크 같음): green #00875A / red #E60012 + 흰 글자. */
internal fun busBadgeBackground(routeName: String): Color = when (busThemeOf(routeName)) {
    BusTheme.Green -> Color(0xFF00875A)
    BusTheme.Red -> Color(0xFFE60012)
}

internal val BusBadgeInk = White
