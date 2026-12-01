package app.kobuggi.hyuabot.ui.bus.timetable

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.ui.common.singlePopBack
import app.kobuggi.hyuabot.ui.bus.BusFixture
import app.kobuggi.hyuabot.ui.bus.BusTimetableActions
import app.kobuggi.hyuabot.ui.bus.BusTimetableScreen
import app.kobuggi.hyuabot.ui.bus.BusTimetableViewModel
import app.kobuggi.hyuabot.ui.bus.busRouteNamesFor
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import dagger.hilt.android.AndroidEntryPoint
import java.time.LocalDateTime
import javax.inject.Inject

/** 버스 시간표(카드 바닥의 '전체 시간표'). 화면은 [BusTimetableScreen]이 그리고 Fragment는 호스트(뒤로)만 맡는다. */
@AndroidEntryPoint
class BusTimetableFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<BusTimetableViewModel>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val popBack = singlePopBack()
        val stopId = arguments?.getInt("stopID", 0) ?: 0
        val routeIds = listOf("firstRouteID", "secondRouteID", "thirdRouteID").map { arguments?.getInt(it, 0) ?: 0 }.filter { it > 0 }
        // Debug only: hyuabot://debug/bus-timetable?state=default|saturday|merged|empty|late|loading|error.
        val fixture = BusFixture.stateName(arguments)?.let(BusFixture::timetable)
        if (fixture == null) viewModel.load(stopId, routeIds)
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                HyuabotTheme {
                    val liveState by viewModel.state.collectAsStateWithLifecycle()
                    val holidays by viewModel.holidays.collectAsStateWithLifecycle()
                    val actions = remember(viewModel) {
                        BusTimetableActions(
                            onBack = popBack,
                            onRetry = { viewModel.load(stopId, routeIds, force = true) },
                        )
                    }
                    BusTimetableScreen(
                        state = fixture?.state ?: liveState,
                        stopId = fixture?.stopId ?: stopId,
                        routeNames = fixture?.routeNames ?: busRouteNamesFor(stopId, routeIds),
                        holidays = holidays,
                        actions = actions,
                        initialNow = fixture?.now ?: LocalDateTime.now(),
                    )
                }
            }
        }
    }
}
