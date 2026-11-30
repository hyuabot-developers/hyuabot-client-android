package app.kobuggi.hyuabot.ui.map

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.WindowCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.inquiry.InquiryLogic
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.placeAt
import app.kobuggi.hyuabot.ui.common.coachmark.showCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 캠퍼스 지도: Compose 화면([CampusMapRoute])을 올려 두는 얇은 호스트. 코치마크 자리와 상태 표시줄 아이콘만 여기서 맡는다. */
@AndroidEntryPoint
class MapFragment @Inject constructor() : Fragment() {
    private val viewModel by viewModels<MapViewModel>()

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    /** 코치마크가 가리킬, Compose 요소 위에 겹친 보이지 않는 뷰. */
    private val anchors = mutableMapOf<MapAnchor, View>()
    private var previousLightStatusBars: Boolean? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val context = requireContext()
        val compose = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                HyuabotTheme {
                    CampusMapRoute(
                        viewModel = viewModel,
                        onBack = { findNavController().popBackStack() },
                        onStatusBarAppearance = ::setLightStatusBars,
                        onAnchor = { anchor, bounds -> anchors[anchor]?.placeAt(bounds) },
                    )
                }
            }
        }
        val root = FrameLayout(context).apply {
            addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        MapAnchor.entries.forEach { anchor ->
            val view = View(context).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            anchors[anchor] = view
            root.addView(view, FrameLayout.LayoutParams(0, 0))
        }
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val fixtureQuery = arguments?.getString("mapFixture")?.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
        when {
            fixtureQuery != null -> viewModel.applyFixture(MapFixture.parse(fixtureQuery))
            arguments?.getBoolean("mapFocusOffice") == true -> {
                viewModel.focusOffice(getString(R.string.inquiry_shuttle_lost_office), InquiryLogic.OFFICE_LATITUDE, InquiryLogic.OFFICE_LONGITUDE)
            }
            !arguments?.getString("mapFocusName").isNullOrEmpty() -> {
                val args = requireArguments()
                viewModel.focusOffice(args.getString("mapFocusName").orEmpty(), args.getDouble("mapFocusLat"), args.getDouble("mapFocusLng"))
            }
            else -> scheduleCoachmark()
        }
    }

    /** 지도가 자리 잡은 뒤 한 번만: 시트 위 검색 바 → 검색 바와 시트 사이 지도. */
    private fun scheduleCoachmark() {
        viewLifecycleOwner.lifecycleScope.launch {
            delay(COACHMARK_DELAY_MS)
            showCoachmarkOnce(userPreferencesRepository, Coachmarks.MAP) {
                listOfNotNull(
                    anchors[MapAnchor.Search]?.takeIf { it.layoutParams.width > 0 }?.let { v ->
                        CoachmarkStep({ v }, R.string.coachmark_map_search_title, R.string.coachmark_map_search_desc)
                    },
                    anchors[MapAnchor.Map]?.takeIf { it.layoutParams.width > 0 }?.let { v ->
                        CoachmarkStep({ v }, R.string.coachmark_map_map_title, R.string.coachmark_map_map_desc)
                    },
                )
            }
        }
    }

    /** 이 화면이 정한 상태 표시줄 아이콘 밝기. 나갈 때 원래 값으로 돌려 둔다. */
    private fun setLightStatusBars(light: Boolean) {
        val window = activity?.window ?: return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (previousLightStatusBars == null) previousLightStatusBars = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = light
    }

    override fun onDestroyView() {
        previousLightStatusBars?.let { previous ->
            activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = previous }
        }
        previousLightStatusBars = null
        anchors.clear()
        super.onDestroyView()
    }

    private companion object {
        const val COACHMARK_DELAY_MS = 800L
    }
}
