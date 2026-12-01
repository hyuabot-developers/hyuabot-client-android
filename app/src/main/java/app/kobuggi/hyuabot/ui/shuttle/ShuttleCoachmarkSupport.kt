package app.kobuggi.hyuabot.ui.shuttle

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkController
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.ensureCoachmarkEligibility
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface ShuttleCoachmarkEntryPoint {
    fun userPreferencesRepository(): UserPreferencesRepository
}

internal tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

/**
 * Invisible Views kept over the Compose screen at the bounds Compose reports, so the View-based coachmark overlay
 * has something to point at. Bounds arrive in Compose root coordinates; [origin] is this layer's own root position.
 */
internal class ShuttleAnchorLayer(context: Context, count: Int) {
    var origin: Offset = Offset.Zero
    val anchors: List<View> = List(count) {
        View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    }
    val root: FrameLayout = FrameLayout(context).apply {
        anchors.forEach { addView(it, FrameLayout.LayoutParams(0, 0)) }
    }

    fun place(index: Int, bounds: Rect) {
        anchors.getOrNull(index)?.placeAt(bounds.translate(-origin))
    }
}

@Composable
internal fun rememberShuttleAnchorLayer(count: Int): ShuttleAnchorLayer {
    val context = LocalContext.current
    return remember(count) { ShuttleAnchorLayer(context, count) }
}

@Composable
internal fun ShuttleAnchorLayerView(layer: ShuttleAnchorLayer) {
    AndroidView(
        factory = {
            (layer.root.parent as? ViewGroup)?.removeView(layer.root)
            layer.root
        },
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { layer.origin = it.positionInRoot() },
    )
}

private class CoachmarkHostOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
    override val lifecycle: Lifecycle get() = registry

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

/** Compose counterpart of `Fragment.showCoachmarkOnce`: shows [steps] once per [key]; removed when this leaves composition. */
@Composable
internal fun ShuttleCoachmarkOnce(key: String, steps: () -> List<CoachmarkStep>) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val currentSteps by rememberUpdatedState(steps)
    val owner = remember { CoachmarkHostOwner() }
    DisposableEffect(owner) { onDispose { owner.destroy() } }
    LaunchedEffect(key) {
        val repository = EntryPointAccessors
            .fromApplication(context.applicationContext, ShuttleCoachmarkEntryPoint::class.java)
            .userPreferencesRepository()
        context.ensureCoachmarkEligibility(repository)
        if (repository.coachmarkSeen(key).first()) return@LaunchedEffect
        view.post {
            if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) return@post
            val activity = context.findHostActivity() ?: return@post
            CoachmarkController.show(activity, currentSteps(), owner) {
                scope.launch { repository.markCoachmarkSeen(key) }
            }
        }
    }
}
