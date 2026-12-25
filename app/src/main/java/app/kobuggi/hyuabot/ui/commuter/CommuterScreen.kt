package app.kobuggi.hyuabot.ui.commuter

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.MessageBlock
import app.kobuggi.hyuabot.ui.common.compose.animationsEnabled
import app.kobuggi.hyuabot.ui.common.compose.rememberSkeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.skeletonPulse
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.HyuabotPullToRefresh
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.LocalTopBarNestedScroll
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding

/** 통학버스 보드의 고정 수치 (dp). 정렬선: 시각 20–64 · 레일 82 · 본문 100 · 지도 버튼 끝 370. */
private object CommuterDimens {
    val ScreenPadding = 20.dp
    val StopRowMin = 60.dp
    val TimeColumn = 44.dp
    val RailColumn = 12.dp
    val RailWidth = 2.dp
    val RowGap = 12.dp
    val TextTop = 10.dp // 본문 위 패딩 9 + 구분선 자리 1
    val DotCenter = 19.dp
    val BusOffset = 30.dp
    val MapButton = 48.dp
    val SegmentHeight = 42.dp
    val HeroHeight = 126.dp
}

/** 보드에서 고정된 색: 버스 마커(두 모드 같음 · 흰 아이콘 대비)와 히어로의 흰색 계열. */
private val BusMarkerColor = Color(0xFFA85600)
private val HeroBadgeText = Color(0xFF0E4A84)
private val HeroSecondary = Color.White.copy(alpha = 0.72f)
private val HeroDotRing = Color(0x47F08100)

private const val Tnum = "tnum"

data class CommuterActions(
    val onBack: () -> Unit,
    val onRoute: (String) -> Unit,
    val onReset: () -> Unit,
    val onExpand: () -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onOpenMap: (CommuterStop) -> Unit,
    val onCloseSheet: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommuterScreen(state: CommuterUiState, actions: CommuterActions) {
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val model = state.model
    val collapsed = scrollBehavior.state.collapsedFraction > 0.5f
    ReportBarCollapsed(collapsed)
    val showReset = model?.showsResetToNearest == true && state.load == CommuterLoad.Idle && !state.failed
    Scaffold(
        modifier = Modifier.testTag("commuter.root"),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.campus_commuter_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = if (collapsed) 0.dp else 4.dp).semantics { heading() },
                    )
                },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(HyuabotIcons.ArrowBack, contentDescription = stringResource(R.string.commuter_back))
                    }
                },
                actions = { if (showReset) ResetAction(collapsed, actions.onReset) },
                expandedHeight = 100.dp,
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    scrolledContainerColor = scheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        CompositionLocalProvider(LocalTopBarNestedScroll provides scrollBehavior.nestedScrollConnection) {
            CommuterBody(state, actions, Modifier.padding(padding))
        }
    }
    state.sheetStop?.let { stop ->
        CommuterStopMapSheet(stop, actions.onCloseSheet)
    }
}

