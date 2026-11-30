package app.kobuggi.hyuabot.ui.menu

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
import app.kobuggi.hyuabot.ui.common.openCustomTab
import app.kobuggi.hyuabot.ui.navigation.AppNavigator
import app.kobuggi.hyuabot.ui.navigation.CampusRoute
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay

/** 캠퍼스 탭 (Compose). 이동 방식은 [CampusDestination]마다 정해져 있다. */
@AndroidEntryPoint
class MenuFragment @Inject constructor() : Fragment() {
    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    private val viewModel by viewModels<CampusViewModel>()

    /** Compose 레이아웃 위치를 따라가는 투명 View. 코치마크(View 기반)가 가리킬 대상이다. */
    private var toolsAnchor: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val anchor = View(ctx).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        toolsAnchor = anchor
        val compose = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { HyuabotTheme { CampusContent() } }
        }
        val root = FrameLayout(ctx).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(anchor, FrameLayout.LayoutParams(0, 0))
        }
        showCoachmarkOnce(userPreferencesRepository, Coachmarks.MENU) {
            listOf(CoachmarkStep({ toolsAnchor }, R.string.coachmark_menu_title, R.string.coachmark_menu_desc))
        }
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewModel.start()
    }

    @Composable
    private fun CampusContent() {
        val liveState by viewModel.state.collectAsStateWithLifecycle()
        // Debug only: hyuabot://debug/campus?state=commuter|seoul|loading|failed|commuterOff shows a board state.
        val state = arguments?.getString("campusFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
            ?.let { CampusFixture.byName(it.substringAfter("state=").substringBefore("&")) } ?: liveState
        val actions = remember(viewModel) {
            CampusActions(onSelect = ::onSelect, onRetry = viewModel::retry, onToolsBounds = ::placeAnchor)
        }
        // 보이는 동안 매 분(0초에 맞춰) 그리고 다시 앞으로 올 때 시각을 갱신해 히어로·일정 배지를 다시 계산한다.
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    viewModel.tick()
                    delay(60_000L - System.currentTimeMillis() % 60_000L)
                }
            }
        }
        CampusScreen(state, actions)
    }

    override fun onDestroyView() {
        toolsAnchor = null
        super.onDestroyView()
    }

    private fun placeAnchor(bounds: Rect) {
        toolsAnchor?.placeAt(bounds)
    }

    private fun onSelect(destination: CampusDestination) {
        AnalyticsManager.logSelect(
            AnalyticsItem.CAMPUS_SELECT_TOOL,
            type = AnalyticsContentType.LIST_ITEM,
            name = destination.id,
            destinationId = destination.id,
        )
        val destinationID = when (destination) {
            CampusDestination.CommuterBus -> R.id.commuterFragment
            CampusDestination.Map -> R.id.mapFragment
            CampusDestination.ReadingRoom -> R.id.readingRoomFragment
            CampusDestination.Calendar -> R.id.calendarFragment
            CampusDestination.Contact -> R.id.contactFragment
            CampusDestination.Setting -> R.id.settingFragment
            CampusDestination.Inquiry -> R.id.inquiryChatFragment
            CampusDestination.Donate -> null
        }
        if (destinationID == null) requireContext().openCustomTab(DONATE_URL) else AppNavigator.navigate(destinationID, Bundle(), from = CampusRoute::class)
    }

    private companion object {
        const val DONATE_URL = "https://qr.kakaopay.com/FWxVPo8iO"
    }
}
