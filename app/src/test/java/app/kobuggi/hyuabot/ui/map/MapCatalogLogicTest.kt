package app.kobuggi.hyuabot.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCatalogLogicTest {
    // 실제 응답에서 옮긴 건물과 강의실(일부).
    private val fusion = building(
        "317",
        "융합교육관",
        "https://m.blog.naver.com/hyerica4473/224154699165",
        "101" to "LIONS칼리지 전공연구원실",
        "301" to "강의실",
    )
    private val fifth = building(
        "305",
        "제5공학관",
        "hanyang.ac.kr/5",
        "B01" to "전기실",
        "B02" to "설비운영실",
        "101" to "행정팀",
        "205-2" to "실험실",
        "205-1" to "실험실",
        "301" to "교수연구실 1",
        "301-1" to "대학원연구실",
        "302" to "교수연구실 2",
        "304" to "304호 강의실",
        "324" to "예비실",
        "414" to "예비실",
    )
    private val third = building(
        "303",
        "제3공학관",
        null,
        "B01-1" to "산업경영공학 학생회실",
        "B08" to "제4공학관 연결통로",
        "103-2" to "실습실",
        "301" to "교수연구실 3",
        "M01" to "기계실",
    )
    private val convention = building("307", "ERICA 컨벤션센터", "https://x.kr")
    private val stand = building("404", "대운동장본부석", null)
    private val pharmacy = building("208", "맞춤의약연구원(HY-IPT)", null, "101~105" to "기초과학연구역량강화사업 공간", "402 ~ 449" to "연구실")
    private val talent = building(null, "창의인재관", null, "01~22" to "사생실", "51~72" to "사생실", "201~222" to "사생실", "47-1" to "휴게실")
    private val catalog = listOf(fusion, fifth, third, convention, stand, pharmacy, talent)

    private fun building(seq: String?, name: String, url: String?, vararg rooms: Pair<String, String>) = CatalogBuilding(
        key = MapCatalogLogic.buildingKey(seq, name),
        name = name,
        latitude = 37.29,
        longitude = 126.83,
        url = url,
        rooms = rooms.map { CatalogRoom(it.second, it.first) },
    )

    private fun rooms(keyword: String) = MapCatalogLogic.search(keyword, catalog).rooms.map { "${it.building} ${it.number}" }

    @Test
    fun buildingKeyPrefersSeqAndFallsBackToName() {
        assertEquals("305", MapCatalogLogic.buildingKey("305", "제5공학관"))
        assertEquals("창의인재관", MapCatalogLogic.buildingKey(null, "창의인재관"))
        assertEquals("창의인재관", MapCatalogLogic.buildingKey("  ", "창의인재관"))
    }

    @Test
    fun floorComesFromTheRoomNumber() {
        assertEquals(MapCatalogLogic.FLOOR_BASEMENT, MapCatalogLogic.floor("B01"))
        assertEquals(MapCatalogLogic.FLOOR_BASEMENT, MapCatalogLogic.floor("B01-1"))
        assertEquals(MapCatalogLogic.FLOOR_BASEMENT, MapCatalogLogic.floor("b12-10"))
        assertEquals(3, MapCatalogLogic.floor("301"))
        assertEquals(3, MapCatalogLogic.floor(" 301-1 "))
        assertEquals(1, MapCatalogLogic.floor("103-2"))
        assertEquals(1, MapCatalogLogic.floor("101~105"))
        assertEquals(4, MapCatalogLogic.floor("402 ~ 449"))
        assertEquals(MapCatalogLogic.FLOOR_MEZZANINE, MapCatalogLogic.floor("M01"))
        assertEquals(MapCatalogLogic.FLOOR_MEZZANINE, MapCatalogLogic.floor("m02-1"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("01~22"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("51~72"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("47-1"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor(""))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("1001"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("001"))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.floor("Main"))
    }

    @Test
    fun floorsAreSortedAndRoomsFollowNaturalOrder() {
        val floors = MapCatalogLogic.floors(fifth)
        assertEquals(listOf(-1, 1, 2, 3, 4), floors.map { it.floor })
        assertEquals(listOf("B01", "B02"), floors[0].rooms.map { it.number })
        assertEquals(listOf("205-1", "205-2"), floors[2].rooms.map { it.number })
        assertEquals(listOf("301", "301-1", "302", "304", "324"), floors[3].rooms.map { it.number })
        assertEquals(listOf(-1, 1, 3, 100), MapCatalogLogic.floors(third).map { it.floor })
        val other = MapCatalogLogic.floors(talent)
        assertEquals(listOf(2, 1000), other.map { it.floor })
        assertEquals(listOf("01~22", "47-1", "51~72"), other[1].rooms.map { it.number })
        assertTrue(MapCatalogLogic.floors(stand).isEmpty())
    }

    @Test
    fun numbersCompareByLeadingDigitsThenText() {
        val sorted = listOf("102", "101-1", "1001", "101", "B02", "B01-1", "B01", "47-1", "01~22").sortedWith(MapCatalogLogic::compareNumbers)
        assertEquals(listOf("B01", "B01-1", "B02", "01~22", "47-1", "101", "101-1", "102", "1001"), sorted)
        assertEquals(0, MapCatalogLogic.compareNumbers("301", " 301 "))
    }

    @Test
    fun initialFloorIsTheRoomFloorThenFirstFloorThenTheFirstOne() {
        val floors = MapCatalogLogic.floors(fifth)
        assertEquals(3, MapCatalogLogic.initialFloor(floors, "301-1"))
        assertEquals(-1, MapCatalogLogic.initialFloor(floors, "B02"))
        assertEquals(1, MapCatalogLogic.initialFloor(floors, null))
        assertEquals("고른 강의실의 층이 없으면 1층", 1, MapCatalogLogic.initialFloor(floors, "601"))
        assertEquals("1층이 없으면 첫 층", 2, MapCatalogLogic.initialFloor(MapCatalogLogic.floors(talent), null))
        assertEquals(MapCatalogLogic.FLOOR_OTHER, MapCatalogLogic.initialFloor(emptyList(), null))
    }

    @Test
    fun emptyKeywordFindsNothing() {
        assertTrue(MapCatalogLogic.search("", catalog).isEmpty)
        assertTrue(MapCatalogLogic.search("   ", catalog).isEmpty)
        assertEquals("제5공학관 301", MapCatalogLogic.normalize("  제5공학관   301 "))
        assertEquals("erica b01", MapCatalogLogic.normalize("ERICA\tB01"))
    }

    @Test
    fun buildingsMatchByNameIgnoringCaseAndSpaces() {
        assertEquals(listOf("제5공학관", "제3공학관"), MapCatalogLogic.search(" 공학관 ", catalog).buildings.map { it.name })
        assertEquals(listOf("ERICA 컨벤션센터"), MapCatalogLogic.search("erica컨벤션", catalog).buildings.map { it.name })
        assertEquals(listOf("ERICA 컨벤션센터"), MapCatalogLogic.search("Erica  컨벤션", catalog).buildings.map { it.name })
        assertEquals(listOf("맞춤의약연구원(HY-IPT)"), MapCatalogLogic.search("hy-ipt", catalog).buildings.map { it.name })
        assertEquals("hanyang.ac.kr/5", MapCatalogLogic.search("제5", catalog).buildings.single().url)
    }

    @Test
    fun numberSearchPutsExactMatchesBeforePrefixMatches() {
        val expected = listOf("융합교육관 301", "제5공학관 301", "제3공학관 301", "제5공학관 301-1")
        assertEquals(expected, rooms("301"))
        assertEquals(expected, rooms("301호"))
        assertEquals(listOf("제5공학관 301", "제5공학관 301-1", "제5공학관 302", "제5공학관 304"), rooms("30").filter { it.startsWith("제5") })
        assertEquals(listOf("제5공학관 B01", "제3공학관 B01-1"), rooms("b01"))
        assertEquals(listOf("제5공학관 B01", "제3공학관 B01-1"), rooms("B01"))
        assertEquals(listOf("제3공학관 M01"), rooms("m01"))
        assertEquals(listOf("제3공학관 103-2"), rooms("103-2"))
        assertEquals(listOf("맞춤의약연구원(HY-IPT) 101~105"), rooms("101~"))
    }

    @Test
    fun nameSearchKeepsCatalogAndNumberOrder() {
        assertEquals(listOf("제5공학관 324", "제5공학관 414"), rooms("예비실"))
        assertEquals(listOf("융합교육관 101"), rooms("lions"))
        // 이름에 호수가 들어 있는 강의실은 한 번만 나온다(호수가 맞는 쪽).
        assertEquals(listOf("제5공학관 304"), rooms("304호"))
        // '호'만으로는 호수 검색이 아니다: 이름으로만 찾는다.
        assertEquals(listOf("제5공학관 304"), rooms("호"))
    }

    @Test
    fun buildingAndRoomSearchSplitsTheKeyword() {
        assertEquals(listOf("제5공학관 301", "제5공학관 301-1"), rooms("제5공학관 301"))
        assertEquals(listOf("제5공학관 301", "제5공학관 301-1"), rooms("제5공학관301"))
        assertEquals(listOf("제5공학관 301", "제5공학관 301-1"), rooms("5공학관 301호"))
        assertEquals(listOf("제5공학관 324", "제5공학관 414"), rooms("제5공학관 예비실"))
        assertEquals(listOf("제5공학관 324", "제5공학관 414"), rooms("제5공학관예비실"))
        assertEquals(listOf("제5공학관 B01", "제3공학관 B01-1"), rooms("공학관 b01"))
        assertEquals(listOf("맞춤의약연구원(HY-IPT) 101~105"), rooms("맞춤의약 101"))
        // 건물 이름만 쓰면 강의실 조각이 비어 강의실은 나오지 않는다.
        assertTrue(rooms("제5공학관").isEmpty())
        assertEquals(listOf("제3공학관 B08"), rooms("공학관"))
        assertTrue(rooms("제1공학관 301").isEmpty())
    }

    @Test
    fun roomResultsCarryTheBuildingAndAreCapped() {
        val room = MapCatalogLogic.search("제3공학관 301", catalog).rooms.single()
        assertEquals(RoomItem("교수연구실 3", "301", "제3공학관", 37.29, 126.83, null), room)

        val many = building("900", "시험관", null, *(100..399).map { it.toString() to "강의실" }.toTypedArray())
        val results = MapCatalogLogic.search("강의실", listOf(many, many))
        assertEquals(MapCatalogLogic.ROOM_LIMIT, results.rooms.size)
        assertEquals("같은 강의실은 한 번만 센다", 300, results.roomCount)
        assertEquals("100", results.rooms.first().number)
        assertFalse(results.isEmpty)
    }

    @Test
    fun selectionShowsRoomsOnlyForCatalogBuildings() {
        val pin = MapBuilding("제5공학관", 37.29, 126.83, null)
        val withRooms = MapCatalogLogic.selectionInfo(pin, catalog)
        assertEquals(MapSelectionInfo("https://hanyang.ac.kr/5", roomsVisible = true, roomsEnabled = true), withRooms)

        val guideOnly = MapCatalogLogic.selectionInfo(convention.toBuilding(), catalog)
        assertEquals(MapSelectionInfo("https://x.kr", roomsVisible = true, roomsEnabled = false), guideOnly)

        val nothing = MapCatalogLogic.selectionInfo(stand.toBuilding(), catalog)
        assertEquals(MapSelectionInfo(null, roomsVisible = true, roomsEnabled = false, noInfo = true), nothing)

        // 건물 목록에는 주소가 없어도 핀에 있으면 그 주소를 쓴다.
        val pinUrl = MapCatalogLogic.selectionInfo(MapBuilding("대운동장본부석", 37.29, 126.83, "x.kr/stand"), catalog)
        assertEquals(MapSelectionInfo("https://x.kr/stand", roomsVisible = true, roomsEnabled = false), pinUrl)

        val notLoaded = MapCatalogLogic.selectionInfo(MapBuilding("제5공학관", 37.29, 126.83, "x.kr"), null)
        assertEquals(MapSelectionInfo("https://x.kr", roomsVisible = true, roomsEnabled = false), notLoaded)

        val unknown = MapCatalogLogic.selectionInfo(MapBuilding("새 건물", 37.29, 126.83, "x.kr"), catalog)
        assertEquals(MapSelectionInfo("https://x.kr"), unknown)

        val office = MapBuilding("셔틀버스 사무실", 37.29, 126.83, null, standalone = true)
        assertEquals(MapSelectionInfo(), MapCatalogLogic.selectionInfo(office, catalog))
        assertEquals(MapSelectionInfo(), MapCatalogLogic.selectionInfo(office, null))
        assertEquals(MapSelectionInfo(), MapCatalogLogic.selectionInfo(office.copy(name = "제5공학관"), catalog))
        assertEquals(MapSelectionInfo(), MapCatalogLogic.selectionInfo(null, catalog))
        assertNull(MapCatalogLogic.find(office.copy(name = "제5공학관"), catalog))
        assertEquals(fifth, MapCatalogLogic.find(pin, catalog))
    }

    @Test
    fun recentsKeepTheLatestTenWithoutDuplicates() {
        val a = MapRecent("305")
        val b = MapRecent("305", "301")
        val c = MapRecent("303", "301")
        assertEquals(listOf(c, b, a), MapCatalogLogic.addRecent(listOf(b, a), c))
        assertEquals(listOf(a, c, b), MapCatalogLogic.addRecent(listOf(c, b, a), a))
        val full = (1..12).fold(emptyList<MapRecent>()) { list, n -> MapCatalogLogic.addRecent(list, MapRecent("305", n.toString())) }
        assertEquals(MapCatalogLogic.RECENT_LIMIT, full.size)
        assertEquals("12", full.first().room)
        assertEquals("3", full.last().room)
    }

    @Test
    fun recentsUseTheBuildingKeyAndResolveAgainstTheCatalog() {
        assertEquals(MapRecent("305"), MapCatalogLogic.recentOf("제5공학관", null, catalog))
        assertEquals(MapRecent("305", "301-1"), MapCatalogLogic.recentOf("제5공학관", "301-1", catalog))
        assertEquals("seq가 없으면 이름", MapRecent("창의인재관", "01~22"), MapCatalogLogic.recentOf("창의인재관", "01~22", catalog))
        assertNull(MapCatalogLogic.recentOf("새 건물", null, catalog))
        assertNull(MapCatalogLogic.recentOf("제5공학관", null, null))

        val stored = listOf(MapRecent("305", "301-1"), MapRecent("999"), MapRecent("303"), MapRecent("305", "999"), MapRecent("창의인재관", "01~22"))
        val resolved = MapCatalogLogic.resolveRecents(stored, catalog)
        assertEquals(
            listOf(
                MapRecentItem.Room(fifth.toItem(CatalogRoom("대학원연구실", "301-1"))),
                MapRecentItem.Building(third.toBuilding()),
                MapRecentItem.Room(talent.toItem(CatalogRoom("사생실", "01~22"))),
            ),
            resolved,
        )
        assertTrue(MapCatalogLogic.resolveRecents(stored, null).isEmpty())
    }

    @Test
    fun recentsSurviveEncoding() {
        val recents = listOf(MapRecent("305", "301-1"), MapRecent("303"), MapRecent("208", "402 ~ 449"), MapRecent("창의인재관", "01~22"))
        val text = MapCatalogLogic.encodeRecents(recents)
        assertEquals("305\t301-1\n303\n208\t402 ~ 449\n창의인재관\t01~22", text)
        assertEquals(recents, MapCatalogLogic.decodeRecents(text))
        assertTrue(MapCatalogLogic.decodeRecents("").isEmpty())
        assertEquals(listOf(MapRecent("305")), MapCatalogLogic.decodeRecents("\n305\n\t301\n305\n"))
        assertEquals("a b\tc d", MapCatalogLogic.encodeRecents(listOf(MapRecent("a\tb", "c\nd"))))
    }

    @Test
    fun aRoomListedTwiceIsShownOnce() {
        // 서버 목록에 같은 호수 · 이름이 두 번 오면 목록의 키가 겹쳐 화면이 죽는다: 하나만 둔다.
        val twice = building("999", "시험관", null, "101" to "강의실", "102" to "실험실", "101" to "강의실", "101" to "준비실")
        val rooms = MapCatalogLogic.floors(twice).single().rooms
        assertEquals(listOf("101" to "강의실", "101" to "준비실", "102" to "실험실"), rooms.map { it.number to it.name })
        assertEquals(rooms.size, rooms.map { "${it.number}-${it.name}" }.toSet().size)
    }
}
