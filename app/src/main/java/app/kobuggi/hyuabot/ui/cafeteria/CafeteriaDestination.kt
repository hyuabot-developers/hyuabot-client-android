package app.kobuggi.hyuabot.ui.cafeteria

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaMenuReportTarget
import app.kobuggi.hyuabot.service.cafeteria.CafeteriaReportKind
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.navigation.MapRoute
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import kotlinx.coroutines.delay

private const val ANCHOR_BOARD = 0
private const val ANCHOR_MEALS = 1

/** 학식 탭. 화면은 [CafeteriaScreen]이 그리고 이 Destination은 호스트(공유 · 시트 · 코치마크 · 로그)만 맡는다. */
@Composable
fun CafeteriaDestination(
    tab: String = "",
    fixture: String = "",
    onOpenMap: (MapRoute) -> Unit,
    viewModel: CafeteriaViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val anchors = rememberCoachmarkAnchors(2)
    ShowCoachmarkOnce(Coachmarks.CAFETERIA) {
        listOf(
            CoachmarkStep({ anchors.views[ANCHOR_MEALS] }, R.string.coachmark_cafeteria_tab_title, R.string.coachmark_cafeteria_tab_desc),
            CoachmarkStep({ anchors.views[ANCHOR_BOARD] }, R.string.coachmark_cafeteria_date_title, R.string.coachmark_cafeteria_date_desc),
            CoachmarkStep({ null }, R.string.coachmark_cafeteria_widget_title, R.string.coachmark_cafeteria_widget_desc, centered = true),
        )
    }
    LaunchedEffect(viewModel) { viewModel.start(tab.takeIf { it.isNotEmpty() }) }

    val liveState by viewModel.state.collectAsStateWithLifecycle()
    // Debug only: hyuabot://debug/cafeteria?state=default|tomorrow|loading|failed|emptyMeal|emptyDay|sheet|sheetLocation|reports|reportSheet|photos.
    val fixtureName = remember(fixture) {
        fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }?.substringAfter("state=")?.substringBefore("&")
    }
    val fixtureState = remember(fixtureName) { fixtureName?.let(CafeteriaFixture::byName) }
    val state = fixtureState ?: liveState
    var sheetSeq by rememberSaveable { mutableStateOf(fixtureName?.let(CafeteriaFixture::sheetSeq)) }
    var reportSheetOpen by rememberSaveable { mutableStateOf(fixtureName?.let(CafeteriaFixture::opensReportSheet) == true) }
    var reportInitial by remember { mutableStateOf<CafeteriaMenuReportTarget?>(null) }
    var photo by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event -> Toast.makeText(context, reportEventMessage(event), Toast.LENGTH_SHORT).show() }
    }
    val actions = remember(viewModel, anchors, fixtureName) {
        CafeteriaActions(
            onPickDate = { date ->
                AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_DATE_CHANGED, type = AnalyticsContentType.DATE_CONTROL)
                viewModel.select(date)
            },
            onMoveWeek = { delta ->
                val item = if (delta < 0) AnalyticsItem.CAFETERIA_PREVIOUS_DATE else AnalyticsItem.CAFETERIA_NEXT_DATE
                AnalyticsManager.logSelect(item, type = AnalyticsContentType.DATE_CONTROL)
                viewModel.select(viewModel.state.value.date.plusWeeks(delta.toLong()))
            },
            onToday = viewModel::goToday,
            onSelectMeal = viewModel::selectMeal,
            onShare = { text ->
                AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_SHARE_BUTTON)
                shareCafeteriaText(context, text)
            },
            onInfo = { seq -> sheetSeq = seq },
            onRetry = viewModel::retry,
            onAnchor = { anchor, bounds ->
                anchors.place(if (anchor == CafeteriaAnchor.Board) ANCHOR_BOARD else ANCHOR_MEALS, bounds)
            },
            onOpenReport = { target ->
                AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_REPORT_OPEN)
                reportInitial = target
                reportSheetOpen = true
            },
            onSendReport = { kind, target, withdraw ->
                val item = when {
                    withdraw -> AnalyticsItem.CAFETERIA_REPORT_WITHDRAW
                    kind == CafeteriaReportKind.SoldOut -> AnalyticsItem.CAFETERIA_REPORT_SOLD_OUT
                    else -> AnalyticsItem.CAFETERIA_REPORT_CHANGED
                }
                AnalyticsManager.logSelect(item)
                // 디버그 화면 값으로는 실제 서버에 제보하지 않는다.
                if (fixtureName == null) viewModel.sendReport(kind, target, withdraw)
            },
            onOpenPhoto = { url, title ->
                AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_PHOTO_OPEN)
                photo = url to title
            },
        )
    }
    // 보이는 동안 매 분(0초에 맞춰) 그리고 다시 앞으로 올 때 시각을 갱신해 운영 중 배지를 다시 계산한다.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // 다시 앞으로 오면 시각부터 맞춘 뒤(자정을 넘겼을 수 있다) 그동안 바뀐 제보를 받는다.
            viewModel.tick()
            viewModel.refreshReports()
            while (true) {
                viewModel.tick()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        CoachmarkAnchorLayer(anchors)
        CafeteriaScreen(state, actions)
    }

    photo?.let { (url, title) -> CafeteriaPhotoViewer(url, title, onDismiss = { photo = null }) }

    if (reportSheetOpen) {
        val korean = currentLocale().language == "ko"
        val sources = (state.load as? CafeteriaLoad.Ready)?.sources.orEmpty()
        // 시트가 열린 동안에도 제보 · 시각이 바뀌면 함께 바뀐다. 제보할 메뉴가 없어지면 닫는다.
        val groups = remember(sources, state.isToday, state.nowMinutes, state.reports, korean) {
            if (state.isToday) CafeteriaReportLogic.groups(sources, state.nowMinutes, korean, state.reports) else emptyList()
        }
        if (groups.isEmpty()) {
            LaunchedEffect(Unit) { reportSheetOpen = false }
        } else {
            CafeteriaReportSheet(groups, reportInitial, actions.onSendReport, onDismiss = { reportSheetOpen = false })
        }
    }

    val openSeq = sheetSeq
    if (openSeq != null) {
        val source by produceState<CafeteriaSource?>(initialValue = null, openSeq, state.date, state.today) {
            value = sheetSource(viewModel, openSeq, state, fixtureName)
            if (value == null) sheetSeq = null
        }
        source?.let {
            CafeteriaInfoSheet(
                source = it,
                nowMinutes = state.nowMinutes,
                onOpenMap = {
                    sheetSeq = null
                    onOpenMap(
                        MapRoute(
                            focusName = resources.getString(cafeteriaNameRes(it.seq)),
                            focusLat = it.latitude,
                            focusLng = it.longitude,
                        ),
                    )
                },
                onDismiss = { sheetSeq = null },
            )
        }
    }
}

