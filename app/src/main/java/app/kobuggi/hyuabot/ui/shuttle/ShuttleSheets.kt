package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.BusSheet
import app.kobuggi.hyuabot.ui.bus.BusSheetCard
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentHeight
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.home.HomeSubwayTransferDestination

// 셔틀 시트 6종(DevShuttle4) 중 설정 · 도움말과 시트들이 함께 쓰는 조각. 호스트(ShuttleRealtimeDestination)와 화면이 정한 최종 매개변수 목록이다.
// 모두 틀은 [BusSheet](위 모서리 28 · surfaceContainer · 핸들 · 머리 56)를 쓴다. 시트 안 묶음은 `BusSheetCard`(sheetCard · r16).
// 정류장 정보 · 정류장 위치 시트는 ShuttleStopSheets.kt, 차량별 시간표 · 알림 시트는 ShuttleTripSheets.kt에 있다.

/** 설정 시트가 부르는 동작. 값은 DataStore에 저장되고 [ShuttleSettings]로 다시 내려온다. */
internal data class ShuttleSettingsActions(
    /** 정렬: true = 출발 순서, false = 방면별. */
    val onOrderMode: (Boolean) -> Unit,
    /** 크게 보여 줄 시간: true = 출발 시각, false = 남은 시간. */
    val onShowDeparture: (Boolean) -> Unit,
    val onShowPresence: (Boolean) -> Unit,
    val onShowSubway: (Boolean) -> Unit,
    val onShowBus: (Boolean) -> Unit,
    val onSubwayDestination: (HomeSubwayTransferDestination) -> Unit,
    val onShowAlt: (Boolean) -> Unit,
)

// ───────────────────────── 공통 조각 ─────────────────────────

