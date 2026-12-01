package app.kobuggi.hyuabot.ui.shuttle.timetable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDirection
import app.kobuggi.hyuabot.ui.shuttle.ShuttleFixture
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStop
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableQuery
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableScreen
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableViewModel

/**
 * 셔틀 시간표(push 화면). 화면은 [ShuttleTimetableScreen]이 그리고 이 Destination은 호스트(경로 인자 · 뒤로 · 코치마크)만 맡는다.
 * [from]은 출발 정류장 ID, [to]는 도착 방면 키(없거나 잘못되면 그 정류장의 첫 방면). [fixture]는 디버그 전용이다.
 */
@Composable
fun ShuttleTimetableDestination(
    from: String = "dormitory_o",
    to: String = "STATION",
    fixture: String = "",
    onBack: () -> Unit,
) {
    val viewModel: ShuttleTimetableViewModel = hiltViewModel()
    val stop = ShuttleStop.from(from) ?: ShuttleStop.DormitoryOut
    val requested = to
    val direction = (ShuttleDirection.from(requested) ?: ShuttleDirection.fromDeepLink(requested))
        ?.takeIf { it in stop.directions } ?: stop.directions.first()
    val initial = ShuttleTimetableQuery(stop, direction)
    // Debug only: hyuabot://debug/shuttle-timetable?fixture=default|campus|weekend|last|via|filter|noservice|noperiod|loading|error.
    val fixtureName = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
    val fixtureData = remember(fixtureName) { fixtureName?.let(ShuttleFixture::timetable) }
    if (fixtureData == null) {
        LaunchedEffect(viewModel) { viewModel.start(initial) }
    }
    val anchors = rememberCoachmarkAnchors(2)
    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val liveQuery by viewModel.query.collectAsStateWithLifecycle()
    val actions = remember(viewModel) {
        ShuttleTimetableActions(
            onBack = onBack,
            onRetry = viewModel::retry,
            onApply = { if (fixtureData == null) viewModel.apply(it) },
            onTabBounds = { anchors.place(0, it) },
            onRouteBounds = { anchors.place(1, it) },
        )
    }
    Box(Modifier.fillMaxSize()) {
        ShuttleTimetableScreen(
            state = fixtureData?.state ?: liveState,
            query = fixtureData?.query ?: liveQuery ?: initial,
            actions = actions,
            initialNow = fixtureData?.now ?: CampusTime.now().toLocalDateTime(),
            liveClock = fixtureData == null,
            initialSheet = fixtureData?.sheet,
            initialTab = fixtureData?.tab,
        )
        CoachmarkAnchorLayer(anchors)
    }
    if (fixtureData == null) {
        ShowCoachmarkOnce(Coachmarks.SHUTTLE_TIMETABLE) {
            listOf(
                CoachmarkStep({ anchors.views[0] }, R.string.coachmark_shuttle_timetable_tab_title, R.string.coachmark_shuttle_timetable_tab_desc),
                CoachmarkStep({ anchors.views[1] }, R.string.coachmark_shuttle_timetable_filter_title, R.string.coachmark_shuttle_timetable_filter_desc),
            )
        }
    }
}
