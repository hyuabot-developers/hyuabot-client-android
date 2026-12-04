package app.kobuggi.hyuabot.ui.navigation

import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.kobuggi.hyuabot.R
import java.lang.ref.WeakReference

@androidx.annotation.StringRes
internal fun TopLevelTab.labelRes(): Int = when (this) {
    TopLevelTab.Shuttle -> R.string.tabbar_shuttle
    TopLevelTab.Bus -> R.string.tabbar_bus
    TopLevelTab.Subway -> R.string.subway
    TopLevelTab.Cafeteria -> R.string.cafeteria
    TopLevelTab.Campus -> R.string.tabbar_campus
}

/** Largest font scale the bar labels follow. Beyond it neighbouring labels would overlap (DevRules). */
internal const val MAX_LABEL_FONT_SCALE = 1.3f

/** [selected] tab is highlighted. [onSelect] is called for a tap on another tab, [onReselect] for a tap on the selected one. */
@Composable
fun HyuabotNavigationBar(
    selected: TopLevelTab?,
    onSelect: (TopLevelTab) -> Unit,
    onReselect: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
    NavigationBar(
        modifier = Modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
    ) {
        TopLevelTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val label = stringResource(tab.labelRes())
            val interactionSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(16.dp)
            // The item's own ripple is bounded to its default indicator size, which differs from the 64×32 pill,
            // so it is disabled here and the same interaction is drawn on the pill below.
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
            NavigationBarItem(
                interactionSource = interactionSource,
                selected = isSelected,
                onClick = { if (isSelected) onReselect(tab) else onSelect(tab) },
                icon = {
                    // Material 3 1.4 draws a 56dp indicator; the board is 64×32 r16, so the pill is drawn here and the
                    // item's own indicator is made transparent below.
                    val pill by animateColorAsState(
                        if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        label = "navIndicator",
                    )
                    Box(
                        modifier = Modifier
                            .requiredSize(width = 64.dp, height = 32.dp)
                            .clip(pillShape)
                            .background(pill)
                            .indication(interactionSource, ripple()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = rememberVectorPainter(NavigationIcons.forTab(tab, isSelected)),
                            contentDescription = null,
                        )
                    }
                },
                label = { TabLabel(label, isSelected) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = Color.Transparent,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            }
        }
    }
    // Transparent View over the bar: the View-based coachmark overlay points at it.
    AndroidView(
        factory = { context ->
            View(context).also {
                it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                NavigationBarAnchor.view = it
            }
        },
        onRelease = { if (NavigationBarAnchor.view === it) NavigationBarAnchor.view = null },
        modifier = Modifier.matchParentSize(),
    )
    }
}

/** The bar's View stand-in, for coachmarks that still highlight Views (shuttle tab tour). */
object NavigationBarAnchor {
    // 바가 사라진 뒤에도 View(와 그 Activity)를 붙잡지 않도록 약한 참조로 둔다.
    private var ref: WeakReference<View>? = null
    var view: View?
        get() = ref?.get()
        set(value) {
            ref = value?.let(::WeakReference)
        }
}

@Composable
private fun TabLabel(text: String, selected: Boolean) {
    val density = LocalDensity.current
    val capped = Density(density.density, fontScale = minOf(density.fontScale, MAX_LABEL_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides capped) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}
