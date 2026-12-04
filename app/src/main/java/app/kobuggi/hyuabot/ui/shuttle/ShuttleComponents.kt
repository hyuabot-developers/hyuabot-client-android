package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.bodyMediumLarge
import app.kobuggi.hyuabot.ui.bus.BusIcons
import app.kobuggi.hyuabot.ui.bus.BusRowDivider
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.MascotImage
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentPalette
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import kotlinx.coroutines.delay

// 셔틀 실시간 화면 조각: 노선 칩 · 정류장 칩 · 위치 줄 · 카드 · 노선도 · 다른 교통편 · 로딩 · 오류.
// 히어로는 ShuttleHero.kt, 출발 행 · 펼침 패널은 ShuttleDepartureRow.kt에 있다.

// ───────────────────────── 칩 · 플래그 ─────────────────────────

/** 노선 이름: 버스 노선 번호 · 전철 행선과 같은 titleMedium(17/22 B) 글자, 색만 노선 색. */
@Composable
internal fun ShuttleChipView(chip: ShuttleChip, modifier: Modifier = Modifier) {
    Text(
        chip.label.text(),
        style = shuttleRouteLabelStyle(),
        color = chip.kind.inkColor(),
        maxLines = 1,
        modifier = modifier,
    )
}

/** 행 플래그(차량별 시간표의 승차 · 하차 알약도 같은 모양): 최소 22 · r11 · 좌우 8 · 12/16 B. */
@Composable
internal fun ShuttleFlag(text: String, fill: Color, ink: Color, icon: ImageVector? = null) {
    Row(
        modifier = Modifier.heightIn(min = 22.dp).clip(RoundedCornerShape(11.dp)).background(fill).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1)
    }
}

// ───────────────────────── 정류장 칩 · 위치 줄 · 공지 ─────────────────────────

/**
 * 정류장 6칸: 3열 × 2행(큰 글꼴은 2열 × 3행). 선택 면 = 페이지 팔레트. 불러오는 동안 흐리고 누를 수 없다.
 * 즐겨찾기가 있으면([favorites]가 null이 아니면) 맨 위에 전폭 '즐겨찾기' 칸 한 줄을 더 둔다. 그 칸을 고르면 [selected]는 null이다.
 */
