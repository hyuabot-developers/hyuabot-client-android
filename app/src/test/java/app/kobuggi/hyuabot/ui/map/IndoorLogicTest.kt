package app.kobuggi.hyuabot.ui.map

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndoorLogicTest {
    private val repository = IndoorRepository { File("src/main/assets/indoor", it).inputStream() }

    private fun floor(index: Int, short: String, level: Double?, spaces: List<IndoorSpace> = emptyList()) =
        IndoorFloor(index = index, name = short, short = short, level = level, width = 200, height = 100, spaces = spaces)

    private val square = listOf(listOf(10, 10), listOf(60, 10), listOf(60, 60), listOf(10, 60))

    @Test
    fun findsARoomOnTheBundledDrawings() {
        val third = repository.buildingNow("303")!!
        val spot = IndoorLogic.findRoom(third, "301")!!
        assertEquals("3F", third.floors[spot.floor].short)
        assertEquals("301", spot.room.number)
        assertTrue(third.floors[spot.floor].spaces[spot.space].rooms.contains(spot.room))
        assertNull(IndoorLogic.findRoom(third, "no-such-room"))
        // Numbers are compared as written.
        assertNull(IndoorLogic.findRoom(third, " 301"))
    }

    @Test
    fun duplicateRoomNumberIsTheFirstInFloorOrder() {
        // 인재관 has '90-2' three times.
        val building = repository.buildingNow("502")!!
        val all = building.floors.flatMap { floor -> floor.spaces.flatMap { it.rooms }.filter { it.number == "90-2" }.map { floor.index } }
        assertEquals(3, all.size)
        assertEquals(all.min(), IndoorLogic.findRoom(building, "90-2")!!.floor)
    }

    @Test
    fun everyRoomTheRouterPlacesIsFoundByTheLookup() {
        // The viewer's lookup and the router's must agree on which rooms are on the drawings.
        val campus = repository.campusNow()!!
        campus.buildings.filter { it.indoor }.forEach { info ->
            val building = repository.buildingNow(info.id)!!
            building.floors.forEach { floor ->
                val withNode = floor.nodes.mapNotNull { it.space }.toSet()
                floor.spaces.forEachIndexed { index, space ->
                    if (space.rooms.isNotEmpty()) assertTrue("${info.id} ${space.rooms.first().number} has no node", index in withNode)
                }
            }
        }
    }

    @Test
    fun matchesTheCatalogBuildingByKeyThenName() {
        val campus = repository.campusNow()!!
        fun catalog(key: String, name: String) = CatalogBuilding(key, name, 37.29, 126.83, null, emptyList())
        assertEquals("303", IndoorLogic.campusBuilding(catalog("303", "anything"), campus)?.id)
        assertEquals("303", IndoorLogic.campusBuilding(catalog("제3공학관", "제3공학관"), campus)?.id)
        assertNull(IndoorLogic.campusBuilding(catalog("9999", "없는 건물"), campus))
        assertNull(IndoorLogic.campusBuilding(catalog("303", "제3공학관"), null))
    }

    @Test
    fun routePlacesComeFromTheCatalogAndTheIndoorData() {
        val campus = repository.campusNow()!!
        val rooms = listOf(CatalogRoom("강의실", "301"))
        val catalog = listOf(
            CatalogBuilding("303", "제3공학관", 37.29, 126.83, null, rooms),
            // No seq on the server: matched by name and re-keyed with the indoor data's id.
            CatalogBuilding("제5공학관", "제5공학관", 37.29, 126.83, null, emptyList()),
            // Not in the indoor data: cannot be an end of a route.
            CatalogBuilding("9999", "없는 건물", 37.29, 126.83, null, rooms),
        )
        val places = IndoorLogic.routeCatalog(catalog, campus)
        assertEquals(campus.buildings.size, places.size)
        assertEquals(campus.buildings.map { it.id }.toSet(), places.map { it.key }.toSet())
        assertEquals(listOf("303", "305"), places.take(2).map { it.key })
        assertEquals(rooms, places.first().rooms)
        assertTrue(places.none { it.name == "없는 건물" })
        // Without the server's catalog the indoor data's buildings are still listed, without rooms.
        val offline = IndoorLogic.routeCatalog(null, campus)
        assertEquals(campus.buildings.map { it.id }, offline.map { it.key })
        assertTrue(offline.all { it.rooms.isEmpty() })
        // The map's own search works on the list.
        assertEquals(listOf("제3공학관 301"), MapCatalogLogic.search("3공학관 301", places).rooms.map { "${it.building} ${it.number}" })

        assertEquals(RouteEnd(RoutePlace("303", "301"), "제3공학관", "301", "강의실"), IndoorLogic.routeEnd(places.first(), rooms.first()))
        assertEquals(RouteEnd(RoutePlace("303", null), "제3공학관"), IndoorLogic.routeEnd(places.first()))
        val drawing = repository.buildingNow("303")!!
        val spot = IndoorLogic.findRoom(drawing, "301")!!
        assertEquals(RoutePlace("303", "301"), IndoorLogic.routeEnd(drawing, spot.room).place)
    }

    @Test
    fun floorsAreOrderedByLevel() {
        val building = IndoorBuilding(
            id = "x",
            name = "x",
            floors = listOf(floor(0, "2F", 2.0), floor(1, "B1", -1.0), floor(2, "?", null), floor(3, "1F", 1.0)),
        )
        assertEquals(listOf("B1", "1F", "2F", "?"), IndoorLogic.sortedFloors(building).map { it.short })
        assertEquals(3, IndoorLogic.initialFloor(building))
        assertEquals(0, IndoorLogic.initialFloor(building.copy(floors = listOf(floor(0, "2F", 2.0), floor(1, "B1", -1.0)))))
        assertEquals(0, IndoorLogic.initialFloor(building.copy(floors = listOf(floor(0, "B2", -2.0), floor(1, "B1", -1.0)))))
        assertNull(IndoorLogic.initialFloor(building.copy(floors = emptyList())))
        // Every bundled building has a first floor to show.
        repository.campusNow()!!.buildings.filter { it.indoor }.forEach {
            val bundled = repository.buildingNow(it.id)!!
            assertTrue(it.id, IndoorLogic.initialFloor(bundled) in bundled.floors.map { floor -> floor.index })
        }
    }

    @Test
    fun floorLabels() {
        assertEquals(FloorLabel.Basement(1), IndoorLogic.floorLabel("B1"))
        assertEquals(FloorLabel.Basement(2), IndoorLogic.floorLabel("B2"))
        assertEquals(FloorLabel.Level(3), IndoorLogic.floorLabel("3F"))
        assertEquals(FloorLabel.Level(12), IndoorLogic.floorLabel(" 12F "))
        assertEquals(FloorLabel.Raw("3F+"), IndoorLogic.floorLabel("3F+"))
        assertEquals(FloorLabel.Raw("M3"), IndoorLogic.floorLabel("M3"))
    }

    @Test
    fun walkingTime() {
        assertEquals(1, IndoorLogic.walkMinutes(0.0))
        assertEquals(1, IndoorLogic.walkMinutes(66.0))
        assertEquals(2, IndoorLogic.walkMinutes(67.0))
        assertEquals(9, IndoorLogic.walkMinutes(580.1))
    }

    @Test
    fun aRoomIsRoutedAsItsBuilding() {
        val rooms = repository.walkNow(RoutePlace("303", "301"), RoutePlace("305", "101"))!!
        assertEquals(repository.routeNow(RoutePlace("303"), RoutePlace("305")), rooms)
        assertEquals(rooms, repository.walkNow(RoutePlace("303"), RoutePlace("305", "128")))
        // Nothing of the inside of either building: one walk outdoors.
        assertTrue(rooms.legs.single() is RouteLeg.Outdoor)
        assertEquals(RoutePlace("303"), IndoorLogic.routePlace(RoutePlace("303", "301")))
        // The route with the rooms is another one: it has floors to walk.
        assertTrue(repository.routeNow(RoutePlace("303", "301"), RoutePlace("305", "101"))!!.legs.any { it is RouteLeg.Indoor })
    }

    @Test
    fun theMarkersStandAtTheEndsOfTheWalk() {
        val campus = repository.campusNow()!!
        listOf("303" to "305", "101" to "305", "305" to "303").forEach { (a, b) ->
            val from = RoutePlace(a, "301")
            val to = RoutePlace(b, "101")
            val result = repository.walkNow(from, to)!!
            val leg = result.legs.single() as RouteLeg.Outdoor
            val walk = IndoorLogic.routeMap(from, to, result, campus) as RouteMap.Walk
            assertEquals(leg.points, walk.line)
            assertEquals(leg.points.first(), walk.start)
            assertEquals(leg.points.last(), walk.end)
            assertEquals(leg.metres, walk.metres, 0.0)
            assertEquals(result.metres, walk.metres, 1e-9)
            // Each end is a door of its building, not the middle of it.
            fun doors(id: String) = campus.buildings.first { it.id == id }.exits.map { RoutePoint(it.lat, it.lon) }
            assertTrue("$a start", walk.start in doors(a))
            assertTrue("$b end", walk.end in doors(b))
        }
    }

    @Test
    fun oneBuildingAtBothEndsHasNoWalk() {
        val campus = repository.campusNow()!!
        val from = RoutePlace("305", "301")
        val to = RoutePlace("305", "128")
        val result = repository.walkNow(from, to)!!
        assertTrue(result.legs.isEmpty())
        val fifth = campus.buildings.first { it.id == "305" }
        val door = RoutePoint(fifth.pin!!.lat, fifth.pin!!.lon)
        assertEquals(RouteMap.Same(door), IndoorLogic.routeMap(from, to, result, campus))
        // The pin lies at a door.
        assertTrue(door in fifth.exits.map { RoutePoint(it.lat, it.lon) })
        // Without a pin the first exit is the door; without either there is none.
        assertEquals(RoutePoint(fifth.exits.first().lat, fifth.exits.first().lon), IndoorLogic.door(fifth.copy(pin = null)))
        assertNull(IndoorLogic.door(fifth.copy(pin = null, exits = emptyList())))
        assertNull(IndoorLogic.door(null))
        // A walk that was found is not shown between the rooms of one building either.
        val walk = IndoorRouteResult(10.0, listOf(RouteLeg.Outdoor(listOf(RoutePoint(1.0, 2.0), RoutePoint(1.0, 3.0)), 10.0)), fromPin = true, toPin = true)
        assertEquals(RouteMap.Same(door), IndoorLogic.routeMap(from, to, walk, campus))
        assertEquals(RouteMap.Walk(walk.legs.filterIsInstance<RouteLeg.Outdoor>().single().points, 10.0), IndoorLogic.routeMap(from, RoutePlace("303"), walk, campus))
    }

    @Test
    fun fitsAFloorInTheView() {
        // 200 x 100 in 400 x 400 with 50 padding: the width decides.
        val fit = IndoorLogic.fit(200, 100, 400f, 400f, 50f)
        assertEquals(1.5f, fit.scale, 1e-6f)
        assertEquals(50f, fit.offsetX, 1e-4f)
        assertEquals(125f, fit.offsetY, 1e-4f)
    }

    @Test
    fun zoomKeepsTheFocusPointAndItsLimits() {
        val base = IndoorLogic.fit(200, 100, 400f, 400f, 0f)
        val zoomed = IndoorLogic.transform(base, base, 2f, 100f, 200f, 0f, 0f, 200, 100, 400f, 400f)
        assertEquals(base.scale * 2, zoomed.scale, 1e-6f)
        // The pixel under the focus point is still under it.
        val pixelX = (100f - base.offsetX) / base.scale
        assertEquals(100f, pixelX * zoomed.scale + zoomed.offsetX, 1e-3f)
        assertEquals(base.scale, IndoorLogic.transform(base, base, 0.1f, 0f, 0f, 0f, 0f, 200, 100, 400f, 400f).scale, 1e-6f)
        assertEquals(
            base.scale * IndoorLogic.MAX_ZOOM,
            IndoorLogic.transform(base, base, 100f, 0f, 0f, 0f, 0f, 200, 100, 400f, 400f).scale,
            1e-4f,
        )
        // A long drag stops with the floor's edge at the middle of the view: here its left and its bottom edge.
        val dragged = IndoorLogic.transform(base, base, 1f, 0f, 0f, 10_000f, -10_000f, 200, 100, 400f, 400f)
        assertEquals(200f, dragged.offsetX, 1e-3f)
        assertEquals(200f, 100 * dragged.scale + dragged.offsetY, 1e-3f)
        // Zoomed in as far as it goes, the floor's ends can still be brought to the middle.
        val close = IndoorLogic.transform(base, base, 100f, 200f, 200f, 0f, 0f, 200, 100, 400f, 400f)
        val end = IndoorLogic.transform(close, base, 1f, 0f, 0f, -100_000f, 0f, 200, 100, 400f, 400f)
        assertEquals(200f, 200 * end.scale + end.offsetX, 1e-2f)
    }

    @Test
    fun focusCentresThePoints() {
        val base = IndoorLogic.fit(200, 100, 400f, 400f, 0f)
        val view = IndoorLogic.focus(listOf(FloorPoint(40, 40), FloorPoint(60, 60)), base, 400f, 400f, 20f, 3f)
        assertEquals(base.scale * 3, view.scale, 1e-6f)
        assertEquals(200f, 50 * view.scale + view.offsetX, 1e-3f)
        assertEquals(200f, 50 * view.scale + view.offsetY, 1e-3f)
        assertEquals(base, IndoorLogic.focus(emptyList(), base, 400f, 400f, 20f, 3f))
        // Points that span the floor are never shown smaller than the whole floor.
        assertEquals(base.scale, IndoorLogic.focus(listOf(FloorPoint(0, 0), FloorPoint(200, 100)), base, 400f, 400f, 100f, 3f).scale, 1e-6f)
    }

    @Test
    fun contentBoxHoldsEverythingDrawn() {
        val spaces = listOf(IndoorSpace("room", square, listOf(IndoorRoom("101", "", 150, 80))))
        val drawn = floor(0, "1F", 1.0, spaces).copy(corridors = listOf(listOf(listOf(5, 20), listOf(40, 20), listOf(40, 90))))
        assertEquals(listOf(FloorPoint(5, 10), FloorPoint(150, 90)), IndoorLogic.contentBox(drawn))
        assertTrue(IndoorLogic.contentBox(floor(0, "1F", 1.0)).isEmpty())
    }

    @Test
    fun pointInPolygon() {
        assertTrue(IndoorLogic.contains(square, 30f, 30f))
        assertFalse(IndoorLogic.contains(square, 70f, 30f))
        assertFalse(IndoorLogic.contains(square.take(2), 30f, 30f))
        assertFalse(IndoorLogic.contains(emptyList(), 30f, 30f))
    }

    @Test
    fun roomAtAPoint() {
        val spaces = listOf(
            IndoorSpace("cell", square),
            // Two numbers in one space.
            IndoorSpace("room", square.map { listOf(it[0] + 60, it[1]) }, listOf(IndoorRoom("101", "", 80, 30), IndoorRoom("102", "", 110, 30))),
            // No shape: only the number's place is known.
            IndoorSpace("room", emptyList(), listOf(IndoorRoom("103", "", 150, 80))),
        )
        val floor = floor(2, "3F", 3.0, spaces)
        assertNull(IndoorLogic.roomAt(floor, 30f, 30f, 10f))
        assertEquals(RoomSpot(2, 1, spaces[1].rooms[0]), IndoorLogic.roomAt(floor, 75f, 55f, 10f))
        assertEquals("102", IndoorLogic.roomAt(floor, 115f, 55f, 10f)?.room?.number)
        assertEquals("103", IndoorLogic.roomAt(floor, 155f, 84f, 10f)?.room?.number)
        assertNull(IndoorLogic.roomAt(floor, 170f, 95f, 10f))
        // Inside a shape beats a number that is written nearer.
        val overlap = floor(0, "1F", 1.0, listOf(spaces[1], IndoorSpace("room", emptyList(), listOf(IndoorRoom("104", "", 76, 56)))))
        assertEquals("101", IndoorLogic.roomAt(overlap, 75f, 55f, 10f)?.room?.number)
    }

    /** Every character is 10 wide at the normal size; a line is 14 high. */
    private fun label(name: String, number: String, width: Float, height: Float) =
        IndoorLogic.roomLabel(name, number, width, height, margin = 2f, lineHeight = 14f) { text, scale -> text.length * 10f * scale }

    @Test
    fun roomLabelIsTheNameOnOneLineWhenItFits() {
        assertEquals(RoomLabel(listOf("강의실"), 1f), label("강의실", "301", 34f, 18f))
        // The name is trimmed; a margin of 2 is kept on each side, in both directions.
        assertEquals(RoomLabel(listOf("강의실"), 1f), label("  강의실 ", "301", 34f, 18f))
        assertEquals(RoomLabel(listOf("Lab A"), 1f), label("Lab A", "301", 54f, 18f))
    }

    @Test
    fun roomLabelWrapsByWordToThreeLines() {
        // 'Deep Learning' is 13 wide in characters: two lines in a box that holds 8.
        assertEquals(RoomLabel(listOf("Deep", "Learning"), 1f), label("Deep Learning", "301", 84f, 32f))
        // Words stay together while they fit; several spaces count as one.
        assertEquals(RoomLabel(listOf("AI Lab", "Room B"), 1f), label("AI  Lab Room B", "301", 64f, 32f))
        assertEquals(RoomLabel(listOf("AI", "Lab", "One"), 1f), label("AI Lab One", "301", 34f, 46f))
    }

    @Test
    fun roomLabelBreaksAWordWiderThanTheBoxByCharacter() {
        // Most Korean names have no space at all.
        assertEquals(RoomLabel(listOf("전자공학", "과실습실"), 1f), label("전자공학과실습실", "116", 44f, 32f))
        assertEquals(RoomLabel(listOf("전자공", "학과실", "습실"), 1f), label("전자공학과실습실", "116", 34f, 46f))
        // The long word starts its own line, and the next word joins what is left of it.
        assertEquals(RoomLabel(listOf("AI", "Lab", "or 2"), 1f), label("AI Labor 2", "116", 44f, 46f))
        // A character outside the basic plane is not cut in two: it counts as one, here 20 wide.
        assertEquals(RoomLabel(listOf("가나", "\uD83D\uDE00\uD83D\uDE00"), 1f), label("가나\uD83D\uDE00\uD83D\uDE00", "116", 44f, 32f))
    }

    @Test
    fun noLineIsASingleCharacter() {
        fun wrap(text: String, width: Float) = IndoorLogic.wrapLabel(text, width, 3) { it.length * 10f }
        // The last piece of a cut word would be one character: it takes one from the piece before.
        assertEquals(listOf("전자공", "학과", "실습"), wrap("전자공학과실습", 30f))
        assertEquals(listOf("강의", "실험"), wrap("강의실험", 30f))
        // With two characters to a line that leaves the piece before with one: no way to write it.
        assertNull(wrap("가나다", 20f))
        // A word of one character on a line of its own is not written either.
        assertNull(wrap("실험실 2", 30f))
        assertEquals(listOf("실험실 2"), wrap("실험실 2", 50f))
        // What is left of a cut word may still be joined by the next word.
        assertEquals(listOf("실험실", "습실 2"), wrap("실험실습실 2", 40f))
        // A name of one character is that character.
        assertEquals(listOf("A"), wrap("A", 10f))
        assertNull(wrap("A", 9f))
        // The steps go on when the normal size leaves a single character: 80 % holds the name on two lines here.
        assertEquals(RoomLabel(listOf("가나다", "라마"), 0.8f), label("가나다라마", "101", 28f, 46f))
    }

    @Test
    fun roomLabelFallsBackToTheSmallerSize() {
        // Too wide for one line and too low for two at the normal size; at 80 % the line is 32 wide.
        assertEquals(RoomLabel(listOf("강의실A"), 0.8f), label("강의실A", "301", 36f, 18f))
        // Four lines at the normal size, three at 80 %: 8 wide each, 11.2 high.
        assertEquals(RoomLabel(listOf("전자공", "학과실", "습실1"), 0.8f), label("전자공학과실습실1", "116", 29f, 46f))
        // Wide enough, but not high enough for two normal lines: two small ones are 22.4 high, and hold five characters.
        assertEquals(RoomLabel(listOf("전자공학과", "실습실"), 0.8f), label("전자공학과실습실", "116", 44f, 27f))
    }

    @Test
    fun roomLabelFallsBackToTheNumber() {
        // The name needs more than three lines at either size.
        assertEquals(RoomLabel(listOf("116"), 1f), label("전자공학과실습실전자공학과", "116", 34f, 46f))
        // Too low for any wrapped name.
        assertEquals(RoomLabel(listOf("116"), 1f), label("전자공학과실습실", "116", 34f, 18f))
        // A room without a name shows its number, on one line only.
        assertEquals(RoomLabel(listOf("116"), 1f), label("", "116", 34f, 18f))
        assertEquals(RoomLabel(listOf("116"), 1f), label("   ", "116", 34f, 60f))
        assertEquals(RoomLabel(listOf("116-1"), 0.65f), label("", "116-1", 34f, 60f))
        assertNull(label("", "116-1", 32f, 60f))
        // For the number only the width counts, and all of it: no margin, no height.
        assertEquals(RoomLabel(listOf("116"), 1f), label("전자공학과실습실", "116", 30f, 5f))
        // Then the number at 80 %: 24 wide.
        assertEquals(RoomLabel(listOf("116"), 0.8f), label("전자공학과실습실", "116", 29f, 18f))
        assertEquals(RoomLabel(listOf("116"), 0.8f), label("", "116", 24f, 60f))
        // Then at 65 %: 19.5 wide.
        assertEquals(RoomLabel(listOf("116"), 0.65f), label("", "116", 23f, 60f))
    }

    @Test
    fun roomLabelIsNothingWhenNothingFits() {
        // Too narrow for the number at 65 %, too low for the name on three small lines; then too narrow for one character.
        assertNull(label("전자공학과실습실", "301", 19f, 18f))
        assertNull(label("강의실", "301", 10f, 60f))
        // Too low for one line of the name, also at the smaller size (11.2 high): the number is not tested on height.
        assertEquals(RoomLabel(listOf("301"), 1f), label("강의실", "301", 60f, 15f))
        assertEquals(RoomLabel(listOf("강의실"), 0.8f), label("강의실", "301", 60f, 17f))
        assertNull(label("", "", 60f, 60f))
        assertNull(label("강의실", "301", 0f, 0f))
    }

    @Test
    fun wrappedLinesNeverPassTheWidthOrTheLineLimit() {
        val campus = repository.campusNow()!!
        val names = campus.buildings.filter { it.indoor }.flatMap { info ->
            repository.buildingNow(info.id)!!.floors.flatMap { floor -> floor.spaces.flatMap { space -> space.rooms.map { it.name } } }
        }.distinct()
        assertTrue(names.size > 100)
        names.forEach { name ->
            for (width in listOf(15f, 40f, 75f, 200f)) {
                val lines = IndoorLogic.wrapLabel(name, width, IndoorLogic.LABEL_MAX_LINES) { it.length * 10f } ?: continue
                assertTrue(name, lines.size in 1..3)
                assertTrue(name, lines.all { it.isNotEmpty() && it.length * 10f <= width })
                assertTrue(name, name.trim().length == 1 || lines.none { it.length == 1 })
                // Nothing but the spaces between words is lost.
                assertEquals(name, name.filterNot { it.isWhitespace() }, lines.joinToString("").filterNot { it.isWhitespace() })
            }
        }
    }

    private val rectangle = listOf(listOf(100, 100), listOf(300, 100), listOf(300, 200), listOf(100, 200))

    @Test
    fun labelRoomOfARectangleWithThePointInTheMiddleIsTheRectangle() {
        assertEquals(LabelRoom(100f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(200, 150)))
        // The order of the corners does not matter.
        assertEquals(LabelRoom(100f, 50f), IndoorLogic.labelRoom(rectangle.reversed(), FloorPoint(200, 150)))
    }

    @Test
    fun labelRoomWithThePointOffTheMiddleIsTheNearerSide() {
        assertEquals(LabelRoom(30f, 20f), IndoorLogic.labelRoom(rectangle, FloorPoint(130, 180)))
        assertEquals(LabelRoom(10f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(290, 150)))
        // On the edge nothing is left on that side.
        assertEquals(LabelRoom(0f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(100, 150)))
    }

    @Test
    fun labelRoomOfAnLShapeStopsAtTheNearestWall() {
        // 200 wide and 200 high, with the top right quarter cut out.
        val shape = listOf(listOf(0, 0), listOf(100, 0), listOf(100, 100), listOf(200, 100), listOf(200, 200), listOf(0, 200))
        // In the upright part: the cut-out's wall is 50 to the right, though the box around the shape reaches 150.
        assertEquals(LabelRoom(50f, 50f), IndoorLogic.labelRoom(shape, FloorPoint(50, 50)))
        // In the lying part: the cut-out's floor is 50 above.
        assertEquals(LabelRoom(50f, 50f), IndoorLogic.labelRoom(shape, FloorPoint(150, 150)))
        // In the corner both parts are open: 60 to the left wall, 40 down.
        assertEquals(LabelRoom(60f, 40f), IndoorLogic.labelRoom(shape, FloorPoint(60, 160)))
    }

    @Test
    fun labelRoomOfAPointOutsideTheShapeReachesToTheBoxAroundIt() {
        val shape = listOf(listOf(0, 0), listOf(100, 0), listOf(100, 100), listOf(200, 100), listOf(200, 200), listOf(0, 200))
        // In the cut-out: the wall is 50 to the left and the floor 50 below; right and above there is only the box.
        assertEquals(LabelRoom(50f, 50f), IndoorLogic.labelRoom(shape, FloorPoint(150, 50)))
        assertEquals(LabelRoom(20f, 20f), IndoorLogic.labelRoom(shape, FloorPoint(180, 20)))
        // Beyond the box nothing is left.
        assertEquals(LabelRoom(0f, 0f), IndoorLogic.labelRoom(rectangle, FloorPoint(400, 400)))
        // No shape, no room.
        assertEquals(LabelRoom(0f, 0f), IndoorLogic.labelRoom(emptyList(), FloorPoint(10, 10)))
    }

    @Test
    fun labelRoomIsSharedByTheRoomsOfOneSpace() {
        // Two rooms side by side: each has half the way to the other, and the wall on its own side.
        assertEquals(LabelRoom(50f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(150, 150), listOf(FloorPoint(250, 150))))
        assertEquals(LabelRoom(50f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(250, 150), listOf(FloorPoint(150, 150))))
        // The wall is nearer than half the way.
        assertEquals(LabelRoom(20f, 50f), IndoorLogic.labelRoom(rectangle, FloorPoint(120, 150), listOf(FloorPoint(280, 150))))
        // One above the other: the height is shared, the width is not.
        assertEquals(LabelRoom(100f, 20f), IndoorLogic.labelRoom(rectangle, FloorPoint(200, 130), listOf(FloorPoint(200, 170))))
        // As far to the side as below counts as to the side.
        assertEquals(LabelRoom(15f, 30f), IndoorLogic.labelRoom(rectangle, FloorPoint(200, 130), listOf(FloorPoint(230, 160))))
        // Several others: each limits its own direction.
        assertEquals(
            LabelRoom(25f, 10f),
            IndoorLogic.labelRoom(rectangle, FloorPoint(200, 130), listOf(FloorPoint(250, 130), FloorPoint(200, 150), FloorPoint(120, 140))),
        )
    }

    @Test
    fun everyBundledRoomWithAShapeHasRoomForItsLabelInsideTheShapesBox() {
        val campus = repository.campusNow()!!
        campus.buildings.filter { it.indoor }.forEach { info ->
            repository.buildingNow(info.id)!!.floors.forEach { floor ->
                floor.spaces.filter { it.polygon.size >= 3 }.forEach { space ->
                    val points = space.rooms.map { FloorPoint(it.x, it.y) }
                    points.forEachIndexed { index, point ->
                        val room = IndoorLogic.labelRoom(space.polygon, point, points.filterIndexed { other, _ -> other != index })
                        assertTrue(room.halfWidth >= 0f && room.halfHeight >= 0f)
                        assertTrue(room.halfWidth * 2 <= space.polygon.maxOf { it[0] } - space.polygon.minOf { it[0] })
                        assertTrue(room.halfHeight * 2 <= space.polygon.maxOf { it[1] } - space.polygon.minOf { it[1] })
                    }
                }
            }
        }
    }

    @Test
    fun aWideBuildingIsTurnedOnAPortraitView() {
        assertTrue(IndoorLogic.isTurned(800, 454, 1080f, 1836f))
        val building = IndoorBuilding(
            id = "1",
            name = "1",
            floors = listOf(floor(0, "1F", 1.0).copy(width = 800, height = 300), floor(1, "2F", 2.0).copy(width = 600, height = 454)),
        )
        // The largest width and the largest height, which may come from different floors.
        assertEquals(FloorPoint(800, 454), IndoorLogic.extent(building))
        assertEquals(FloorPoint(0, 0), IndoorLogic.extent(building.copy(floors = emptyList())))
    }

    @Test
    fun aNearSquareBuildingIsNotTurned() {
        // Turned would be larger, but by less than 1.15 times: 1080 / 710 against 1080 / 800.
        assertFalse(IndoorLogic.isTurned(800, 710, 1080f, 1836f))
        assertFalse(IndoorLogic.isTurned(800, 800, 1080f, 1836f))
        // A tall building is already drawn large.
        assertFalse(IndoorLogic.isTurned(454, 800, 1080f, 1836f))
    }

    @Test
    fun aWideBuildingIsNotTurnedOnALandscapeView() {
        assertFalse(IndoorLogic.isTurned(800, 454, 1836f, 1080f))
        assertFalse(IndoorLogic.isTurned(0, 0, 1080f, 1836f))
    }

    @Test
    fun aBuildingIsTurnedFromTheGainOn() {
        // Plain is 1000 / width and turned is 1000 / 1000, so the gain is width / 1000.
        assertTrue(IndoorLogic.isTurned(1151, 1000, 1000f, 2000f))
        assertFalse(IndoorLogic.isTurned(1149, 1000, 1000f, 2000f))
    }

    @Test
    fun aTurnedFloorIsAQuarterTurnClockwise() {
        // 200 wide, 100 high: the left end goes to the top.
        assertEquals(FloorPoint(100, 0), IndoorLogic.turn(FloorPoint(0, 0), 100))
        assertEquals(FloorPoint(100, 200), IndoorLogic.turn(FloorPoint(200, 0), 100))
        assertEquals(FloorPoint(0, 0), IndoorLogic.turn(FloorPoint(0, 100), 100))
        assertEquals(FloorPoint(0, 200), IndoorLogic.turn(FloorPoint(200, 100), 100))

        val room = IndoorRoom("101", "Office", 30, 20)
        val plain = floor(0, "1F", 1.0, listOf(IndoorSpace("room", square, listOf(room)))).copy(
            corridors = listOf(listOf(listOf(0, 70), listOf(200, 70), listOf(200, 90), listOf(0, 90))),
            nodes = listOf(IndoorNode(x = 30, y = 60, kind = "room", space = 0)),
            edges = listOf(listOf(0, 0)),
        )
        val turned = IndoorLogic.turned(plain)
        assertEquals(100, turned.width)
        assertEquals(200, turned.height)
        // By the floor's own height, whatever the largest floor of its building is.
        assertEquals(listOf(listOf(90, 10), listOf(90, 60), listOf(40, 60), listOf(40, 10)), turned.spaces[0].polygon)
        assertEquals(listOf(listOf(listOf(30, 0), listOf(30, 200), listOf(10, 200), listOf(10, 0))), turned.corridors)
        assertEquals(IndoorRoom("101", "Office", 80, 30), turned.spaces[0].rooms[0])
        assertEquals(IndoorNode(x = 40, y = 30, kind = "room", space = 0), turned.nodes[0])
        assertEquals(plain.edges, turned.edges)
        assertEquals(plain.index, turned.index)
        assertNull(turned.geo)
    }

    @Test
    fun aChangeOfSizeKeepsTheZoomAndThePlace() {
        // 200 x 100 in 400 x 400, zoomed to twice the fit and moved.
        val base = IndoorLogic.fit(200, 100, 400f, 400f, 0f)
        val view = FloorFit(4f, -100f, -50f)
        // The view gets shorter (the room panel grew): nothing moves.
        val shorter = IndoorLogic.fit(200, 100, 400f, 300f, 0f)
        assertEquals(view, IndoorLogic.resized(view, shorter, null, 200, 100, 400f, 400f, 400f, 300f, 10f))
        // A selected room whose point stays in sight does not move the view either: (60, 40) is at (140, 110).
        val seen = IndoorLogic.resized(view, shorter, FloorPoint(60, 40), 200, 100, 400f, 400f, 400f, 300f, 10f)
        assertEquals(view, seen)
        // One whose point the panel would cover is brought just above it: (60, 95) is at (140, 330).
        val covered = IndoorLogic.resized(view, shorter, FloorPoint(60, 95), 200, 100, 400f, 400f, 400f, 300f, 10f)
        assertEquals(FloorFit(4f, -100f, -90f), covered)
        // A point that was out of sight before stays where the user left it: (150, 40) is at (500, 110).
        val unseen = IndoorLogic.resized(view, shorter, FloorPoint(150, 40), 200, 100, 400f, 400f, 400f, 300f, 10f)
        assertEquals(view, unseen)
        // And back when the view grows again: still where the user left it.
        assertEquals(view, IndoorLogic.resized(view, base, FloorPoint(60, 95), 200, 100, 400f, 300f, 400f, 400f, 10f))
        // A view that is now closer than allowed is brought back to the fit's scale.
        val wide = IndoorLogic.fit(200, 100, 1000f, 1000f, 0f)
        val grown = IndoorLogic.resized(FloorFit(2f, 0f, 100f), wide, null, 200, 100, 400f, 400f, 1000f, 1000f, 10f)
        assertEquals(wide.scale, grown.scale, 1e-6f)
    }

    @Test
    fun aRouteTurnsWithItsFloor() {
        val route = listOf(FloorPoint(10, 80), FloorPoint(150, 80), FloorPoint(150, 20))
        assertEquals(listOf(FloorPoint(20, 10), FloorPoint(20, 150), FloorPoint(80, 150)), IndoorLogic.turned(route, 100))
        assertEquals(emptyList<FloorPoint>(), IndoorLogic.turned(emptyList(), 100))
    }

    @Test
    fun theLabelBoxOfATurnedRoomIsWorkedOutOnTheTurnedShape() {
        // 120 wide and 40 high, the label point 20 from its left wall and 10 from its top wall.
        val shape = listOf(listOf(40, 30), listOf(160, 30), listOf(160, 70), listOf(40, 70))
        val plain = floor(0, "1F", 1.0, listOf(IndoorSpace("room", shape, listOf(IndoorRoom("101", "Office", 60, 40)))))
        assertEquals(LabelRoom(20f, 10f), IndoorLogic.labelRoom(shape, FloorPoint(60, 40)))

        val turned = IndoorLogic.turned(plain).spaces[0]
        val at = FloorPoint(turned.rooms[0].x, turned.rooms[0].y)
        assertEquals(FloorPoint(60, 60), at)
        // Now 40 wide and 120 high: the top wall is the right one, the left wall the top one.
        assertEquals(LabelRoom(10f, 20f), IndoorLogic.labelRoom(turned.polygon, at))
    }

    @Test
    fun aRoomOfATurnedFloorIsTheOneAtTheSamePlaceOfTheFloor() {
        val first = IndoorRoom("101", "Office", 20, 30)
        val second = IndoorRoom("102", "Store", 50, 30)
        val plain = floor(0, "1F", 1.0, listOf(IndoorSpace("cell", emptyList()), IndoorSpace("room", square, listOf(first, second))))
        val turned = IndoorLogic.turned(plain)

        val shown = IndoorLogic.sameRoom(RoomSpot(0, 1, second), plain, turned)!!
        assertEquals(RoomSpot(0, 1, IndoorRoom("102", "Store", 70, 50)), shown)
        assertEquals(RoomSpot(0, 1, second), IndoorLogic.sameRoom(shown, turned, plain))
        // Not turned: the room itself.
        assertEquals(RoomSpot(0, 1, first), IndoorLogic.sameRoom(RoomSpot(0, 1, first), plain, plain))
        // A room of another floor, or one the floor does not have.
        assertNull(IndoorLogic.sameRoom(RoomSpot(1, 1, second), plain, turned))
        assertNull(IndoorLogic.sameRoom(RoomSpot(0, 1, IndoorRoom("103", "", 0, 0)), plain, turned))
        assertNull(IndoorLogic.sameRoom(RoomSpot(0, 5, second), plain, turned))
    }

    @Test
    fun aTapOnATurnedBundledFloorFindsTheRoomTheFloorHasThere() {
        val campus = repository.campusNow()!!
        campus.buildings.filter { it.indoor }.forEach { info ->
            repository.buildingNow(info.id)!!.floors.forEach { floor ->
                val turned = IndoorLogic.turned(floor)
                floor.spaces.forEach { space ->
                    space.rooms.forEach { room ->
                        val at = IndoorLogic.turn(FloorPoint(room.x, room.y), floor.height)
                        val hit = IndoorLogic.roomAt(turned, at.x.toFloat(), at.y.toFloat(), 8f)
                        assertEquals(
                            "${info.id} ${floor.short} ${room.number}",
                            IndoorLogic.roomAt(floor, room.x.toFloat(), room.y.toFloat(), 8f),
                            hit?.let { IndoorLogic.sameRoom(it, turned, floor) },
                        )
                    }
                }
            }
        }
    }
}
