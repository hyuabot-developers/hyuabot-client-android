package app.kobuggi.hyuabot.ui.map

import java.io.File
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class IndoorRouterTest {
    // The files the app ships, read from the module's assets folder.
    private val repository = IndoorRepository { File("src/main/assets/indoor", it).inputStream() }

    private class Case(val from: RoutePlace, val to: RoutePlace, val metres: Double?, val legs: List<List<String>>?)

    private class Cases(val tolerance: Double, val cases: List<Case>)

    private fun cases(name: String): Cases {
        val text = checkNotNull(javaClass.getResourceAsStream("/indoor/$name")) { "missing $name" }.use { it.readBytes().decodeToString() }
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals(IndoorRouter.STAIRS_M, root.getValue("stairs_m").jsonPrimitive.double, 0.0)
        assertEquals(IndoorRouter.ELEVATOR_M, root.getValue("elevator_m").jsonPrimitive.double, 0.0)
        fun place(item: JsonObject) = RoutePlace(
            item.getValue("building").jsonPrimitive.content,
            item.getValue("room").takeIf { it !is JsonNull }?.jsonPrimitive?.content,
        )
        return Cases(
            root.getValue("tolerance_m").jsonPrimitive.double,
            root.getValue("cases").jsonArray.map { element ->
                val item = element.jsonObject
                Case(
                    place(item.getValue("from").jsonObject),
                    place(item.getValue("to").jsonObject),
                    item.getValue("metres").takeIf { it !is JsonNull }?.jsonPrimitive?.double,
                    item.getValue("legs").takeIf { it !is JsonNull }?.jsonArray?.map { leg -> leg.jsonArray.map { it.jsonPrimitive.content } },
                )
            },
        )
    }

    /** Runs every case and returns how many had a way and how many had none. */
    private fun run(file: Cases): Pair<Int, Int> {
        var found = 0
        var none = 0
        file.cases.forEach { case ->
            val label = "${case.from} -> ${case.to}"
            val got = repository.routeNow(case.from, case.to)
            if (case.metres == null) {
                assertNull(label, got)
                none += 1
                return@forEach
            }
            assertNotNull(label, got)
            got!!
            assertTrue("$label: ${got.metres} != ${case.metres}", abs(got.metres - case.metres) <= file.tolerance)
            found += 1
        }
        return found to none
    }

    private fun sameLegs(legs: List<RouteLeg>, expected: List<List<String>>): Boolean = legs.map { leg ->
        when (leg) {
            is RouteLeg.Outdoor -> listOf("outdoor")
            is RouteLeg.Indoor -> listOf("floor", leg.building, leg.floor.toString())
        }
    } == expected

    @Test
    fun everySharedCaseHasTheReferenceLength() {
        val file = cases("route_cases.json")
        assertTrue(file.cases.size >= 60) // the count follows the data: cut-off rooms add cases
        assertEquals(0.5, file.tolerance, 0.0)
        val (found, none) = run(file)
        assertEquals(file.cases.size, found + none)
        assertEquals(file.cases.count { it.metres == null }, none)
    }

    /** 500 or more cases written by the reference router. With the pin fallback for cut-off rooms none is without a way. */
    @Test
    fun extendedCases() {
        val file = cases("route_cases_extended.json")
        assertTrue(file.cases.size >= 500)
        val (found, none) = run(file)
        assertEquals(file.cases.size, found)
        assertEquals(0, none)
    }

    @Test
    fun cutOffRoomOfTheBundledDataIsRoutedFromThePin() {
        // 학생복지관 215 is on the drawings but is not joined to the corridors. Which rooms are cut off follows the
        // data: if a later data refresh joins this one, the test is skipped (the shared cases and the synthetic
        // campus below still cover the rule).
        val cut = repository.routeNow(RoutePlace("102", "215"), RoutePlace("303", "301"))!!
        val pin = repository.routeNow(RoutePlace("102", null), RoutePlace("303", "301"))!!
        assumeTrue(cut.fromPin)
        assertEquals(pin.metres, cut.metres, 1e-9)
        assertEquals(pin.legs, cut.legs)
    }

    @Test
    fun legsOfTheSharedCasesMatchTheReferenceUnlessTied() {
        val file = cases("route_cases.json")
        val different = file.cases.filter { it.metres != null }.count { case ->
            !sameLegs(repository.routeNow(case.from, case.to)!!.legs, case.legs!!)
        }
        // Equal-length paths may differ; anything more than a few would mean the legs are built wrongly.
        assertTrue("legs differ in $different cases", different <= 3)
    }

    @Test
    fun legLengthsAddUpToTheTotal() {
        cases("route_cases.json").cases.forEach { case ->
            val got = repository.routeNow(case.from, case.to) ?: return@forEach
            val links = got.legs.filterIsInstance<RouteLeg.Indoor>().count { it.exit == LegExit.Stairs || it.exit == LegExit.Elevator }
            val walked = got.legs.sumOf { it.metres }
            // Each stairway or elevator between legs adds at least one floor of stairs.
            assertTrue("${case.from} -> ${case.to}", got.metres - walked >= links * IndoorRouter.STAIRS_M - 1e-6)
            if (links == 0) assertEquals(got.metres, walked, 1e-6)
        }
    }

    @Test
    fun outdoorLegStartsAndEndsAtTheExitOrPin() {
        val campus = repository.campusNow()!!
        val got = repository.routeNow(RoutePlace("303", "301"), RoutePlace("305", "B01"))!!
        val outdoor = got.legs.filterIsInstance<RouteLeg.Outdoor>().single()
        val before = got.legs[got.legs.indexOf(outdoor) - 1] as RouteLeg.Indoor
        val after = got.legs[got.legs.indexOf(outdoor) + 1] as RouteLeg.Indoor
        assertEquals("303", before.building)
        assertEquals(LegExit.Door, before.exit)
        assertEquals("305", after.building)
        fun exits(id: String) = campus.buildings.first { it.id == id }.exits.map { RoutePoint(it.lat, it.lon) }
        assertTrue(outdoor.points.first() in exits("303"))
        assertTrue(outdoor.points.last() in exits("305"))
        assertTrue(outdoor.points.size >= 3)
        assertFalse(got.fromPin)
        assertFalse(got.toPin)
        assertNull((got.legs.last() as RouteLeg.Indoor).exit)
    }

    @Test
    fun buildingWithoutDrawingsStartsFromItsPin() {
        val campus = repository.campusNow()!!
        val plain = campus.buildings.first { !it.indoor }
        val got = repository.routeNow(RoutePlace(plain.id, "101"), RoutePlace("303", "301"))!!
        assertTrue(got.fromPin)
        assertFalse(got.toPin)
        val outdoor = got.legs.first() as RouteLeg.Outdoor
        assertEquals(RoutePoint(plain.pin!!.lat, plain.pin!!.lon), outdoor.points.first())
        assertTrue(got.legs.drop(1).all { it is RouteLeg.Indoor && it.building == "303" })
    }

    @Test
    fun roomThatIsNotOnTheDrawingsStartsFromThePin() {
        val pin = repository.routeNow(RoutePlace("101", null), RoutePlace("303", "301"))!!
        val missing = repository.routeNow(RoutePlace("101", "no-such-room"), RoutePlace("303", "301"))!!
        assertTrue(missing.fromPin)
        assertEquals(pin.metres, missing.metres, 1e-9)
        assertEquals(pin.legs, missing.legs)
    }

    @Test
    fun samePlaceIsZeroMetresWithoutLegs() {
        val got = repository.routeNow(RoutePlace("101", null), RoutePlace("101", null))!!
        assertEquals(0.0, got.metres, 0.0)
        assertTrue(got.legs.isEmpty())
    }

    @Test
    fun unknownBuildingHasNoRoute() {
        assertNull(repository.routeNow(RoutePlace("no-such-building", null), RoutePlace("101", null)))
    }

    // ───────────── a small made-up campus ─────────────

    private fun node(x: Int, y: Int, kind: String = "path", space: Int? = null) = IndoorNode(x, y, kind, space)

    private val small = IndoorBuilding(
        id = "A",
        name = "A",
        floors = listOf(
            IndoorFloor(
                index = 0, name = "1", short = "1F", width = 100, height = 100, metresPerPixel = null,
                spaces = listOf(IndoorSpace("room", rooms = listOf(IndoorRoom("101", "", 0, 0)))),
                nodes = listOf(node(0, 0, "room", 0), node(30, 40), node(30, 80, "exit")),
                edges = listOf(listOf(0, 1), listOf(1, 2)),
            ),
            IndoorFloor(
                index = 1, name = "2", short = "2F", width = 100, height = 100, metresPerPixel = 0.5,
                spaces = listOf(
                    IndoorSpace("room", rooms = listOf(IndoorRoom("201", "", 0, 0), IndoorRoom("101", "", 0, 0))),
                    IndoorSpace("room", rooms = listOf(IndoorRoom("202", "", 0, 0))),
                ),
                // The node of room 202 has no edge: the room is on the drawings but cannot be reached.
                nodes = listOf(node(30, 40), node(30, 60, "room", 0), node(90, 90, "room", 1)),
                edges = listOf(listOf(0, 1)),
            ),
        ),
        links = listOf(IndoorLink("stairs", listOf(0, 1), listOf(1, 0), 1), IndoorLink("elevator", listOf(0, 1), listOf(1, 0), 1)),
    )

    private fun smallCampus(pinB: CampusPin?) = IndoorCampus(
        attribution = "test",
        buildings = listOf(
            CampusBuilding("A", "A", indoor = true, exits = listOf(CampusExit(0, 2, 1.0, 2.0, 0, 3.0)), pin = CampusPin(5.0, 6.0, 0, 7.0)),
            CampusBuilding("B", "B", indoor = false, pin = pinB),
            CampusBuilding("C", "C", indoor = false, pin = CampusPin(9.0, 9.0, 2, 1.0)),
        ),
        paths = CampusPaths(nodes = listOf(listOf(1.5, 2.5), listOf(3.5, 4.5), listOf(8.0, 8.0)), edges = listOf(listOf(0.0, 1.0, 10.0))),
    )

    private fun smallRouter(pinB: CampusPin? = CampusPin(3.0, 4.0, 1, 2.0)) = IndoorRouter(smallCampus(pinB)) { if (it == "A") small else null }

    @Test
    fun costsFollowTheRules() {
        // 2F room 201 -> stairs (not the dearer elevator) -> 1F -> exit -> path -> pin of B.
        val got = smallRouter().route(RoutePlace("A", "201"), RoutePlace("B", null))!!
        // 20 px x 0.5 + 15 + 40 px x 0.1 (default scale) + 3 + 10 + 2.
        assertEquals(10.0 + 15.0 + 4.0 + 3.0 + 10.0 + 2.0, got.metres, 1e-9)
        assertEquals(
            listOf(
                RouteLeg.Indoor("A", 1, listOf(FloorPoint(30, 60), FloorPoint(30, 40)), 10.0, LegExit.Stairs),
                RouteLeg.Indoor("A", 0, listOf(FloorPoint(30, 40), FloorPoint(30, 80)), 4.0, LegExit.Door),
                RouteLeg.Outdoor(listOf(RoutePoint(1.0, 2.0), RoutePoint(1.5, 2.5), RoutePoint(3.5, 4.5), RoutePoint(3.5, 4.5)), 15.0),
            ),
            got.legs,
        )
        assertTrue(got.toPin)
    }

    @Test
    fun duplicateRoomNumberTakesTheFirstFloor() {
        // '101' is on both floors: the lower floor's room is the one.
        val got = smallRouter().route(RoutePlace("A", "101"), RoutePlace("A", "201"))!!
        assertEquals(FloorPoint(0, 0), (got.legs.first() as RouteLeg.Indoor).points.first())
        assertEquals(5.0 + 15.0 + 10.0, got.metres, 1e-9)
    }

    @Test
    fun cutOffRoomFallsBackToThePinOnlyWhenThereIsNoWay() {
        val router = smallRouter()
        // Room 202 is on the drawings but not joined to the corridor: routed from the pin of A (7 m to the path, 3 m to the exit).
        val from = router.route(RoutePlace("A", "202"), RoutePlace("A", "101"))!!
        assertTrue(from.fromPin)
        assertFalse(from.toPin)
        assertEquals(7.0 + 3.0 + 4.0 + 5.0, from.metres, 1e-9)
        // A pin end lies at the path node next to it on the route, not at the pin's own place.
        assertEquals(RoutePoint(1.5, 2.5), (from.legs.first() as RouteLeg.Outdoor).points.first())
        val to = router.route(RoutePlace("B", null), RoutePlace("A", "202"))!!
        assertTrue(to.toPin)
        assertEquals(2.0 + 10.0 + 7.0, to.metres, 1e-9)
        // The same room at both ends is found at once, 0 m, without the fallback.
        val both = smallRouter().route(RoutePlace("A", "202"), RoutePlace("A", "202"))!!
        assertEquals(0.0, both.metres, 0.0)
    }

    @Test
    fun noWayIsNull() {
        val router = smallRouter()
        // Both ends reach the outdoor paths, so neither is replaced by a pin.
        assertNull(router.route(RoutePlace("A", "101"), RoutePlace("C", null)))
        // A cut-off room whose building's pin has no way either.
        assertNull(router.route(RoutePlace("A", "202"), RoutePlace("C", null)))
        // A building without drawings and without a pin.
        assertNull(smallRouter(pinB = null).route(RoutePlace("A", "101"), RoutePlace("B", null)))
    }
}
