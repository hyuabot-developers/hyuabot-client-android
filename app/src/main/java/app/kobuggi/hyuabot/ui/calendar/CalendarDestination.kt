package app.kobuggi.hyuabot.ui.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.BuildConfig

/** 학사일정: 월 그리드(일정 막대)와 날짜별 목록. 화면은 [CalendarScreen]이 그린다. */
@Composable
fun CalendarDestination(
    fixture: String = "",
    onBack: () -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    LaunchedEffect(viewModel) {
        viewModel.start(fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }, BuildConfig.DEBUG)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val latestOnBack by rememberUpdatedState(onBack)
    val actions = remember(viewModel) {
        CalendarActions(
            onBack = { latestOnBack() },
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
