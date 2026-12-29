package app.kobuggi.hyuabot.ui.map

import app.kobuggi.hyuabot.test.MainDispatcherRule
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The indoor map and the route screen over the bundled data. Files are read on real threads: the tests wait for the
 * state.
 */
class IndoorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = IndoorRepository { File("src/main/assets/indoor", it).inputStream() }
    private val third = RouteEnd(RoutePlace("303", "301"), "제3공학관", "301", "강의실")
    private val fifth = RouteEnd(RoutePlace("305", "101"), "제5공학관", "101", "행정실")

    private fun viewModel() = IndoorViewModel(repository, MapBuildingCatalog({ emptyList() }, { 0L }))

    /** Nothing of the view model may still be at work when a test ends: it would come back to a main thread now gone. */
    private suspend fun IndoorViewModel.settle() {
        await { it.campusLoaded && it.directions?.outcome != RouteOutcome.Loading }
    }

    private suspend fun IndoorViewModel.await(done: (IndoorUiState) -> Boolean): IndoorUiState =
        withContext(Dispatchers.Default) { withTimeout(WAIT_MS) { state.first(done) } }

    private suspend fun IndoorViewModel.events(count: Int): List<IndoorEvent> =
        withContext(Dispatchers.Default) { withTimeout(WAIT_MS) { events.take(count).toList() } }

    @Test
    fun theEndsAreKeptWhenTheRouteScreenIsClosed() = runTest {
        val viewModel = viewModel()
        // 'From here' on one room …
        viewModel.openDirections(from = third)
        assertEquals(DirectionsState(from = third), viewModel.state.value.directions)
        // … back to the map …
        viewModel.closeDirections()
        assertNull(viewModel.state.value.directions)
        // … and 'directions to here' on another: both ends are there.
        viewModel.openDirections(to = fifth)
        val directions = viewModel.await { it.directions?.outcome is RouteOutcome.Found }.directions!!
        assertEquals(third, directions.from)
        assertEquals(fifth, directions.to)
        // The walk is the buildings' one: the rooms are only shown.
        val found = directions.outcome as RouteOutcome.Found
        assertEquals(repository.routeNow(RoutePlace("303"), RoutePlace("305")), found.result)
        // Swapped and closed: what is kept is what was there last.
        viewModel.swap()
        viewModel.closeDirections()
        viewModel.openDirections()
        assertEquals(fifth, viewModel.state.value.directions!!.from)
        assertEquals(third, viewModel.state.value.directions!!.to)
        viewModel.settle()
    }

    @Test
    fun whatHappensIsToldOnce() = runTest {
        val viewModel = viewModel()
        viewModel.openDirections(from = third)
        // Already open: filling in the other end is not the screen being opened again.
        viewModel.openDirections(to = fifth)
        viewModel.await { it.directions?.outcome is RouteOutcome.Found }
        // Nothing was collecting meanwhile, and nothing is lost or told twice.
        assertEquals(listOf(IndoorEvent.RouteShown, IndoorEvent.RouteFound("305")), viewModel.events(2))

        // Both ends in one building: a route that is not a walk is not a found route.
        viewModel.openDirections(to = third)
        viewModel.await { it.directions?.let { now -> now.to == third && now.outcome is RouteOutcome.Found } == true }
        viewModel.closeDirections()
        viewModel.openDirections()
        assertEquals(listOf(IndoorEvent.RouteShown), viewModel.events(1))
        viewModel.settle()
        viewModel.closeDirections()

        val building = CatalogBuilding("303", "제3공학관", 37.29, 126.83, null, emptyList())
        viewModel.openBuilding(building)
        viewModel.await { it.viewer != null }
        // Another room of the building that is already shown is not the map being opened again.
        viewModel.openBuilding(building, "301")
        viewModel.await { it.viewer?.selected != null }
        viewModel.openBuilding(building.copy(key = "305", name = "제5공학관"))
        viewModel.await { it.viewer?.building?.id == "305" }
        assertEquals(listOf(IndoorEvent.IndoorShown("303"), IndoorEvent.IndoorShown("305")), viewModel.events(2))
        viewModel.settle()
    }

    @Test
    fun aRoomOnTheDrawingHasTheDrawingsName() = runTest {
        val viewModel = viewModel()
        // The server's list names the room differently.
        val building = CatalogBuilding("303", "제3공학관", 37.29, 126.83, null, listOf(CatalogRoom("목록의 이름", "301")))
        var opened: String? = null
        viewModel.openBuilding(building, "301") { opened = it }
        val viewer = viewModel.await { it.viewer != null }.viewer!!
        assertEquals("303", opened)
        val drawn = IndoorLogic.findRoom(repository.buildingNow("303")!!, "301")!!.room
        assertTrue(drawn.name.isNotBlank())
        assertNotEquals("목록의 이름", drawn.name)
        // The panel shows the selected room: the same name as the plan's label.
        assertEquals(drawn, viewer.selected!!.room)

        // A tap selects, a floor change clears, and the route end of the room carries the drawing's name too.
        viewModel.selectRoom(viewer.selected)
        viewModel.routeWithSelectedRoom(RouteSide.From)
        val from = viewModel.state.value.directions!!.from
        assertEquals(RouteEnd(RoutePlace("303", "301"), "제3공학관", "301", drawn.name), from)
        viewModel.settle()
    }

    @Test
    fun theDestinationWaitsForTheBuildingList() = runTest {
        // Asked for right away: the bundled list has not been read yet.
        val viewModel = viewModel()
        val building = CatalogBuilding("305", "제5공학관", 37.29, 126.83, null, listOf(CatalogRoom("행정실", "101")))
        viewModel.openDirectionsTo(building, "101")
        assertTrue(viewModel.state.value.directions != null)
        val directions = viewModel.await { it.directions?.to != null }.directions!!
        assertEquals(RouteEnd(RoutePlace("305", "101"), "제5공학관", "101", "행정실"), directions.to)
        // Nothing selected on the map: the screen opens with what it had.
        viewModel.openDirectionsTo(null, null)
        assertEquals(directions.to, viewModel.state.value.directions!!.to)
        viewModel.settle()
    }

    private companion object {
        const val WAIT_MS = 20_000L
    }
}
