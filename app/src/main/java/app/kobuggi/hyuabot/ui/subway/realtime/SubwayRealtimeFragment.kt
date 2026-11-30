package app.kobuggi.hyuabot.ui.subway.realtime

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.SubwayRoute
import app.kobuggi.hyuabot.ui.subway.SubwayActions
import app.kobuggi.hyuabot.ui.subway.SubwayDisplayLogic
import app.kobuggi.hyuabot.ui.subway.SubwayFixture
import app.kobuggi.hyuabot.ui.subway.SubwayHeading
import app.kobuggi.hyuabot.ui.subway.SubwayLine
import app.kobuggi.hyuabot.ui.subway.SubwayScreen
import app.kobuggi.hyuabot.ui.subway.SubwayTab
import app.kobuggi.hyuabot.ui.subway.SubwayViewModel
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay

/** 전철 탭. 화면은 [SubwayScreen]이 그리고 Fragment는 호스트(15초 갱신 · 시간표 이동 · 코치마크 · 로그)만 맡는다. */
@AndroidEntryPoint
class SubwayRealtimeFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<SubwayViewModel>()

    /** Compose 세그먼트 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var segmentAnchor: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val anchor = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        segmentAnchor = anchor
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { SubwayContent() } }
        }
        val root = FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(anchor, FrameLayout.LayoutParams(0, 0))
        }
        showCoachmarkOnce(userPreferencesRepository, Coachmarks.SUBWAY) {
            listOf(
                CoachmarkStep({ segmentAnchor }, R.string.coachmark_subway_tab_title, R.string.coachmark_subway_tab_desc),
                CoachmarkStep({ null }, R.string.coachmark_subway_transfer_tip_title, R.string.coachmark_subway_transfer_tip_desc, centered = true),
            )
        }
        return root
    }

    @Composable
    private fun SubwayContent() {
        val liveState by viewModel.state.collectAsStateWithLifecycle()
        val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
        // Debug only: hyuabot://debug/subway?state=default|suin|transfer|late|lateTransfer|loading|loadingTransfer|error.
        val fixture = remember { SubwayFixture.stateName(arguments)?.let(SubwayFixture::realtime) }
        val actions = remember(viewModel) {
            SubwayActions(
                onTimetable = ::openTimetable,
                onRefresh = viewModel::refresh,
                onRetry = viewModel::refresh,
                onSegmentBounds = ::placeAnchor,
            )
        }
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
        SubwayScreen(
            state = fixture?.first ?: liveState,
            isRefreshing = fixture == null && isRefreshing,
            actions = actions,
            initialTab = fixture?.second ?: SubwayTab.Line4,
        )
    }

    private fun openTimetable(line: SubwayLine, heading: SubwayHeading) {
        AnalyticsManager.logSelect(AnalyticsItem.SUBWAY_SHOW_ENTIRE_TIMETABLE)
        val args = bundleOf(
            "stationID" to SubwayDisplayLogic.timetableStation(line),
            "heading" to heading.api,
        )
        AppNavigator.navigate(R.id.subwayTimetableFragment, args, from = SubwayRoute::class)
    }

    private fun placeAnchor(bounds: Rect) {
        segmentAnchor?.placeAt(bounds)
    }

    override fun onDestroyView() {
        segmentAnchor = null
        super.onDestroyView()
    }

    private companion object {
        const val POLL_MILLIS = 15_000L
    }
}