/** 섹션 머리: 13/18 B · 좌우 4. 첫 섹션은 위 0, 나머지는 위 [top]. */
@Composable
internal fun ShuttleSectionHeader(text: String, first: Boolean = false, top: Dp = 12.dp) {
    Text(
        text,
        style = sectionHeaderStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(top = if (first) 0.dp else top, start = 4.dp, bottom = if (first) 8.dp else 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun ShuttleRowText(title: String, body: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        if (body != null) Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 스위치 행: 최소 64 · 패딩 10/16 · 행 전체가 토글. 꺼지면 투명도 .45(DevShuttle4 공통 규칙). */
@Composable
internal fun ShuttleSwitchRow(
    title: String,
    body: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShuttleRowText(title, body, Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            thumbContent = if (checked) {
                { Icon(HyuabotIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else {
                null
            },
            colors = SwitchDefaults.colors(
                checkedTrackColor = scheme.primary,
                checkedThumbColor = scheme.onPrimary,
                checkedIconColor = scheme.primary,
                checkedBorderColor = scheme.primary,
                uncheckedTrackColor = scheme.surfaceContainerHighest,
                uncheckedThumbColor = scheme.outline,
                uncheckedBorderColor = scheme.outline,
            ),
        )
    }
}

@Composable
internal fun ShuttleRowDivider() {
    HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * 시트 세그먼트: 다른 페이지(버스 · 전철)의 세그먼트와 같은 칸 · 라벨 · 여백(체크 아이콘 없음). 큰 글꼴이면 라벨 2줄까지 늘어난다.
 * [itemPadding]은 칸 안쪽 좌우 여백(기본 4).
 */
@Composable
internal fun <T> ShuttleSheetSegments(
    items: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelOf: @Composable (T) -> String,
    groupLabel: String,
    modifier: Modifier = Modifier,
    itemPadding: Dp = 4.dp,
) {
    val colors = hyuabotSegmentedButtonColors()
    val large = isLargeFont()
    SingleChoiceSegmentedButtonRow(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .hyuabotSegmentTrack()
            .semantics { contentDescription = groupLabel },
        space = (-1).dp,
    ) {
        items.forEach { item ->
            SegmentedButton(
                selected = item == selected,
                onClick = { onSelect(item) },
                shape = HyuabotSegmentShape,
                modifier = if (large) Modifier.fillMaxHeight().heightIn(min = HyuabotSegmentHeight) else Modifier.height(HyuabotSegmentHeight),
                colors = colors,
                contentPadding = PaddingValues(horizontal = itemPadding),
                icon = {},
                label = { HyuabotSegmentLabel(labelOf(item)) },
            )
        }
    }
}

/** 시트 안 전체 폭 FilledTonalButton: 높이 [height] · 완전 둥금 · 16/20 B + 아이콘 18. */
@Composable
internal fun ShuttleTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    height: Dp = 50.dp,
) {
    val scheme = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        shape = RoundedCornerShape(height / 2),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center)
    }
}

// ───────────────────────── 설정 ─────────────────────────

/**
 * 셔틀 설정 시트(보드 ShuttleSettings): 보기 · 환승 정보 · 다른 교통편 묶음과 [도움말] [문의하기].
 * 값을 바꾸면 [actions]를 부르고, 화면은 [settings]가 바뀌는 대로 다시 그린다.
 *
 * @param onHelp [도움말]: 호스트가 [ShuttleHelpSheet]로 바꿔 연다.
 * @param onInquiry [문의하기]: 호스트가 시트를 닫고 문의 화면(진입점 shuttle)으로 이동한다.
 */
@Composable
internal fun ShuttleSettingsSheet(
    settings: ShuttleSettings,
    actions: ShuttleSettingsActions,
    onHelp: () -> Unit,
    onInquiry: () -> Unit,
    onDismiss: () -> Unit,
) {
    BusSheet(title = stringResource(R.string.shuttle_c_settings_title), onDismiss = onDismiss) {
        BusSheetCard {
            SegmentRow(
                title = stringResource(R.string.shuttle_c_set_sort),
                items = listOf(false, true),
                selected = settings.orderMode,
                labelOf = { stringResource(if (it) R.string.shuttle_c_set_sort_order else R.string.shuttle_c_set_sort_dest) },
                onSelect = actions.onOrderMode,
            )
            ShuttleRowDivider()
            SegmentRow(
                title = stringResource(R.string.shuttle_c_set_big),
                items = listOf(false, true),
                selected = settings.showDeparture,
                labelOf = { stringResource(if (it) R.string.shuttle_c_set_big_departure else R.string.shuttle_c_set_big_remaining) },
                onSelect = actions.onShowDeparture,
            )
            ShuttleRowDivider()
            ShuttleSwitchRow(
                stringResource(R.string.shuttle_c_set_presence),
                stringResource(R.string.shuttle_c_set_presence_body),
                settings.showPresence,
                actions.onShowPresence,
            )
        }
        BusSheetCard(Modifier.padding(top = 12.dp)) {
            ShuttleSwitchRow(
                stringResource(R.string.shuttle_c_set_subway),
                stringResource(R.string.shuttle_c_set_subway_body),
                settings.showSubway,
                actions.onShowSubway,
            )
            ShuttleRowDivider()
            ShuttleSwitchRow(
                stringResource(R.string.shuttle_c_set_bus50),
                stringResource(R.string.shuttle_c_set_bus50_body),
                settings.showBus,
                actions.onShowBus,
            )
            ShuttleRowDivider()
            SubwayDestinationRow(settings.showSubway, settings.subwayDestination, actions.onSubwayDestination)
        }
        BusSheetCard(Modifier.padding(top = 12.dp)) {
            ShuttleSwitchRow(
                stringResource(R.string.shuttle_c_set_alt),
                stringResource(R.string.shuttle_c_set_alt_body),
                settings.showAlt,
                actions.onShowAlt,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShuttleTonalButton(stringResource(R.string.shuttle_c_set_help), onHelp, Modifier.weight(1f), HyuabotIcons.Help, height = 48.dp)
            ShuttleTonalButton(stringResource(R.string.shuttle_c_set_inquiry), onInquiry, Modifier.weight(1f), HyuabotIcons.ChatBubble, height = 48.dp)
        }
    }
}

/** 세로로 쌓은 행: 라벨 16/20 B → 8 → 세그먼트. 패딩 10/16/12. */
@Composable
private fun <T> SegmentRow(title: String, items: List<T>, selected: T, labelOf: @Composable (T) -> String, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(8.dp))
        ShuttleSheetSegments(items, selected, onSelect, labelOf, groupLabel = title)
    }
}

/**
 * 전철 환승 방면: 줄을 누르면 카드 안에서 선택 목록이 펼쳐진다(드롭다운 메뉴 대신).
 * 고른 값은 줄 오른쪽에 알약으로 보이고, 목록에서는 고른 항목에 체크 · 연한 바탕이 붙는다. 전철 환승이 꺼지면 .45로 흐려지고 누를 수 없다.
 */
@Composable
private fun SubwayDestinationRow(enabled: Boolean, destination: HomeSubwayTransferDestination, onSelect: (HomeSubwayTransferDestination) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val name = stringResource(destination.titleRes)
    val description = stringResource(R.string.shuttle_c_set_subway_dest_a11y, name)
    val open = expanded && enabled
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "subwayDestChevron")
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(enabled = enabled, role = Role.Button) { expanded = !expanded }
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShuttleRowText(stringResource(R.string.shuttle_c_set_subway_dest), stringResource(R.string.shuttle_c_set_subway_dest_body), Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalHyuabotColors.current.brandTint)
                    .padding(start = 12.dp, end = 8.dp)
                    .heightIn(min = 32.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(name, style = MaterialTheme.typography.titleSmall, color = scheme.primary, maxLines = 1)
                Icon(HyuabotIcons.ExpandMore, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp).rotate(rotation))
            }
        }
        androidx.compose.animation.AnimatedVisibility(visible = open) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HomeSubwayTransferDestination.entries.forEach { option ->
                    val selected = option == destination
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) LocalHyuabotColors.current.brandTint else Color.Transparent)
                            .selectable(selected = selected, role = Role.RadioButton) {
                                expanded = false
                                onSelect(option)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(option.titleRes),
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
                                color = if (selected) scheme.primary else scheme.onSurface,
                            )
                        }
                        if (selected) Icon(HyuabotIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

// ───────────────────────── 도움말 ─────────────────────────

/** 셔틀 도움말 시트: 기존 ShuttleHelpDialog 다섯 항목을 묶음 카드로. 5번 본문은 줄을 누르면 펼쳐진다는 새 동작 문구로 고쳤다. */
@Composable
internal fun ShuttleHelpSheet(onDismiss: () -> Unit) {
    val sections = listOf(
        R.string.shuttle_help_lost_title to R.string.shuttle_help_lost_content,
        R.string.shuttle_help_time_title to R.string.shuttle_help_time_content,
        R.string.shuttle_help_stop_title to R.string.shuttle_help_stop_content,
        R.string.shuttle_help_via_title to R.string.shuttle_help_via_content,
        R.string.shuttle_help_departure_title to R.string.shuttle_c_help_row_content,
    )
    BusSheet(title = stringResource(R.string.shuttle_c_help_title), onDismiss = onDismiss) {
        sections.forEachIndexed { index, (title, body) ->
            // 카드 사이만 12: 마지막 카드 아래는 시트의 아래 여백만 남긴다.
            BusSheetCard(Modifier.padding(bottom = if (index == sections.lastIndex) 0.dp else 12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                    Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
