package app.kobuggi.hyuabot.ui.bus

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The bus location sheet renders the fixture timeline and the error state. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2400dp")
class BusApproachSheetTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun fixtureShowsEachStopRowOnce() {
        compose.setContent {
            HyuabotTheme { BusApproachSheet("3102", 216000379, BusFixture.approachSheet(), onRetry = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        // 창: 두 번째 버스가 있는 9번째 정류장의 한 정류장 먼 곳(10번째)까지 + 이 정류장. 버스 양옆(1 · 3 · 7)은 남고 4–6만 한 줄로 접힌다.
        compose.onAllNodes(hasContentDescription("한양대입구", substring = true)).assertCountEquals(2)
        compose.onAllNodes(hasContentDescription("경기테크노파크(미정차), 2", substring = true)).assertCountEquals(1)
        // 제목 · 닫기 · 기준 시각은 없다.
        compose.onAllNodesWithText("Bus locations").assertCountEquals(0)
        compose.onAllNodesWithText("As of", substring = true).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("Close")).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("3 stops skipped")).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("Bus, ", substring = true)).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("해양중학교", substring = true)).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("그랑시티자이1차건너편", substring = true)).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("한양대입구, Bus, 22 seats left, 3 stops away", substring = true)).assertCountEquals(1)
        // 한 정류장 전은 단수로 읽는다.
        compose.onAllNodes(hasContentDescription("한양대입구, 1 stop away")).assertCountEquals(1)
    }

    @Test
    fun stopWithTwoVehiclesShowsCountWithoutSeats() {
        compose.setContent {
            HyuabotTheme { BusApproachSheet("3102", 216000379, BusFixture.approachSheet(), onRetry = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        // 인덱스 8에 두 대(입석 · 31석): 대수만 읽고 좌석은 읽지 않는다(행은 음성 한 항목이라 글자 대신 설명으로 확인).
        compose.onAllNodes(hasContentDescription("그랑시티자이2차건너편, 2 buses, 9 stops away")).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("31 seats", substring = true)).assertCountEquals(0)
        // 한 대인 인덱스 2는 그대로.
        compose.onAllNodes(hasContentDescription("한양대입구, Bus, 22 seats left, 3 stops away")).assertCountEquals(1)
    }

    @Test
    fun noVehiclesShowsMessageNearestStopAndThisStop() {
        val stations = (0 until 5).map { BusApproachStation(sequence = 40 - it, name = "S$it", vehicles = emptyList()) }
        val state = BusSheetState.Ready(BusApproachSheetModel("한양대ERICA컨벤션센터", stations))
        compose.setContent {
            HyuabotTheme { BusApproachSheet("3102", 216000379, state, onRetry = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("No buses running nearby").assertCountEquals(1)
        // 바로 앞 정류장과 이 정류장만: 창 끝까지 이어진 나머지는 ⋮로 접지 않고 잘라 낸다.
        compose.onAllNodes(hasContentDescription("S0, 1 stop away")).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("stops skipped", substring = true)).assertCountEquals(0)
        compose.onAllNodes(hasContentDescription("S1", substring = true)).assertCountEquals(0)
    }

    @Test
    fun loadingStateShowsHeaderWithoutTitle() {
        compose.setContent {
            HyuabotTheme { BusApproachSheet("3102", 216000379, BusSheetState.Loading, onRetry = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("3102").assertCountEquals(1)
        compose.onAllNodesWithText("Bus locations").assertCountEquals(0)
    }

    @Test
    fun failedStateShowsRetry() {
        compose.setContent {
            HyuabotTheme { BusApproachSheet("3102", 216000379, BusSheetState.Failed, onRetry = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("Couldn't load bus locations").assertCountEquals(1)
    }
}
