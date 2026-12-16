package app.kobuggi.hyuabot.ui.cafeteria

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentPalette
import kotlinx.coroutines.launch

/** 메뉴 행에서 고를 수 있는 제보 하나: 그 종류를 제보하거나, 이미 내가 했으면 거둔다. */
internal data class CafeteriaReportAction(
    val kind: CafeteriaReportKind,
    val withdraw: Boolean,
    @param:StringRes val label: Int,
    val icon: ImageVector,
)

/** 행 하나의 제보 선택지. 카드 행의 TalkBack 동작과 제보 시트가 함께 쓴다. */
internal fun reportActions(row: CafeteriaMenuRow): List<CafeteriaReportAction> {
    val mine = row.report?.mine.orEmpty()
    return CafeteriaReportKind.entries.map { kind ->
        val withdraw = kind in mine
        val label = when (kind) {
            CafeteriaReportKind.SoldOut -> if (withdraw) R.string.cafeteria_report_action_withdraw_soldout else R.string.cafeteria_report_action_soldout
            CafeteriaReportKind.Changed -> if (withdraw) R.string.cafeteria_report_action_withdraw_changed else R.string.cafeteria_report_action_changed
        }
        val icon = when {
            withdraw -> HyuabotIcons.Undo
            kind == CafeteriaReportKind.SoldOut -> HyuabotIcons.Cancel
            else -> HyuabotIcons.Sync
        }
        CafeteriaReportAction(kind, withdraw, label, icon)
    }
}

/** 제보를 보내는 동작: 종류 · 대상 행 · 거두기 여부. */
internal typealias CafeteriaReportSend = (CafeteriaReportKind, CafeteriaMenuReportTarget, Boolean) -> Unit

@Composable
@ReadOnlyComposable
internal fun reportBadgeText(badge: CafeteriaReportBadge): String {
    val resources = LocalResources.current
    val soldOut = badge.kind == CafeteriaReportKind.SoldOut
    return when (badge.style) {
        CafeteriaReportBadge.Style.Confirmed ->
            resources.getString(if (soldOut) R.string.cafeteria_report_soldout_confirmed else R.string.cafeteria_report_changed_confirmed)
        CafeteriaReportBadge.Style.Reported ->
            resources.getString(if (soldOut) R.string.cafeteria_report_soldout_count else R.string.cafeteria_report_changed_count, badge.count ?: 0)
        CafeteriaReportBadge.Style.Pending ->
            resources.getString(if (soldOut) R.string.cafeteria_report_soldout_pending else R.string.cafeteria_report_changed_pending)
    }
}

/** 품절이 공개된 메뉴는 취소선을 긋는다. 아래 제보 줄이 까닭을 함께 알린다. */
internal fun soldOutDecoration(soldOut: Boolean): TextDecoration? = if (soldOut) TextDecoration.LineThrough else null

/** 제보 한 줄 알약: 확인됨은 빨강, 공개된 제보는 주황, 공개 전인 내 제보는 흐린 회색. */
@Composable
internal fun ReportBadge(badge: CafeteriaReportBadge, modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = when (badge.style) {
        CafeteriaReportBadge.Style.Confirmed ->
            if (dark) Color(0xFFF87171).copy(alpha = 0.16f) to Color(0xFFFCA5A5) else Color(0xFFFDE8E8) to Color(0xFFB91C1C)
        CafeteriaReportBadge.Style.Reported ->
            if (dark) Color(0xFFFF9F2E).copy(alpha = 0.16f) to Color(0xFFFFB259) else Color(0xFFFFF1E6) to Color(0xFF9A3412)
        CafeteriaReportBadge.Style.Pending -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
    }
    Box(
        modifier
            .heightIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(fill)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(reportBadgeText(badge), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1)
    }
}

/**
 * 메뉴 제보 FAB. 지금 제보할 수 없으면 회색으로 두되 눌리기는 하고, 누르면 까닭을 말풍선으로 잠깐 보여 준다.
 * TalkBack은 그 까닭을 상태로 읽는다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CafeteriaReportFab(availability: CafeteriaReportAvailability, onOpen: (CafeteriaReportAvailability.Available) -> Unit, modifier: Modifier = Modifier) {
    val reason = availability.unavailableReason()?.let { stringResource(it) }
    val label = stringResource(R.string.cafeteria_report_fab)
    val tooltip = rememberTooltipState()
    val scope = rememberCoroutineScope()
    val palette = hyuabotSegmentPalette(HyuabotSegmentTone.Brand)
    val dark = isSystemInDarkTheme()
    val (container, content) = if (reason == null) {
        palette.selected to palette.onSelected
    } else {
        // 비활성이어도 페이지 위에서 보이도록 흐린 회색 면 + 흰 아이콘(iOS systemGray2).
        (if (dark) Color(0xFF636366) else Color(0xFFAEAEB2)) to Color.White
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(reason ?: label) } },
        state = tooltip,
        modifier = modifier,
    ) {
        FloatingActionButton(
            onClick = {
                if (availability is CafeteriaReportAvailability.Available) onOpen(availability) else scope.launch { tooltip.show() }
            },
            modifier = Modifier
                .size(56.dp)
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    if (reason != null) stateDescription = reason
                },
            shape = CircleShape,
            containerColor = container,
            contentColor = content,
            elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
        ) {
            Icon(HyuabotIcons.Feedback, contentDescription = null, modifier = Modifier.size(24.dp))
        }
    }
}

@StringRes
private fun CafeteriaReportAvailability.unavailableReason(): Int? = when (this) {
    is CafeteriaReportAvailability.Available -> null
    CafeteriaReportAvailability.NotLoaded -> R.string.cafeteria_report_unavailable_loading
    CafeteriaReportAvailability.NotToday -> R.string.cafeteria_report_unavailable_not_today
    CafeteriaReportAvailability.NoOpenMeal -> R.string.cafeteria_report_unavailable_closed
}
