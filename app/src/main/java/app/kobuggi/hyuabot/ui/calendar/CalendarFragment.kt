package app.kobuggi.hyuabot.ui.calendar

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 학사일정: 월 그리드(일정 막대)와 날짜별 목록. 화면은 [CalendarScreen]이 그리고 Fragment는 호스트 역할만 한다. */
@AndroidEntryPoint
class CalendarFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<CalendarViewModel>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { CalendarContent() } }
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.start(arguments?.getString("calendarFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }, BuildConfig.DEBUG)
    }

    @Composable
    private fun CalendarContent() {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val actions = remember(viewModel) {
            CalendarActions(
                onBack = { findNavController().popBackStack() },
                onToday = viewModel::goToday,
                onPreviousMonth = { viewModel.moveMonth(-1) },
                onNextMonth = { viewModel.moveMonth(1) },
                onSelectDate = viewModel::selectDate,
                onClearSelection = viewModel::clearSelection,
                onToggleCategory = viewModel::toggleCategory,
                onRetry = viewModel::retry,
            )
        }
        CalendarScreen(state, actions)
    }
}
