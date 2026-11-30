package app.kobuggi.hyuabot.ui.cafeteria

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.CafeteriaRoute
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay

/** 학식 탭. 화면은 [CafeteriaScreen]이 그리고 Fragment는 호스트(공유 · 시트 · 코치마크 · 로그)만 맡는다. */
@AndroidEntryPoint
class CafeteriaFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<CafeteriaViewModel>()

    /** Compose 레이아웃 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var boardAnchor: View? = null
    private var mealsAnchor: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val board = anchorView()
        val meals = anchorView()
        boardAnchor = board
        mealsAnchor = meals
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { CafeteriaContent() } }
        }
        val root = FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(board, FrameLayout.LayoutParams(0, 0))
            addView(meals, FrameLayout.LayoutParams(0, 0))
        }
        showCoachmarkOnce(userPreferencesRepository, Coachmarks.CAFETERIA) {
            listOf(
                CoachmarkStep({ mealsAnchor }, R.string.coachmark_cafeteria_tab_title, R.string.coachmark_cafeteria_tab_desc),
                CoachmarkStep({ boardAnchor }, R.string.coachmark_cafeteria_date_title, R.string.coachmark_cafeteria_date_desc),
                CoachmarkStep({ null }, R.string.coachmark_cafeteria_widget_title, R.string.coachmark_cafeteria_widget_desc, centered = true),
            )
        }
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.start(arguments?.getString("tab"))
    }

    private fun anchorView() = View(requireContext()).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }

    @Composable
    private fun CafeteriaContent() {
        val liveState by viewModel.state.collectAsStateWithLifecycle()
        // Debug only: hyuabot://debug/cafeteria?state=default|tomorrow|loading|failed|emptyMeal|emptyDay|sheet|sheetLocation.
        val fixtureName = remember {
            arguments?.getString("cafeteriaFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
                ?.substringAfter("state=")?.substringBefore("&")
        }
        val fixture = remember { fixtureName?.let(CafeteriaFixture::byName) }
        val state = fixture ?: liveState
        var sheetSeq by rememberSaveable { mutableStateOf(fixtureName?.let(CafeteriaFixture::sheetSeq)) }
        val actions = remember(viewModel) {
            CafeteriaActions(
                onPickDate = { date ->
                    AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_DATE_CHANGED, type = AnalyticsContentType.DATE_CONTROL)
                    viewModel.select(date)
                },
                onMoveWeek = { delta ->
                    val item = if (delta < 0) AnalyticsItem.CAFETERIA_PREVIOUS_DATE else AnalyticsItem.CAFETERIA_NEXT_DATE
                    AnalyticsManager.logSelect(item, type = AnalyticsContentType.DATE_CONTROL)
                    viewModel.select(viewModel.state.value.date.plusWeeks(delta.toLong()))
                },
                onToday = viewModel::goToday,
                onSelectMeal = viewModel::selectMeal,
                onShare = { text ->
                    AnalyticsManager.logSelect(AnalyticsItem.CAFETERIA_SHARE_BUTTON)
                    shareCafeteriaText(requireContext(), text)
                },
                onInfo = { seq -> sheetSeq = seq },
                onRetry = viewModel::retry,
                onAnchor = ::placeAnchor,
            )
        }
        // 보이는 동안 매 분(0초에 맞춰) 그리고 다시 앞으로 올 때 시각을 갱신해 운영 중 배지를 다시 계산한다.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    viewModel.tick()
                    delay(60_000L - System.currentTimeMillis() % 60_000L)
                }
            }
        }
        CafeteriaScreen(state, actions)

        val openSeq = sheetSeq
        if (openSeq != null) {
            val source by produceState<CafeteriaSource?>(initialValue = null, openSeq, state.date, state.today) {
                value = sheetSource(openSeq, state, fixtureName)
                if (value == null) sheetSeq = null
            }
            source?.let {
                CafeteriaInfoSheet(
                    source = it,
                    nowMinutes = state.nowMinutes,
                    onOpenMap = {
                        sheetSeq = null
                        val args = Bundle().apply {
                            putString("mapFocusName", getString(cafeteriaNameRes(it.seq)))
                            putDouble("mapFocusLat", it.latitude)
                            putDouble("mapFocusLng", it.longitude)
                        }
                        AppNavigator.navigate(R.id.mapFragment, args, from = CafeteriaRoute::class)
                    },
                    onDismiss = { sheetSeq = null },
                )
            }
        }
    }

    /** 정보 시트는 고른 날짜와 상관없이 오늘 기준이다. 오늘 값을 못 받으면 고른 날의 값으로 대신한다. */
    private suspend fun sheetSource(seq: Int, state: CafeteriaUiState, fixtureName: String?): CafeteriaSource? {
        if (fixtureName != null) return CafeteriaFixture.sheetSources(fixtureName).firstOrNull { it.seq == seq }
        val shown = (state.load as? CafeteriaLoad.Ready)?.sources?.firstOrNull { it.seq == seq }
        if (state.isToday && shown != null) return shown
        return viewModel.todaySources()?.firstOrNull { it.seq == seq } ?: shown
    }

    private fun placeAnchor(anchor: CafeteriaAnchor, bounds: Rect) {
        when (anchor) {
            CafeteriaAnchor.Board -> boardAnchor
            CafeteriaAnchor.Meals -> mealsAnchor
        }?.placeAt(bounds)
    }

    override fun onDestroyView() {
        boardAnchor = null
        mealsAnchor = null
        super.onDestroyView()
    }
}
