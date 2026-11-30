package app.kobuggi.hyuabot.ui.subway

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R

// 전철 화면 · 시간표가 함께 쓰는 색과 치수 (DevSubway1 · 공통: 전철 색). 노선색은 라이트 · 다크가 같다.

internal val SubwayGutter = 20.dp
internal val SubwayCardRadius = 16.dp
internal val SubwayTouch = 48.dp
internal const val SUBWAY_TNUM = "tnum"

/** fontScale이 이 값 이상이면 큰 글자 배치로 바꾼다(DevRules). */
internal const val SUBWAY_LARGE_FONT_SCALE = 1.3f

@Composable
@ReadOnlyComposable
internal fun isLargeFont(): Boolean = LocalConfiguration.current.fontScale >= SUBWAY_LARGE_FONT_SCALE

internal object SubwayColors {
    /** 글자가 없는 곳만: 환승 레일 선 · 점, 환승역 아이콘. */
    val Line4 = Color(0xFF00A4E3)
    val Suin = Color(0xFFFABE00)

    /** 4호선 히어로 바탕 · 노선 배지 · 시간표 다음 칸. */
    val Line4Surface = Color(0xFF0078A8)

    /** 수인분당선 히어로 바탕 · 시간표 다음 칸 · 노랑 배지 글자. */
    val SuinSurface = Color(0xFF3D2A00)
    val White = Color(0xFFFFFFFF)

    /** 히어로 안 막차 배지 글자(다크도 같음). */
    val HeroLastInk = Color(0xFFD70015)
}

/** 히어로 한 장이 쓰는 색 묶음. */
@Immutable
internal data class SubwayHeroPalette(
    val background: Color,
    val text: Color,
    val sub: Color,
    val faint: Color,
    val divider: Color,
    val badgeBackground: Color,
    val badgeInk: Color,
    val big: Color,
)

internal val SubwayLine.heroPalette: SubwayHeroPalette
    get() = when (this) {
        SubwayLine.Line4 -> SubwayHeroPalette(
            background = SubwayColors.Line4Surface,
            text = SubwayColors.White,
            sub = SubwayColors.White,
            faint = SubwayColors.White,
            divider = SubwayColors.White.copy(alpha = 0.35f),
            badgeBackground = SubwayColors.White,
            badgeInk = SubwayColors.Line4Surface,
            big = SubwayColors.White,
        )
        SubwayLine.Suin -> SubwayHeroPalette(
            background = SubwayColors.SuinSurface,
            text = SubwayColors.White,
            sub = SubwayColors.White.copy(alpha = 0.78f),
            faint = SubwayColors.White.copy(alpha = 0.6f),
            divider = SubwayColors.Suin.copy(alpha = 0.35f),
            badgeBackground = SubwayColors.Suin,
            badgeInk = SubwayColors.SuinSurface,
            big = SubwayColors.Suin,
        )
    }

/** 노선 배지(작은 알약) 바탕 · 글자. 4호선 = #0078A8 + 흰, 수인 = #FABE00 + #3D2A00. */
internal val SubwayLine.badgeBackground: Color
    get() = if (this == SubwayLine.Line4) SubwayColors.Line4Surface else SubwayColors.Suin

internal val SubwayLine.badgeInk: Color
    get() = if (this == SubwayLine.Line4) SubwayColors.White else SubwayColors.SuinSurface

internal val SubwayLine.dotColor: Color
    get() = if (this == SubwayLine.Line4) SubwayColors.Line4Surface else SubwayColors.Suin

internal val SubwayRouteLine.line: SubwayLine
    get() = if (this == SubwayRouteLine.Line4) SubwayLine.Line4 else SubwayLine.Suin

/** 환승 레일의 선 · 점 색(글자가 없는 곳이라 밝은 노선색). */
internal val SubwayRouteLine.railColor: Color
    get() = if (this == SubwayRouteLine.Line4) SubwayColors.Line4 else SubwayColors.Suin

@get:StringRes
internal val SubwayLine.nameRes: Int
    get() = if (this == SubwayLine.Line4) R.string.subway_line_name_line4 else R.string.subway_line_name_suin

@get:StringRes
internal val SubwayLine.badgeRes: Int
    get() = if (this == SubwayLine.Line4) R.string.subway_badge_line4 else R.string.subway_badge_suin

@get:StringRes
internal val SubwayRouteLine.nameRes: Int
    get() = line.nameRes

@StringRes
internal fun subwayDirectionRes(line: SubwayLine, heading: SubwayHeading): Int = when (line) {
    SubwayLine.Line4 -> if (heading == SubwayHeading.Up) R.string.subway_direction_line4_up else R.string.subway_direction_line4_down
    SubwayLine.Suin -> if (heading == SubwayHeading.Up) R.string.subway_direction_suin_up else R.string.subway_direction_suin_down
}
