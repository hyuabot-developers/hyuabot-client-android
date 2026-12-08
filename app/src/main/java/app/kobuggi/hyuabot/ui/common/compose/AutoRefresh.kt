package app.kobuggi.hyuabot.ui.common.compose

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 화면이 보이는 동안의 주기 갱신. 자동 갱신 · 당겨서 새로고침 · 다시 시도 · FAB가 모두 이 반복 하나를 거친다.
 *
 * - [run]을 시작하면 바로 한 번 받고, 받기가 끝난 시점부터 [intervalMillis]를 잰다.
 * - [requestRefresh]는 받는 중이거나 직전 받기가 끝난 지 [minGapMillis]가 안 됐으면 무시한다.
 *   받으면 바로 받고 카운트다운을 처음부터 다시 잰다.
 * - 받기가 실패해도 반복은 이어진다.
 */
@Stable
class AutoRefreshController(
    val intervalMillis: Long,
    private val minGapMillis: Long = MIN_GAP_MILLIS,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    /** 지금 받는 중인지. FAB 화살표는 이 동안만 돈다. */
    var isFetching by mutableStateOf(false)
        private set

    /** 이번 카운트다운이 시작된 시각([clock] 기준). 받는 중이거나 멈춰 있으면 0. */
    var cycleStartMillis by mutableLongStateOf(0L)
        private set

    /** 다음 자동 갱신 시각([clock] 기준). 받는 중이거나 멈춰 있으면 0. */
    var nextAtMillis by mutableLongStateOf(0L)
        private set

    private val manualRequests = Channel<Unit>(Channel.CONFLATED)
    private var running = false
    private var lastDoneAt: Long? = null

    fun now(): Long = clock()

    /**
     * 수동 새로고침을 요청한다. 받아들였으면 true.
     * [ignoreGap]은 오류 화면의 다시 시도처럼 방금 실패한 직후에도 바로 받아야 할 때 쓴다(받는 중이면 그래도 무시한다).
     */
    fun requestRefresh(ignoreGap: Boolean = false): Boolean {
        if (!running || isFetching) return false
        val done = lastDoneAt
        if (!ignoreGap && done != null && clock() - done < minGapMillis) return false
        return manualRequests.trySend(Unit).isSuccess
    }

    /** 취소될 때까지 [fetch]를 주기적으로 부른다. [fetch]의 인자는 수동 요청으로 받는지 여부. */
    suspend fun run(fetch: suspend (manual: Boolean) -> Unit) {
        manualRequests.tryReceive()
        running = true
        var manual = false
        try {
            while (true) {
                isFetching = true
                cycleStartMillis = 0L
                nextAtMillis = 0L
                try {
                    fetch(manual)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // 실패해도 반복은 이어 간다(다음 주기에 다시 받는다).
                } finally {
                    isFetching = false
                    lastDoneAt = clock()
                }
                val start = clock()
                cycleStartMillis = start
                nextAtMillis = start + intervalMillis
                manual = withTimeoutOrNull(intervalMillis) { manualRequests.receive() } != null
            }
        } finally {
            running = false
            isFetching = false
            cycleStartMillis = 0L
            nextAtMillis = 0L
        }
    }

    companion object {
        const val MIN_GAP_MILLIS = 2_000L
    }
}

/**
 * 보이는 동안(STARTED)만 [fetch]를 주기적으로 부르는 [AutoRefreshController]. 화면을 떠나면 멈추고, 돌아오면 바로 한 번 받는다.
 * [enabled]가 false면(디버그 고정 화면) 반복하지 않는다.
 */
@Composable
fun rememberAutoRefresh(
    intervalMillis: Long,
    enabled: Boolean = true,
    fetch: suspend (manual: Boolean) -> Unit,
): AutoRefreshController {
    val controller = remember(intervalMillis) { AutoRefreshController(intervalMillis) }
    val latestFetch by rememberUpdatedState(fetch)
    if (enabled) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle, controller) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                controller.run { manual -> latestFetch(manual) }
            }
        }
    }
    return controller
}

/**
 * 새로고침 FAB: 다음 자동 갱신까지 줄어드는 링 + 가운데 남은 초. 받는 동안에는 숫자 대신 화살표가 돈다.
 * 색은 페이지 세그먼트 색조([tone])를 따른다. 링 진행도는 그리기 단계에서만 읽고, 초 표시는 FAB 안에서만 다시 그린다.
 * 접근성: 이름은 "새로고침" 하나로 두고 초가 바뀌는 것은 읽지 않는다(남은 시간 틱은 알리지 않는다).
 */