/** 직접 고른 노선이 자동 노선과 다를 때만: 펼침은 글자 버튼, 접힘은 아이콘만. */
@Composable
private fun ResetAction(collapsed: Boolean, onReset: () -> Unit) {
    val label = stringResource(R.string.commuter_route_reset_nearest)
    if (collapsed) {
        IconButton(onClick = onReset, modifier = Modifier.padding(end = 2.dp).testTag("commuter.reset_nearest")) {
            Icon(HyuabotIcons.NearMe, contentDescription = label, modifier = Modifier.size(18.dp))
        }
    } else {
        TextButton(
            onClick = onReset,
            modifier = Modifier.padding(end = 8.dp).height(48.dp).testTag("commuter.reset_nearest"),
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            // 셔틀의 '가장 가까운 정류장'과 같은 아이콘 14 · 13/18 B.
            Icon(HyuabotIcons.NearMe, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun CommuterBody(state: CommuterUiState, actions: CommuterActions, modifier: Modifier) {
    val model = state.model
    val loading = state.load == CommuterLoad.First
    val failed = state.failed && !loading
    val bottom = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    HyuabotPullToRefresh(
        isRefreshing = state.load == CommuterLoad.Refresh,
        onRefresh = actions.onRefresh,
        loadingLabel = stringResource(R.string.commuter_loading_a11y),
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
            when {
                failed -> item(key = "error") { CommuterError(actions.onRetry) }
                // 노선 탭이 히어로와 타임라인을 함께 바꾸므로 맨 위에 둔다: 탭 → 히어로 → (위치 안내) → 타임라인.
                loading -> {
                    item(key = "segments") { RouteSegments(emptyList(), enabled = false, onPick = {}) }
                    item(key = "hero-skeleton") { HeroSkeleton() }
                    item(key = "hero-gap") { Spacer(Modifier.height(16.dp)) }
                    item(key = "skeleton") { TimelineSkeleton() }
                }
                model != null -> {
                    item(key = "segments") {
                        RouteSegments(model.routes, enabled = true, onPick = actions.onRoute)
                    }
                    val hero = model.hero
                    if (hero != null) item(key = "hero") { HeroCard(hero) }
                    if (model.running && !state.locationGranted) {
                        item(key = "no-location") { LocationOffNote(actions.onOpenSettings) }
                    }
                    item(key = "hero-gap") { Spacer(Modifier.height(16.dp)) }
                    items(model.rows, key = { row ->
                        when (row) {
                            is CommuterTimelineRow.Fold -> "fold"
                            is CommuterTimelineRow.Stop -> "stop-${row.row.index}"
                        }
                    }) { row ->
                        when (row) {
                            is CommuterTimelineRow.Fold -> FoldRow(row, actions.onExpand)
                            is CommuterTimelineRow.Stop -> StopRow(row.row, actions.onOpenMap)
                        }
                    }
                    if (model.rows.any { it is CommuterTimelineRow.Stop && it.row.stop.time == null }) {
                        item(key = "unknown-times") {
                            Text(
                                stringResource(R.string.commuter_unknown_times_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = CommuterDimens.ScreenPadding, end = CommuterDimens.ScreenPadding, top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── 히어로 ─────────────────────────

@Composable
private fun directionLabel(direction: CommuterDirection) = stringResource(
    if (direction == CommuterDirection.ToCampus) R.string.commuter_direction_to else R.string.commuter_direction_from,
)

@Composable
private fun HeroCard(hero: CommuterHero) {
    val colors = LocalHyuabotColors.current
    val typography = MaterialTheme.typography
    val label = stringResource(
        when {
            hero.kind == CommuterHeroKind.Near -> R.string.commuter_hero_near
            hero.kind == CommuterHeroKind.Next -> R.string.commuter_hero_next
            hero.direction == CommuterDirection.ToCampus -> R.string.commuter_hero_first
            else -> R.string.commuter_hero_depart
        },
    )
    val phaseLabel = stringResource(
        when (hero.phase) {
            CommuterPhase.BeforeRun -> R.string.commuter_status_before
            CommuterPhase.Finished -> R.string.commuter_status_finished
            CommuterPhase.Off -> R.string.commuter_status_off
            CommuterPhase.Departed -> R.string.commuter_status_departed
            CommuterPhase.Running -> R.string.commuter_status_running
        },
    )
    val departed = hero.phase == CommuterPhase.Departed
    // 운행이 끝난 뒤의 시각은 다가오는 시각처럼 보이지 않게 흐리게 둔다(취소선은 '이미 출발'에만).
    val muted = departed || hero.phase == CommuterPhase.Finished
    val departedNote = stringResource(R.string.commuter_departed_note)
    val time = hero.stop.time ?: "—"
    val description = stringResource(
        R.string.commuter_hero_a11y, hero.routeName, hero.routeSummary, phaseLabel, label, hero.stop.name, time,
    ).let { if (departed) "$it $departedNote" else it }
    Column(
        modifier = Modifier
            .padding(start = CommuterDimens.ScreenPadding, end = CommuterDimens.ScreenPadding, top = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.brandDeep)
            .padding(20.dp)
            .semantics(mergeDescendants = true) { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(label, style = typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = HeroSecondary)
            Box(
                modifier = Modifier
                    .heightIn(min = 22.dp)
                    .widthIn(min = 22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White)
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    hero.routeName,
                    style = typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = Tnum),
                    color = HeroBadgeText,
                )
            }
            Text(
                hero.routeSummary,
                modifier = Modifier.weight(1f),
                style = typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HeroDot(hero.phase == CommuterPhase.Running, colors.accent)
                Text(phaseLabel, style = typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
            }
        }
        // 큰 글꼴(≥1.3)에서는 시각과 정류장을 세로로 쌓고 줄 수를 늘린다(DevRules: 히어로 3칸 → 세로 쌓기).
        val stacked = LocalDensity.current.fontScale >= 1.3f
        val lines = if (stacked) 2 else 1
        val timeText: @Composable () -> Unit = {
            Text(
                time,
                style = typography.titleLarge.copy(
                    fontSize = 40.sp,
                    lineHeight = 48.sp,
                    letterSpacing = (-0.5).sp,
                    fontFeatureSettings = Tnum,
                    // 이미 떠난 하교 버스: 탈 수 없는 시각이라는 걸 취소선과 흐린 색으로 보여 준다.
                    textDecoration = if (departed) TextDecoration.LineThrough else null,
                ),
                color = if (muted) HeroSecondary else Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }
        val stopText: @Composable (Modifier) -> Unit = { m ->
            Text(
                hero.stop.name,
                modifier = m,
                style = typography.titleSmall,
                color = if (muted) HeroSecondary else Color.White,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                timeText()
                stopText(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                timeText()
                stopText(Modifier.weight(1f))
            }
        }
        if (departed) {
            Text(departedNote, style = typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
        }
    }
}

/** 운행 중이면 accent 점 + 3 링, 아니면 흰 72% 1.5 테두리의 빈 점. 점은 8, 링은 점 밖으로 그린다. */
@Composable
private fun HeroDot(running: Boolean, accent: Color) {
    Box(
        modifier = Modifier
            .size(8.dp)
            .then(
                if (running) {
                    Modifier
                        .drawBehind { drawCircle(HeroDotRing, radius = size.minDimension / 2 + 3.dp.toPx()) }
                        .background(accent, CircleShape)
                } else {
                    Modifier.border(1.5.dp, HeroSecondary, CircleShape)
                },
            )
            .clearAndSetSemantics {},
    )
}

// ───────────────────────── 위치 꺼짐 안내 · 노선 ─────────────────────────

@Composable
private fun LocationOffNote(onOpenSettings: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .padding(start = CommuterDimens.ScreenPadding, end = CommuterDimens.ScreenPadding, top = 12.dp)
            .fillMaxWidth()
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(HyuabotIcons.LocationOff, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.commuter_location_off),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        // 보이는 높이 44 · 오른쪽 −8. 터치는 Compose 기본 최소 터치 영역(48)이 넓혀 준다.
        Row(
            modifier = Modifier
                .offset(x = 8.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(R.string.commuter_location_settings),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                color = scheme.primary,
            )
            Icon(HyuabotIcons.ChevronRight, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteSegments(routes: List<CommuterRouteItem>, enabled: Boolean, onPick: (String) -> Unit) {
    val colors = hyuabotSegmentedButtonColors()
    // 로딩 중에는 노선 이름을 아직 모르므로 빈 칸 3개를 흐리게 그린다.
    val items = routes.ifEmpty { List(3) { CommuterRouteItem("", "", CommuterDirection.ToCampus, false) } }
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = CommuterDimens.ScreenPadding, end = CommuterDimens.ScreenPadding, top = 16.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack(),
        space = (-1).dp,
    ) {
        items.forEach { route ->
            val label = if (route.name.isEmpty()) "" else stringResource(R.string.commuter_segment_label, route.name, directionLabel(route.direction))
            val description = if (route.name.isEmpty()) "" else stringResource(
                R.string.commuter_segment_a11y, route.name, directionLabel(route.direction), route.summary,
            )
            SegmentedButton(
                selected = route.isSelected,
                onClick = { onPick(route.name) },
                shape = HyuabotSegmentShape,
                modifier = Modifier.height(CommuterDimens.SegmentHeight).semantics { contentDescription = description },
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = { HyuabotSegmentLabel(label) },
            )
        }
    }
}

// ───────────────────────── 타임라인 ─────────────────────────

@Composable
private fun FoldRow(fold: CommuterTimelineRow.Fold, onExpand: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val railDone = colorResource(R.color.md_rail_done)
    val railColor = if (fold.passed) railDone else scheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(role = Role.Button, onClick = onExpand)
            .padding(horizontal = CommuterDimens.ScreenPadding)
            .testTag("commuter.fold"),
        horizontalArrangement = Arrangement.spacedBy(CommuterDimens.RowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(timeColumnWidth()))
        Box(
            Modifier
                .width(CommuterDimens.RailColumn)
                .fillMaxHeight()
                .clearAndSetSemantics {}
                .drawBehind {
                    val x = size.width / 2
                    drawLine(
                        color = railColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
                    )
                },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.commuter_fold, fold.hiddenCount),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.primary,
            )
            Icon(HyuabotIcons.ExpandMore, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun StopRow(row: CommuterStopRow, onOpenMap: (CommuterStop) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalHyuabotColors.current
    val typography = MaterialTheme.typography
    val separator = scheme.outlineVariant
    val stop = row.stop
    val known = stop.time != null
    val dim = !known || (row.isPassed && !row.isNear)
    val timeColor = when {
        dim -> scheme.onSurfaceVariant
        stop.isCampus || row.isNear -> scheme.primary
        else -> scheme.onSurface
    }
    val tag = when (row.tag) {
        CommuterTag.Departure -> stringResource(R.string.commuter_tag_departure)
        CommuterTag.Arrival -> stringResource(R.string.commuter_tag_arrival)
        null -> null
    }
    val hasMap = stop.hasCoordinate
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CommuterDimens.StopRowMin)
            .height(IntrinsicSize.Min)
            .background(if (row.isNear) colors.brandTint else Color.Transparent)
            .padding(start = CommuterDimens.ScreenPadding, end = 6.dp)
            .semantics(mergeDescendants = true) {}
            .testTag("commuter.stop.${row.index}"),
        horizontalArrangement = Arrangement.spacedBy(CommuterDimens.RowGap),
    ) {
        // 시각을 모르는 정류장은 '—'를 줄줄이 늘어놓지 않고 비워 둔다(타임라인 아래 안내 한 줄이 까닭을 말한다).
        Text(
            stop.time.orEmpty(),
            modifier = Modifier.width(timeColumnWidth()).padding(top = 9.dp),
            maxLines = 1,
            softWrap = false,
            style = typography.titleSmall.copy(fontWeight = if (known) FontWeight.Bold else FontWeight.Normal, fontFeatureSettings = Tnum),
            color = timeColor,
        )
        Rail(row, Modifier.width(CommuterDimens.RailColumn).fillMaxHeight())
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .drawBehind {
                    if (row.hasSeparator) {
                        val inset = 14.dp.toPx()
                        drawRect(separator, Offset.Zero, Size(size.width - inset, 1.dp.toPx()))
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(top = CommuterDimens.TextTop, end = if (hasMap) 0.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        stop.name,
                        modifier = Modifier.weight(1f, fill = false),
                        style = typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (row.isPassed && !row.isNear) scheme.onSurfaceVariant else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (tag != null) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 22.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (row.isNear) scheme.surface else colors.brandTint)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(tag, style = typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = scheme.primary)
                        }
                    }
                }
                if (stop.detail.isNotEmpty()) {
                    Text(
                        stop.detail,
                        style = typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hasMap) {
                val mapLabel = stringResource(R.string.commuter_map_a11y, stop.name)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .size(CommuterDimens.MapButton)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onOpenMap(stop) }
                        .semantics { contentDescription = mapLabel }
                        .testTag("commuter.map.${row.index}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        HyuabotIcons.Map,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** 레일 2 + 점. 선은 점 위·아래로 이어지고, 버스 구간은 마커(점 아래 30) 위가 지난 색 · 아래가 남은 색. */
@Composable
private fun Rail(row: CommuterStopRow, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val railDone = colorResource(R.color.md_rail_done)
    val brand = scheme.primary
    val bg = scheme.surface
    val tag = stringResource(R.string.commuter_bus_a11y)
    Box(
        modifier = modifier
            .drawBehind {
                val cx = size.width / 2
                val dotY = CommuterDimens.DotCenter.toPx()
                val radius = when (row.dot) {
                    CommuterDot.Near -> 6.dp
                    CommuterDot.Passed -> 4.dp
                    else -> 5.dp
                }.toPx()
                val w = CommuterDimens.RailWidth.toPx()
                fun rect(color: Color, from: Float, to: Float) {
                    if (to > from) drawRect(color, Offset(cx - w / 2, from), Size(w, to - from))
                }
                when (row.railTop) {
                    CommuterRail.Hidden -> Unit
                    CommuterRail.Done -> rect(railDone, 0f, dotY - radius)
                    else -> rect(brand, 0f, dotY - radius)
                }
                when (row.railBottom) {
                    CommuterRail.Hidden -> Unit
                    CommuterRail.Done -> rect(railDone, dotY + radius, size.height)
                    CommuterRail.Brand -> rect(brand, dotY + radius, size.height)
                    CommuterRail.Split -> {
                        val split = dotY + CommuterDimens.BusOffset.toPx()
                        rect(railDone, dotY + radius, split)
                        rect(brand, split, size.height)
                    }
                }
                val center = Offset(cx, dotY)
                when (row.dot) {
                    CommuterDot.Near -> {
                        drawCircle(bg, radius + 3.dp.toPx(), center)
                        drawCircle(brand, radius, center)
                    }
                    CommuterDot.Passed -> drawCircle(railDone, radius, center)
                    CommuterDot.Filled -> drawCircle(brand, radius, center)
                    CommuterDot.Hollow -> {
                        drawCircle(bg, radius, center)
                        drawCircle(brand, radius - 1.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                    }
                }
            },
    ) {
        if (row.hasBus) {
            BusMarker(
                description = tag,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .wrapContentSize(Alignment.TopCenter, unbounded = true)
                    .offset(y = CommuterDimens.DotCenter + CommuterDimens.BusOffset - 10.dp),
            )
        }
    }
}

/** 버스: 두 정류장 점의 한가운데. 원 20 + 배경색 2 링 + 흰 버스 아이콘 12, 퍼지는 링 1.8초(×2.1, 시작 45%). */
@Composable
private fun BusMarker(description: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = LocalHyuabotColors.current.accent
    val animated = animationsEnabled()
    val progress = if (animated) {
        val transition = rememberInfiniteTransition(label = "bus-ping")
        transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearOutSlowInEasing)), label = "bus-ping-progress").value
    } else {
        0f
    }
    Box(
        modifier = modifier
            .size(20.dp)
            .testTag("commuter.bus")
            .semantics { contentDescription = description; role = Role.Image },
        contentAlignment = Alignment.Center,
    ) {
        if (animated) {
            Box(Modifier.size(20.dp).scale(1f + 1.1f * progress).alpha(0.45f * (1f - progress)).clip(CircleShape).background(accent))
        }
        Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.surface))
        Box(Modifier.size(20.dp).clip(CircleShape).background(BusMarkerColor), contentAlignment = Alignment.Center) {
            Icon(HyuabotIcons.DirectionsBus, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }
}

// ───────────────────────── 로딩 · 오류 ─────────────────────────

/** 스켈레톤 반짝임 0.8초, 행마다 80ms씩 늦게 시작한다. */
@Composable
private fun rowPulse(index: Int) = rememberSkeletonPulse(durationMillis = 800, startOffsetMillis = index * 80)

@Composable
private fun HeroSkeleton() {
    val alpha = rowPulse(0)
    Box(
        Modifier
            .padding(start = CommuterDimens.ScreenPadding, end = CommuterDimens.ScreenPadding, top = 16.dp)
            .fillMaxWidth()
            .height(CommuterDimens.HeroHeight)
            .skeletonPulse(alpha)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.outlineVariant)
            .clearAndSetSemantics {},
    )
}

@Composable
private fun TimelineSkeleton() {
    val bar = MaterialTheme.colorScheme.outlineVariant
    val loading = stringResource(R.string.commuter_loading_a11y)
    val widths = listOf(0.62f, 0.48f, 0.70f, 0.55f, 0.66f, 0.44f, 0.58f)
    val subWidths = listOf(0.34f, 0.40f, 0.28f, 0.38f, 0.30f, 0.36f, 0.26f)
    Column(Modifier.fillMaxWidth().semantics { contentDescription = loading }) {
        widths.forEachIndexed { index, fraction ->
            val alpha = rowPulse(index)
            Row(
                modifier = Modifier.fillMaxWidth().height(CommuterDimens.StopRowMin).padding(horizontal = CommuterDimens.ScreenPadding).skeletonPulse(alpha),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CommuterDimens.RowGap),
            ) {
                Box(Modifier.width(timeColumnWidth()).height(14.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                Box(Modifier.width(CommuterDimens.RailColumn), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(bar))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(fraction).height(14.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                    Box(Modifier.fillMaxWidth(subWidths[index]).height(10.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                }
            }
        }
    }
}

@Composable
private fun CommuterError(onRetry: () -> Unit) {
    MessageBlock(
        illustration = R.drawable.mascot_error,
        title = stringResource(R.string.commuter_error),
        body = stringResource(R.string.commuter_error_message),
        actionLabel = stringResource(R.string.commuter_retry),
        onAction = onRetry,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

// ───────────────────────── 지도 앱 시트 ─────────────────────────

/** 시각 열: 보드 44dp. 글꼴이 커지면 '06:35'가 줄바꿈되지 않도록 배율에 맞춰 넓힌다(100%에서는 그대로 44). */
@Composable
private fun timeColumnWidth(): Dp = CommuterDimens.TimeColumn * (1f + (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f) * 0.8f)
