package app.kobuggi.hyuabot.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.ErrorCard
import app.kobuggi.hyuabot.ui.common.compose.Godo
import app.kobuggi.hyuabot.ui.common.compose.LocalHyuabotColors
import app.kobuggi.hyuabot.ui.common.compose.fullLine
import app.kobuggi.hyuabot.ui.navigation.TabReselect
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/** iOS CampusDestination과 같은 목적지 ID (분석 이벤트의 name · destination_id). */
enum class CampusDestination(val id: String) {
    CommuterBus("commuter_bus"),
    Map("map"),
    ReadingRoom("reading_room"),
    Calendar("calendar"),
    Contact("contact"),
    Setting("setting"),
    Inquiry("inquiry"),
    Donate("donate"),
}

/** 화면이 밖으로 알리는 일. 이동·분석·외부 링크는 호스트가 맡는다. */
data class CampusActions(
    val onSelect: (CampusDestination) -> Unit,
    val onRetry: () -> Unit,
    /** 코치마크가 가리킬 "캠퍼스 도구" 영역(루트 좌표). */
    val onToolsBounds: (Rect) -> Unit = {},
)

private val ScreenGutter = 20.dp
private val SectionGap = 16.dp
private val HeroRadius = 20.dp
private val CardRadius = 16.dp
/** 카드 위 제목·링크는 카드 모서리 곡선 안쪽으로 들인다 (화면 여백 20 + 12). */
private val CardInset = 12.dp
private val HeaderInset = ScreenGutter + CardInset
/** 카드 위 제목과 카드 사이 간격. */
private val HeaderGap = 6.dp
private val HeroDim = Color.White.copy(alpha = 0.72f)
private val HeroChevronTint = Color.White.copy(alpha = 0.6f)
private val HeroRule = Color.White.copy(alpha = 0.16f)

/** 노선 배지 글자(보드: 라이트·다크 모두 #0E4A84, 배지 바탕은 흰색). */
private val RouteBadgeInk = Color(0xFF0E4A84)

/** 상태 점의 3dp 링(보드 box-shadow: rgba(240,129,0,.28), 다크에서도 같은 값). */
private val StatusRing = Color(0xFFF08100).copy(alpha = 0.28f)

private data class CampusTool(val destination: CampusDestination, val icon: ImageVector, val label: Int)

private val tools = listOf(
    CampusTool(CampusDestination.Map, CampusIcons.Map, R.string.campus_map_short),
    CampusTool(CampusDestination.ReadingRoom, CampusIcons.Book, R.string.campus_reading_room_title),
    CampusTool(CampusDestination.Contact, CampusIcons.Phone, R.string.campus_contact_short),
    CampusTool(CampusDestination.Calendar, CampusIcons.Calendar, R.string.campus_calendar_title),
)

private data class SupportRow(val destination: CampusDestination, val icon: ImageVector, val label: Int)

private val supportRows = listOf(
    SupportRow(CampusDestination.Setting, CampusIcons.Settings, R.string.menu_settings),
    SupportRow(CampusDestination.Inquiry, CampusIcons.Chat, R.string.menu_chat),
    SupportRow(CampusDestination.Donate, CampusIcons.Heart, R.string.menu_donate),
)

