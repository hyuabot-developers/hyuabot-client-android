package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.MealPeriod

/**
 * 조식 · 중식 · 석식 세그먼트. 불러오는 동안에는 누를 수 없고 흐려진다.
 *
 * @param onBounds 코치마크가 가리킬 세그먼트 위치.
 */
@Composable
internal fun CafeteriaMealSegments(selected: MealPeriod, enabled: Boolean, onSelect: (MealPeriod) -> Unit, onBounds: (Rect) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = SegmentedButtonDefaults.colors(
        activeContainerColor = scheme.primaryContainer,
        activeContentColor = scheme.onPrimaryContainer,
        activeBorderColor = scheme.outline,
        inactiveContainerColor = Color.Transparent,
        inactiveContentColor = scheme.onSurface,
        inactiveBorderColor = scheme.outline,
        disabledActiveContainerColor = Color.Transparent,
        disabledActiveContentColor = scheme.onSurface,
        disabledActiveBorderColor = scheme.outline,
        disabledInactiveContainerColor = Color.Transparent,
        disabledInactiveContentColor = scheme.onSurface,
        disabledInactiveBorderColor = scheme.outline,
    )
    val groupLabel = stringResource(R.string.cafeteria_meal_group)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = 8.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .semantics { contentDescription = groupLabel }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        space = (-1).dp,
    ) {
        MealPeriod.entries.forEachIndexed { index, meal ->
            SegmentedButton(
                selected = meal == selected,
                onClick = { onSelect(meal) },
                shape = SegmentedButtonDefaults.itemShape(index, MealPeriod.entries.size),
                modifier = Modifier.heightIn(min = 40.dp),
                enabled = enabled,
                colors = colors,
                icon = {
                    SegmentedButtonDefaults.Icon(
                        active = meal == selected,
                        activeContent = { Icon(CafeteriaIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                },
                label = {
                    Text(stringResource(meal.labelRes), style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center)
                },
            )
        }
    }
}
