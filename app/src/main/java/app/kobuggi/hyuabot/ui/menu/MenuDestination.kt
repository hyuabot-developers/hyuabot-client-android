package app.kobuggi.hyuabot.ui.menu

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkAnchorLayer
import app.kobuggi.hyuabot.ui.common.coachmark.CoachmarkStep
import app.kobuggi.hyuabot.ui.common.coachmark.Coachmarks
import app.kobuggi.hyuabot.ui.common.coachmark.ShowCoachmarkOnce
import app.kobuggi.hyuabot.ui.common.coachmark.rememberCoachmarkAnchors
import app.kobuggi.hyuabot.ui.common.openCustomTab
import app.kobuggi.hyuabot.ui.navigation.InquiryRoute
import app.kobuggi.hyuabot.ui.navigation.MapRoute
import app.kobuggi.hyuabot.util.AnalyticsContentType
import app.kobuggi.hyuabot.util.AnalyticsItem
import app.kobuggi.hyuabot.util.AnalyticsManager
import kotlinx.coroutines.delay

private const val DONATE_URL = "https://qr.kakaopay.com/FWxVPo8iO"

/**
 * 캠퍼스 탭 (Compose). 이동 방식은 [CampusDestination]마다 정해져 있다.
 * 이름이 enum [CampusDestination]과 겹치지 않도록 `Menu`로 부른다.
 */
@Composable
fun MenuDestination(
    fixture: String = "",
    onOpenCommuter: () -> Unit,
    onOpenMap: (MapRoute) -> Unit,
    onOpenReadingRoom: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenContact: () -> Unit,
    onOpenSetting: () -> Unit,
    onOpenInquiry: (InquiryRoute) -> Unit,
    viewModel: CampusViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val anchors = rememberCoachmarkAnchors(1)
    ShowCoachmarkOnce(Coachmarks.MENU) {
        listOf(CoachmarkStep({ anchors.views[0] }, R.string.coachmark_menu_title, R.string.coachmark_menu_desc))
    }
    LaunchedEffect(viewModel) { viewModel.start() }

    val liveState by viewModel.state.collectAsStateWithLifecycle()
    // Debug only: hyuabot://debug/campus?state=commuter|departed|seoul|loading|failed|commuterOff shows a board state.
    val state = fixture.takeIf { BuildConfig.DEBUG && it.isNotEmpty() }
        ?.let { CampusFixture.byName(it.substringAfter("state=").substringBefore("&")) } ?: liveState
    val latestCommuter by rememberUpdatedState(onOpenCommuter)
    val latestMap by rememberUpdatedState(onOpenMap)
    val latestReadingRoom by rememberUpdatedState(onOpenReadingRoom)
    val latestCalendar by rememberUpdatedState(onOpenCalendar)
    val latestContact by rememberUpdatedState(onOpenContact)
    val latestSetting by rememberUpdatedState(onOpenSetting)
    val latestInquiry by rememberUpdatedState(onOpenInquiry)
    val actions = remember(viewModel, anchors, context) {
        CampusActions(
            onSelect = { destination ->
                AnalyticsManager.logSelect(
                    AnalyticsItem.CAMPUS_SELECT_TOOL,
                    type = AnalyticsContentType.LIST_ITEM,
                    name = destination.id,
                    destinationId = destination.id,
                )
                when (destination) {
                    CampusDestination.CommuterBus -> latestCommuter()
                    CampusDestination.Map -> latestMap(MapRoute())
                    CampusDestination.ReadingRoom -> latestReadingRoom()
                    CampusDestination.Calendar -> latestCalendar()
                    CampusDestination.Contact -> latestContact()
                    CampusDestination.Setting -> latestSetting()
                    CampusDestination.Inquiry -> latestInquiry(InquiryRoute())
                    CampusDestination.Donate -> context.openCustomTab(DONATE_URL)
                }
            },
            onRetry = viewModel::retry,
            onToolsBounds = { anchors.place(0, it) },
        )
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
    Box(Modifier.fillMaxSize()) {
        CoachmarkAnchorLayer(anchors)
        CampusScreen(state, actions)
    }
}
