package app.kobuggi.hyuabot.ui.cafeteria

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.time.MealPeriod
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFabClearance
import app.kobuggi.hyuabot.ui.common.compose.HyuabotIcons
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.navigation.TabReselect
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import java.time.LocalDate
import kotlin.math.roundToInt

/** 코치마크가 가리킬 화면 부분. */
enum class CafeteriaAnchor { Board, Meals }

/** 학식 화면의 동작. 이동 · 공유 · 로그는 호스트가 맡고, 화면은 람다로만 알린다. */
data class CafeteriaActions(
    val onPickDate: (LocalDate) -> Unit = {},
    val onMoveWeek: (Int) -> Unit = {},
    val onToday: () -> Unit = {},
    val onSelectMeal: (MealPeriod) -> Unit = {},
    val onShare: (String) -> Unit = {},
    val onInfo: (Int) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAnchor: (CafeteriaAnchor, Rect) -> Unit = { _, _ -> },
    /** 제보 시트를 연다. 카드 행을 길게 눌렀으면 그 행을 펼쳐 둔다. */
    val onOpenReport: (CafeteriaMenuReportTarget?) -> Unit = {},
    val onSendReport: CafeteriaReportSend = { _, _, _ -> },
)

/** 리스트 항목 종류. 같은 종류끼리만 재사용되게 [LazyColumn]에 알린다. */
private enum class CafeteriaItem { Board, Meals, Loading, Failed, Empty, Card }

