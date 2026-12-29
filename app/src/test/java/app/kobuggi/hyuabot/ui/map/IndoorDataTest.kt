package app.kobuggi.hyuabot.ui.map

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every bundled file must decode: a file the app cannot read would silently turn a building into one without drawings. */
class IndoorDataTest {
    private val folder = File("src/main/assets/indoor")
    private val repository = IndoorRepository { File(folder, it).inputStream() }

    @Test
    fun campusDecodes() {
        val campus = repository.campusNow()!!
        assertEquals(1, campus.version)
        assertEquals("© OpenStreetMap contributors", campus.attribution)
        // How many there are follows the data: a refresh of the files must not break this.
        assertTrue(campus.buildings.isNotEmpty())
        assertEquals(campus.buildings.size, campus.buildings.map { it.id }.toSet().size)
        assertTrue(campus.paths.nodes.isNotEmpty() && campus.paths.nodes.all { it.size == 2 })
        assertTrue(campus.paths.edges.isNotEmpty() && campus.paths.edges.all { it.size == 3 })
        campus.paths.edges.forEach { edge ->
            assertTrue(edge[0].toInt() in campus.paths.nodes.indices && edge[1].toInt() in campus.paths.nodes.indices)
        }
        campus.buildings.forEach { building ->
            building.pin?.let { assertTrue(building.id, it.path in campus.paths.nodes.indices) }
            building.exits.forEach { assertTrue(building.id, it.path in campus.paths.nodes.indices) }
        }
    }

    @Test
    fun everyBuildingFileDecodesAndIsListed() {
        val campus = repository.campusNow()!!
        val files = folder.resolve("buildings").listFiles { file -> file.extension == "json" }!!.map { it.nameWithoutExtension }.toSet()
        assertTrue(files.isNotEmpty())
        assertEquals(campus.buildings.filter { it.indoor }.map { it.id }.toSet(), files)

        var rooms = 0
        campus.buildings.filter { it.indoor }.forEach { info ->
            val building = repository.buildingNow(info.id)
            assertNotNull(info.id, building)
            building!!
            assertEquals(1, building.version)
            assertEquals(info.id, building.id)
            assertEquals(info.name, building.name)
            assertTrue(info.id, building.floors.isNotEmpty())
            assertEquals(info.id, info.floors.map { it.index to it.short }, building.floors.map { it.index to it.short })
            building.floors.forEachIndexed { position, floor ->
                val where = "${info.id} floor ${floor.index}"
                // Links and exits find a floor by its index: it must be the floor's place in the list.
                assertEquals(where, position, floor.index)
                assertTrue(where, floor.width > 0 && floor.height > 0 && floor.short.isNotEmpty())
                floor.edges.forEach { assertTrue(where, it.size == 2 && it.all { node -> node in floor.nodes.indices }) }
                floor.nodes.forEach { node -> node.space?.let { assertTrue(where, it in floor.spaces.indices) } }
                floor.corridors.forEach { ring -> assertTrue(where, ring.all { it.size == 2 }) }
                floor.spaces.forEach { space -> assertTrue(where, space.polygon.all { it.size == 2 }) }
                floor.geo?.let { assertTrue(where, it.lat.size == 3 && it.lon.size == 3) }
                rooms += floor.spaces.sumOf { it.rooms.size }
            }
            building.links.forEach { link ->
                assertTrue(info.id, link.kind == IndoorKind.STAIRS || link.kind == IndoorKind.ELEVATOR)
                listOf(link.from, link.to).forEach { end ->
                    assertEquals(info.id, 2, end.size)
                    assertTrue(info.id, end[1] in building.floors[end[0]].nodes.indices)
                }
            }
            info.exits.forEach { assertEquals(info.id, "exit", building.floors[it.floor].nodes[it.node].kind) }
        }
        assertTrue(rooms > 0)
    }

    @Test
    fun buildingWithoutDrawingsOrUnknownReadsAsNull() {
        val plain = repository.campusNow()!!.buildings.first { !it.indoor }
        assertNull(repository.buildingNow(plain.id))
        assertNull(repository.buildingNow("no-such-building"))
    }

    @Test
    fun missingOrBrokenFilesReadAsNull() {
        val empty = IndoorRepository { error("no file") }
        assertNull(empty.campusNow())
        assertNull(empty.buildingNow("303"))
        assertNull(empty.routeNow(RoutePlace("303"), RoutePlace("305")))
        assertNull(empty.walkNow(RoutePlace("303"), RoutePlace("305")))
        val broken = IndoorRepository { "{".byteInputStream() }
        assertNull(broken.campusNow())
    }

    @Test
    fun aFailureIsReportedOnceAndReadAgain() {
        var fail = true
        var opened = 0
        val reports = ArrayList<Throwable>()
        val source = IndoorSource {
            opened += 1
            if (fail) error("unreadable") else File(folder, it).inputStream()
        }
        val repository = IndoorRepository(source) { reports += it }
        assertNull(repository.campusNow())
        assertNull(repository.campusNow())
        // Read again each time, reported once.
        assertEquals(2, opened)
        assertEquals(1, reports.size)
        assertTrue(reports.single().message!!.contains("campus.json"))
        assertEquals("unreadable", reports.single().cause!!.message)

        fail = false
        assertNotNull(repository.campusNow())
        fail = true
        assertNull(repository.buildingNow("303"))
        assertEquals(2, reports.size)
        fail = false
        // The failure was not kept: the building reads once the file can be read.
        assertNotNull(repository.buildingNow("303"))
        assertEquals(2, reports.size)
        // A building without drawings is not a failure.
        assertNull(repository.buildingNow("no-such-building"))
        assertEquals(2, reports.size)
    }

    @Test
    fun theWalkBetweenBuildingsReadsNoDrawing() {
        val opened = ArrayList<String>()
        val counting = IndoorRepository {
            opened += it
            File(folder, it).inputStream()
        }
        assertNotNull(counting.walkNow(RoutePlace("303", "301"), RoutePlace("305", "101")))
        assertEquals(listOf("campus.json"), opened)
    }

    @Test
    fun filesAreReadOnce() {
        var opened = 0
        val counting = IndoorRepository {
            opened += 1
            File(folder, it).inputStream()
        }
        counting.buildingNow("303")
        counting.buildingNow("303")
        counting.campusNow()
        assertEquals(2, opened)
    }
}
