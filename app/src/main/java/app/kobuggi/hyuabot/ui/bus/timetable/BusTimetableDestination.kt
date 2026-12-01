package app.kobuggi.hyuabot.ui.bus.timetable

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.os.bundleOf
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.ui.bus.BusFixture
import app.kobuggi.hyuabot.ui.bus.BusTimetableActions
import app.kobuggi.hyuabot.ui.bus.BusTimetableScreen
import app.kobuggi.hyuabot.ui.bus.BusTimetableViewModel
import app.kobuggi.hyuabot.ui.bus.busRouteNamesFor
import java.time.LocalDateTime

/** 버스 시간표(카드 바닥의 '전체 시간표'). 화면은 [BusTimetableScreen]이 그리고 이 함수는 호스트(불러오기 · 뒤로)만 맡는다. */
@Composable
fun BusTimetableDestination(
    stopId: Int,
    firstRouteId: Int,
    secondRouteId: Int,
    thirdRouteId: Int,
    fixtureName: String = "",
    onBack: () -> Unit,
) {
    val viewModel = hiltViewModel<BusTimetableViewModel>()
    val routeIds = remember(firstRouteId, secondRouteId, thirdRouteId) {
        listOf(firstRouteId, secondRouteId, thirdRouteId).filter { it > 0 }
    }
    // Debug only: hyuabot://debug/bus-timetable?state=default|saturday|merged|empty|late|loading|error.
    val fixture = remember { BusFixture.stateName(bundleOf("busFixture" to fixtureName))?.let(BusFixture::timetable) }
    LaunchedEffect(viewModel) {
        if (fixture == null) viewModel.load(stopId, routeIds)
    }
    val liveState by viewModel.state.collectAsStateWithLifecycle()
    val holidays by viewModel.holidays.collectAsStateWithLifecycle()
    val actions = remember(viewModel, onBack) {
        BusTimetableActions(
            onBack = onBack,
            onRetry = { viewModel.load(stopId, routeIds, force = true) },
        )
    }
    BusTimetableScreen(
        state = fixture?.state ?: liveState,
        stopId = fixture?.stopId ?: stopId,
        routeNames = fixture?.routeNames ?: busRouteNamesFor(stopId, routeIds),
        holidays = holidays,
        actions = actions,
        initialNow = remember { fixture?.now ?: LocalDateTime.now() },
    )
}
