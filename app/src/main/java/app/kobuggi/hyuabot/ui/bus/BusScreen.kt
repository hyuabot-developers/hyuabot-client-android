package app.kobuggi.hyuabot.ui.bus

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.alternative.BusAlternativeCard
import app.kobuggi.hyuabot.ui.bus.alternative.BusAlternativeCardModel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.ServiceEndedCard
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshController
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFab
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFabClearance
import app.kobuggi.hyuabot.ui.common.compose.HyuabotPullToRefresh
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.LocalTopBarNestedScroll
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.navigation.TabReselect
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import kotlin.math.roundToInt

/** 버스 화면의 동작. 이동 · 시트 · 로그는 호스트가 맡고, 화면은 람다로만 알린다. */
data class BusActions(
    val onSelectTab: (BusTab) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onStopInfo: (BusSectionSpec) -> Unit = {},
    val onTimetable: (BusSectionSpec) -> Unit = {},
    val onLog: (BusSectionSpec) -> Unit = {},
    /** 실시간 도착 행: (카드, 노선 ID, 노선 이름). 버스 위치 시트를 연다. */
    val onArrival: (BusSectionSpec, Int, String) -> Unit = { _, _, _ -> },
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNotice: (String) -> Unit = {},
    val onSegmentBounds: (Rect) -> Unit = {},
)

private enum class BusItem { Segments, Notice, Hero, Card, Alternative, Error }

/** 탭의 페이지 색조. 세그먼트와 새로고침 FAB가 같이 쓴다. */
private val BusTab.tone: HyuabotSegmentTone
    get() = if (this == BusTab.City) HyuabotSegmentTone.BusGreen else HyuabotSegmentTone.BusRed

@Composable
private fun BusTab.label(): String = stringResource(
    when (this) {
        BusTab.City -> R.string.bus_tab_city
        BusTab.Seoul -> R.string.bus_tab_seoul
        BusTab.Suwon -> R.string.bus_tab_suwon
    },
)

