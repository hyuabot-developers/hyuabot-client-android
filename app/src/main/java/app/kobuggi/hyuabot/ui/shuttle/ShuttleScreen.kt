package app.kobuggi.hyuabot.ui.shuttle

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.BusIcons
import app.kobuggi.hyuabot.ui.bus.BusNotice
import app.kobuggi.hyuabot.ui.bus.BusNoticeRow
import app.kobuggi.hyuabot.ui.bus.BusRowDivider
import app.kobuggi.hyuabot.ui.common.compose.HyuabotPullToRefresh
import app.kobuggi.hyuabot.ui.common.compose.LocalTopBarNestedScroll
import app.kobuggi.hyuabot.ui.common.compose.ReportBarCollapsed
import app.kobuggi.hyuabot.ui.common.compose.animationsEnabled
import app.kobuggi.hyuabot.ui.navigation.TabReselect
import app.kobuggi.hyuabot.ui.navigation.TopLevelTab
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** 셔틀 화면의 동작. 이동 · 시트 · 알림은 호스트가 맡고, 화면은 람다로만 알린다. */
internal data class ShuttleActions(
    val onSelectStop: (ShuttleStop) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onStopInfo: (ShuttleStopSpec) -> Unit = {},
    val onNearest: () -> Unit = {},
    val onTimetable: (ShuttleStop, ShuttleDirection) -> Unit = { _, _ -> },
    val onVia: (ShuttleViaSpec) -> Unit = {},
    val onAlarm: (ShuttleAlarmSpec) -> Unit = {},
    val onAltStop: (ShuttleAltStopSpec) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNotice: (String) -> Unit = {},
    val onFocusConsumed: () -> Unit = {},
    val onChipBounds: (Rect) -> Unit = {},
)

private enum class ShuttleItem { Notice, Chips, Location, Stale, Hero, Card, Error }

private const val NOTICE_INTERVAL_MILLIS = 5_000L

