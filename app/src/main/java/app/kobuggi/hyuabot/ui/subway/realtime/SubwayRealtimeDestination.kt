package app.kobuggi.hyuabot.ui.subway.realtime

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.os.bundleOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.navigation.SubwayTimetableRoute
import app.kobuggi.hyuabot.ui.subway.SubwayActions
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic
import app.kobuggi.hyuabot.ui.subway.SubwayFixture
import app.kobuggi.hyuabot.ui.subway.SubwayScreen
import app.kobuggi.hyuabot.ui.subway.SubwayTab
import app.kobuggi.hyuabot.ui.subway.SubwayViewModel
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import kotlinx.coroutines.delay

private const val POLL_MILLIS = 15_000L

/** 전철 탭. 화면은 [SubwayScreen]이 그리고 이 함수는 호스트(15초 갱신 · 시간표 이동 · 코치마크 · 로그)만 맡는다. */
@Composable
fun SubwayRealtimeDestination(
    fixtureName: String = "",
    onOpenTimetable: (SubwayTimetableRoute) -> Unit,
) {
    val viewModel = hiltViewModel<SubwayViewModel>()
    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    // Debug only: hyuabot://debug/subway?state=default|suin|transfer|late|lateTransfer|loading|loadingTransfer|error.
    val fixture = remember { SubwayFixture.stateName(bundleOf("subwayFixture" to fixtureName))?.let(SubwayFixture::realtime) }
    if (fixture == null) {
        // 보이는 동안(STARTED)만 15초마다 갱신한다. 화면을 떠나면 반복이 멈추고, 돌아오면 바로 한 번 받는다.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.fetch()
                    delay(POLL_MILLIS)
                }
            }
        }
    }
    val anchors = rememberCoachmarkAnchors(1)
    ShowCoachmarkOnce(Coachmarks.SUBWAY) {
        listOf(
            CoachmarkStep({ anchors.views[0] }, R.string.coachmark_subway_tab_title, R.string.coachmark_subway_tab_desc),
            CoachmarkStep({ null }, R.string.coachmark_subway_transfer_tip_title, R.string.coachmark_subway_transfer_tip_desc, centered = true),
        )
    }
    Box(Modifier.fillMaxSize()) {
        CoachmarkAnchorLayer(anchors)
        val onSegmentBounds = { bounds: Rect -> anchors.place(0, bounds) }
        val actions = remember(viewModel) {
            SubwayActions(
                onTimetable = { line, heading ->
                    AnalyticsManager.logSelect(AnalyticsItem.SUBWAY_SHOW_ENTIRE_TIMETABLE)
                    onOpenTimetable(SubwayTimetableRoute(stationID = SubwayDisplayLogic.timetableStation(line), heading = heading.api))
                },
                onRefresh = viewModel::refresh,
                onRetry = viewModel::refresh,
                onSegmentBounds = onSegmentBounds,
            )
        }
        SubwayScreen(
            state = fixture?.first ?: liveState,
            isRefreshing = fixture == null && isRefreshing,
            actions = actions,
            initialTab = fixture?.second ?: SubwayTab.Line4,
        )
    }
}
