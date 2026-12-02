package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import java.time.LocalDate

// 메뉴 카드 자리에 대신 그리는 빈 상태 · 오류 · 불러오는 중.

/** 고른 식사(또는 그날 전체)에 메뉴가 없을 때. 버튼은 메뉴가 있는 다른 식사나 다음 날로 옮긴다. */
@Composable
internal fun CafeteriaEmptyBlock(
    empty: CafeteriaEmptyState,
    date: LocalDate,
    mealTitle: String,
    onSelectMeal: (MealPeriod) -> Unit,
    onPickDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (title, body, action) = when (empty) {
        is CafeteriaEmptyState.NoMenusForMeal -> Triple<String, String?, String>(
            stringResource(R.string.cafeteria_empty_meal_title, mealTitle),
            stringResource(R.string.cafeteria_empty_meal_body, mealTitle),
            stringResource(R.string.cafeteria_empty_meal_action, stringResource(empty.alternative.labelRes)),
        )
        CafeteriaEmptyState.NoMenusForDay -> Triple(
            stringResource(R.string.cafeteria_empty_day_title),
            null,
            stringResource(R.string.cafeteria_empty_day_action),
        )
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        MessageBlock(
            icon = CafeteriaIcons.ForkKnife,
            illustration = R.drawable.mascot_empty,
            title = title,
            body = body,
            actionLabel = action,
            onAction = {
                when (empty) {
                    is CafeteriaEmptyState.NoMenusForMeal -> onSelectMeal(empty.alternative)
                    CafeteriaEmptyState.NoMenusForDay -> onPickDate(date.plusDays(1))
                }
            },
            modifier = Modifier.padding(horizontal = 32.dp),
            actionGap = if (body == null) 12.dp else 20.dp,
        )
    }
}

/** 받아 둔 값도 없이 불러오기에 실패했을 때. TalkBack이 바로 알린다. */
@Composable
internal fun CafeteriaFailedBlock(onRetry: () -> Unit) {
    MessageBlock(
        icon = CafeteriaIcons.WifiOff,
        illustration = R.drawable.mascot_error,
        title = stringResource(R.string.cafeteria_error_title),
        body = stringResource(R.string.cafeteria_error_body),
        actionLabel = stringResource(R.string.cafeteria_retry),
        onAction = onRetry,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** 메뉴 카드 모양 스켈레톤 두 장. 두 번째 카드는 100ms 늦게 깜빡인다. */
@Composable
internal fun CafeteriaLoadingCards() {
    val label = stringResource(R.string.cafeteria_loading_a11y)
    Column(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = label
            liveRegion = LiveRegionMode.Polite
        },
    ) {
        repeat(2) { index -> SkeletonCard(startOffsetMillis = index * 100) }
    }
}

@Composable
private fun SkeletonCard(startOffsetMillis: Int) {
    val scheme = MaterialTheme.colorScheme
    val pulse = rememberSkeletonPulse(durationMillis = 1_600, startOffsetMillis = startOffsetMillis)
    val bar = Modifier.clip(RoundedCornerShape(6.dp)).background(scheme.outlineVariant)
    Column(
        modifier = Modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(CafeteriaCardRadius))
            .background(scheme.surfaceContainerLow)
            .skeletonPulse(pulse),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(bar.fillMaxWidth(0.42f).height(18.dp))
            Box(bar.fillMaxWidth(0.58f).height(14.dp))
        }
        repeat(3) {
            HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = scheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(bar.fillMaxWidth(0.36f).height(16.dp))
                    Box(bar.fillMaxWidth(0.5f).height(12.dp))
                }
                Box(bar.size(width = 52.dp, height = 16.dp))
            }
        }
    }
}