/**
 * 셔틀 탭 화면: 큰 제목 + 설정 · 공지 · 정류장 칩 · 위치 줄 · 히어로 · 방면 카드.
 * 표시 규칙은 [ShuttleDisplayLogic]이 계산한 [state]를 그대로 그리고, 동작은 [ShuttleActions]로 호스트에 맡긴다.
 *
 * @param focusDirection 딥링크로 받은 방면. 그 카드로 스크롤한 뒤 [ShuttleActions.onFocusConsumed]를 부른다.
 * @param initialExpandedKey 처음에 펼쳐 둘 행의 [ShuttleRow.key](디버그 픽스처용).
 * @param initialDiagram 처음에 노선도를 펼쳐 둘 방면(디버그 픽스처용).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShuttleScreen(
    state: ShuttleUiState,
    selectedStop: ShuttleStop,
    locationMode: ShuttleLocationMode,
    presence: ShuttlePresence?,
    settings: ShuttleSettings,
    isRefreshing: Boolean,
    actions: ShuttleActions,
    modifier: Modifier = Modifier,
    focusDirection: ShuttleDirection? = null,
    initialExpandedKey: String? = null,
    initialDiagram: Set<ShuttleDirection> = emptySet(),
) {
    val scheme = MaterialTheme.colorScheme
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction > 0.5f } }
    ReportBarCollapsed(collapsed)
    val listState = rememberLazyListState()
    LaunchedEffect(listState, scrollBehavior) {
        TabReselect.flow.collect { reselected ->
            if (reselected == TopLevelTab.Shuttle) {
                scrollBehavior.state.heightOffset = 0f
                listState.animateScrollToItem(0)
            }
        }
    }
    val ready = state as? ShuttleUiState.Ready
    val notices = remember(ready?.notices) { ready?.notices.orEmpty().map { BusNotice(it.title, it.url) } }
    var noticeIndex by rememberSaveable { mutableIntStateOf(0) }
    val animated = animationsEnabled()
    // 공지는 5초마다 자동으로 넘어간다. 애니메이션을 끄면(배율 0) 멈추고 누를 때만 넘어간다.
    LaunchedEffect(notices.size, noticeIndex, animated) {
        if (notices.size > 1 && animated) {
            delay(NOTICE_INTERVAL_MILLIS)
            noticeIndex = (noticeIndex + 1) % notices.size
        }
    }
    // 정류장 · 정렬을 바꾸면 펼침과 노선도를 닫는다.
    val resetToken = selectedStop.id + settings.orderMode
    var expandedKey by rememberSaveable { mutableStateOf(initialExpandedKey) }
    var diagrams by rememberSaveable(stateSaver = ShuttleStateSavers.DirectionSetSaver) { mutableStateOf(initialDiagram) }
    var token by rememberSaveable { mutableStateOf(resetToken) }
    LaunchedEffect(resetToken) {
        if (token != resetToken) {
            token = resetToken
            expandedKey = null
            diagrams = emptySet()
        }
    }

    val content = ready?.model?.content
    val showNotices = notices.isNotEmpty() && content !is ShuttleContent.OtherTransitOnly
    val showHero = ready != null && ready.model.hero.isNotEmpty()
    val leadingCount = (if (showNotices) 1 else 0) + 2 + (if (ready?.isStale == true) 1 else 0) + (if (showHero) 1 else 0)
    LaunchedEffect(focusDirection, content) {
        val direction = focusDirection ?: return@LaunchedEffect
        if (content == null) return@LaunchedEffect
        val cards = (content as? ShuttleContent.Directions)?.cards.orEmpty()
        val index = cards.indexOfFirst { it.direction == direction }
        if (index >= 0) listState.animateScrollToItem(leadingCount + index)
        actions.onFocusConsumed()
    }

    Scaffold(
        modifier = modifier,
        containerColor = scheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        stringResource(R.string.tabbar_shuttle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .offset { IntOffset((4.dp.toPx() * (1f - scrollBehavior.state.collapsedFraction)).roundToInt(), 0) }
                            .semantics { heading() },
                    )
                },
                actions = {
                    IconButton(onClick = actions.onSettings) {
                        Icon(BusIcons.SlidersHorizontal, contentDescription = stringResource(R.string.shuttle_c_settings_a11y))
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
                loadingLabel = stringResource(R.string.shuttle_c_loading),
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (showNotices) {
                        item(key = "notice", contentType = ShuttleItem.Notice) {
                            BusNoticeRow(
                                notices = notices,
                                index = noticeIndex,
                                onNext = { noticeIndex = (noticeIndex + 1) % notices.size },
                                onOpen = actions.onNotice,
                                descriptionRes = R.string.shuttle_c_notice_a11y,
                            )
                        }
                    }
                    item(key = "chips", contentType = ShuttleItem.Chips) {
                        ShuttleStopChipGrid(
                            selected = selectedStop,
                            enabled = state !is ShuttleUiState.Loading,
                            onSelect = actions.onSelectStop,
                            onBounds = actions.onChipBounds,
                        )
                    }
                    item(key = "location", contentType = ShuttleItem.Location) {
                        ShuttleLocationRow(
                            mode = locationMode,
                            presence = presence.takeIf { settings.showPresence && state is ShuttleUiState.Ready },
                            stop = selectedStop,
                            infoEnabled = ready != null,
                            onNearest = actions.onNearest,
                            onInfo = { ready?.model?.let { actions.onStopInfo(ShuttleStopSpec(it.stop, it.latitude, it.longitude)) } },
                        )
                    }
                    when (state) {
                        ShuttleUiState.Loading -> shuttleLoadingItems(selectedStop)
                        ShuttleUiState.Failed -> item(key = "error", contentType = ShuttleItem.Error) {
                            ShuttleErrorBlock(
                                onRetry = actions.onRetry,
                                onTimetable = { actions.onTimetable(selectedStop, selectedStop.directions.first()) },
                            )
                        }
                        is ShuttleUiState.Ready -> shuttleReadyItems(
                            ready = state,
                            settings = settings,
                            env = ShuttleRowEnv(
                                model = state.model,
                                showDeparture = settings.showDeparture,
                                expandedKey = expandedKey,
                                onToggle = { key -> expandedKey = if (expandedKey == key) null else key },
                                transfer = state.transfer,
                                locations = state.locations,
                                actions = actions,
                            ),
                            diagrams = diagrams,
                            onToggleDiagram = { direction ->
                                diagrams = if (direction in diagrams) diagrams - direction else diagrams + direction
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun LazyListScope.shuttleReadyItems(
    ready: ShuttleUiState.Ready,
    settings: ShuttleSettings,
    env: ShuttleRowEnv,
    diagrams: Set<ShuttleDirection>,
    onToggleDiagram: (ShuttleDirection) -> Unit,
) {
    val model = ready.model
    val actions = env.actions
    // 갱신에 실패하면 받아 둔 값을 흐리게 두고 배너로 알린다.
    val dim = if (ready.isStale) Modifier.alpha(0.5f) else Modifier
    if (ready.isStale) {
        item(key = "stale", contentType = ShuttleItem.Stale) { ShuttleStaleBanner(onRetry = actions.onRetry) }
    }
    if (model.hero.isNotEmpty()) {
        item(key = "hero", contentType = ShuttleItem.Hero) { ShuttleHero(model.hero, env.showDeparture, dim) }
    }
    when (val content = model.content) {
        is ShuttleContent.Directions -> content.cards.forEach { card ->
            item(key = "card-${card.direction.key}", contentType = ShuttleItem.Card) {
                val open = card.direction in diagrams
                ShuttleDirectionCardView(
                    card = card,
                    env = env,
                    diagramOpen = open,
                    onToggleDiagram = { onToggleDiagram(card.direction) },
                    modifier = dim,
                )
            }
        }
        is ShuttleContent.Order -> item(key = "card-order", contentType = ShuttleItem.Card) {
            ShuttleOrderCardView(content.card, env, dim)
        }
        is ShuttleContent.OtherTransitOnly -> item(key = "card-other", contentType = ShuttleItem.Card) {
            ShuttleOtherTransitCard(content, env, settings.showAlt, dim)
        }
    }
}

@Composable
private fun ShuttleDirectionCardView(
    card: ShuttleDirectionCard,
    env: ShuttleRowEnv,
    diagramOpen: Boolean,
    onToggleDiagram: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = env.model
    val directionName = card.direction.displayName()
    ShuttleCard(modifier) {
        ShuttleCardHeader(
            title = stringResource(R.string.shuttle_c_direction_header, directionName),
            subtitle = null,
            diagram = card.matrix?.let { ShuttleDiagramToggle(diagramOpen, directionName, onToggleDiagram) },
        )
        if (diagramOpen && card.matrix != null) ShuttleRouteMatrix(card.matrix, directionName)
        ShuttleStatusRows(card.status, card.rows, env)
        ShuttleAltRows(card.alts, env)
        ShuttleCardLink(
            text = stringResource(R.string.shuttle_c_timetable),
            description = stringResource(R.string.shuttle_c_timetable_a11y, directionName),
            onClick = { env.actions.onTimetable(model.stop, card.direction) },
        )
    }
}

/** 카드 본문: 도는 방면은 출발 행, 끝난 방면은 '오늘 운행이 끝났어요', 운행이 없는 방면은 요일별 안내. */
@Composable
private fun ShuttleStatusRows(status: ShuttleDirectionStatus, rows: List<ShuttleRow>, env: ShuttleRowEnv) {
    when (status) {
        ShuttleDirectionStatus.Running -> rows.forEach { ShuttleDepartureRow(it, env) }
        ShuttleDirectionStatus.Ended -> ShuttleEndedRow()
        ShuttleDirectionStatus.NoService -> ShuttleNoServiceRow(env.model.isWeekend)
    }
}

