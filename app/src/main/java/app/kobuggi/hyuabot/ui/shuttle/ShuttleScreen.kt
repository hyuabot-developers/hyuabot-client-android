package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.ui.common.compose.sectionHeaderStyle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.bus.BusIcons
import app.kobuggi.hyuabot.ui.bus.BusNotice
import app.kobuggi.hyuabot.ui.bus.BusNoticeRow
import app.kobuggi.hyuabot.ui.bus.BusRowDivider
import app.kobuggi.hyuabot.ui.common.compose.ServiceEndedCard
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
    val onSelectFavorites: () -> Unit = {},
    val onToggleFavorite: (ShuttleStop, ShuttleDirection) -> Unit = { _, _ -> },
)

private enum class ShuttleItem { Notice, Chips, Location, Stale, Hero, Card, Error }

private const val NOTICE_INTERVAL_MILLIS = 5_000L

/**
 * 셔틀 탭 화면: 큰 제목 + 설정 · 공지 · 정류장 칩 · 위치 줄 · 히어로 · 방면 카드.
 * 표시 규칙은 [ShuttleDisplayLogic]이 계산한 [state]를 그대로 그리고, 동작은 [ShuttleActions]로 호스트에 맡긴다.
 *
 * @param favorites 저장된 즐겨찾기. 비어 있지 않으면 정류장 칩 위에 즐겨찾기 탭이 보이고 방면 카드 별이 켜진다.
 * @param favoritesMode 즐겨찾기 탭을 보고 있는가([ShuttleUiState.Ready.favorites]로 카드를 그린다).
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
    favorites: List<ShuttleFavorite> = emptyList(),
    favoritesMode: Boolean = false,
) {
    val ready = state as? ShuttleUiState.Ready
    // 칩과 본문이 같은 값을 보도록 Ready면 본문 상태(favorites)를, 불러오는 중이면 뷰모델 값을 쓴다.
    val inFavorites = if (ready != null) ready.favorites != null else favoritesMode && favorites.isNotEmpty()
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
    // 정류장 · 즐겨찾기 탭 · 정렬을 바꾸면 펼침과 노선도를 닫는다.
    val resetToken = (if (inFavorites) "favorites" else selectedStop.id) + settings.orderMode
    var expandedKey by rememberSaveable { mutableStateOf(initialExpandedKey) }
    var diagrams by rememberSaveable(stateSaver = ShuttleStateSavers.DirectionSetSaver) { mutableStateOf(initialDiagram) }
    var favoriteDiagrams by rememberSaveable(stateSaver = ShuttleStateSavers.KeySetSaver) { mutableStateOf(emptySet<String>()) }
    var token by rememberSaveable { mutableStateOf(resetToken) }
    LaunchedEffect(resetToken) {
        if (token != resetToken) {
            token = resetToken
            expandedKey = null
            diagrams = emptySet()
            favoriteDiagrams = emptySet()
        }
    }

    val content = ready?.model?.content
    // 즐겨찾기 탭은 선택 정류장의 '다른 교통편만' 상태와 상관없이 공지를 보인다.
    val showNotices = notices.isNotEmpty() && (inFavorites || content !is ShuttleContent.OtherTransitOnly)
    val showHero = ready != null && !inFavorites && ready.model.hero.isNotEmpty()
    val leadingCount = (if (showNotices) 1 else 0) + 2 + (if (ready?.isStale == true) 1 else 0) + (if (showHero) 1 else 0)
    // 공지는 데이터가 온 뒤 칩 위에 끼어든다. LazyColumn은 보이던 첫 항목(칩)에 위치를 고정하므로 그대로 두면
    // 공지가 화면 위로 밀려 잘린 채 시작한다. 목록 맨 위에 있었다면 공지가 보이도록 처음으로 되돌린다.
    LaunchedEffect(showNotices) {
        if (showNotices && listState.firstVisibleItemIndex <= 1 && !listState.isScrollInProgress) {
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(focusDirection, content, inFavorites) {
        val direction = focusDirection ?: return@LaunchedEffect
        // 딥링크는 정류장을 고르므로 즐겨찾기 탭 상태가 사라진 뒤에 스크롤한다.
        if (content == null || inFavorites) return@LaunchedEffect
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
                            selected = selectedStop.takeUnless { inFavorites },
                            enabled = state !is ShuttleUiState.Loading,
                            onSelect = actions.onSelectStop,
                            onBounds = actions.onChipBounds,
                            // 공지와 정류장 버튼 사이를 버튼 행 간격(8dp)과 같게 맞춘다(그리드 안쪽 여백 4dp 포함).
                            topGap = if (showNotices) 4.dp else 16.dp,
                            favorites = if (favorites.isNotEmpty()) ShuttleFavoritesTab(inFavorites, actions.onSelectFavorites) else null,
                        )
                    }
                    item(key = "location", contentType = ShuttleItem.Location) {
                        ShuttleLocationRow(
                            mode = locationMode,
                            presence = presence.takeIf { settings.showPresence && state is ShuttleUiState.Ready && !inFavorites },
                            stop = selectedStop,
                            infoEnabled = ready != null,
                            onNearest = actions.onNearest,
                            onInfo = { ready?.model?.let { actions.onStopInfo(ShuttleStopSpec(it.stop, it.latitude, it.longitude)) } },
                            favoritesMode = inFavorites,
                        )
                    }
                    when (state) {
                        ShuttleUiState.Loading -> if (inFavorites) shuttleFavoriteLoadingItems(favorites) else shuttleLoadingItems(selectedStop)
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
                            onToggleDiagram = { direction -> diagrams = diagrams.toggled(direction) },
                            favorites = favorites,
                            favoriteDiagrams = favoriteDiagrams,
                            onToggleFavoriteDiagram = { key -> favoriteDiagrams = favoriteDiagrams.toggled(key) },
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
    favorites: List<ShuttleFavorite>,
    favoriteDiagrams: Set<String>,
    onToggleFavoriteDiagram: (String) -> Unit,
) {
    val model = ready.model
    val actions = env.actions
    // 갱신에 실패하면 받아 둔 값을 흐리게 두고 배너로 알린다.
    val dim = if (ready.isStale) Modifier.alpha(0.5f) else Modifier
    if (ready.isStale) {
        item(key = "stale", contentType = ShuttleItem.Stale) { ShuttleStaleBanner(onRetry = actions.onRetry) }
    }
    // 즐겨찾기 탭은 여러 정류장을 섞어 보여 주므로 한 정류장 기준인 히어로를 두지 않는다.
    if (ready.favorites != null) {
        shuttleFavoriteItems(ready.favorites, env, dim, ready.isStale, favoriteDiagrams, onToggleFavoriteDiagram)
        return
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
                    favoriteOn = ShuttleFavorite(model.stop, card.direction) in favorites,
                )
            }
        }
        is ShuttleContent.Order -> item(key = "card-order", contentType = ShuttleItem.Card) {
            ShuttleOrderCardView(content.card, env, dim)
        }
        is ShuttleContent.OtherTransitOnly -> {
            // 히어로 자리: 모든 방면이 끝났거나(Late) 운휴(Halt)일 때 가운데 정렬 안내.
            item(key = "ended", contentType = ShuttleItem.Hero) {
                ServiceEndedCard(
                    title = stringResource(if (content.halted) R.string.shuttle_halt_title else R.string.shuttle_c_ended),
                    body = stringResource(if (content.halted) R.string.shuttle_halt_body else R.string.service_ended_body),
                    modifier = dim.padding(start = ShuttleGutter, end = ShuttleGutter, top = 4.dp),
                )
            }
            item(key = "card-other", contentType = ShuttleItem.Card) {
                ShuttleOtherTransitCard(content, env, settings.showAlt, dim)
            }
        }
    }
}

/**
 * 즐겨찾기 탭: 카드마다 그 정류장의 모델로 행 · 시트 · 시간표 링크를 연다. 배지 너비는 탭 전체 행 기준.
 * 히어로가 없으니 첫 카드가 히어로 자리(위치 줄 아래 4)에 온다. 갱신 실패 배너가 있으면 보통 간격.
 */
