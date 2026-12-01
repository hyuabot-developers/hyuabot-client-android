package app.kobuggi.hyuabot.ui.common.coachmark

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Compose 화면용 코치마크 자리 표시 뷰 모음. 코치마크는 View를 가리키므로, Compose 요소의 위치를 [place]로 알려 주면
 * [AnchorHost]가 올려 둔 보이지 않는 뷰가 그 자리로 옮겨 간다.
 */
class AnchorViews<K : Any>(private val keys: List<K>) {
    internal val views = mutableMapOf<K, View>()
    internal var coordinates: LayoutCoordinates? = null

    fun view(key: K): View? = views[key]

    /** [bounds]는 Compose 루트 좌표. 호스트 뷰의 원점을 빼서 호스트 기준으로 맞춘다. */
    fun place(key: K, bounds: Rect) {
        val origin = coordinates?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        views[key]?.placeAt(bounds.translate(-origin))
    }

    internal fun create(context: Context): FrameLayout = FrameLayout(context).also { root ->
        keys.forEach { key ->
            val view = View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            views[key] = view
            root.addView(view, FrameLayout.LayoutParams(0, 0))
        }
    }
}

@Composable
fun <K : Any> rememberAnchorViews(keys: List<K>): AnchorViews<K> = remember { AnchorViews(keys) }

/** 보이지 않는 앵커 뷰를 담는 호스트. 화면 내용보다 먼저(아래에) 그려 터치를 가로채지 않게 한다. */
@Composable
fun <K : Any> AnchorHost(anchors: AnchorViews<K>, modifier: Modifier = Modifier.fillMaxSize()) {
    AndroidView(
        factory = { anchors.create(it) },
        modifier = modifier.onGloballyPositioned { anchors.coordinates = it },
    )
}

/**
 * [showCoachmarkOnce]의 Compose 버전. 한 번도 안 봤을 때만 [steps]를 보여 주고, 끝나면 본 것으로 기록한다.
 * 화면([owner])이 멈추면(다른 화면으로 넘어가면) 오버레이를 걷는다. Fragment 뷰가 파괴되던 때와 같은 동작이다.
 */
suspend fun showCoachmarkOnceFrom(
    activity: Activity,
    owner: LifecycleOwner,
    scope: CoroutineScope,
    repository: UserPreferencesRepository,
    key: String,
    steps: () -> List<CoachmarkStep>,
) {
    activity.ensureCoachmarkEligibility(repository)
    if (repository.coachmarkSeen(key).first()) return
    withFrameNanos { }
    if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
    val proxy = object : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }
    proxy.registry.currentState = Lifecycle.State.STARTED
    val observer = object : LifecycleEventObserver {
        override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
            if (event == Lifecycle.Event.ON_STOP) {
                proxy.registry.currentState = Lifecycle.State.DESTROYED
                owner.lifecycle.removeObserver(this)
            }
        }
    }
    owner.lifecycle.addObserver(observer)
    CoachmarkController.show(activity, steps(), proxy) {
        owner.lifecycle.removeObserver(observer)
        scope.launch { repository.markCoachmarkSeen(key) }
    }
}