/**
 * 학식 탭 화면: 큰 제목 툴바(오늘 · 공유) · 날짜 보드 · 식사 세그먼트 · 식당별 메뉴 카드.
 * 상태 계산은 [CafeteriaDisplayLogic], 동작은 [CafeteriaActions]로 호스트에 맡긴다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CafeteriaScreen(state: CafeteriaUiState, actions: CafeteriaActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val resources = LocalResources.current
    val korean = currentLocale().language == "ko"
    val mealTitle = stringResource(state.meal.labelRes)
    val sources = (state.load as? CafeteriaLoad.Ready)?.sources.orEmpty()
    val priceTemplate = stringResource(R.string.cafeteria_price_format)
    val priceFormat = remember(priceTemplate) { { amount: String -> priceTemplate.format(amount) } }
    val counts = remember(sources) { CafeteriaDisplayLogic.counts(sources) }
    val cards = remember(sources, state.meal, state.isToday, state.nowMinutes, korean, priceFormat, state.reports) {
        CafeteriaDisplayLogic.cards(sources, state.meal, state.isToday, state.nowMinutes, korean, priceFormat, state.reports, acceptsReports = state.isToday)
    }
    val reportAvailability = remember(sources, state.isToday, state.load, state.nowMinutes, korean, state.reports) {
        CafeteriaReportLogic.availability(sources, state.isToday, state.load is CafeteriaLoad.Ready, state.nowMinutes, korean, state.reports)
    }
    val emptyState = remember(counts, state.meal) { CafeteriaDisplayLogic.emptyState(state.meal, counts) }
    val shareText = remember(sources, state.meal, state.date, mealTitle, priceFormat) {
        CafeteriaDisplayLogic.shareText(sources, state.meal, state.date, mealTitle, priceFormat) { seq -> resources.getString(cafeteriaNameRes(seq)) }
    }
    val fullDate = rememberDateText(state.date)

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // 접히는 동안 매 프레임 화면 전체를 다시 그리지 않도록, 절반을 넘는 순간에만 바뀌는 값으로 읽는다.
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }
    ReportBarCollapsed(collapsed)
    val listState = rememberLazyListState()
    LaunchedEffect(listState, scrollBehavior) {
        TabReselect.flow.collect { tab ->
            if (tab == TopLevelTab.Cafeteria) {
                scrollBehavior.state.heightOffset = 0f
                listState.animateScrollToItem(0)
            }
        }
    }

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = { CafeteriaReportFab(reportAvailability, onOpen = { actions.onOpenReport(null) }) },
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.cafeteria),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .offset { IntOffset((4.dp.toPx() * (1f - scrollBehavior.state.collapsedFraction)).roundToInt(), 0) }
                            .semantics { heading() },
                    )
                },
                actions = {
                    if (!state.isToday) TodayPill(actions.onToday)
                    ShareButton(shareText, stringResource(R.string.cafeteria_share_a11y, fullDate, mealTitle), actions.onShare)
                    Spacer(Modifier.width(4.dp))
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
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            // FAB가 마지막 카드를 가리지 않게 한다.
            contentPadding = PaddingValues(bottom = AutoRefreshFabClearance),
        ) {
            item(key = "board", contentType = CafeteriaItem.Board) {
                CafeteriaDateBoard(
                    date = state.date,
                    today = state.today,
                    fullDate = fullDate,
                    onPickDate = actions.onPickDate,
                    onMoveWeek = actions.onMoveWeek,
                    onBounds = { actions.onAnchor(CafeteriaAnchor.Board, it) },
                )
            }
            item(key = "meals", contentType = CafeteriaItem.Meals) {
                CafeteriaMealSegments(
                    selected = state.meal,
                    enabled = state.load !is CafeteriaLoad.Loading,
                    onSelect = actions.onSelectMeal,
                    onBounds = { actions.onAnchor(CafeteriaAnchor.Meals, it) },
                    emptyMeals = if (state.load is CafeteriaLoad.Ready) counts.filterValues { it == 0 }.keys else emptySet(),
                )
            }
            when (state.load) {
                CafeteriaLoad.Loading -> item(key = "loading", contentType = CafeteriaItem.Loading) { CafeteriaLoadingCards() }
                CafeteriaLoad.Failed -> item(key = "failed", contentType = CafeteriaItem.Failed) { CafeteriaFailedBlock(actions.onRetry) }
                is CafeteriaLoad.Ready -> if (emptyState != null) {
                    item(key = "empty", contentType = CafeteriaItem.Empty) {
                        // 날짜판·식사 탭 아래 남은 높이의 한가운데에 놓는다.
                        val remaining by remember {
                            derivedStateOf {
                                val info = listState.layoutInfo
                                val used = info.visibleItemsInfo.filter { it.key == "board" || it.key == "meals" }.sumOf { it.size }
                                (info.viewportSize.height - used - info.afterContentPadding).coerceAtLeast(0)
                            }
                        }
                        val height = with(LocalDensity.current) { remaining.toDp() }
                        CafeteriaEmptyBlock(
                            emptyState, state.date, mealTitle, actions.onSelectMeal, actions.onPickDate,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).height(height),
                        )
                    }
                } else {
                    itemsIndexed(cards, key = { _, card -> card.seq }, contentType = { _, _ -> CafeteriaItem.Card }) { index, card ->
                        CafeteriaMenuCard(
                            card,
                            mealTitle,
                            topGap = if (index == 0) 8.dp else 16.dp,
                            onInfo = actions.onInfo,
                            onReportRow = actions.onOpenReport,
                            onSend = actions.onSendReport,
                        )
                    }
                }
            }
        }
    }
}

/** '오늘' 토널 알약: 보이는 32 · 좌우 14 · r16, 터치 48. 고른 날이 오늘이 아닐 때만 보인다. */
@Composable
private fun TodayPill(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.cafeteria_today_a11y)
    Box(
        modifier = Modifier
            .heightIn(min = CafeteriaTouch)
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(16.dp)).background(scheme.primaryContainer).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.cafeteria_today),
                style = MaterialTheme.typography.labelLarge.copy(lineHeight = 18.sp),
                color = scheme.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}

/** 공유 버튼. 보낼 메뉴가 없으면([shareText]가 null) 꺼진다. */
@Composable
private fun ShareButton(shareText: String?, description: String, onShare: (String) -> Unit) {
    IconButton(
        onClick = { shareText?.let(onShare) },
        enabled = shareText != null,
        modifier = Modifier.size(CafeteriaTouch).semantics { contentDescription = description },
    ) {
        Icon(HyuabotIcons.IosShare, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}
