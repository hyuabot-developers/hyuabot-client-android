package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.BusApproachSheetQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusApproachLogicTest {
    private fun bus(seats: Int? = 30) = BusApproachVehicle(BusApproachLogic.seatsOf(seats))

    /** 가까운 순 [count]개, [buses]의 인덱스에 버스. */
    private fun stations(count: Int, buses: Map<Int, List<BusApproachVehicle>> = emptyMap(), names: (Int) -> String = { "S$it" }) =
        (0 until count).map { BusApproachStation(sequence = 100 - it, name = names(it), vehicles = buses[it].orEmpty()) }

    @Test
    fun `seats null or negative hide, zero is full, positive is available`() {
        assertEquals(BusSeats.Unknown, BusApproachLogic.seatsOf(null))
        assertEquals(BusSeats.Unknown, BusApproachLogic.seatsOf(-1))
        assertEquals(BusSeats.Full, BusApproachLogic.seatsOf(0))
        assertEquals(BusSeats.Available(22), BusApproachLogic.seatsOf(22))
    }

    @Test
    fun `window cuts one stop past the second nearest vehicle`() {
        val list = stations(30, mapOf(2 to listOf(bus()), 8 to listOf(bus()), 20 to listOf(bus())))
        assertEquals(10, BusApproachLogic.window(list).size)
    }

    @Test
    fun `window keeps at least five stops`() {
        val list = stations(30, mapOf(0 to listOf(bus()), 1 to listOf(bus())))
        assertEquals(5, BusApproachLogic.window(list).size)
    }

    @Test
    fun `window shows all stations when fewer than five`() {
        assertEquals(3, BusApproachLogic.window(stations(3)).size)
        assertEquals(0, BusApproachLogic.window(emptyList()).size)
    }

    @Test
    fun `two vehicles at one stop count as two`() {
        val list = stations(30, mapOf(6 to listOf(bus(), bus()), 12 to listOf(bus())))
        assertEquals(8, BusApproachLogic.window(list).size)
    }

    @Test
    fun `single vehicle cuts one stop past it`() {
        assertEquals(13, BusApproachLogic.window(stations(30, mapOf(11 to listOf(bus())))).size)
        assertEquals(5, BusApproachLogic.window(stations(30, mapOf(1 to listOf(bus())))).size)
    }

    @Test
    fun `no vehicles shows only the nearest stop and this stop`() {
        val timeline = BusApproachLogic.timeline(stations(30), "Mine")
        assertFalse(timeline.hasVehicles)
        // 가까운 5개 중 바로 앞 정류장만 남고, 창 끝에 닿은 나머지 4개는 접지 않고 잘라 낸다.
        assertEquals(listOf("S0", "Mine"), timeline.rows.map { it.name })
        assertFalse(timeline.rows.any { it.isCollapsed })
    }

    @Test
    fun `one bus at the nearest stop shows it, its neighbour and this stop`() {
        val rows = BusApproachLogic.timeline(stations(30, mapOf(0 to listOf(bus()))), "Mine").rows
        assertEquals(listOf("2", "1", "null"), collapsedShape(rows))
        assertFalse(rows.any { it.isCollapsed })
    }

    @Test
    fun `timeline orders farthest first and ends with the current stop`() {
        val list = stations(10, mapOf(2 to listOf(bus()), 8 to listOf(bus())))
        val rows = BusApproachLogic.timeline(list, "Mine").rows
        assertEquals(listOf("10", "9", "8", "x3", "4", "3", "2", "1", "null"), collapsedShape(rows))
        assertEquals(10, rows.first().stopsBefore)
        assertEquals(1, rows[rows.size - 2].stopsBefore)
        val current = rows.last()
        assertTrue(current.isCurrent)
        assertNull(current.stopsBefore)
        assertEquals("Mine", current.name)
        // 인덱스 2의 버스는 '3정거장 전'(실시간 arrival.stops와 같다).
        assertEquals(1, rows.single { it.stopsBefore == 3 }.vehicles.size)
    }

    @Test
    fun `duplicate station names keep distinct keys by sequence`() {
        val list = stations(8, mapOf(4 to listOf(bus())), names = { if (it == 0 || it == 4) "한양대입구" else "S$it" })
        val rows = BusApproachLogic.timeline(list, "Mine").rows
        assertEquals(2, rows.count { it.name == "한양대입구" })
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
        assertEquals(listOf("seq-96", "seq-100"), rows.filter { it.name == "한양대입구" }.map { it.key })
    }

    @Test
    fun `timeline has vehicles only when a shown stop has a bus`() {
        assertTrue(BusApproachLogic.timeline(stations(30, mapOf(3 to listOf(bus()))), "Mine").hasVehicles)
        // 72정류장 밖 버스도 창이 그 정류장까지 늘어나 보인다(count 100으로 받는 이유).
        assertTrue(BusApproachLogic.timeline(stations(100, mapOf(71 to listOf(bus()))), "Mine").hasVehicles)
        assertFalse(BusApproachLogic.timeline(stations(30), "Mine").hasVehicles)
    }

    @Test
    fun `realtime rows open their own route id`() {
        fun row(route: String, routeId: Int, stops: Int?, realtime: Boolean = true) =
            BusArrivalRow(route, routeId, realtime, stops, 5, false, BusSeats.Unknown, null)
        // 이름이 서버에서 바뀌어도(예: '3102(급행)') 행이 가진 노선 ID를 그대로 쓴다.
        assertEquals(216000061, BusApproachLogic.routeIdFor(row("3102(급행)", 216000061, 3)))
        assertEquals(11, BusApproachLogic.routeIdFor(row("B", 11, 1)))
    }

    @Test
    fun `timetable rows and buses already at the stop are not tappable`() {
        fun row(stops: Int?, realtime: Boolean = true) = BusArrivalRow("A", 10, realtime, stops, 5, false, BusSeats.Unknown, null)
        assertNull(BusApproachLogic.routeIdFor(row(null, realtime = false)))
        assertNull(BusApproachLogic.routeIdFor(row(null)))
        // 접근 목록은 내 정류장을 빼므로 0전 버스는 시트에 나오지 않는다.
        assertNull(BusApproachLogic.routeIdFor(row(0)))
    }

    private fun response(approach: List<BusApproachSheetQuery.Approach>?) = BusApproachSheetQuery.Bus(
        "BusRouteStop",
        BusApproachSheetQuery.Stop("BusStop", "한양대ERICA컨벤션센터"),
        approach,
    )

    @Test
    fun `missing bus maps to no model`() {
        assertNull(busApproachModelOf(null))
    }

    @Test
    fun `null approach maps to no buses, not an error`() {
        val model = busApproachModelOf(response(null))!!
        assertTrue(model.stations.isEmpty())
        assertFalse(BusApproachLogic.timeline(model.stations, "Mine").hasVehicles)
    }

    @Test
    fun `response maps stations in order with seats`() {
        val model = busApproachModelOf(
            response(
                listOf(
                    BusApproachSheetQuery.Approach("BusApproachStation", 17, "A", emptyList()),
                    BusApproachSheetQuery.Approach(
                        "BusApproachStation", 16, "B",
                        listOf(
                            BusApproachSheetQuery.Vehicle("BusVehicle", 0),
                            BusApproachSheetQuery.Vehicle("BusVehicle", null),
                        ),
                    ),
                ),
            ),
        )!!
        assertEquals("한양대ERICA컨벤션센터", model.stopName)
        assertEquals(listOf(17, 16), model.stations.map { it.sequence })
        assertEquals(listOf(BusSeats.Full, BusSeats.Unknown), model.stations[1].vehicles.map { it.seats })
        assertTrue(model.stations[0].vehicles.isEmpty())
    }

    private fun collapsedShape(rows: List<BusApproachRow>) =
        rows.map { if (it.isCollapsed) "x${it.collapsedCount}" else "${it.stopsBefore}" }

    @Test
    fun `collapse keeps index zero and bus stops and folds runs of two or more`() {
        // 버스 2 · 8: 양옆 1 · 3 · 7은 남고(1은 0 옆이기도 하다), 4–6만 접힌다.
        val rows = BusApproachLogic.collapse(stations(9, mapOf(2 to listOf(bus()), 8 to listOf(bus()))))
        assertEquals(listOf("1", "2", "3", "4", "x3", "8", "9"), collapsedShape(rows))
        assertEquals(3, rows.single { it.isCollapsed }.collapsedCount)
        assertFalse(rows.any { it.isCurrent })
    }

    @Test
    fun `collapse keeps one stop on each side of a bus`() {
        // 버스 9: 0 · 8 · 9 · 10만 남고, 1–7은 접히고 창 끝에 닿은 11–19는 잘린다.
        val rows = BusApproachLogic.collapse(stations(20, mapOf(9 to listOf(bus()))))
        assertEquals(listOf("1", "x7", "9", "10", "11"), collapsedShape(rows))
    }

    @Test
    fun `collapse never folds a single stop`() {
        // 버스 3: 0 · 2 · 3 · 4가 남고 사이의 1은 하나뿐이라 그대로 둔다. 창 끝의 5는 잘린다.
        val rows = BusApproachLogic.collapse(stations(6, mapOf(3 to listOf(bus()))))
        assertEquals(listOf("1", "2", "3", "4", "5"), collapsedShape(rows))
        assertFalse(rows.any { it.isCollapsed })
    }

    @Test
    fun `collapse with no gap or adjacent buses keeps every stop`() {
        val adjacent = BusApproachLogic.collapse(stations(3, mapOf(1 to listOf(bus()), 2 to listOf(bus()))))
        assertEquals(listOf("1", "2", "3"), collapsedShape(adjacent))
    }

    @Test
    fun `collapse with bus at index zero trims the rest`() {
        val rows = BusApproachLogic.collapse(stations(5, mapOf(0 to listOf(bus(), bus()))))
        assertEquals(listOf("1", "2"), collapsedShape(rows))
        assertEquals(2, rows.first().vehicles.size)
    }

    @Test
    fun `collapse without buses keeps only the nearest stop`() {
        assertEquals(listOf("1"), collapsedShape(BusApproachLogic.collapse(stations(5))))
        assertEquals(listOf("1"), collapsedShape(BusApproachLogic.collapse(stations(2))))
        assertTrue(BusApproachLogic.collapse(emptyList()).isEmpty())
    }

    @Test
    fun `collapsed keys stay unique next to duplicate names`() {
        val list = stations(9, mapOf(2 to listOf(bus()), 8 to listOf(bus())), names = { "한양대입구" })
        val rows = BusApproachLogic.timeline(list, "Mine").rows
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
        assertEquals(listOf("9", "8", "x3", "4", "3", "2", "1", "null"), collapsedShape(rows))
        assertTrue(rows.last().isCurrent)
    }

    @Test
    fun `pass through stops are detected by suffix`() {
        assertTrue(BusApproachLogic.isPassThrough("경기테크노파크(미정차)"))
        assertTrue(BusApproachLogic.isPassThrough("협성연립삼거리(경유) "))
        assertFalse(BusApproachLogic.isPassThrough("한양대입구"))
        assertFalse(BusApproachLogic.isPassThrough("(미정차)정류장"))
    }

    @Test
    fun `bus at a pass through stop keeps its bus and count`() {
        val list = stations(8, mapOf(3 to listOf(bus())), names = { if (it == 3) "송산교(미정차)" else "S$it" })
        val rows = BusApproachLogic.collapse(list)
        val row = rows.single { it.vehicles.isNotEmpty() }
        assertTrue(row.passThrough)
        assertEquals(4, row.stopsBefore)
        assertEquals(listOf("1", "2", "3", "4", "5"), collapsedShape(rows))
    }
}