@Composable
fun AutoRefreshFab(
    controller: AutoRefreshController,
    tone: HyuabotSegmentTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = hyuabotSegmentPalette(tone)
    val container by animateColorAsState(palette.selected, label = "autoRefreshContainer")
    val content by animateColorAsState(palette.onSelected, label = "autoRefreshContent")
    val animated = animationsEnabled()
    val progress = remember { Animatable(1f) }
    val fullSeconds = ((controller.intervalMillis + STEP_MILLIS - 1) / STEP_MILLIS).toInt()
    var secondsLeft by remember(controller) { mutableIntStateOf(fullSeconds) }
    LaunchedEffect(controller, animated) {
        snapshotFlow { controller.cycleStartMillis to controller.nextAtMillis }.collectLatest { (start, end) ->
            if (end == 0L) {
                // 받는 동안은 링을 꽉 채워 두고(iOS와 같다), 받기가 끝나면 그때부터 줄인다.
                progress.snapTo(1f)
                return@collectLatest
            }
            val total = (end - start).coerceAtLeast(1L)
            fun remaining() = (end - controller.now()).coerceIn(0L, total)
            if (animated) {
                val left = remaining()
                progress.snapTo(left.toFloat() / total)
                // 링은 시계와 맞아야 하므로 시스템 애니메이션 배율(개발자 옵션 · 절전)을 따르지 않는다.
                withContext(RealTimeMotion) {
                    progress.animateTo(0f, tween(durationMillis = left.toInt(), easing = LinearEasing))
                }
            } else {
                // 애니메이션을 끈 기기: 1초 단위로 줄인다.
                while (true) {
                    val left = remaining()
                    progress.snapTo(left.toFloat() / total)
                    if (left == 0L) break
                    delay(STEP_MILLIS)
                }
            }
        }
    }
    LaunchedEffect(controller) {
        snapshotFlow { controller.nextAtMillis }.collectLatest { end ->
            if (end == 0L) {
                // 받는 동안 미리 꽉 찬 초로 되돌려, 받기가 끝난 첫 프레임에 지난 주기의 숫자(0)가 보이지 않게 한다.
                secondsLeft = fullSeconds
                return@collectLatest
            }
            // 올림한 초(15 → 1)를 초가 바뀌는 순간에 맞춰 바꾼다.
            while (true) {
                val left = (end - controller.now()).coerceAtLeast(0L)
                secondsLeft = ((left + STEP_MILLIS - 1) / STEP_MILLIS).toInt()
                if (left == 0L) break
                delay(left % STEP_MILLIS + if (left % STEP_MILLIS == 0L) STEP_MILLIS else 0L)
            }
        }
    }
    val description = stringResource(R.string.auto_refresh_fab)
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier
            .size(FAB_SIZE)
            // 이름만 붙이고 클릭 동작은 FAB 자신의 것을 그대로 둔다(여기서 clearAndSetSemantics를 쓰면 클릭 동작까지 지워진다).
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        shape = CircleShape,
        containerColor = container,
        contentColor = content,
        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(RING_INSET)
                .drawBehind {
                    val stroke = RING_STROKE.toPx()
                    val inset = stroke / 2
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(inset, inset)
                    drawArc(content.copy(alpha = SPENT_ALPHA), 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    drawArc(content, -90f, 360f * progress.value, false, topLeft, arcSize, style = Stroke(stroke))
                }
                // 매초 바뀌는 숫자는 읽지 않는다.
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (controller.isFetching || controller.nextAtMillis == 0L) {
                RefreshArrow(spinning = controller.isFetching && animated, tint = content)
            } else {
                Text(
                    text = secondsLeft.toString(),
                    color = content,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RefreshArrow(spinning: Boolean, tint: Color) {
    if (spinning) {
        val rotation by rememberInfiniteTransition(label = "autoRefreshSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(SPIN_MILLIS, easing = LinearEasing), RepeatMode.Restart),
            label = "autoRefreshRotation",
        )
        Icon(HyuabotIcons.Refresh, null, Modifier.size(ICON_SIZE).graphicsLayer { rotationZ = rotation }, tint = tint)
    } else {
        Icon(HyuabotIcons.Refresh, null, Modifier.size(ICON_SIZE), tint = tint)
    }
}

/** FAB가 목록 끝을 가리지 않도록 목록 아래에 더하는 여백(56 + 위아래 16). */
val AutoRefreshFabClearance = 88.dp

private val FAB_SIZE = 56.dp
private val ICON_SIZE = 24.dp
private val RING_INSET = 6.dp
private val RING_STROKE = 2.5.dp
private const val SPENT_ALPHA = 0.25f
private const val SPIN_MILLIS = 900
private const val STEP_MILLIS = 1_000L

/** 시스템 애니메이션 배율과 무관하게 실제 시간대로 움직인다. */
private object RealTimeMotion : MotionDurationScale {
    override val scaleFactor: Float = 1f
}
