package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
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
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding

/**
 * 조식 · 중식 · 석식 세그먼트. 불러오는 동안에는 누를 수 없고 흐려진다.
 *
 * @param onBounds 코치마크가 가리킬 세그먼트 위치.
 */
@Composable
internal fun CafeteriaMealSegments(selected: MealPeriod, enabled: Boolean, onSelect: (MealPeriod) -> Unit, onBounds: (Rect) -> Unit) {
    val colors = hyuabotSegmentedButtonColors()
    val groupLabel = stringResource(R.string.cafeteria_meal_group)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = 8.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack()
            .semantics { contentDescription = groupLabel }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        space = (-1).dp,
    ) {
        MealPeriod.entries.forEachIndexed { index, meal ->
            SegmentedButton(
                selected = meal == selected,
                onClick = { onSelect(meal) },
                shape = SegmentedButtonDefaults.itemShape(index, MealPeriod.entries.size),
                modifier = Modifier.heightIn(min = HyuabotSegmentHeight),
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = { HyuabotSegmentLabel(stringResource(meal.labelRes)) },
            )
        }
    }
}