/**
 * 캠퍼스 탭: 큰 제목 → 히어로(ERICA = 통학버스, 서울 = 학사일정) → 다가오는 일정(ERICA만) → 도구 4칸 → 지원 및 설정.
 * 캠퍼스 탭이 다시 눌리면([TabReselect]) 맨 위로 올라가며 큰 제목이 펼쳐진다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusScreen(state: CampusUiState, actions: CampusActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    ReportBarCollapsed(scrollBehavior.state.collapsedFraction > 0.5f)
    val listState = rememberLazyListState()
    LaunchedEffect(listState, scrollBehavior) {
        TabReselect.flow.collect { tab ->
            if (tab == TopLevelTab.Campus) {
                scrollBehavior.state.heightOffset = 0f
                listState.animateScrollToItem(0)
            }
        }
    }
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                // 펼친 제목은 왼쪽 20(M3 기본 16 + 4), 접힌 제목은 16 그대로: 접히는 만큼 보정을 줄인다.
                title = {
                    Text(
                        stringResource(R.string.tabbar_campus),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .offset { IntOffset((4.dp.toPx() * (1f - scrollBehavior.state.collapsedFraction)).roundToInt(), 0) }
                            .semantics { heading() },
                    )
                },
                // 줄 64 + 제목 36 = 100: 제목 아래 16에서 히어로가 시작한다(보드 y 170 = 54 + 100 + 16).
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
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            // 보드의 120(NavigationBar 80 + 제스처 24 + 16)에서 막대가 본문 밖에 있는 앱 구조상 16만 남는다.
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "hero") { Hero(state.hero, actions) }
            if (state.showsEventCard) {
                item(key = "events") { EventsSection(state.events, actions) }
            }
            item(key = "tools") { ToolsSection(actions) }
            item(key = "support") { SupportSection(actions) }
        }
    }
}

// region hero

@Composable
private fun Hero(hero: CampusHero, actions: CampusActions) {
    when (hero) {
        CampusHero.Loading -> HeroSkeleton()
        CampusHero.Failed -> ErrorCard(
            message = stringResource(R.string.commuter_error),
            retryLabel = stringResource(R.string.commuter_retry),
            onRetry = actions.onRetry,
            modifier = Modifier.padding(horizontal = ScreenGutter - 16.dp),
            topGap = 16.dp,
        )
        is CampusHero.Commuter -> CommuterHero(hero.hero) { actions.onSelect(CampusDestination.CommuterBus) }
        is CampusHero.Events -> EventHero(hero) { actions.onSelect(CampusDestination.Calendar) }
        CampusHero.None -> Unit
    }
}

@Composable
private fun HeroSkeleton() {
    val loading = stringResource(R.string.commuter_loading_a11y)
    Box(
        modifier = Modifier
            .padding(start = ScreenGutter, end = ScreenGutter, top = 16.dp)
            .fillMaxWidth()
            .height(126.dp)
            .clip(RoundedCornerShape(HeroRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clearAndSetSemantics { contentDescription = loading },
    )
}

@Composable
private fun HeroSurface(onClick: () -> Unit, description: String, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(HeroRadius),
        color = LocalHyuabotColors.current.brandDeep,
        contentColor = Color.White,
        interactionSource = source,
        modifier = Modifier
            .padding(start = ScreenGutter, end = ScreenGutter, top = 16.dp)
            .fillMaxWidth()
            .graphicsLayer { alpha = if (pressed) 0.9f else 1f },
    ) {
        Column(
            modifier = Modifier
                .padding(ScreenGutter)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                },
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

private val HeroLabel = TextStyle(fontFamily = Godo, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold)

/** 보드 `.cp-num`(tabular-nums)이 붙은 13/18 글자. */
private val NumLabel = TextStyle(fontFamily = Godo, fontSize = 13.sp, lineHeight = 18.sp, fontFeatureSettings = "tnum")

/** 굵은 13/18 숫자 (일정 날짜 · D-day). */
private val HeroNumLabel = HeroLabel.copy(fontFeatureSettings = "tnum").fullLine()

/** 노선 · 일정 배지 글자 12/22 굵게 숫자 고정폭. */
private val BadgeLabel = TextStyle(fontFamily = Godo, fontSize = 12.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum").fullLine()

@Composable
private fun spokenTime(time: String): String {
    val parts = time.split(":")
    return if (parts.size == 2) stringResource(R.string.campus_spoken_time, parts[0], parts[1]) else time
}

@Composable
private fun CommuterHero(hero: CampusCommuterHero, onClick: () -> Unit) {
    val accent = LocalHyuabotColors.current.accent
    val state = stringResource(if (hero.running) R.string.campus_commuter_running else R.string.campus_commuter_before_run)
    val description = stringResource(
        R.string.campus_commuter_hero_desc,
        hero.routeName, hero.routeSummary, state,
        hero.departStop, spokenTime(hero.departTime), hero.arriveStop, spokenTime(hero.arriveTime),
    )
    HeroSurface(onClick, description) {
        Row(
            modifier = Modifier.heightIn(min = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.campus_commuter_title), style = HeroLabel.fullLine(), color = HeroDim)
            RouteBadge(hero.routeName)
            Text(
                hero.routeSummary,
                style = HeroLabel.fullLine(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusDot(accent)
                Text(state, style = HeroLabel.fullLine())
            }
        }
        // 큰 글꼴(≥1.3)에서는 시각과 정류장을 세로로 쌓고 줄 수를 늘린다(DevRules: 히어로 3칸 → 세로 쌓기).
        val stacked = LocalDensity.current.fontScale >= 1.3f
        val lines = if (stacked) 2 else 1
        val stopLines: @Composable (Modifier) -> Unit = { m ->
            Column(modifier = m, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    hero.departStop,
                    style = MaterialTheme.typography.titleSmall.fullLine(),
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(R.string.campus_commuter_arrival, hero.arriveTime, hero.arriveStop),
                    style = NumLabel.fullLine(),
                    color = HeroDim,
                    maxLines = lines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BigNumber(hero.departTime)
                    Spacer(Modifier.weight(1f))
                    HeroChevron()
                }
                stopLines(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                BigNumber(hero.departTime)
                stopLines(Modifier.weight(1f))
                HeroChevron()
            }
        }
    }
}

@Composable
private fun RouteBadge(name: String) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Color.White)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name,
            style = BadgeLabel,
            color = RouteBadgeInk,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun StatusDot(color: Color) {
    // 레이아웃 크기는 8(보드 box-shadow는 자리를 차지하지 않는다), 바깥 3dp 링은 그려서만 낸다.
    Box(
        modifier = Modifier
            .size(8.dp)
            .drawBehind { drawCircle(StatusRing, radius = size.minDimension / 2 + 3.dp.toPx()) }
            .clip(CircleShape)
            .background(color)
            .clearAndSetSemantics {},
    )
}

