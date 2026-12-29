package app.kobuggi.hyuabot.ui.map

import android.app.Application
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The indoor map and the route screen show the bundled data. Drawing is rendered for real (native graphics), in light and dark. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "ko-w411dp-h900dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IndoorScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val repository = IndoorRepository { File("src/main/assets/indoor", it).inputStream() }
    private val third = repository.buildingNow("303")!!

    @Test
    fun indoorMapShowsTheRoomItWasOpenedOn() {
        val spot = IndoorLogic.findRoom(third, "301")!!
        var routedTo = 0
        var floor = -1
        compose.setContent {
            HyuabotTheme {
                IndoorMapScreen(
                    IndoorViewerState(third, spot.floor, spot, focus = 1),
                    IndoorMapActions(onRouteTo = { routedTo += 1 }, onSelectFloor = { floor = it }),
                )
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("제3공학관").assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("제3공학관 3층 평면도")).assertCountEquals(1)
        compose.onAllNodesWithText("301호", substring = true).assertCountEquals(1)
        // The panel names the room as the drawing does: one name for a room, on the plan and below it.
        assertTrue(spot.room.name.isNotBlank())
        compose.onAllNodesWithText(MapLogic.roomTitle("301호", "301", spot.room.name)).assertCountEquals(1)
        compose.onAllNodesWithText("제3공학관 · 3층").assertCountEquals(1)
        // One chip for each floor, with the short label.
        third.floors.forEach { compose.onAllNodesWithText(it.short).assertCountEquals(1) }
        compose.onNodeWithText("B1").performClick()
        assertEquals(third.floors.first { it.short == "B1" }.index, floor)
        compose.onNodeWithText("여기로 길찾기").performClick()
        assertEquals(1, routedTo)
    }

    @Test
    fun tappingTheDrawingReportsARoomOrNothing() {
        val taps = ArrayList<RoomSpot?>()
        val floor = third.floors.first { it.short == "3F" }
        compose.setContent {
            HyuabotTheme { IndoorMapScreen(IndoorViewerState(third, floor.index), IndoorMapActions(onSelectRoom = { taps += it })) }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("방을 누르면 이름을 볼 수 있어요").assertCountEquals(1)
        val plan = compose.onNodeWithContentDescription("제3공학관 3층 평면도")
        // Zoom and move first: the gestures must not break the drawing.
        plan.performTouchInput { pinch(center + Offset(-20f, 0f), center + Offset(-200f, 0f), center + Offset(20f, 0f), center + Offset(200f, 0f)) }
        plan.performTouchInput { down(topLeft + Offset(2f, 2f)); up() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertTrue(taps.isNotEmpty())
    }

    @Test
    fun zoomAndPlaceSurviveATapAndADeselect() {
        val floor = third.floors.first { it.short == "3F" }
        var state by mutableStateOf(IndoorViewerState(third, floor.index))
        var selecting = false
        val taps = ArrayList<RoomSpot?>()
        compose.setContent {
            HyuabotTheme {
                IndoorMapScreen(
                    state,
                    IndoorMapActions(
                        onSelectRoom = {
                            taps += it
                            if (selecting) state = state.copy(selected = it)
                        },
                    ),
                )
            }
        }
        compose.waitForIdle()
        val plan = compose.onNodeWithContentDescription("제3공학관 3층 평면도")

        fun roomAt(point: Offset): RoomSpot? {
            taps.clear()
            plan.performTouchInput { down(topLeft + point); up() }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            return taps.single()
        }

        // Points in the upper part of the plan: they stay in the plan when the panel below it grows.
        val points = (1..6).flatMap { column -> (1..5).map { row -> Offset(column * 58f, row * 60f) } }
        val before = points.associateWith { roomAt(it) }
        plan.performTouchInput {
            val left = center + Offset(-20f, 0f)
            val right = center + Offset(20f, 0f)
            pinch(left, center + Offset(-150f, 0f), right, center + Offset(150f, 0f))
        }
        plan.performTouchInput { down(center); moveBy(Offset(-60f, 90f)); up() }
        compose.waitForIdle()
        // A point that is on a room now and was not on it before the zoom: a view that starts over would lose it.
        val point = points.first { roomAt(it) != null && roomAt(it) != before[it] }
        val room = roomAt(point)!!

        selecting = true
        assertEquals(room, roomAt(point))
        assertEquals(room, state.selected)
        // The panel has grown and the plan is shorter: the same point is still the same room.
        assertEquals(room, roomAt(point))
        // Another room, and then none.
        val other = points.first { roomAt(it).let { hit -> hit != null && hit != room } }
        assertEquals(room, roomAt(point))
        selecting = false
        state = state.copy(selected = null)
        compose.waitForIdle()
        assertEquals(room, roomAt(point))
        assertTrue(roomAt(other) != room)
    }

    @Test
    fun theTurnIsNotDecidedAgainWhenTheViewGetsShorter() {
        val floor = third.floors.first { it.short == "3F" }
        val extent = IndoorLogic.extent(third)
        // Two heights of one view between which the turn rule alone would decide differently.
        val tall = 800
        val turned = IndoorLogic.isTurned(extent.x, extent.y, 400f, tall.toFloat())
        val short = (tall downTo 200).first { IndoorLogic.isTurned(extent.x, extent.y, 400f, it.toFloat()) != turned }
        var height by mutableIntStateOf(tall)
        val taps = ArrayList<RoomSpot?>()
        compose.setContent {
            HyuabotTheme {
                val size = with(LocalDensity.current) { Modifier.requiredSize(400.toDp(), height.toDp()) }
                IndoorFloorView(floor, "plan", size, extent = extent, onTap = { taps += it })
            }
        }
        compose.waitForIdle()
        val plan = compose.onNodeWithContentDescription("plan")

        fun rooms(): List<RoomSpot?> = (1..7).flatMap { column -> (1..3).map { row -> Offset(column * 50f, row * 50f) } }
            .map { point ->
                taps.clear()
                plan.performTouchInput { down(topLeft + point); up() }
                compose.mainClock.advanceTimeBy(1_000)
                compose.waitForIdle()
                taps.single()
            }

        val before = rooms()
        assertTrue(before.any { it != null })
        height = short
        compose.waitForIdle()
        assertEquals(before, rooms())
    }

    /** Renders a floor with a selected room, and returns the picture's pixels. */
    private fun render(): IntArray {
        val floor = third.floors.first { it.short == "3F" }
        val spot = IndoorLogic.findRoom(third, "301")!!
        val focus = floor.spaces[spot.space].polygon.map { FloorPoint(it[0], it[1]) }
        compose.setContent {
            HyuabotTheme { IndoorFloorView(floor = floor, description = "plan", selected = spot, focus = focus) }
        }
        compose.waitForIdle()
        val image = compose.onNodeWithContentDescription("plan").captureToImage()
        val map = image.toPixelMap()
        return IntArray(map.width * map.height) { map[it % map.width, it / map.width].toArgb() }
    }

    @Test
    fun floorIsRenderedInTheLightTheme() {
        val pixels = render()
        // Shapes, lines, text and the pin: far more than a blank background.
        assertTrue(pixels.distinct().size > 8)
        val background = pixels.asList().groupingBy { it }.eachCount().maxBy { it.value }.key
        assertTrue("light background", android.graphics.Color.luminance(background) > 0.5f)
    }

    @Test
    @Config(qualifiers = "ko-w411dp-h900dp-night")
    fun floorIsRenderedInTheDarkTheme() {
        val pixels = render()
        assertTrue(pixels.distinct().size > 8)
        val background = pixels.asList().groupingBy { it }.eachCount().maxBy { it.value }.key
        assertTrue("dark background", android.graphics.Color.luminance(background) < 0.5f)
    }

    @Test
    fun everyBundledFloorDraws() {
        // Every floor of every building is drawn once, with a room selected where there is one.
        val campus = repository.campusNow()!!
        val floors = campus.buildings.filter { it.indoor }.flatMap { info -> repository.buildingNow(info.id)!!.floors }
        var shown by mutableIntStateOf(0)
        compose.setContent {
            HyuabotTheme {
                val floor = floors[shown]
                val space = floor.spaces.indexOfFirst { it.rooms.isNotEmpty() }
                IndoorFloorView(
                    floor = floor,
                    description = "plan",
                    selected = if (space >= 0) RoomSpot(floor.index, space, floor.spaces[space].rooms.first()) else null,
                )
            }
        }
        for (index in floors.indices) {
            shown = index
            compose.waitForIdle()
        }
        assertTrue(floors.isNotEmpty())
    }

    @Test
    fun routeScreenShowsTheWalkOutdoorsOnly() {
        val campus = repository.campusNow()!!
        val from = RouteEnd(RoutePlace("303", "301"), "제3공학관", "301", "강의실")
        val to = RouteEnd(RoutePlace("305", "101"), "제5공학관", "101", "")
        val result = repository.walkNow(from.place, to.place)
        assertNotNull(result)
        result!!
        // The Naver map cannot be made in a unit test: what it is asked to draw is kept instead.
        val drawn = ArrayList<RouteMap>()
        compose.setContent {
            HyuabotTheme {
                DirectionsScreen(
                    DirectionsState(from, to, outcome = RouteOutcome.Found(result)),
                    campus,
                    campusLoaded = true,
                    catalog = null,
                    actions = DirectionsActions(),
                    map = { route, _, _ -> drawn += route },
                )
            }
        }
        compose.waitForIdle()
        // The rooms stay in the two fields.
        compose.onAllNodesWithText("제3공학관 301호", substring = true).assertCountEquals(1)
        compose.onAllNodesWithText("제5공학관 101호", substring = true).assertCountEquals(1)
        val leg = result.legs.single() as RouteLeg.Outdoor
        val summary = "약 ${Math.round(leg.metres)} m · 도보 약 ${IndoorLogic.walkMinutes(leg.metres)}분"
        compose.onAllNodesWithText(summary).assertCountEquals(1)
        // No course line, no floors to choose from.
        compose.onAllNodesWithText("→", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("층", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("같은 건물이에요").assertCountEquals(0)
        val walk = drawn.last() as RouteMap.Walk
        assertEquals(leg.points, walk.line)
        assertEquals(leg.points.first(), walk.start)
        assertEquals(leg.points.last(), walk.end)
    }

    @Test
    fun routeScreenSaysWhenBothEndsAreInOneBuilding() {
        val campus = repository.campusNow()!!
        val from = RouteEnd(RoutePlace("305", "301"), "제5공학관", "301", "")
        val to = RouteEnd(RoutePlace("305", "128"), "제5공학관", "128", "")
        val result = repository.walkNow(from.place, to.place)!!
        val drawn = ArrayList<RouteMap>()
        compose.setContent {
            HyuabotTheme {
                DirectionsScreen(
                    DirectionsState(from, to, outcome = RouteOutcome.Found(result)),
                    campus,
                    campusLoaded = true,
                    catalog = null,
                    actions = DirectionsActions(),
                    map = { route, _, _ -> drawn += route },
                )
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("같은 건물이에요").assertCountEquals(1)
        compose.onAllNodesWithText("도보", substring = true).assertCountEquals(0)
        val pin = campus.buildings.first { it.id == "305" }.pin!!
        assertEquals(RouteMap.Same(RoutePoint(pin.lat, pin.lon)), drawn.last())
    }

    @Test
    fun routeScreenStates() {
        val campus = repository.campusNow()!!
        var state by mutableStateOf(DirectionsState())
        var loaded by mutableStateOf<IndoorCampus?>(campus)
        val chosen = ArrayList<RouteEnd>()
        compose.setContent {
            HyuabotTheme {
                DirectionsScreen(state, loaded, campusLoaded = true, catalog = null, actions = DirectionsActions(onChoose = { chosen += it }))
            }
        }
        compose.waitForIdle()
        compose.onAllNodesWithText("출발지와 도착지를 고르면 길을 찾아 드려요").assertCountEquals(1)
        state = DirectionsState(outcome = RouteOutcome.None)
        compose.waitForIdle()
        compose.onAllNodesWithText("길을 찾지 못했어요").assertCountEquals(1)
        // The picker lists every building of the indoor data when the server's catalog is not at hand.
        state = DirectionsState(picking = RouteSide.To)
        compose.waitForIdle()
        compose.onAllNodesWithText("도착지 선택").assertCountEquals(1)
        compose.onNodeWithText(campus.buildings.first().name).performClick()
        assertEquals(listOf(RouteEnd(RoutePlace(campus.buildings.first().id), campus.buildings.first().name)), chosen)
        loaded = null
        compose.waitForIdle()
        compose.onAllNodesWithText("길찾기 자료를 불러오지 못했어요").assertCountEquals(1)
    }
}
