package app.kobuggi.hyuabot.ui.subway.timetable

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
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic
import app.kobuggi.hyuabot.ui.subway.SubwayFixture
import app.kobuggi.hyuabot.ui.subway.SubwayHeading
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableActions
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableScreen
import app.kobuggi.hyuabot.ui.subway.SubwayTimetableViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 전철 시간표(방면 카드의 '시간표 ›'). 화면은 [SubwayTimetableScreen]이 그리고 Fragment는 호스트(뒤로)만 맡는다. */
@AndroidEntryPoint
class SubwayTimetableFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<SubwayTimetableViewModel>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        // Debug only: hyuabot://debug/subway-timetable?state=default|weekend|oido|last|loading|error.
        val fixture = SubwayFixture.stateName(arguments)?.let(SubwayFixture::timetable)
        if (fixture != null) {
            viewModel.startFixture(fixture)
        } else {
            viewModel.start(
                arguments?.getString("stationID") ?: SubwayDisplayLogic.LINE4_STATION_ID,
                arguments?.getString("heading") ?: SubwayHeading.Up.api,
            )
        }
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                HyuabotTheme {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val actions = remember(viewModel) {
                        SubwayTimetableActions(
                            onBack = { findNavController().popBackStack() },
                            onSelectDay = viewModel::selectDay,
                            onExpand = viewModel::expand,
                            onRetry = viewModel::load,
                        )
                    }
                    SubwayTimetableScreen(state = state, actions = actions)
                }
            }
        }
    }
}