/**
 * 버스 탭 화면: 큰 제목 + 설정 · 세그먼트 · 공지 행 · 히어로 · 정류장 카드.
 * 상태 계산은 [BusDisplayLogic], 동작은 [BusActions]로 호스트에 맡긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusScreen(
    state: BusUiState,
    layout: BusRealtimeLayout,
    selectedTab: BusTab,
    isRefreshing: Boolean,
    actions: BusActions,
    modifier: Modifier = Modifier,
    autoRefresh: AutoRefreshController? = null,
    /** 정류장 카드 아래 대체 경로 카드. 없으면 그리지 않는다. */
    alternative: BusAlternativeCardModel? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }
    ReportBarCollapsed(collapsed)
    val listState = rememberLazyListState()
    LaunchedEffect(listState, scrollBehavior) {
        TabReselect.flow.collect { reselected ->
            if (reselected == TopLevelTab.Bus) {
                scrollBehavior.state.heightOffset = 0f
                listState.animateScrollToItem(0)
            }
        }
    }
    val noticeRotation = rememberNoticeRotation((state as? BusUiState.Ready)?.model?.notices.orEmpty().size)

    Scaffold(
        modifier = modifier,
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            // 색은 위 세그먼트와 같은 탭 상태에서 정한다(시내 초록, 그 밖 빨강).
            if (autoRefresh != null) AutoRefreshFab(autoRefresh, selectedTab.tone, onClick = actions.onRefresh)
        },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.tabbar_bus),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .offset { IntOffset((4.dp.toPx() * (1f - scrollBehavior.state.collapsedFraction)).roundToInt(), 0) }
                            .semantics { heading() },
                    )
                },
                actions = {
                    IconButton(onClick = actions.onSettings) {
                        Icon(
                            HyuabotIcons.Tune,
                            contentDescription = stringResource(R.string.bus_settings_a11y),
                            // 상단바 아이콘은 탭마다 18dp로 맞춘다(셔틀 날씨 · 설정).
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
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
            HyuabotPullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = actions.onRefresh,
                loadingLabel = stringResource(R.string.bus_loading),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = if (autoRefresh != null) AutoRefreshFabClearance else 24.dp),
                ) {
                    item(key = "segments", contentType = BusItem.Segments) {
                        BusSegmentedRow(
                            items = BusTab.entries,
                            selected = selectedTab,
                            onSelect = actions.onSelectTab,
                            labelOf = { it.label() },
                            groupLabel = stringResource(R.string.bus_segment_group),
                            enabled = state !is BusUiState.Loading,
                            onBounds = actions.onSegmentBounds,
                            tone = selectedTab.tone,
                        )
                    }
                    when (state) {
                        BusUiState.Loading -> busLoadingItems(layout.sections(selectedTab))
                        BusUiState.Failed -> item(key = "error", contentType = BusItem.Error) {
                            BusErrorBlock(
                                stringResource(R.string.bus_realtime_error_title),
                                stringResource(R.string.bus_error_body),
                                stringResource(R.string.bus_retry),
                                actions.onRetry,
                                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        is BusUiState.Ready -> busReadyItems(
                            tab = selectedTab,
                            model = state.model,
                            noticeRotation = noticeRotation,
                            actions = actions,
                            alternative = alternative,
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.busReadyItems(
    tab: BusTab,
    model: BusScreenModel,
    noticeRotation: NoticeRotation,
    actions: BusActions,
    alternative: BusAlternativeCardModel?,
) {
    val tabModel = model.tab(tab)
    if (model.notices.isNotEmpty()) {
        // 5초 공지 넘김은 이 행 안에서만 다시 그린다.
        item(key = "notice", contentType = BusItem.Notice) { RotatingNoticeRow(model.notices, noticeRotation, actions.onNotice) }
    }
    if (tabModel.hero.isNotEmpty()) {
        item(key = "hero-$tab", contentType = BusItem.Hero) { BusHero(tabModel.hero, tabModel.cards) }
    } else {
        // 도착 예정 버스가 하나도 없으면 히어로 자리에 셔틀 · 전철과 같은 가운데 정렬 안내.
        item(key = "ended-$tab", contentType = BusItem.Hero) {
            ServiceEndedCard(
                title = stringResource(R.string.bus_empty_title),
                body = stringResource(R.string.service_ended_body),
                modifier = Modifier.padding(start = BusGutter, end = BusGutter, top = BusSectionGap),
            )
        }
    }
    tabModel.cards.forEachIndexed { index, card ->
        item(key = "card-$tab-${card.spec.stopId}-${card.spec.routeIds.joinToString("-")}", contentType = BusItem.Card) {
            BusCard(
                busCardDescription(card.spec),
                topGap = if (index == 0 && tabModel.hero.isNotEmpty()) BusSectionGap else 16.dp,
            ) {
                BusCardHeader(card.spec) { actions.onStopInfo(card.spec) }
                if (card.rows.isEmpty()) {
                    BusEmptyRow()
                } else {
                    val destination = card.spec.destinationStopId?.let { busShortName(it) }.orEmpty()
                    val chevronSlot = card.rows.any { BusApproachLogic.routeIdFor(it) != null }
                    card.rows.forEach { row ->
                        val routeId = BusApproachLogic.routeIdFor(row)
                        // 같은 행이면 같은 람다를 넘겨 15초 갱신에 바뀌지 않은 행이 다시 그려지지 않게 한다.
                        val onClick = remember(card.spec, routeId, row.route, actions) {
                            routeId?.let { id -> { actions.onArrival(card.spec, id, row.route) } }
                        }
                        BusArrivalRowItem(row, destination, onClick = onClick, chevronSlot = chevronSlot)
                    }
                }
                BusCardFooter(card.spec, { actions.onTimetable(card.spec) }, { actions.onLog(card.spec) })
            }
        }
    }
    if (alternative != null) {
        item(key = "alternative-$tab", contentType = BusItem.Alternative) { BusAlternativeCard(alternative) }
    }
}

private fun LazyListScope.busLoadingItems(sections: List<BusSectionSpec>) {
    item(key = "hero-skeleton", contentType = BusItem.Hero) { BusHeroSkeleton() }
    sections.forEach { spec ->
        item(key = "skeleton-${spec.stopId}-${spec.routeIds.joinToString("-")}", contentType = BusItem.Card) {
            BusCard(busCardDescription(spec)) {
                BusCardHeader(spec) {}
                repeat(3) {
                    BusRowDivider()
                    BusSkeletonRow(it)
                }
                BusCardFooter(spec, {}, {})
            }
        }
    }
}
