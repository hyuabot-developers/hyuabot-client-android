package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R

/** M3 ColorScheme에 대응 역할이 없는 보드 토큰(DevTokens). */
@Immutable
data class HyuabotColors(
    val brandTint: Color,
    val brandDeep: Color,
    val accent: Color,
    val accentText: Color,
    val iconTertiary: Color,
    val popup: Color,
    val sheetCard: Color,
    /** Dividers on [sheetCard]; `outlineVariant` nearly matches the dark card (1.06:1). */
    val sheetCardDivider: Color,
    /** A connecting line on [sheetCard] (the bus location rail), a little stronger than a divider. */
    val sheetCardRail: Color,
)

val LocalHyuabotColors = staticCompositionLocalOf<HyuabotColors> { error("HyuabotTheme is missing") }

internal val Godo = FontFamily(
    Font(R.font.godo_medium, FontWeight.Normal),
    Font(R.font.godo_bold, FontWeight.Bold),
)

private fun godo(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Float = 0f) = TextStyle(
    fontFamily = Godo,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = spacing.sp,
)

/** 4dp 그리드에 맞춘 글자 크기 (Godo · 모두 4dp 행간). */
private val HyuabotTypography = Typography(
    headlineLarge = godo(30, 36, FontWeight.Bold, -0.3f),
    headlineMedium = godo(30, 36, FontWeight.Bold, -0.3f),
    headlineSmall = godo(24, 32),
    titleLarge = godo(22, 28, FontWeight.Bold),
    titleMedium = godo(17, 22, FontWeight.Bold),
    titleSmall = godo(15, 20, FontWeight.Bold),
    bodyLarge = godo(16, 20),
    bodyMedium = godo(14, 20),
    bodySmall = godo(13, 18),
    labelLarge = godo(14, 20, FontWeight.Bold),
    labelMedium = godo(12, 16),
)

/** 15/20 보통 굵기: 시트 · 카드의 본문 한 줄(테마 단계 사이 값이라 따로 둔다). */
val Typography.bodyMediumLarge: TextStyle get() = bodyLarge.copy(fontSize = 15.sp)

/** 20/26 굵게: 모든 바텀시트 제목(iOS HYUSheet 제목과 같은 크기). */
val Typography.sheetTitle: TextStyle get() = titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp)

/** 값 리소스(values / values-night)의 `md_*` 색 역할로 M3 ColorScheme을 만든다. */
@Composable
fun HyuabotTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val primary = colorResource(R.color.md_primary)
    val onPrimary = colorResource(R.color.md_on_primary)
    val primaryContainer = colorResource(R.color.md_primary_container)
    val onPrimaryContainer = colorResource(R.color.md_on_primary_container)
    val surface = colorResource(R.color.md_surface)
    val lowest = colorResource(R.color.md_surface_container_lowest)
    val highest = colorResource(R.color.md_surface_container_highest)
    val container = colorResource(R.color.md_surface_container)
    val onSurface = colorResource(R.color.md_on_surface)
    val onSurfaceVariant = colorResource(R.color.md_on_surface_variant)
    val outline = colorResource(R.color.md_outline)
    val outlineVariant = colorResource(R.color.md_outline_variant)
    val tertiaryContainer = colorResource(R.color.md_tertiary_container)
    val onTertiaryContainer = colorResource(R.color.md_on_tertiary_container)
    val secondaryContainer = colorResource(R.color.md_secondary_container)
    val onSecondaryContainer = colorResource(R.color.md_on_secondary_container)
    val inverseSurface = colorResource(R.color.md_inverse_surface)
    val inverseOnSurface = colorResource(R.color.md_inverse_on_surface)
    val low = colorResource(R.color.md_surface_container_low)
    val high = colorResource(R.color.md_surface_container_high)
    val error = colorResource(R.color.md_error)
    val extended = HyuabotColors(
        brandTint = colorResource(R.color.md_brand_tint),
        brandDeep = colorResource(R.color.md_brand_deep),
        accent = colorResource(R.color.md_accent),
        accentText = colorResource(R.color.md_accent_text),
        iconTertiary = colorResource(R.color.md_icon_tertiary),
        popup = colorResource(R.color.md_popup),
        sheetCard = colorResource(R.color.md_sheet_card),
        sheetCardDivider = colorResource(R.color.md_sheet_card_divider),
        sheetCardRail = colorResource(R.color.md_sheet_card_rail),
    )
    val scheme = if (dark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer, background = surface, surface = surface,
            surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainerHigh = high,
            surfaceContainerHighest = highest, surfaceContainer = container, error = error,
            onBackground = onSurface, onSurface = onSurface, onSurfaceVariant = onSurfaceVariant,
            outline = outline, outlineVariant = outlineVariant, tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer, secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer, inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer, background = surface, surface = surface,
            surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainerHigh = high,
            surfaceContainerHighest = highest, surfaceContainer = container, error = error,
            onBackground = onSurface, onSurface = onSurface, onSurfaceVariant = onSurfaceVariant,
            outline = outline, outlineVariant = outlineVariant, tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer, secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer, inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
        )
    }
    CompositionLocalProvider(LocalHyuabotColors provides extended) {
        MaterialTheme(colorScheme = scheme, typography = HyuabotTypography) {
            // 글자·아이콘 기본색(LocalContentColor)이 야간 모드에서도 onSurface를 따르도록 Surface로 감싼다.
            Surface(color = scheme.surface, contentColor = scheme.onSurface, content = content)
        }
    }
}
