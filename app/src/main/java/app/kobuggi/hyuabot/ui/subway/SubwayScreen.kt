package app.kobuggi.hyuabot.ui.subway

import app.kobuggi.hyuabot.ui.common.compose.ServiceEndedCard
import app.kobuggi.hyuabot.ui.common.compose.isLargeFont
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshController
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFab
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFabClearance
import app.kobuggi.hyuabot.ui.common.compose.HyuabotPullToRefresh
import app.kobuggi.hyuabot.ui.common.compose.LocalTopBarNestedScroll
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentTrack
import app.kobuggi.hyuabot.ui.common.compose.hyuabotSegmentedButtonColors
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentHeight
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentLabel
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentShape
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentPadding
import app.kobuggi.hyuabot.ui.navigation.TabReselect
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** 전철 탭의 세 갈래. 들어올 때마다 4호선으로 시작한다. */
enum class SubwayTab { Line4, Suin, Transfer }

/** 전철 화면의 동작. 이동 · 로그는 호스트가 맡고, 화면은 람다로만 알린다. */
data class SubwayActions(
    val onTimetable: (SubwayLine, SubwayHeading) -> Unit = { _, _ -> },
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSegmentBounds: (Rect) -> Unit = {},
)

private enum class SubwayItem { Segments, Hero, Card, Transfer, Error }

/**
 * 전철 탭 화면: 큰 제목(앱 바 액션 없음) · 노선 세그먼트 · 노선별 히어로 + 방면 카드 2장 또는 빠른 환승 카드 2장.
 * 상태 계산은 [SubwayDisplayLogic] · [SubwayTransferLogic], 동작은 [SubwayActions]로 호스트에 맡긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubwayScreen(
    state: SubwayUiState,
    isRefreshing: Boolean,
    actions: SubwayActions,
    modifier: Modifier = Modifier,
    initialTab: SubwayTab = SubwayTab.Line4,
    autoRefresh: AutoRefreshController? = null,
) {
    var tab by rememberSaveable(key = "subway-tab-$initialTab") { mutableStateOf(initialTab) }
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // 접히는 동안 매 프레임 화면 전체를 다시 그리지 않도록, 절반을 넘는 순간에만 바뀌는 값으로 읽는다.
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }
    ReportBarCollapsed(collapsed)
    val listState = rememberLazyListState()
    LaunchedEffect(listState, scrollBehavior) {
        TabReselect.flow.collect { reselected ->
            if (reselected == TopLevelTab.Subway) {
                scrollBehavior.state.heightOffset = 0f
                listState.animateScrollToItem(0)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            // 색은 위 세그먼트와 같은 탭 상태에서 정한다.
            if (autoRefresh != null) AutoRefreshFab(autoRefresh, tab.tone, onClick = actions.onRefresh)
        },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.subway),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .offset { IntOffset((4.dp.toPx() * (1f - scrollBehavior.state.collapsedFraction)).roundToInt(), 0) }
                            .semantics { heading() },
                    )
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
                loadingLabel = stringResource(R.string.subway_loading),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = if (autoRefresh != null) AutoRefreshFabClearance else 24.dp),
                ) {
                    item(key = "segments", contentType = SubwayItem.Segments) {
                        SubwayLineSegmentedRow(
                            selected = tab,
                            enabled = state !is SubwayUiState.Loading,
                            onSelect = { tab = it },
                            onBounds = actions.onSegmentBounds,
                        )
                    }
                    when (state) {
                        SubwayUiState.Loading -> subwayLoadingItems(tab, actions)
                        SubwayUiState.Failed -> item(key = "error", contentType = SubwayItem.Error) {
                            SubwayErrorBlock(stringResource(R.string.subway_error_title), actions.onRetry)
                        }
                        is SubwayUiState.Ready -> subwayReadyItems(tab, state.model, actions)
                    }
                }
            }
        }
    }
}

/** 탭의 페이지 색조. 세그먼트와 새로고침 FAB가 같이 쓴다. */
private val SubwayTab.tone: HyuabotSegmentTone
    get() = when (this) {
        SubwayTab.Line4 -> HyuabotSegmentTone.Line4
        SubwayTab.Suin -> HyuabotSegmentTone.Suin
        SubwayTab.Transfer -> HyuabotSegmentTone.Brand
    }

/** 노선 탭이 그리는 노선. 빠른 환승 탭은 null. */
private val SubwayTab.line: SubwayLine?
    get() = when (this) {
        SubwayTab.Line4 -> SubwayLine.Line4
        SubwayTab.Suin -> SubwayLine.Suin
        SubwayTab.Transfer -> null
    }

/** 빠른 환승 카드 두 장: 제목과 머리 아이콘 색(타는 노선 → 갈아탈 노선). */
private enum class TransferDirection(val key: String, @param:StringRes val titleRes: Int, val from: Color, val to: Color) {
    ToIncheon("incheon", R.string.subway_transfer_from_hanyang, SubwayColors.Line4, SubwayColors.Suin),
    ToHanyang("hanyang", R.string.subway_transfer_from_incheon, SubwayColors.Suin, SubwayColors.Line4),
}

