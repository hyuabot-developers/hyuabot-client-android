package app.kobuggi.hyuabot.ui.subway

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

/** How much of the subway screen recomposes when the 20 s poll publishes. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2400dp")
class SubwayScreenRecompositionTest {
    @get:Rule
    val compose = createComposeRule()

    private val counter = RecompositionCounter()

    @After
    fun tearDown() = counter.uninstall()

    private fun render(name: String): Pair<SubwayScreenModel, (SubwayUiState) -> Unit> {
        val (initial, tab) = requireNotNull(SubwayFixture.realtime(name))
        var state by mutableStateOf(initial)
        counter.install()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HyuabotTheme { SubwayScreen(state = state, isRefreshing = false, actions = Actions, initialTab = tab) }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        counter.reset()
        return (initial as SubwayUiState.Ready).model to { next ->
            state = next
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    @Test
    fun pollWithSameTrainsDoesNotRecompose() {
        val (model, emit) = render("line4")

        emit(SubwayUiState.Ready(model.repolled()))

        println(counter.report("subway line4: 20 s poll, same trains"))
        assertEquals(0, counter.of("SubwayScreen"))
        assertEquals(0, counter.of("SubwayTrainRow"))
    }

    @Test
    fun transferTabPollWithSameTrainsDoesNotRecompose() {
        val (model, emit) = render("transfer")

        emit(SubwayUiState.Ready(model.repolled()))

        println(counter.report("subway transfer: 20 s poll, same trains"))
        assertEquals(0, counter.of("SubwayTransferRouteRow"))
    }

    @Test
    fun oneUpTrainRecomposesOnlyTheUpCardAndHero() {
        val (model, emit) = render("line4")
        val first = model.line4Up.first()

        emit(SubwayUiState.Ready(model.repolled().copy(line4Up = listOf(first.copy(minutes = first.minutes + 1)) + model.line4Up.drop(1))))

        println(counter.report("subway line4: one up train changed"))
        assertEquals(1, counter.of("SubwayTrainRow"))
    }

    private companion object {
        val Actions = SubwayActions()
    }
}