private fun LazyListScope.shuttleFavoriteItems(
    cards: List<ShuttleFavoriteCard>,
    env: ShuttleRowEnv,
    dim: Modifier,
    isStale: Boolean,
    diagrams: Set<String>,
    onToggleDiagram: (String) -> Unit,
) {
    val badgeAlts = cards.flatMap { it.card.alts }
    cards.forEachIndexed { index, favoriteCard ->
        val key = favoriteCard.favorite.key
        item(key = "favorite-$key", contentType = ShuttleItem.Card) {
            ShuttleDirectionCardView(
                card = favoriteCard.card,
                env = env.withModel(favoriteCard.model),
                diagramOpen = key in diagrams,
                onToggleDiagram = { onToggleDiagram(key) },
                modifier = dim,
                withStopName = true,
                favoriteOn = true,
                badgeAlts = badgeAlts,
                top = if (index == 0 && !isStale) 4.dp else 16.dp,
            )
        }
    }
}

/**
 * 방면 카드. 정류장 화면은 '… 방면', 즐겨찾기 탭([withStopName])은 '정류장 → 방면'을 머리에 쓰고 나머지는 같다.
 * [badgeAlts]는 배지 너비를 맞출 다른 교통편 행 전체(기본은 그 정류장 화면 전체).
 */