private fun LazyListScope.subwayReadyItems(tab: SubwayTab, model: SubwayScreenModel, actions: SubwayActions) {
    val line = tab.line
    if (line == null) {
        TransferDirection.entries.forEach { direction ->
            val routes = if (direction == TransferDirection.ToIncheon) model.toIncheon else model.toHanyang
            item(key = "transfer-${direction.key}", contentType = SubwayItem.Transfer) {
                TransferCard(direction, routes, model.loadedAt)
            }
        }
        return
    }
    val up = if (line == SubwayLine.Line4) model.line4Up else model.suinUp
    val down = if (line == SubwayLine.Line4) model.line4Down else model.suinDown
    item(key = "hero-$tab", contentType = SubwayItem.Hero) {
        if (up.isEmpty() && down.isEmpty()) {
            // 양방향 모두 끝나면 반쪽짜리 '운행 종료' 둘 대신 셔틀 · 버스와 같은 가운데 정렬 안내.
            ServiceEndedCard(
                title = stringResource(R.string.subway_empty_ended),
                body = stringResource(R.string.service_ended_body),
                modifier = Modifier.padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp),
            )
        } else {
            SubwayHero(line, up, down)
        }
    }
    item(key = "card-$tab-up", contentType = SubwayItem.Card) {
        DirectionCard(line, SubwayHeading.Up, up, actions)
    }
    item(key = "card-$tab-down", contentType = SubwayItem.Card) {
        DirectionCard(line, SubwayHeading.Down, down, actions)
    }
}

private fun LazyListScope.subwayLoadingItems(tab: SubwayTab, actions: SubwayActions) {
    val line = tab.line
    if (line == null) {
        TransferDirection.entries.forEach { direction ->
            item(key = "transfer-skeleton-${direction.key}", contentType = SubwayItem.Transfer) {
                SubwayCard {
                    SubwayTransferHeader(stringResource(direction.titleRes), direction.from, direction.to)
                    repeat(2) { SubwaySkeletonRow(it) }
                }
            }
        }
        return
    }
    item(key = "hero-skeleton", contentType = SubwayItem.Hero) { SubwayHeroSkeleton() }
    SubwayHeading.entries.forEach { heading ->
        item(key = "card-skeleton-${heading.api}", contentType = SubwayItem.Card) {
            SubwayCard {
                SubwayDirectionHeader(line, heading)
                repeat(3) { SubwaySkeletonRow(it) }
                SubwayTimetableFooter(line, heading) { actions.onTimetable(line, heading) }
            }
        }
    }
}

/**
 * 방면 카드: 히어로는 요약일 뿐이라 첫 열차부터 모든 열차를 행으로 놓는다(셔틀 · 버스와 같은 규칙).
 * 열차가 하나뿐이고 막차가 아니면 이후 정보가 없다는 한 줄을 덧붙인다(막차면 행의 막차 배지가 말해 준다).
 */
@Composable
private fun DirectionCard(line: SubwayLine, heading: SubwayHeading, rows: List<SubwayArrivalRow>, actions: SubwayActions) {
    SubwayCard {
        SubwayDirectionHeader(line, heading)
        if (rows.isEmpty()) {
            SubwayEmptyRow(stringResource(R.string.subway_empty_ended))
        } else {
            rows.forEach { SubwayTrainRow(it) }
            if (rows.size == 1 && !rows.first().isLast) SubwayEmptyRow(stringResource(R.string.subway_empty_no_more))
        }
        SubwayTimetableFooter(line, heading) { actions.onTimetable(line, heading) }
    }
}

@Composable
private fun TransferCard(direction: TransferDirection, routes: List<SubwayTransferRoute>, loadedAt: LocalDateTime) {
    SubwayCard {
        SubwayTransferHeader(stringResource(direction.titleRes), direction.from, direction.to)
        if (routes.isEmpty()) {
            SubwayEmptyRow(stringResource(R.string.subway_empty_transfer))
        } else {
            routes.forEach { route -> SubwayTransferRouteRow(route, loadedAt) }
        }
    }
}

/**
 * 4호선 · 수인분당선 · 빠른 환승 세그먼트(글자만, 체크 없음 · 통학버스 노선 칸과 같은 모양). 불러오는 동안에는 누를 수 없고 흐려진다.
 * 높이 42(칸 40 + 1px 테두리), 큰 글꼴에서는 라벨 2줄까지 늘어난다.
 */
@Composable
private fun SubwayLineSegmentedRow(selected: SubwayTab, enabled: Boolean, onSelect: (SubwayTab) -> Unit, onBounds: (Rect) -> Unit) {
    val tone = selected.tone
    val colors = hyuabotSegmentedButtonColors(tone)
    val groupLabel = stringResource(R.string.subway_segment_group)
    val large = isLargeFont()
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .padding(start = SubwayGutter, end = SubwayGutter, top = 16.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (enabled) 1f else 0.5f)
            .hyuabotSegmentTrack(tone)
            .semantics { contentDescription = groupLabel }
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        space = (-1).dp,
    ) {
        SubwayTab.entries.forEach { tab ->
            SegmentedButton(
                selected = tab == selected,
                onClick = { onSelect(tab) },
                shape = HyuabotSegmentShape,
                modifier = if (large) Modifier.fillMaxHeight().heightIn(min = HyuabotSegmentHeight) else Modifier.height(HyuabotSegmentHeight),
                enabled = enabled,
                colors = colors,
                contentPadding = HyuabotSegmentPadding,
                icon = {},
                label = { HyuabotSegmentLabel(stringResource(tab.labelRes)) },
            )
        }
    }
}

@get:StringRes
private val SubwayTab.labelRes: Int
    get() = when (this) {
        SubwayTab.Line4 -> R.string.subway_tab_blue
        SubwayTab.Suin -> R.string.subway_tab_yellow
        SubwayTab.Transfer -> R.string.subway_tab_transfer
    }
