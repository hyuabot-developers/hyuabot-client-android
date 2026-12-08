package app.kobuggi.hyuabot.ui.bus

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.kobuggi.hyuabot.test.RecompositionCounter
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** How much of the bus screen recomposes when a 15 s poll or the notice carousel updates. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2400dp")
class BusScreenRecompositionTest {
    @get:Rule
    val compose = createComposeRule()

    private val counter = RecompositionCounter()

    @After
    fun tearDown() = counter.uninstall()

    private val fixture = requireNotNull(BusFixture.realtime("seoul"))
    private val model = (fixture.state as BusUiState.Ready).model

    private fun render(): (BusUiState) -> Unit {
        var state by mutableStateOf(fixture.state)
        counter.install()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HyuabotTheme {
                BusScreen(state = state, layout = fixture.layout, selectedTab = fixture.tab, isRefreshing = false, actions = Actions)
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        counter.reset()
        return { next ->
            state = next
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    @Test
    fun pollWithSameArrivalsDoesNotRecompose() {
        val emit = render()

        emit(BusUiState.Ready(model.repolled()))

        println(counter.report("bus: 15 s poll, same arrivals"))
        assertEquals(0, counter.of("BusScreen"))
        assertEquals(0, counter.of("BusArrivalRowItem"))
    }

    @Test
    fun oneArrivalRecomposesOnlyItsCard() {
        val emit = render()
        val tab = model.tab(fixture.tab)
        val index = tab.cards.indexOfLast { it.rows.isNotEmpty() }
        val card = tab.cards[index]
        val changedCard = card.copy(rows = listOf(card.rows.first().copy(minutes = card.rows.first().minutes + 1)) + card.rows.drop(1))
        val cards = tab.cards.toMutableList().also { it[index] = changedCard }
        val next = model.repolled().copy(tabs = model.tabs + (fixture.tab to tab.copy(cards = cards)))

        emit(BusUiState.Ready(next))

        println(counter.report("bus: one arrival changed (cards=${tab.cards.size})"))
        assertEquals(1, counter.of("BusArrivalRowItem"))
        assertEquals(1, counter.of("BusCardHeader"))
    }

    @Test
    fun noticeRotationRecomposesOnlyTheNotice() {
        render()

        compose.mainClock.advanceTimeBy(5_100)
        compose.waitForIdle()

        println(counter.report("bus: notice rotation (5 s)"))
        assertTrue(counter.of("BusNoticeRow") > 0)
        assertEquals(0, counter.of("BusScreen"))
        assertEquals(0, counter.of("BusCardHeader"))
    }

    private companion object {
        val Actions = BusActions()
    }
}