@Composable
internal fun ShuttleStopChipGrid(
    selected: ShuttleStop?,
    enabled: Boolean,
    onSelect: (ShuttleStop) -> Unit,
    onBounds: (Rect) -> Unit,
    modifier: Modifier = Modifier,
    favorites: ShuttleFavoritesTab? = null,
    topGap: Dp = 16.dp,
) {
    val large = isLargeFont()
    val palette = hyuabotSegmentPalette(HyuabotSegmentTone.Brand)
    Column(
        modifier = modifier
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = topGap)
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .selectableGroup()
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (favorites != null) {
            val ink = if (favorites.selected) palette.onSelected else palette.inactiveInk
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = if (large) 52.dp else 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (favorites.selected) palette.selected else palette.track)
                    .selectable(selected = favorites.selected, enabled = enabled, role = Role.RadioButton, onClick = favorites.onSelect)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            ) {
                Icon(
                    if (favorites.selected) HyuabotIcons.Star else HyuabotIcons.StarBorder,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    stringResource(R.string.shuttle_c_favorites),
                    style = MaterialTheme.typography.titleSmall,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ShuttleStop.entries.chunked(if (large) 2 else 3).forEach { line ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { stop ->
                    val isSelected = stop == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .heightIn(min = if (large) 52.dp else 44.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) palette.selected else palette.track)
                            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(stop) }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
                            Text(
                                stop.displayName(),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isSelected) palette.onSelected else palette.inactiveInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 위치 줄: 위치 버튼 · presence · 정류장 정보 ⓘ. 큰 글꼴은 줄바꿈을 허용한다.
 * presence 숫자에는 liveRegion을 걸지 않고, 혼잡 단계가 바뀔 때만 잠깐 건다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShuttleLocationRow(
    mode: ShuttleLocationMode,
    presence: ShuttlePresence?,
    stop: ShuttleStop,
    infoEnabled: Boolean,
    onNearest: () -> Unit,
    onInfo: () -> Unit,
    modifier: Modifier = Modifier,
    favoritesMode: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    // 즐겨찾기 탭은 정류장을 고른 게 아니므로 '가장 가까운 정류장'으로 돌아가는 버튼만 두고 ⓘ는 숨긴다.
    val nearest = mode == ShuttleLocationMode.Nearest && !favoritesMode
    val tint = if (nearest) scheme.primary else scheme.onSurfaceVariant
    val label = stringResource(if (nearest || favoritesMode) R.string.shuttle_c_location_nearest else R.string.shuttle_c_location_manual)
    val description = stringResource(
        when {
            favoritesMode -> R.string.shuttle_c_location_favorites_a11y
            nearest -> R.string.shuttle_c_location_nearest_a11y
            else -> R.string.shuttle_c_location_manual_a11y
        },
    )
    FlowRow(
        modifier = modifier.padding(start = ShuttleGutter, end = ShuttleGutter).fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onNearest)
                .padding(end = 4.dp)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(HyuabotIcons.NearMe, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = tint, maxLines = 2)
        }
        Spacer(Modifier.weight(1f))
        Row(modifier = Modifier.offset(x = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (presence != null) Box(Modifier.offset(x = 5.dp)) { ShuttlePresencePill(presence) }
            if (!favoritesMode) IconButton(
                onClick = onInfo,
                enabled = infoEnabled,
                modifier = Modifier.alpha(if (infoEnabled) 1f else 0.5f),
            ) {
                Icon(
                    BusIcons.Info,
                    contentDescription = stringResource(R.string.shuttle_c_stop_info_a11y, stop.displayName()),
                    tint = scheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ShuttlePresencePill(presence: ShuttlePresence) {
    val level = presence.level
    var announced by remember { mutableStateOf(level) }
    var announce by remember { mutableStateOf(false) }
    LaunchedEffect(level) {
        if (announced != level) {
            announced = level
            announce = true
            delay(1_500)
            announce = false
        }
    }
    val levelText = stringResource(
        when (level) {
            ShuttlePresenceLevel.Relaxed -> R.string.shuttle_c_presence_relaxed
            ShuttlePresenceLevel.Normal -> R.string.shuttle_c_presence_normal
            ShuttlePresenceLevel.Crowded -> R.string.shuttle_c_presence_crowded
        },
    )
    val description = stringResource(R.string.shuttle_c_presence_a11y, presence.viewers, levelText)
    Row(
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 10.dp, end = 12.dp)
            .semantics { contentDescription = description; if (announce) liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(level.dotColor()))
        Text(
            stringResource(R.string.shuttle_c_presence, presence.viewers),
            style = tnum(MaterialTheme.typography.labelLarge).copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

/** 갱신 실패(받아 둔 데이터는 흐리게 보이는 중): 위치 줄 아래 배너. 누르면 다시 받는다. */
@Composable
internal fun ShuttleStaleBanner(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShuttleCardRadius))
            .background(scheme.surfaceContainerLow)
            .clickable(role = Role.Button, onClick = onRetry)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.shuttle_c_stale),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(stringResource(R.string.shuttle_c_retry), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    }
}

// ───────────────────────── 카드 ─────────────────────────

/** 카드 바깥: 위 16(위치 줄 바로 아래 첫 카드는 히어로처럼 [top] 4) · r16 · surface(카드색) · clip. */
@Composable
internal fun ShuttleCard(modifier: Modifier = Modifier, top: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .padding(start = ShuttleGutter, end = ShuttleGutter, top = top)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShuttleCardRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) { content() }
}

/** 카드 머리: 제목(17/22 B) + 둘째 줄(선택) · 노선도 버튼(방면 카드만, 펼치면 brandTint 바탕). */
@Composable
internal fun ShuttleCardHeader(
    title: String,
    subtitle: String?,
    diagram: ShuttleDiagramToggle?,
    favorite: ShuttleFavoriteToggle? = null,
    titleDescription: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val large = isLargeFont()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // 별은 제목 바로 뒤: 제목이 길면 제목이 줄고(fill = false) 별은 늘 보인다.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = if (large) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).semantics {
                        heading()
                        if (titleDescription != null) contentDescription = titleDescription
                    },
                )
                if (favorite != null) ShuttleFavoriteStar(favorite)
            }
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = if (large) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (diagram != null) {
            val description = stringResource(
                if (diagram.open) R.string.shuttle_c_diagram_close_a11y else R.string.shuttle_c_diagram_open_a11y,
                diagram.directionName,
            )
            IconButton(
                onClick = diagram.onToggle,
                modifier = Modifier.background(if (diagram.open) LocalHyuabotColors.current.brandTint else Color.Transparent, CircleShape),
            ) {
                Icon(
                    HyuabotIcons.Route,
                    contentDescription = description,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 제목 옆 별(20dp). 터치 영역은 48dp로 두고 아이콘이 제목에 붙어 보이도록 왼쪽으로 당긴다. */
@Composable
private fun ShuttleFavoriteStar(favorite: ShuttleFavoriteToggle) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(
        if (favorite.on) R.string.shuttle_c_favorite_remove_a11y else R.string.shuttle_c_favorite_add_a11y,
        favorite.directionName,
    )
    IconButton(onClick = favorite.onToggle, modifier = Modifier.offset(x = (-6).dp)) {
        Icon(
            if (favorite.on) HyuabotIcons.Star else HyuabotIcons.StarBorder,
            contentDescription = description,
            tint = if (favorite.on) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

internal class ShuttleDiagramToggle(val open: Boolean, val directionName: String, val onToggle: () -> Unit)

/** 카드 머리 별: [on]이면 즐겨찾기에 들어 있다. */
internal class ShuttleFavoriteToggle(val on: Boolean, val directionName: String, val onToggle: () -> Unit)

/** 정류장 칩 위 즐겨찾기 탭. */
internal class ShuttleFavoritesTab(val selected: Boolean, val onSelect: () -> Unit)

/** 카드 바닥 링크: 위 전폭 선 + 시계 16 + '전체 시간표' 14/20 B brand. 보이는 44 · 터치 48. */
@Composable
internal fun ShuttleCardLink(text: String, description: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant)
    Box(Modifier.fillMaxWidth().heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            Icon(BusIcons.Clock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = scheme.primary, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/** 끝난 방면: 카드는 남기고 행 하나('오늘 운행이 끝났어요'). 끝난 상태가 새로 생길 때 한 번 알린다. */
@Composable
internal fun ShuttleEndedRow() {
    BusRowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(ShuttleIcons.Moon, contentDescription = null, tint = LocalHyuabotColors.current.iconTertiary, modifier = Modifier.size(14.dp))
        Text(
            stringResource(R.string.shuttle_c_ended),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 그 요일 운행이 없는 방면: 위 구분선 + [ShuttleEmptyBlock]. */
@Composable
internal fun ShuttleNoServiceRow(weekend: Boolean) {
    BusRowDivider()
    ShuttleEmptyBlock(
        title = stringResource(if (weekend) R.string.shuttle_c_none_weekend_title else R.string.shuttle_c_none_weekday_title),
        body = stringResource(if (weekend) R.string.shuttle_c_none_weekend_body else R.string.shuttle_c_none_weekday_body),
    )
}

/** 카드 안 두 줄 빈 안내(방면 카드 · 정류장 시트 공통): 최소 88 · 가운데 · 제목 15/20 B + 본문 13/18. */
@Composable
internal fun ShuttleEmptyBlock(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ───────────────────────── 노선도 ─────────────────────────

/**
 * 노선도 판: 위에 정류장 이름 머리 행, 아래에 노선 종류마다 한 줄(칩 + 선과 점).
 * 서는 곳만 점: 탑승 14 채움 · 경유 10 테 2.5 · 끝 14 테 3(속 bg), 지나치는 곳은 선만.
 */
@Composable
internal fun ShuttleRouteMatrix(matrix: ShuttleMatrix, directionName: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val background = scheme.background
    val labels = matrix.rows.map { row ->
        row.chip.label.text() + " " + row.stops.map { shuttleStopName(it) }.joinToString("→")
    }.joinToString("; ")
    val description = stringResource(R.string.shuttle_c_diagram_a11y, directionName, labels)
    Column(
        modifier = modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(52.dp))
            matrix.columns.forEach { id ->
                Text(
                    shuttleStopName(id, short = true),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        matrix.rows.forEach { row ->
            Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(52.dp)) { ShuttleChipView(row.chip) }
                val color = row.chip.kind.inkColor()
                val indices = row.stops.map { matrix.columns.indexOf(it) }.filter { it >= 0 }
                Canvas(Modifier.weight(1f).fillMaxHeight()) {
                    if (indices.isEmpty()) return@Canvas
                    val cell = size.width / matrix.columns.size
                    val y = size.height / 2f
                    val first = indices.min()
                    val last = indices.max()
                    drawLine(color, Offset((first + 0.5f) * cell, y), Offset((last + 0.5f) * cell, y), strokeWidth = 4.dp.toPx())
                    indices.forEach { index ->
                        val center = Offset((index + 0.5f) * cell, y)
                        when (index) {
                            first -> drawCircle(color, radius = 7.dp.toPx(), center = center)
                            last -> {
                                drawCircle(background, radius = 7.dp.toPx(), center = center)
                                drawCircle(color, radius = 7.dp.toPx() - 1.5.dp.toPx(), center = center, style = Stroke(3.dp.toPx()))
                            }
                            else -> {
                                drawCircle(background, radius = 5.dp.toPx(), center = center)
                                drawCircle(color, radius = 5.dp.toPx() - 1.25.dp.toPx(), center = center, style = Stroke(2.5.dp.toPx()))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── 다른 교통편 ─────────────────────────

/** 다른 교통편 행: 최소 60 · 배지 + 방면(15/20 B) + 정류장(13/18) · 'n분' · ⓘ. [divider]면 위에 x16부터 구분선. */
@Composable
internal fun ShuttleAltRowView(row: ShuttleAltRow, badgeWidth: Dp, onInfo: () -> Unit, divider: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val next = row.next
    val label = row.label.text()
    val minutesText = next?.minutes?.let { stringResource(R.string.shuttle_c_minutes_value, it) } ?: stringResource(R.string.shuttle_c_alt_none)
    val description = stringResource(R.string.shuttle_c_alt_a11y, row.badge, label, row.busStopName, minutesText)
    if (divider) BusRowDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                row.badge,
                style = shuttleRouteLabelStyle(),
                color = row.tone.inkColor(),
                maxLines = 1,
                modifier = Modifier.widthIn(min = badgeWidth),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(row.busStopName, style = MaterialTheme.typography.titleSmall, maxLines = if (isLargeFont()) 2 else 1, overflow = TextOverflow.Ellipsis)
                Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val bigStyle = shuttleRowValueStyle()
            when {
                next?.minutes == null -> Text(minutesText, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.End)
                next.isRealtime -> Text(minutesText, style = bigStyle, color = scheme.onSurface, maxLines = 1, modifier = Modifier.widthIn(min = 52.dp), textAlign = TextAlign.End)
                else -> Text(minutesText, style = bigStyle.copy(fontWeight = FontWeight.Normal), color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.widthIn(min = 52.dp), textAlign = TextAlign.End)
            }
        }
        IconButton(onClick = onInfo) {
            Icon(
                BusIcons.Info,
                contentDescription = stringResource(R.string.shuttle_c_alt_info_a11y, row.badge),
                tint = scheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

// ───────────────────────── 로딩 · 오류 ─────────────────────────

/** 스켈레톤 행: 높이 64 · 좌우 16 · 칩 48×22 + 값 52×20 / 줄 120×12. 1.6초 펄스, 행마다 0.08초 지연. */
@Composable
internal fun ShuttleSkeletonRow(index: Int) {
    val pulse = rememberSkeletonPulse(durationMillis = 1_600, startOffsetMillis = index * 80)
    val bar = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.outlineVariant)
    Row(
        modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp).skeletonPulse(pulse),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.outlineVariant).size(width = 48.dp, height = 22.dp))
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(bar.size(width = 52.dp, height = 20.dp))
            Box(bar.size(width = 120.dp, height = 12.dp))
        }
    }
}

/** 첫 로딩 실패: 정류장 칩 · 위치 줄만 남기고 가운데에 안내 + [다시 시도] [전체 시간표]. */
@Composable
internal fun ShuttleErrorBlock(onRetry: () -> Unit, onTimetable: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.padding(start = 32.dp, end = 32.dp, top = 64.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MascotImage(R.drawable.mascot_error)
        Text(
            stringResource(R.string.shuttle_c_error_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).semantics { heading() },
        )
        Text(
            stringResource(R.string.shuttle_c_error_body),
            style = MaterialTheme.typography.bodyMediumLarge,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
        FlowRow(
            modifier = Modifier.padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = 40.dp),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, scheme.outline),
                contentPadding = PaddingValues(horizontal = 24.dp),
            ) { Text(stringResource(R.string.shuttle_c_retry), style = MaterialTheme.typography.labelLarge, color = scheme.primary) }
            FilledTonalButton(
                onClick = onTimetable,
                modifier = Modifier.heightIn(min = 44.dp),
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
            ) { Text(stringResource(R.string.shuttle_c_error_timetable), style = MaterialTheme.typography.titleSmall) }
        }
    }
}

/** 모든 다른 교통편 행의 배지 글자 중 가장 넓은 것에 맞춘 너비(섹션이 달라도 정류장 · 방면 글자가 같은 x에서 시작한다). */
@Composable
internal fun rememberAltBadgeWidth(alts: List<ShuttleAltRow>): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = shuttleRouteLabelStyle()
    return remember(alts.map { it.badge }, style, density) {
        val widest = alts.maxOfOrNull { measurer.measure(it.badge, style).size.width } ?: 0
        with(density) { widest.toDp() }
    }
}
