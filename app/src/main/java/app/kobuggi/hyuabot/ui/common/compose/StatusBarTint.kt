package app.kobuggi.hyuabot.ui.common.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Tells the app host that the top bar of the visible screen has collapsed. The host paints the status bar
 * strip in the same colour as the bar (surface expanded, surfaceContainer collapsed), as the board does.
 */
object StatusBarTint {
    var collapsed by mutableStateOf(false)

    /** The screen that reported last. The outgoing screen of a pop must not clear what the incoming one just set. */
    internal var owner: Any? = null
}

@Composable
fun ReportBarCollapsed(collapsed: Boolean) {
    val token = remember { Any() }
    SideEffect {
        StatusBarTint.collapsed = collapsed
        StatusBarTint.owner = token
    }
    DisposableEffect(token) {
        onDispose {
            if (StatusBarTint.owner === token) {
                StatusBarTint.collapsed = false
                StatusBarTint.owner = null
            }
        }
    }
}