/** 다른 교통편 행들. 배지 너비는 화면 전체 행 기준이라 카드가 달라도 글자가 같은 x에서 시작한다. ⓘ는 정류장 위치 시트를 연다. */
@Composable
private fun ShuttleAltRows(alts: List<ShuttleAltRow>, env: ShuttleRowEnv) {
    val model = env.model
    val badgeWidth = rememberAltBadgeWidth(model.allAlts())
    alts.forEach { alt ->
        ShuttleAltRowView(alt, badgeWidth) {
            env.actions.onAltStop(ShuttleAltStopSpec(model.stop, model.latitude, model.longitude, alt))
        }
    }
}

/** 출발 순서 모드: 카드 한 장(최대 8줄) + 방면별 '… 방면 시간표' 링크. 다른 교통편과 노선도는 없다. */
@Composable
private fun ShuttleOrderCardView(
    card: ShuttleOrderCard,
    env: ShuttleRowEnv,
    modifier: Modifier = Modifier,
) {
    val model = env.model
    ShuttleCard(modifier) {
        ShuttleCardHeader(title = stringResource(R.string.shuttle_c_order_title, model.stop.displayName()), subtitle = null, diagram = null)
        ShuttleStatusRows(card.status, card.rows, env)
        card.links.forEach { direction ->
            val name = stringResource(R.string.shuttle_c_order_link, direction.displayName())
            ShuttleCardLink(text = name, description = name, onClick = { env.actions.onTimetable(model.stop, direction) })
        }
    }
}

/** 정류장 전체가 끝났거나 운휴일 때: 공지 · 히어로 · 방면 카드 대신 '다른 교통편' 카드 하나와 '셔틀 전체 시간표' 링크. */
@Composable
private fun ShuttleOtherTransitCard(
    content: ShuttleContent.OtherTransitOnly,
    env: ShuttleRowEnv,
    altEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val model = env.model
    ShuttleCard(modifier) {
        ShuttleCardHeader(
            title = stringResource(R.string.shuttle_c_other_title),
            subtitle = stringResource(R.string.shuttle_c_other_body),
            diagram = null,
        )
        if (content.alts.isEmpty()) {
            BusRowDivider()
            Text(
                stringResource(if (altEnabled) R.string.shuttle_c_alt_none else R.string.shuttle_c_other_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp).heightIn(min = 20.dp),
            )
        }
        ShuttleAltRows(content.alts, env)
        val text = stringResource(R.string.shuttle_c_other_link)
        ShuttleCardLink(text = text, description = text, onClick = { env.actions.onTimetable(model.stop, model.stop.directions.first()) })
    }
}

/** 첫 로딩: 히어로 자리 + 방면 카드 머리(실제 글자) 아래 스켈레톤 행. 행 수는 첫 카드 3 · 나머지 2 · 캠퍼스로 오는 정류장 4. */
private fun LazyListScope.shuttleLoadingItems(stop: ShuttleStop) {
    item(key = "hero-skeleton", contentType = ShuttleItem.Hero) { ShuttleHeroSkeleton() }
    stop.directions.forEachIndexed { index, direction ->
        item(key = "skeleton-${direction.key}", contentType = ShuttleItem.Card) {
            ShuttleCard {
                ShuttleCardHeader(
                    title = stringResource(R.string.shuttle_c_direction_header, direction.displayName()),
                    subtitle = null,
                    diagram = null,
                )
                repeat(if (stop.isInbound) 4 else if (index == 0) 3 else 2) {
                    BusRowDivider()
                    ShuttleSkeletonRow(it)
                }
            }
        }
    }
}
