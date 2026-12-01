package app.kobuggi.hyuabot.ui.shuttle.timetable

import androidx.compose.runtime.getValue
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.service.time.CampusTime
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.singlePopBack
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDirection
import app.kobuggi.hyuabot.ui.shuttle.ShuttleFixture
import app.kobuggi.hyuabot.ui.shuttle.ShuttleStop
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableActions
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableQuery
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableScreen
import app.kobuggi.hyuabot.ui.shuttle.ShuttleTimetableViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 셔틀 시간표(push 화면). 화면은 [ShuttleTimetableScreen]이 그리고 Fragment는 호스트(경로 인자 · 뒤로 · 코치마크)만 맡는다.
 * 인자 `from`은 출발 정류장 ID, `to`는 도착 방면 키(없거나 잘못되면 그 정류장의 첫 방면).
 */
@AndroidEntryPoint
class ShuttleTimetableFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<ShuttleTimetableViewModel>()

    /** Compose 요일 세그먼트 · 경로 버튼 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var tabAnchor: View? = null
    private var routeAnchor: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val stop = ShuttleStop.from(arguments?.getString("from")) ?: ShuttleStop.DormitoryOut
        val requested = arguments?.getString("to")
        val direction = (ShuttleDirection.from(requested) ?: ShuttleDirection.fromDeepLink(requested))
            ?.takeIf { it in stop.directions } ?: stop.directions.first()
        val initial = ShuttleTimetableQuery(stop, direction)
        val popBack = singlePopBack()
        // Debug only: hyuabot://debug/shuttle-timetable?fixture=default|campus|weekend|last|via|filter|noservice|noperiod|loading|error.
        val fixture = ShuttleFixture.name(arguments)?.let(ShuttleFixture::timetable)
        if (fixture == null) viewModel.start(initial)
        val tab = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val route = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        tabAnchor = tab
        routeAnchor = route
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                HyuabotTheme {
                    val liveState by viewModel.state.collectAsStateWithLifecycle()
                    val liveQuery by viewModel.query.collectAsStateWithLifecycle()
                    val actions = remember(viewModel) {
                        ShuttleTimetableActions(
                            onBack = popBack,
                            onRetry = viewModel::retry,
                            onApply = { if (fixture == null) viewModel.apply(it) },
                            onTabBounds = { tabAnchor?.placeAt(it) },
                            onRouteBounds = { routeAnchor?.placeAt(it) },
                        )
                    }
                    ShuttleTimetableScreen(
                        state = fixture?.state ?: liveState,
                        query = fixture?.query ?: liveQuery ?: initial,
                        actions = actions,
                        initialNow = fixture?.now ?: CampusTime.now().toLocalDateTime(),
                        liveClock = fixture == null,
                        initialSheet = fixture?.sheet,
                        initialTab = fixture?.tab,
                    )
                }
            }
        }
        if (fixture == null) {
            showCoachmarkOnce(userPreferencesRepository, Coachmarks.SHUTTLE_TIMETABLE) {
                listOf(
                    CoachmarkStep({ tabAnchor }, R.string.coachmark_shuttle_timetable_tab_title, R.string.coachmark_shuttle_timetable_tab_desc),
                    CoachmarkStep({ routeAnchor }, R.string.coachmark_shuttle_timetable_filter_title, R.string.coachmark_shuttle_timetable_filter_desc),
                )
            }
        }
        return FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(tab, FrameLayout.LayoutParams(0, 0))
            addView(route, FrameLayout.LayoutParams(0, 0))
        }
    }

    override fun onDestroyView() {
        tabAnchor = null
        routeAnchor = null
        super.onDestroyView()
    }
}
