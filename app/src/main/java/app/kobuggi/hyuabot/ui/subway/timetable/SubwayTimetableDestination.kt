package app.kobuggi.hyuabot.ui.subway.timetable

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.os.bundleOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic
import app.kobuggi.hyuabot.ui.subway.SubwayFixture
import app.kobuggi.hyuabot.ui.subway.SubwayHeading
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableActions
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableScreen
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableViewModel

/** 전철 시간표(방면 카드의 '시간표 ›'). 화면은 [SubwayTimetableScreen]이 그리고 이 함수는 호스트(시작 · 뒤로)만 맡는다. */
@Composable
fun SubwayTimetableDestination(
    stationId: String = SubwayDisplayLogic.LINE4_STATION_ID,
    heading: String = SubwayHeading.Up.api,
    fixtureName: String = "",
    onBack: () -> Unit,
) {
    val viewModel = hiltViewModel<SubwayTimetableViewModel>()
    // state는 start()/startFixture() 뒤에만 읽을 수 있으므로 첫 구성에서 바로 시작하고 그 흐름을 돌려받는다(둘 다 한 번만 동작).
    val stateFlow = remember(viewModel) {
        // Debug only: hyuabot://debug/subway-timetable?state=default|weekend|oido|last|loading|error.
        val fixture = SubwayFixture.stateName(bundleOf("subwayFixture" to fixtureName))?.let(SubwayFixture::timetable)
        if (fixture != null) viewModel.startFixture(fixture) else viewModel.start(stationId, heading)
        viewModel.state
    }
    val state by stateFlow.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onBack) {
        SubwayTimetableActions(
            onBack = onBack,
            onSelectDay = viewModel::selectDay,
            onExpand = viewModel::expand,
            onRetry = viewModel::load,
        )
    }
    SubwayTimetableScreen(state = state, actions = actions)
}
