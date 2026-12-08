package app.kobuggi.hyuabot.ui.cafeteria

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.kobuggi.hyuabot.test.RecompositionCounter
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How much of the cafeteria screen recomposes on the minute clock. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2400dp")
class CafeteriaScreenRecompositionTest {
    @get:Rule
    val compose = createComposeRule()

    private val counter = RecompositionCounter()

    @After
    fun tearDown() = counter.uninstall()

    @Test
    fun minuteTickWithSameBadgesRecomposesNoCard() {
        val initial = CafeteriaFixture.default
        var state by mutableStateOf(initial)
        counter.install()
        compose.mainClock.autoAdvance = false
        compose.setContent { HyuabotTheme { CafeteriaScreen(state = state, actions = Actions) } }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        counter.reset()

        state = initial.copy(nowMinutes = initial.nowMinutes + 1)
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        println(counter.report("cafeteria: minute tick, same badges"))
        assertEquals(0, counter.of("CafeteriaMenuCard"))
    }

    private companion object {
        val Actions = CafeteriaActions()
    }
}