@Composable
private fun BigNumber(text: String) {
    Text(
        text,
        style = TextStyle(
            fontFamily = Godo,
            fontSize = 40.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum",
        ).fullLine(),
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun HeroChevron() {
    Icon(
        CampusIcons.HeroChevron,
        contentDescription = null,
        tint = HeroChevronTint,
        modifier = Modifier.size(16.dp),
    )
}

@Composable
private fun eventBadgeText(badge: CampusEventBadge): String = when (badge) {
    CampusEventBadge.Ongoing -> stringResource(R.string.campus_event_ongoing)
    is CampusEventBadge.Days -> stringResource(R.string.campus_event_days, badge.days)
}

private fun monthDay(event: CampusEvent) = "${event.start.monthValue}.${"%02d".format(event.start.dayOfMonth)}"

@Composable
private fun EventHero(hero: CampusHero.Events, onClick: () -> Unit) {
    val accent = LocalHyuabotColors.current.accent
    val first = hero.first
    val badge = eventBadgeText(first.badge)
    val description = stringResource(
        R.string.campus_event_hero_desc,
        stringResource(R.string.campus_event_row_desc, first.title, first.meta, badge),
    )
    HeroSurface(onClick, description) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            BigNumber(badge)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusDot(accent)
                    Text(stringResource(R.string.campus_events_title), style = HeroLabel.fullLine(), color = HeroDim)
                }
                Text(first.title, style = MaterialTheme.typography.titleSmall.fullLine(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    first.meta,
                    style = NumLabel.fullLine(),
                    color = HeroDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HeroChevron()
        }
        if (hero.rest.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val pull = 4.dp.roundToPx()
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height - pull) { placeable.place(0, -pull) }
                    }
                    .fillMaxWidth(),
            ) {
                HorizontalDivider(color = HeroRule)
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    hero.rest.forEach { event ->
                        Row(
                            modifier = Modifier.heightIn(min = 28.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                monthDay(event),
                                style = HeroNumLabel,
                                color = HeroDim,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.widthIn(min = 30.dp),
                            )
                            Text(
                                event.title,
                                style = MaterialTheme.typography.bodyMedium.fullLine(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(eventBadgeText(event.badge), style = HeroNumLabel, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

// endregion

// region sections

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = sectionHeaderStyle().fullLine(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun cardColor() = MaterialTheme.colorScheme.surfaceContainerLow

@Composable
private fun EventsSection(events: List<CampusEvent>, actions: CampusActions) {
    val scheme = MaterialTheme.colorScheme
    val openCalendar = { actions.onSelect(CampusDestination.Calendar) }
    // 머리 줄: 보이는 높이 18, 터치 48(위아래 15씩 넓힘) → 위 여백은 28 - 15, 카드는 6 아래에 오도록 9만 끌어올린다.
    Column(modifier = Modifier.padding(top = SectionGap - 15.dp)) {
        Row(
            // 오른쪽 32 - 8: '전체 보기' 글자 오른쪽 끝은 카드 모서리 안쪽(32), 터치는 그 바깥 8까지.
            modifier = Modifier.fillMaxWidth().padding(start = HeaderInset, end = HeaderInset - 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SectionHeader(stringResource(R.string.campus_events_title))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = openCalendar)
                    .minimumInteractiveComponentSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(stringResource(R.string.campus_events_all), style = HeroLabel.fullLine(), color = scheme.primary)
                Icon(CampusIcons.LinkChevron, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(12.dp))
            }
        }
        // 터치 높이 48로 넓힌 머리 줄과 보드의 간격(머리 아래 6)의 차이만큼 카드를 끌어올린다.
        Column(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val pull = 9.dp.roundToPx()
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height - pull) { placeable.place(0, -pull) }
                }
                .padding(horizontal = ScreenGutter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardRadius))
                .background(cardColor()),
        ) {
            events.forEachIndexed { index, event ->
                EventRow(event, showsDivider = index > 0, onClick = openCalendar)
            }
        }
    }
}

@Composable
private fun EventRow(event: CampusEvent, showsDivider: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val badge = eventBadgeText(event.badge)
    val description = stringResource(R.string.campus_event_row_desc, event.title, event.meta, badge)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .height(IntrinsicSize.Min)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = description }
            .padding(start = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.width(26.dp).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
            Text(
                event.start.dayOfMonth.toString(),
                style = TextStyle(fontFamily = Godo, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum").fullLine(),
            )
            Text(
                event.start.dayOfWeek.getDisplayName(DateTextStyle.SHORT, Locale.getDefault()),
                style = MaterialTheme.typography.labelMedium.fullLine(),
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            if (showsDivider) HorizontalDivider(color = scheme.outlineVariant)
            Row(
                modifier = Modifier.weight(1f, fill = false).padding(top = 10.dp, bottom = 10.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        event.title,
                        style = MaterialTheme.typography.bodyMedium.fullLine().copy(fontWeight = FontWeight.Bold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        event.meta,
                        style = NumLabel.fullLine(),
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(LocalHyuabotColors.current.brandTint)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        badge,
                        style = BadgeLabel,
                        color = scheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolsSection(actions: CampusActions) {
    val columns = CampusLogic.toolColumns(LocalDensity.current.fontScale)
    Column(
        modifier = Modifier
            .padding(top = SectionGap, start = ScreenGutter, end = ScreenGutter)
            .onGloballyPositioned { actions.onToolsBounds(it.boundsInRoot()) },
    ) {
        SectionHeader(stringResource(R.string.campus_tools_title), Modifier.padding(start = CardInset, bottom = HeaderGap))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tools.chunked(columns).forEach { rowTools ->
                Row(
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowTools.forEach { tool ->
                        ToolTile(tool, Modifier.weight(1f).fillMaxHeight()) { actions.onSelect(tool.destination) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTile(tool: CampusTool, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(CardRadius),
        color = cardColor(),
        modifier = modifier.heightIn(min = 80.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp).semantics(mergeDescendants = true) { role = Role.Button },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Icon(tool.icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
            Text(
                stringResource(tool.label),
                style = MaterialTheme.typography.labelLarge.fullLine().copy(lineHeight = 18.sp),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SupportSection(actions: CampusActions) {
    Column(modifier = Modifier.padding(top = SectionGap, start = ScreenGutter, end = ScreenGutter)) {
        SectionHeader(stringResource(R.string.campus_support_title), Modifier.padding(start = CardInset, bottom = HeaderGap))
        // 행은 보이는 높이 44, 터치 48: 48 높이 행을 4씩 겹쳐 쌓고(겹친 곳은 아래 행이 받음) 위아래 2를 묶음 모서리에서 잘라낸다.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardRadius))
                .background(cardColor())
                .layout { measurable, constraints ->
                    val bleed = 2.dp.roundToPx()
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height - 2 * bleed) { placeable.place(0, -bleed) }
                },
            verticalArrangement = Arrangement.spacedBy((-4).dp),
        ) {
            supportRows.forEachIndexed { index, row -> SupportRowItem(row, showsDivider = index > 0, actions) }
        }
    }
}

@Composable
private fun SupportRowItem(row: SupportRow, showsDivider: Boolean, actions: CampusActions) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalHyuabotColors.current
    val label = stringResource(row.label)
    val donate = row.destination == CampusDestination.Donate
    val donateDescription = stringResource(R.string.campus_donate_desc)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button) { actions.onSelect(row.destination) }
            .then(if (donate) Modifier.clearAndSetSemantics { contentDescription = donateDescription; role = Role.Button } else Modifier),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.align(Alignment.CenterVertically).size(32.dp).clip(RoundedCornerShape(9.dp)).background(colors.brandTint),
                contentAlignment = Alignment.Center,
            ) {
                Icon(row.icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f).align(Alignment.CenterVertically)) {
                if (showsDivider) HorizontalDivider(color = scheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = if (showsDivider) 43.dp else 44.dp).padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge.fullLine(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (donate) {
                        Icon(CampusIcons.ArrowUpRight, contentDescription = null, tint = colors.iconTertiary, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}

// endregion
