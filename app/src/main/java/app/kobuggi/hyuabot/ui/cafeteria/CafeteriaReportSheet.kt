package app.kobuggi.hyuabot.ui.cafeteria

import app.kobuggi.hyuabot.ui.common.compose.sheetHandleLabel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentPalette
import app.kobuggi.hyuabot.ui.common.compose.sheetTitle
import kotlinx.coroutines.launch

private val SheetGutter = 20.dp

/**
 * 메뉴 제보 시트: 지금 운영 중인 식사의 메뉴를 식당 · 식사별로 묶어 보여 준다.
 * 메뉴를 누르면 그 자리에서 선택지(품절 · 메뉴 다름, 내 제보면 취소)가 펼쳐지고, 한 번에 한 행만 펼친다.
 * 선택지를 누르면 시트를 닫은 뒤 [onSend]를 부른다.
 *
 * @param groups 지금 값. 시트가 열린 동안 제보가 바뀌면 함께 바뀐다.
 * @param initial 처음 펼쳐 둘 행(카드 행을 길게 눌러 열었을 때).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CafeteriaReportSheet(
    groups: List<CafeteriaReportGroup>,
    initial: CafeteriaMenuReportTarget?,
    onSend: CafeteriaReportSend,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(initial) }

    // 시트가 닫히는 동안 한 번 더 눌러 두 번 보내지 않게 한다.
    var picked by remember { mutableStateOf(false) }
    val title = stringResource(R.string.cafeteria_report_sheet_title)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = scheme.surfaceContainer,
        tonalElevation = 0.dp,
        dragHandle = { Box(Modifier.sheetHandleLabel().padding(top = 12.dp, bottom = 4.dp).size(width = 32.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(scheme.outline)) },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = SheetGutter)
                .semantics { paneTitle = title },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = SheetGutter, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.sheetTitle, modifier = Modifier.weight(1f).semantics { heading() })
                val close = stringResource(R.string.cafeteria_sheet_close)
                IconButton(
                    onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } },
                    modifier = Modifier.size(CafeteriaTouch).semantics { contentDescription = close },
                ) {
                    Icon(HyuabotIcons.Close, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
            groups.forEach { group ->
                Spacer(Modifier.height(12.dp))
                ReportGroup(
                    group = group,
                    expanded = expanded,
                    onToggle = { target -> expanded = if (expanded == target) null else target },
                    onPick = { kind, target, withdraw ->
                        if (picked) return@ReportGroup
                        picked = true
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            onDismiss()
                            onSend(kind, target, withdraw)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ReportGroup(
    group: CafeteriaReportGroup,
    expanded: CafeteriaMenuReportTarget?,
    onToggle: (CafeteriaMenuReportTarget) -> Unit,
    onPick: CafeteriaReportSend,
) {
    val scheme = MaterialTheme.colorScheme
    val name = stringResource(cafeteriaNameRes(group.cafeteriaId))
    val overline = listOfNotNull(name, stringResource(group.meal.labelRes), group.timeText).joinToString(" · ")
    Column(
        Modifier
            .padding(horizontal = SheetGutter)
            .fillMaxWidth()
            .clip(RoundedCornerShape(CafeteriaCardRadius))
            .background(scheme.surfaceContainerLowest),
    ) {
        Text(
            overline,
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp),
        )
        group.rows.forEachIndexed { index, row ->
            val target = row.target ?: return@forEachIndexed
            if (index > 0) HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = scheme.outlineVariant)
            ReportRow(name, row, target, expanded == target, onToggle, onPick)
        }
    }
}

@Composable
private fun ReportRow(
    cafeteria: String,
    row: CafeteriaMenuRow,
    target: CafeteriaMenuReportTarget,
    isExpanded: Boolean,
    onToggle: (CafeteriaMenuReportTarget) -> Unit,
    onPick: CafeteriaReportSend,
) {
    val scheme = MaterialTheme.colorScheme
    val resources = LocalResources.current
    val badges = CafeteriaReportLogic.badges(row.report).map { reportBadgeText(it) }
    val soldOut = CafeteriaReportLogic.isSoldOut(row.report)
    val actions = reportActions(row)
    val detail = (listOfNotNull(row.sides) + badges).filter { it.isNotEmpty() }.joinToString(SIDE_SEPARATOR)
    val spoken = (listOf(cafeteria, row.main) + listOfNotNull(row.sides?.replace(SIDE_SEPARATOR, ", ")) + badges).joinToString(", ")
    val state = stringResource(if (isExpanded) R.string.cafeteria_report_expanded else R.string.cafeteria_report_collapsed)
    val chevron by animateFloatAsState(if (isExpanded) 180f else 0f, label = "reportChevron")
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CafeteriaTouch)
                .clickable(role = Role.Button) { onToggle(target) }
                .semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    stateDescription = state
                    customActions = actions.map { action ->
                        CustomAccessibilityAction(resources.getString(action.label)) {
                            onPick(action.kind, target, action.withdraw)
                            true
                        }
                    }
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    row.main,
                    style = MaterialTheme.typography.titleSmall.copy(textDecoration = soldOutDecoration(soldOut)),
                    color = if (soldOut) scheme.onSurfaceVariant else Color.Unspecified,
                )
                if (detail.isNotEmpty()) {
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(
                HyuabotIcons.ExpandMore,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp).rotate(chevron),
            )
        }
        AnimatedVisibility(visible = isExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                actions.forEach { action ->
                    ReportOption(action, Modifier.weight(1f)) { onPick(action.kind, target, action.withdraw) }
                }
            }
        }
    }
}

/** 펼친 행의 선택지 버튼. 거두기는 빨간 글자에 흐린 면, 제보는 페이지 색조의 옅은 면. */
@Composable
private fun ReportOption(action: CafeteriaReportAction, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val palette = hyuabotSegmentPalette(HyuabotSegmentTone.Brand)
    val (fill, ink) = if (action.withdraw) scheme.surfaceContainerHighest to scheme.error else palette.track to palette.selected
    Row(
        modifier = modifier
            .heightIn(min = CafeteriaTouch)
            .clip(RoundedCornerShape(12.dp))
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(action.icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(
            stringResource(action.label),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
