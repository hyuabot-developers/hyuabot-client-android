package app.kobuggi.hyuabot.ui.navigation

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Fired when the already selected tab is tapped again; tab roots scroll back to the top. */
object TabReselect {
    private val events = MutableSharedFlow<TopLevelTab>(extraBufferCapacity = 1)
    val flow: SharedFlow<TopLevelTab> = events.asSharedFlow()

    fun emit(tab: TopLevelTab) {
        events.tryEmit(tab)
    }
}
