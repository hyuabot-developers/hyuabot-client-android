package app.kobuggi.hyuabot.ui.shuttle

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import app.kobuggi.hyuabot.test.RecompositionCounter
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import java.time.LocalDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * How much of the shuttle screen recomposes when the ViewModel publishes a new state.
 *
 * The state is held in a `mutableStateOf` (structural equality, like the `StateFlow` the screen
 * collects), so a state equal to the previous one must not recompose anything.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h2400dp")
class ShuttleScreenRecompositionTest {
    @get:Rule
    val compose = createComposeRule()

    private val counter = RecompositionCounter()

    // 14:02:05 → the first rows are a few minutes away; 10 s later the same minute is shown.
    private val base = LocalDateTime.of(2026, 11, 25, 14, 2, 5)

    @After
    fun tearDown() = counter.uninstall()

    private fun render(
        initial: ShuttleUiState.Ready,
        favorites: List<ShuttleFavorite> = emptyList(),
        expandedKey: String? = null,
    ): (ShuttleUiState) -> Unit {
        var state by mutableStateOf<ShuttleUiState>(initial)
        counter.install()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            HyuabotTheme {
                ShuttleScreen(
                    state = state,
                    selectedStop = ShuttleStop.DormitoryOut,
                    locationMode = ShuttleLocationMode.Manual,
                    presence = ShuttlePresence(23),
                    settings = ShuttleSettings(),
                    isRefreshing = false,
                    actions = Actions,
                    initialExpandedKey = expandedKey,
                    favorites = favorites,
                    favoritesMode = initial.favorites != null,
                )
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
    fun tickWithSameDisplayDoesNotRecompose() {
        val emit = render(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base))

        emit(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base.plusSeconds(10)))

        println(counter.report("shuttle: 10 s tick, same display"))
        assertEquals(0, counter.of("ShuttleScreen"))
        assertEquals(0, counter.of("ShuttleDepartureRow"))
    }

    @Test
    fun oneAlternativeArrivalRecomposesOnlyItsCard() {
        val first = ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base)
        val emit = render(first)

        emit(first.withFirstAltMinutes(99))

