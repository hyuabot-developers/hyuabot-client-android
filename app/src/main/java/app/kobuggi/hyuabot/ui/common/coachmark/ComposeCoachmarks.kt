package app.kobuggi.hyuabot.ui.common.coachmark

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CoachmarkEntryPoint {
    fun userPreferencesRepository(): UserPreferencesRepository
}

private const val OVERLAY_TAG = "coachmark_overlay"

/**
 * Invisible Views that mirror Compose bounds so the View-based coachmark overlay has something to point at.
 * Put [CoachmarkAnchorLayer] in the screen and forward the Compose bounds with [place].
 */
class ComposeCoachmarkAnchors(context: Context, count: Int) {
    val views: List<View> = List(count) { View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO } }
    private var origin = Offset.Zero

    /** [bounds] are in Compose root coordinates (`boundsInRoot()`). */
    fun place(index: Int, bounds: Rect) {
        views.getOrNull(index)?.placeAt(bounds.translate(-origin))
    }

    internal fun updateOrigin(origin: Offset) {
        this.origin = origin
    }
}

@Composable
fun rememberCoachmarkAnchors(count: Int): ComposeCoachmarkAnchors {
    val context = LocalContext.current
    return remember(count) { ComposeCoachmarkAnchors(context, count) }
}

/** Place this under the screen content (first child of a `Box`). It has zero-size children and consumes no touches. */
@Composable
fun CoachmarkAnchorLayer(anchors: ComposeCoachmarkAnchors) {
    AndroidView(
        factory = { context ->
            FrameLayout(context).apply {
                anchors.views.forEach { (it.parent as? ViewGroup)?.removeView(it) }
                anchors.views.forEach { addView(it, FrameLayout.LayoutParams(0, 0)) }
            }
        },
        modifier = Modifier.fillMaxSize().onGloballyPositioned { anchors.updateOrigin(it.positionInRoot()) },
    )
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Shows [steps] once per [key]; the overlay is removed when the screen leaves. */
@Composable
fun ShowCoachmarkOnce(
    key: String,
    delayMillis: Long = 0L,
    awaitReady: suspend () -> Unit = {},
    steps: () -> List<CoachmarkStep>,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val latestSteps = rememberUpdatedState(steps)
    val repository = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, CoachmarkEntryPoint::class.java).userPreferencesRepository()
    }
    LaunchedEffect(key) {
        context.ensureCoachmarkEligibility(repository)
        if (repository.coachmarkSeen(key).first()) return@LaunchedEffect
        awaitReady()
        if (delayMillis > 0) delay(delayMillis)
        withFrameNanos { }
        val activity = context.findActivity() ?: return@LaunchedEffect
        CoachmarkController.show(activity, latestSteps.value(), owner) {
            scope.launch { repository.markCoachmarkSeen(key) }
        }
    }
    DisposableEffect(context) {
        onDispose {
            val root = context.findActivity()?.findViewById<ViewGroup>(android.R.id.content)
            root?.findViewWithTag<View>(OVERLAY_TAG)?.let { root.removeView(it) }
        }
    }
}