@StringRes
private fun reportEventMessage(event: CafeteriaReportEvent): Int = when (event) {
    CafeteriaReportEvent.Sent -> R.string.cafeteria_report_toast_sent
    CafeteriaReportEvent.Withdrawn -> R.string.cafeteria_report_toast_withdrawn
    CafeteriaReportEvent.MenuChanged -> R.string.cafeteria_report_toast_menu_changed
    CafeteriaReportEvent.RateLimited -> R.string.cafeteria_report_toast_rate_limited
    CafeteriaReportEvent.Failed -> R.string.cafeteria_report_toast_failed
}

/** 정보 시트는 고른 날짜와 상관없이 오늘 기준이다. 오늘 값을 못 받으면 고른 날의 값으로 대신한다. */
private suspend fun sheetSource(
    viewModel: CafeteriaViewModel,
    seq: Int,
    state: CafeteriaUiState,
    fixtureName: String?,
): CafeteriaSource? {
    if (fixtureName != null) return CafeteriaFixture.sheetSources(fixtureName).firstOrNull { it.seq == seq }
    val shown = (state.load as? CafeteriaLoad.Ready)?.sources?.firstOrNull { it.seq == seq }
    if (state.isToday && shown != null) return shown
    return viewModel.todaySources()?.firstOrNull { it.seq == seq } ?: shown
}
