package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors

/** 이 글자 배율부터 식당 이름을 두 줄까지 허용한다. */
private const val FONT_SCALE_LARGE = 1.3f

/**
 * 식당 하나의 한 끼 메뉴 카드: 이름 · 운영 시간 · 상태 배지 머리 + 메뉴 행.
 * 머리는 TalkBack 제목으로 '식당 식사, 시간, 상태'를 한 번에 읽는다.
 * [onInfo]는 식당 번호를 받는다: 목록이 카드마다 새 람다를 만들지 않아 1분 시계가 돌아도 같은 카드는 다시 그리지 않는다.
 */
@Composable
internal fun CafeteriaMenuCard(
    card: CafeteriaCard,
    mealTitle: String,
    topGap: Dp,
    onInfo: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onReportRow: (CafeteriaMenuReportTarget) -> Unit = {},
    onSend: CafeteriaReportSend = { _, _, _ -> },
    onPhoto: CafeteriaPhotoOpen = { _, _ -> },
) {
    val scheme = MaterialTheme.colorScheme
    val name = stringResource(cafeteriaNameRes(card.seq))
    val title = stringResource(R.string.cafeteria_card_title_a11y, name, mealTitle)
    val timeText = card.timeText ?: stringResource(R.string.cafeteria_time_unknown)
    val statusText = card.status?.let { stringResource(statusLabelRes(it)) }
    val heading = listOfNotNull(title, timeText, statusText).joinToString(", ")
    val infoLabel = stringResource(R.string.cafeteria_info_a11y, name)
    val large = LocalDensity.current.fontScale >= FONT_SCALE_LARGE
    Column(
        modifier = modifier
            .padding(start = CafeteriaGutter, end = CafeteriaGutter, top = topGap)
            .fillMaxWidth()
            .clip(RoundedCornerShape(CafeteriaCardRadius))
            .background(scheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    heading()
                    contentDescription = heading
                },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    name,
                    // 식당 이름은 카드 안의 보조 머리(15/20 B): 주인공인 메뉴 이름(16 B)보다 한 단계 작게 둔다.
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = if (large) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TimeLine(timeText, card.status)
            }
            IconButton(onClick = { onInfo(card.seq) }, modifier = Modifier.requiredSize(CafeteriaTouch).semantics { contentDescription = infoLabel }) {
                Icon(HyuabotIcons.Info, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        }
        card.rows.forEach { row ->
            HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 1.dp, color = scheme.outlineVariant)
            MenuRow(row, onReportRow, onSend, onPhoto)
        }
    }
}

/** 운영 시간 + 상태 배지. 좁거나 글자가 크면 배지가 다음 줄로 내려간다. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeLine(timeText: String, status: CafeteriaCardStatus?) {
    FlowRow(
        modifier = Modifier.heightIn(min = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            timeText,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR_NUMBERS),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        status?.let { StatusBadge(it) }
    }
}

/** 운영 상태 알약. 운영 중은 강조색 점, 곧 마감은 오류색 점, 나머지는 점 없이 흐린 글자. 정보 시트도 쓴다. */
@Composable
internal fun StatusBadge(status: CafeteriaCardStatus, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalHyuabotColors.current
    val (dot, text) = when (status) {
        CafeteriaCardStatus.Open -> colors.accent to colors.accentText
        CafeteriaCardStatus.ClosingSoon -> scheme.error to scheme.error
        CafeteriaCardStatus.BeforeOpen, CafeteriaCardStatus.Closed -> null to scheme.onSurfaceVariant
    }
    Row(
        modifier = modifier
            .heightIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(scheme.surface)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dot != null) Box(Modifier.size(6.dp).clip(CircleShape).background(dot))
        Text(
            stringResource(statusLabelRes(status)),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = text,
            maxLines = 1,
        )
    }
}

/**
 * 메뉴 한 행: (천원의 아침밥 태그) · 대표 메뉴 · 반찬 · 가격 · 제보 줄, 사진이 있으면 오른쪽에 사진. TalkBack은 한 문장으로 읽는다.
 * 가격은 사진이 있든 없든 같은 자리에 온다.
 * 제보할 수 있는 행은 길게 누르면 그 행을 펼친 제보 시트를 열고, TalkBack에는 제보 동작을 붙인다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuRow(
    row: CafeteriaMenuRow,
    onReportRow: (CafeteriaMenuReportTarget) -> Unit,
    onSend: CafeteriaReportSend,
    onPhoto: CafeteriaPhotoOpen,
) {
    val scheme = MaterialTheme.colorScheme
    val badges = CafeteriaReportLogic.badges(row.report)
    val badgeTexts = badges.map { reportBadgeText(it) }
    val spoken = (listOf(row.spoken()) + badgeTexts).joinToString(", ")
    val soldOut = CafeteriaReportLogic.isSoldOut(row.report)
    val decoration = soldOutDecoration(soldOut)
    val target = row.target?.takeIf { row.canReport }
    val resources = LocalResources.current
    val reportActions = target?.let { reportActions(row) }.orEmpty()
    val openReport by rememberUpdatedState(onReportRow)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (target != null) Modifier.pointerInput(target) { detectTapGestures(onLongPress = { openReport(target) }) } else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = spoken
                val photoActions = listOfNotNull(
                    row.photoUrl?.let { url ->
                        CustomAccessibilityAction(resources.getString(R.string.cafeteria_photo_open)) {
                            onPhoto(url, row.main)
                            true
                        }
                    },
                )
                val sendActions = target?.let { reported ->
                    reportActions.map { action ->
                        CustomAccessibilityAction(resources.getString(action.label)) {
                            onSend(action.kind, reported, action.withdraw)
                            true
                        }
                    }
                }.orEmpty()
                if (photoActions.isNotEmpty() || sendActions.isNotEmpty()) customActions = photoActions + sendActions
            },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            row.tag?.let { MenuTag(it) }
            Text(
                row.main,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, textDecoration = decoration),
                color = if (soldOut) scheme.onSurfaceVariant else Color.Unspecified,
            )
            row.sides?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall.copy(textDecoration = decoration),
                    color = scheme.onSurfaceVariant,
                    // 사진이 글자 폭을 줄이므로 한 줄을 더 준다.
                    maxLines = if (row.photoUrl == null) 2 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            row.price?.let {
                Text(it, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = TABULAR_NUMBERS), maxLines = 1)
            }
            if (badges.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    badges.forEach { ReportBadge(it) }
                }
            }
        }
        row.photoUrl?.let { url -> CafeteriaMenuPhoto(url, dimmed = soldOut, onOpen = { onPhoto(url, row.main) }) }
    }
}

@Composable
private fun MenuTag(tag: String) {
    Box(
        Modifier
            .heightIn(min = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(LocalHyuabotColors.current.brandTint)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(tag, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
    }
}
