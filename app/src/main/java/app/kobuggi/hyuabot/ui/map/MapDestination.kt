package app.kobuggi.hyuabot.ui.map

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalResources
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.inquiry.InquiryLogic
import kotlinx.coroutines.delay

private const val COACHMARK_DELAY_MS = 800L

/**
 * 캠퍼스 지도: Compose 화면([CampusMapRoute])에 코치마크 자리와 상태 표시줄 아이콘 처리를 더한다.
 * [focusOffice] · [focusName]이 있으면 그 자리로 옮기고(코치마크 없음), [fixture]는 디버그 전용이다.
 */
@Composable
fun MapDestination(
    onBack: () -> Unit,
    fixture: String = "",
    focusOffice: Boolean = false,
    focusName: String = "",
    focusLat: Double = 0.0,
    focusLng: Double = 0.0,
    viewModel: MapViewModel = hiltViewModel(),
    indoorViewModel: IndoorViewModel = hiltViewModel(),
) {
    val resources = LocalResources.current
    val activity = LocalActivity.current
    val anchors = rememberCoachmarkAnchors(MapAnchor.entries.size)

    // 이 화면이 정한 상태 표시줄 아이콘 밝기. 나갈 때 원래 값으로 돌려 둔다.
    val previousLightStatusBars = remember { arrayOfNulls<Boolean>(1) }
    val setLightStatusBars = remember(activity) {
        { light: Boolean ->
            activity?.window?.let { window ->
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (previousLightStatusBars[0] == null) previousLightStatusBars[0] = controller.isAppearanceLightStatusBars
                controller.isAppearanceLightStatusBars = light
            }
            Unit
        }
    }
    DisposableEffect(activity) {
        onDispose {
            previousLightStatusBars[0]?.let { previous ->
                activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = previous }
            }
            previousLightStatusBars[0] = null
        }
    }

    LaunchedEffect(viewModel) {
        val fixtureQuery = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
        when {
            fixtureQuery != null -> viewModel.applyFixture(MapFixture.parse(fixtureQuery))
            focusOffice -> {
                viewModel.focusOffice(resources.getString(R.string.inquiry_shuttle_lost_office), InquiryLogic.OFFICE_LATITUDE, InquiryLogic.OFFICE_LONGITUDE)
            }
            focusName.isNotEmpty() -> viewModel.focusOffice(focusName, focusLat, focusLng)
        }
        // 화면이 뜰 때마다: 건물 목록이 없거나 하루가 지났으면 받는다(픽스처에서는 받지 않는다).
        viewModel.loadCatalog()
    }

    // 지도가 자리 잡은 뒤 한 번만: 시트 위 검색 바 → 검색 바와 시트 사이 지도.
    if (!(BuildConfig.DEBUG && fixture.isNotEmpty()) && !focusOffice && focusName.isEmpty()) {
        ShowCoachmarkOnce(Coachmarks.MAP, delayMillis = COACHMARK_DELAY_MS) {
            listOfNotNull(
                anchors.views[MapAnchor.Search.ordinal].takeIf { it.layoutParams.width > 0 }?.let { v ->
                    CoachmarkStep({ v }, R.string.coachmark_map_search_title, R.string.coachmark_map_search_desc)
                },
                anchors.views[MapAnchor.Map.ordinal].takeIf { it.layoutParams.width > 0 }?.let { v ->
                    CoachmarkStep({ v }, R.string.coachmark_map_map_title, R.string.coachmark_map_map_desc)
                },
            )
        }
    }

    val onAnchor = remember(anchors) { { anchor: MapAnchor, bounds: Rect -> anchors.place(anchor.ordinal, bounds) } }
    Box(Modifier.fillMaxSize()) {
        CoachmarkAnchorLayer(anchors)
        CampusMapRoute(
            viewModel = viewModel,
            indoorViewModel = indoorViewModel,
            onBack = onBack,
            onStatusBarAppearance = setLightStatusBars,
            onAnchor = onAnchor,
        )
    }
}
