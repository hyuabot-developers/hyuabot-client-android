package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentHeight
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone

/**
 * 조식 · 중식 · 석식 세그먼트. 불러오는 동안에는 누를 수 없고 흐려진다.
 * 메뉴가 없는 식사([emptyMeals])는 고르지 않은 동안 글자를 흐리게 해, 누르기 전에 비었는지 보이게 한다.
 *
 * @param onBounds 코치마크가 가리킬 세그먼트 위치.
 */
@Composable
internal fun CafeteriaMealSegments(
    selected: MealPeriod,
    enabled: Boolean,
    onSelect: (MealPeriod) -> Unit,
    onBounds: (Rect) -> Unit,
    emptyMeals: Set<MealPeriod> = emptySet(),
) {
    val colors = hyuabotSegmentedButtonColors(HyuabotSegmentTone.Brand)
    val groupLabel = stringResource(R.string.cafeteria_meal_group)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = 8.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack(HyuabotSegmentTone.Brand)
            .semantics { contentDescription = groupLabel }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        space = (-1).dp,
    ) {
        MealPeriod.entries.forEach { meal ->
            SegmentedButton(
                selected = meal == selected,
                onClick = { onSelect(meal) },
                shape = HyuabotSegmentShape,
                modifier = Modifier.heightIn(min = HyuabotSegmentHeight),
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = {
                    val dim = meal != selected && meal in emptyMeals
                    Box(Modifier.alpha(if (dim) 0.45f else 1f)) { HyuabotSegmentLabel(stringResource(meal.labelRes)) }
                },
            )
        }
    }
}
