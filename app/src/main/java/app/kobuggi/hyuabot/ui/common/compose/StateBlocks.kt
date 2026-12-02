package app.kobuggi.hyuabot.ui.common.compose

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ───────────────────────── 움직임 줄이기 ─────────────────────────

/** 시스템 '애니메이터 지속 시간 배율' (개발자 옵션 · 접근성 > 애니메이션 제거). 0이면 움직임을 끈다. */
@Composable
fun animatorDurationScale(): Float {
    val context = LocalContext.current
    return remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }.getOrDefault(1f)
    }
}

/** 반복 애니메이션(펄스 · 핑)을 돌려도 되는지. 미리보기에서도 멈춘다. */
@Composable
fun animationsEnabled(): Boolean = !LocalInspectionMode.current && animatorDurationScale() != 0f

// ───────────────────────── 로딩 스켈레톤 ─────────────────────────

private object Opaque : State<Float> {
    override val value: Float = 1f
}

/**
 * 스켈레톤 반짝임: 투명도 1 ↔ 0.55를 [durationMillis]마다 오간다. 움직임을 끄면 1로 멈춘다.
 * 값을 [State]로 돌려주므로 [skeletonPulse]로 그리기 단계에서만 읽어, 프레임마다 다시 구성하지 않는다.
 */
@Composable
fun rememberSkeletonPulse(durationMillis: Int = 700, startOffsetMillis: Int = 0): State<Float> {
    if (!animationsEnabled()) return Opaque
    return rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(tween(durationMillis), RepeatMode.Reverse, StartOffset(startOffsetMillis)),
        label = "skeletonAlpha",
    )
}

/** [rememberSkeletonPulse]의 투명도를 그리기 단계에서 적용한다. */
fun Modifier.skeletonPulse(alpha: State<Float>): Modifier = graphicsLayer { this.alpha = alpha.value }

// ───────────────────────── 글자 ─────────────────────────

/** 카드 밖 섹션 머리 글자: 13/18 굵게 · 자간 0.26 (= 0.02em). */
@Composable
@ReadOnlyComposable
fun sectionHeaderStyle(): TextStyle =
    MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.26.sp)

/**
 * 카드 묶음 사이의 보이지 않는 섹션 이름.
 * 화면에는 제목을 그리지 않고 [gap](기본 16) 높이의 빈 칸만 둔다: 카드끼리는 간격으로만 구분한다.
 * TalkBack에는 [title]을 제목(heading)으로 읽혀, 제목 단위로 건너뛰는 탐색은 그대로 쓸 수 있다.
 */
@Composable
fun SectionHeading(title: String, modifier: Modifier = Modifier, gap: Dp = 16.dp) {
    Spacer(
        modifier
            .fillMaxWidth()
            .height(gap)
            .semantics {
                heading()
                contentDescription = title
            },
    )
}

// ───────────────────────── 빈 상태 · 오류 ─────────────────────────

/**
 * 가운데 안내 블록: 아이콘 48(iconTertiary) → [titleGap] → 제목 17/22 B → [bodyGap] → 설명 15/20 → [actionGap] → 외곽선 버튼 40.
 * [illustration]을 주면 아이콘 대신 캐릭터 그림([MascotImage])을 그리고, 그림 아래 투명 여백만큼 [titleGap]을 줄인다.
 * 바깥 여백은 [modifier]로 준다. [actionLabel]이 없으면 버튼을 그리지 않는다.
 */
@Composable
fun MessageBlock(
    icon: ImageVector,
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    titleGap: Dp = 16.dp,
    bodyGap: Dp = 4.dp,
    actionGap: Dp = 20.dp,
    fullLine: Boolean = false,
    @DrawableRes illustration: Int? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val titleStyle = MaterialTheme.typography.titleMedium
    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp)
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (illustration != null) {
            MascotImage(illustration)
        } else {
            Icon(icon, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(48.dp))
        }
        Text(
            title,
            style = if (fullLine) titleStyle.fullLine() else titleStyle,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = if (illustration != null) (titleGap - MascotBottomTrim).coerceAtLeast(0.dp) else titleGap).semantics { heading() },
        )
        if (body != null) {
            Text(
                body,
                style = if (fullLine) bodyStyle.fullLine() else bodyStyle,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = bodyGap),
            )
        }
        if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.padding(top = actionGap).heightIn(min = 40.dp),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, scheme.outline),
                contentPadding = PaddingValues(horizontal = 24.dp),
            ) {
                val label = MaterialTheme.typography.labelLarge
                Text(actionLabel, style = if (fullLine) label.fullLine() else label, color = scheme.primary)
            }
        }
    }
}

/** 캐릭터 그림 아래의 투명 여백. 레이아웃 높이에서 이만큼 잘라 다음 요소와의 간격을 맞춘다. */
private val MascotBottomTrim = 12.dp

/** 캐릭터 원본을 160 정사각형에 균일 스케일로 그린다. 그림 아래 투명 여백([MascotBottomTrim])만큼 레이아웃 높이를 줄인다. */
@Composable
internal fun MascotImage(@DrawableRes id: Int, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier.size(160.dp).layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val trimmed = (placeable.height - MascotBottomTrim.roundToPx()).coerceAtLeast(0)
            layout(placeable.width, trimmed) { placeable.place(0, 0) }
        },
    )
}
