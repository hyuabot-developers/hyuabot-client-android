package app.kobuggi.hyuabot.ui.common.coachmark

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CoachmarkEntryPoint {
    fun userPreferencesRepository(): UserPreferencesRepository
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Compose 화면용 코치마크 호스트. 보이지 않는 앵커 View를 [content]가 알려 주는 세그먼트 bounds에 맞추고,
 * 아직 보지 않았다면 [key] 코치마크를 한 번 띄운다. [steps]는 앵커 제공자를 받아 단계 목록을 만든다.
 */
@Composable
fun CoachmarkHost(
    key: String,
    steps: (anchor: () -> View?) -> List<CoachmarkStep>,
    content: @Composable (onSegmentBounds: (Rect) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val anchor = remember { View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO } }
    var hostOffset by remember { mutableStateOf(Offset.Zero) }
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var shown by remember { mutableStateOf(false) }

    LaunchedEffect(key) {
        val repository = EntryPointAccessors
            .fromApplication(context.applicationContext, CoachmarkEntryPoint::class.java)
            .userPreferencesRepository()
        context.ensureCoachmarkEligibility(repository)
        if (repository.coachmarkSeen(key).first()) return@LaunchedEffect
        val activity = context.findActivity() ?: return@LaunchedEffect
        withFrameNanos { }
        shown = true
        CoachmarkController.show(activity, steps { anchor }, owner) {
            scope.launch { repository.markCoachmarkSeen(key) }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            if (shown) {
                context.findActivity()?.findViewById<ViewGroup>(android.R.id.content)
                    ?.findViewWithTag<View>("coachmark_overlay")
                    ?.let { (it.parent as? ViewGroup)?.removeView(it) }
            }
        }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { hostOffset = it.positionInRoot() }) {
        AndroidView(
            factory = { ctx -> FrameLayout(ctx).apply { addView(anchor, FrameLayout.LayoutParams(0, 0)) } },
            modifier = Modifier.fillMaxSize(),
        )
        content { bounds -> anchor.placeAt(bounds.translate(-hostOffset)) }
    }
}