        println(counter.report("shuttle: one bus arrival changed"))
        val cards = (first.model.content as ShuttleContent.Directions).cards.size
        assertTrue("cards=$cards recomposed=${counter.of("ShuttleDirectionCardView")}", counter.of("ShuttleDirectionCardView") <= 1)
        assertEquals(0, counter.of("ShuttleDepartureRow"))
    }

    @Test
    fun minuteRolloverRecomposesRowsNotChrome() {
        val emit = render(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base))

        emit(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base.plusMinutes(1)))

        println(counter.report("shuttle: minute rollover"))
        assertTrue(counter.of("ShuttleDepartureRow") > 0)
        assertEquals(0, counter.of("ShuttleStopChipGrid"))
        assertEquals(0, counter.of("ShuttleLocationRow"))
    }

    @Test
    fun minuteRolloverKeepsWeatherTokenStill() {
        // toReady는 틱마다 날씨를 새로 만든다. 값이 같으면 상단바 날씨는 다시 그리지 않는다.
        fun weather() = ShuttleWeather(ShuttleWeather.Condition.Rain, ShuttleWeather.Precipitation.StartsAt(15), 4, false)
        val emit = render(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base).copy(weather = weather()))

        emit(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base.plusMinutes(1)).copy(weather = weather()))

        println(counter.report("shuttle: minute rollover, weather unchanged"))
        assertTrue(counter.of("ShuttleDepartureRow") > 0)
        assertEquals(0, counter.of("ShuttleWeatherToken"))
    }

    @Test
    fun minuteRolloverWithSavedFavoritesKeepsChipsStill() {
        val emit = render(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base), favorites = Favorites)

        emit(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base.plusMinutes(1)))

        println(counter.report("shuttle: minute rollover, favorites saved"))
        assertEquals(0, counter.of("ShuttleStopChipGrid"))
        assertEquals(0, counter.of("ShuttleLocationRow"))
    }

    @Test
    fun favoritesTabRecomposesOnlyTheChangedCard() {
        val first = ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base, favorites = Favorites)
        val emit = render(first, favorites = Favorites)
        val tickSame = ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base.plusSeconds(10), favorites = Favorites)

        emit(tickSame)
        assertEquals("same display must not recompose", 0, counter.total())
        emit(first.withFirstFavoriteAltMinutes(99))

        println(counter.report("shuttle: favorites tab, one bus arrival changed"))
        assertEquals(1, counter.of("ShuttleDirectionCardView"))
        assertEquals(0, counter.of("ShuttleDepartureRow"))
    }

    @Test
    fun newTransferPayloadRecomposesOnlyTheOpenPanel() {
        val first = ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base)
        val content = first.model.content as ShuttleContent.Directions
        val row = content.cards.first { it.direction == ShuttleDirection.Station }.rows.first()
        val emit = render(first, expandedKey = row.key)
        var asked = 0
        val fresh = ShuttleTransferSource { _, _ ->
            asked++
            emptyList()
        }

        emit(first.copy(transfer = fresh))

        println(counter.report("shuttle: poll with only transfer data changed, one row open"))
        assertEquals(0, counter.of("ShuttleDirectionCardView"))
        assertEquals(0, counter.of("ShuttleDepartureRow"))
        assertEquals(1, counter.of("ShuttleExpandedPanel"))
        assertTrue("the open panel must read the new transfer source", asked > 0)
    }

    @Test
    fun noticeRotationRecomposesOnlyTheNotice() {
        render(ShuttleFixture.weekdayReady(ShuttleStop.DormitoryOut, base))

        compose.mainClock.advanceTimeBy(5_100)
        compose.waitForIdle()

        println(counter.report("shuttle: notice rotation (5 s)"))
        assertTrue(counter.of("BusNoticeRow") > 0)
        assertEquals(0, counter.of("ShuttleScreen"))
        assertEquals(0, counter.of("ShuttleDirectionCardView"))
    }

    private companion object {
        val Actions = ShuttleActions()
        val Favorites = listOf(
            ShuttleFavorite(ShuttleStop.DormitoryOut, ShuttleDirection.Station),
            ShuttleFavorite(ShuttleStop.Station, ShuttleDirection.Campus),
        )

        fun ShuttleUiState.Ready.withFirstFavoriteAltMinutes(minutes: Int): ShuttleUiState.Ready {
            val cards = requireNotNull(favorites)
            val index = cards.indexOfFirst { it.card.alts.isNotEmpty() }
            val favorite = cards[index]
            val alt = favorite.card.alts.first()
            val changed = alt.copy(arrivals = listOf(alt.arrivals.first().copy(minutes = minutes)) + alt.arrivals.drop(1))
            val next = cards.toMutableList().also { it[index] = favorite.copy(card = favorite.card.copy(alts = listOf(changed) + favorite.card.alts.drop(1))) }
            return copy(favorites = next)
        }

        /** Same state, but the first alternative bus of the first card now arrives in [minutes]. */
        fun ShuttleUiState.Ready.withFirstAltMinutes(minutes: Int): ShuttleUiState.Ready {
            val content = model.content as ShuttleContent.Directions
            val index = content.cards.indexOfFirst { it.alts.isNotEmpty() }
            val card = content.cards[index]
            val alt = card.alts.first()
            val changed = alt.copy(arrivals = listOf(alt.arrivals.first().copy(minutes = minutes)) + alt.arrivals.drop(1))
            val cards = content.cards.toMutableList().also { it[index] = card.copy(alts = listOf(changed) + card.alts.drop(1)) }
            return copy(model = model.copy(content = ShuttleContent.Directions(cards)))
        }
    }
}
