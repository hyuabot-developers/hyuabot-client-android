package app.kobuggi.hyuabot.ui.subway.timetable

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
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic
import app.kobuggi.hyuabot.ui.subway.SubwayFixture
import app.kobuggi.hyuabot.ui.subway.SubwayHeading
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableActions
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableScreen
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableViewModel
import kotlinx.coroutines.delay

/** 늦은 열차는 전철 실시간 응답에 실린다. 원본(전철 실시간 수집)이 20초마다 바뀌므로 같은 주기로 받는다. */
private const val POLL_MILLIS = 20_000L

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
    val fixture = remember(fixtureName) { SubwayFixture.stateName(bundleOf("subwayFixture" to fixtureName))?.let(SubwayFixture::timetable) }
    val isFixture = fixture != null
    val stateFlow = remember(viewModel) {
        // Debug only: hyuabot://debug/subway-timetable?state=default|weekend|oido|delay|delaySuin|last|loading|error.
        if (fixture != null) viewModel.startFixture(fixture) else viewModel.start(stationId, heading)
        viewModel.state
    }
    val state by stateFlow.collectAsStateWithLifecycle()
    if (!isFixture) {
        // 보이는 동안(STARTED)만 20초마다 늦은 열차를 새로 받는다. 화면을 떠나면 멈추고, 돌아오면 바로 한 번 받는다.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle, viewModel) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.refreshDelays()
                    delay(POLL_MILLIS)
                }
            }
        }
    }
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