@Composable
private fun ShuttleDirectionCardView(
    card: ShuttleDirectionCard,
    env: ShuttleRowEnv,
    diagramOpen: Boolean,
    onToggleDiagram: () -> Unit,
    modifier: Modifier = Modifier,
    withStopName: Boolean = false,
    favoriteOn: Boolean = false,
    badgeAlts: List<ShuttleAltRow> = env.model.allAlts(),
    top: Dp = 16.dp,
) {
    val model = env.model
    val directionName = card.direction.displayName()
    // 즐겨찾기 탭은 같은 방면이 여러 정류장에 있을 수 있어 낭독 이름에 정류장을 붙인다.
    val stopName = if (withStopName) model.stop.displayName() else null
    val a11yName = stopName?.let { stringResource(R.string.shuttle_c_favorite_a11y_name, it, directionName) }
    val spokenName = a11yName ?: directionName
    ShuttleCard(modifier, top = top) {
        ShuttleCardHeader(
            title = if (stopName != null) {
                stringResource(R.string.shuttle_c_favorite_header, stopName, directionName)
            } else {
                stringResource(R.string.shuttle_c_direction_header, directionName)
            },
            subtitle = null,
            diagram = card.matrix?.let { ShuttleDiagramToggle(diagramOpen, spokenName, onToggleDiagram) },
            titleDescription = a11yName?.let { stringResource(R.string.shuttle_c_direction_header, it) },
            favorite = ShuttleFavoriteToggle(favoriteOn, spokenName) { env.actions.onToggleFavorite(model.stop, card.direction) },
        )
        if (diagramOpen && card.matrix != null) ShuttleRouteMatrix(card.matrix, spokenName)
        ShuttleStatusRows(card.status, card.rows, env)
        if (card.alts.isNotEmpty()) ShuttleAltSectionLabel()
        ShuttleAltRows(card.alts, env, badgeAlts, firstDivider = false)
        ShuttleCardLink(
            text = stringResource(R.string.shuttle_c_timetable),
            description = stringResource(R.string.shuttle_c_timetable_a11y, spokenName),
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

/** 방면 카드 안에서 셔틀 행과 시내버스 행을 가르는 작은 라벨 '다른 교통편'(구분선 + 13 B 회색). */
@Composable
private fun ShuttleAltSectionLabel() {
    BusRowDivider()
    Text(
        stringResource(R.string.shuttle_c_other_title),
        style = sectionHeaderStyle(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
    )
}

/** 다른 교통편 행들. 배지 너비는 화면 전체 행 기준이라 카드가 달라도 글자가 같은 x에서 시작한다. ⓘ는 정류장 위치 시트를 연다. */
@Composable
private fun ShuttleAltRows(
    alts: List<ShuttleAltRow>,
    env: ShuttleRowEnv,
    badgeAlts: List<ShuttleAltRow> = env.model.allAlts(),
    firstDivider: Boolean = true,
) {
    val model = env.model
    val badgeWidth = rememberAltBadgeWidth(badgeAlts)
    alts.forEachIndexed { index, alt ->
        ShuttleAltRowView(alt, badgeWidth, onInfo = {
            env.actions.onAltStop(ShuttleAltStopSpec(model.stop, model.latitude, model.longitude, alt))
        }, divider = index > 0 || firstDivider)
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

/** 정류장 전체가 끝났거나 운휴일 때: 히어로 자리 안내([ServiceEndedCard]) 아래, 방면 카드 대신 '다른 교통편' 카드 하나와 '셔틀 전체 시간표' 링크. */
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
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).heightIn(min = 20.dp),
            )
        }
        ShuttleAltRows(content.alts, env)
        val text = stringResource(R.string.shuttle_c_other_link)
        ShuttleCardLink(text = text, description = text, onClick = { env.actions.onTimetable(model.stop, model.stop.directions.first()) })
    }
}

private fun <T> Set<T>.toggled(item: T): Set<T> = if (item in this) this - item else this + item

/** 즐겨찾기 탭 첫 로딩: 히어로 없이 즐겨찾기 카드 머리(실제 글자) 아래 스켈레톤 행 두 줄. */
private fun LazyListScope.shuttleFavoriteLoadingItems(favorites: List<ShuttleFavorite>) {
    favorites.forEachIndexed { index, favorite ->
        item(key = "skeleton-favorite-${favorite.key}", contentType = ShuttleItem.Card) {
            ShuttleCard(top = if (index == 0) 4.dp else 16.dp) {
                ShuttleCardHeader(
                    title = stringResource(R.string.shuttle_c_favorite_header, favorite.stop.displayName(), favorite.direction.displayName()),
                    subtitle = null,
                    diagram = null,
                )
                repeat(2) {
                    BusRowDivider()
                    ShuttleSkeletonRow(it)
                }
            }
        }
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
