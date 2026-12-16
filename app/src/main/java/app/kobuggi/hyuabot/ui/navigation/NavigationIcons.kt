package app.kobuggi.hyuabot.ui.navigation

import androidx.annotation.DrawableRes
import app.kobuggi.hyuabot.R

/**
 * NavigationBar icons: Material Symbols Rounded, 24dp. The selected tab uses the filled variant of the same
 * symbol (M3 convention). "restaurant" has no separate filled form, so the cafeteria tab keeps one drawable.
 */
internal object NavigationIcons {
    @DrawableRes
    fun forTab(tab: TopLevelTab, selected: Boolean): Int = when (tab) {
        TopLevelTab.Shuttle -> if (selected) R.drawable.ic_tab_shuttle_filled else R.drawable.ic_tab_shuttle
        TopLevelTab.Bus -> if (selected) R.drawable.ic_tab_bus_filled else R.drawable.ic_tab_bus
        TopLevelTab.Subway -> if (selected) R.drawable.ic_tab_subway_filled else R.drawable.ic_tab_subway
        TopLevelTab.Cafeteria -> R.drawable.ic_tab_cafeteria
        TopLevelTab.Campus -> if (selected) R.drawable.ic_tab_campus_filled else R.drawable.ic_tab_campus
    }
}
