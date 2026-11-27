package app.kobuggi.hyuabot.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapLogicTest {
    private val a = MapBuilding("제1공학관", 37.1, 126.1, "hanyang.ac.kr/a")
    private val b = MapBuilding("제3공학관", 37.2, 126.2, null)
    private val c = MapBuilding("학술정보관", 37.3, 126.3, "https://x.kr")
    private val number = { n: String -> "${n}호" }

    @Test
    fun regionIsUsableOnlyWhenValidAndSmall() {
        assertTrue(MapLogic.isRegionUsable(37.30, 37.29, 126.83, 126.84))
        assertFalse("뒤집힌 위도", MapLogic.isRegionUsable(37.29, 37.30, 126.83, 126.84))
        assertFalse("뒤집힌 경도", MapLogic.isRegionUsable(37.30, 37.29, 126.84, 126.83))
        assertFalse("같은 위도", MapLogic.isRegionUsable(37.3, 37.3, 126.83, 126.84))
        assertFalse("1도 이상 위도", MapLogic.isRegionUsable(38.5, 37.3, 126.83, 126.84))
        assertFalse("1도 이상 경도", MapLogic.isRegionUsable(37.30, 37.29, 125.0, 126.84))
        assertFalse("범위 밖 위도", MapLogic.isRegionUsable(91.0, 90.5, 126.83, 126.84))
        assertFalse("범위 밖 경도", MapLogic.isRegionUsable(37.30, 37.29, 126.83, 181.0))
    }

    @Test
    fun searchVisibleIgnoresBlank() {
        assertFalse(MapLogic.isSearchVisible(""))
        assertFalse(MapLogic.isSearchVisible("   "))
        assertTrue(MapLogic.isSearchVisible(" 304 "))
    }

    @Test
    fun guideUrlNormalizes() {
        assertNull(MapLogic.guideUrl(null))
        assertNull(MapLogic.guideUrl("  "))
        assertEquals("https://hanyang.ac.kr/a", MapLogic.guideUrl("hanyang.ac.kr/a"))
        assertEquals("http://x.kr", MapLogic.guideUrl(" http://x.kr "))
        assertEquals("https://x.kr", MapLogic.guideUrl("https://x.kr"))
    }

    @Test
    fun roomTitleKeepsNumberOnceAndHandlesBlankNames() {
        assertEquals("304호 컴퓨터실습실", MapLogic.roomTitle("304호", "304", "컴퓨터실습실"))
        assertEquals("304호", MapLogic.roomTitle("304호", "304", "  "))
        assertEquals("304호", MapLogic.roomTitle("304호", "304", "304호 실습실"))
        assertEquals("304호", MapLogic.roomTitle("304호", "304", "실습실 304"))
        assertEquals("제3공학관 304호", MapLogic.resultLabel(" 제3공학관 ", "304호"))
    }

    @Test
    fun matchBuildingsByNameIgnoringCaseAndSpaces() {
        val all = listOf(a, b, c, MapBuilding("ABC Hall", 0.0, 0.0))
        assertEquals(listOf(a, b), MapLogic.matchBuildings(" 공학관 ", all))
        assertEquals(listOf("ABC Hall"), MapLogic.matchBuildings("abc", all).map { it.name })
        assertTrue(MapLogic.matchBuildings("  ", all).isEmpty())
        assertTrue(MapLogic.matchBuildings("대강당", all).isEmpty())
    }

    @Test
    fun searchResultsDedupBuildingsAndReportEmpty() {
        val room = RoomItem("컴퓨터실습실", "304", "제3공학관", 37.2, 126.2, null)
        val results = MapLogic.searchResults("공학관", listOf(a, a, b, c), listOf(room))
        assertEquals(listOf(a, b), results.buildings)
        assertEquals(listOf(room), results.rooms)
        assertFalse(results.isEmpty)
        assertTrue(MapLogic.searchResults("대강당", listOf(a), emptyList()).isEmpty)
        assertFalse(MapLogic.searchResults("대강당", listOf(a), listOf(room)).isEmpty)
    }

    @Test
    fun selectedBuildingLeavesTheClusterAndStaysVisible() {
        val plan = MapLogic.markerPlan(listOf(a, b, c), selected = b, result = null, numberText = number)
        assertEquals(listOf("제1공학관", "학술정보관"), plan.clustered.map { it.key })
        assertTrue(plan.clustered.none { it.selected })
        assertEquals("제3공학관", plan.selected?.key)
        assertTrue(plan.selected?.selected == true)
    }

    @Test
    fun selectedBuildingOutsideTheVisibleRegionStillGetsAPin() {
        val plan = MapLogic.markerPlan(listOf(a), selected = c, result = null, numberText = number)
        assertEquals(listOf("제1공학관"), plan.clustered.map { it.key })
        assertEquals("학술정보관", plan.selected?.label)
    }

    @Test
    fun noSelectionClustersEverything() {
        val plan = MapLogic.markerPlan(listOf(a, b), selected = null, result = null, numberText = number)
        assertEquals(2, plan.clustered.size)
        assertNull(plan.selected)
    }

    @Test
    fun resultModeShowsOnePinWithRoomLabel() {
        val room = RoomItem("컴퓨터실습실", "304", "제3공학관", 37.2, 126.2, null)
        val plan = MapLogic.markerPlan(listOf(a, b, c), selected = b, result = room, numberText = number)
        assertTrue(plan.clustered.isEmpty())
        assertEquals("제3공학관 304호", plan.selected?.label)
        assertEquals(37.2, plan.selected?.latitude ?: 0.0, 0.0)
        assertEquals(126.2, plan.selected?.longitude ?: 0.0, 0.0)
    }

    @Test
    fun clusterLabelCapsAt99() {
        assertEquals("2", MapLogic.clusterLabel(2))
        assertEquals("99", MapLogic.clusterLabel(99))
        assertEquals("99+", MapLogic.clusterLabel(100))
    }

    @Test
    fun clusterZoomStepsAndCaps() {
        assertEquals(17.5, MapLogic.nextClusterZoom(16.0), 0.0)
        assertEquals(18.0, MapLogic.nextClusterZoom(17.0), 0.0)
        assertEquals(18.0, MapLogic.nextClusterZoom(18.0), 0.0)
    }

    @Test
    fun recenterGoesToResultOrCampus() {
        val room = RoomItem("컴퓨터실습실", "304", "제3공학관", 37.2, 126.2, null)
        val result = MapLogic.recenterTarget(room)
        assertEquals(37.2, result.latitude, 0.0)
        assertEquals(MapLogic.RESULT_ZOOM, result.zoom, 0.0)
        val campus = MapLogic.recenterTarget(null)
        assertEquals(MapLogic.CAMPUS_LATITUDE, campus.latitude, 0.0)
        assertEquals(MapLogic.CAMPUS_LONGITUDE, campus.longitude, 0.0)
        assertEquals(MapLogic.CAMPUS_ZOOM, campus.zoom, 0.0)
    }

    @Test
    fun expandedSheetNeverShrinksBelowCollapsed() {
        assertEquals(844f - 118f - 8f, MapLogic.expandedSheetHeight(844f, 118f), 0f)
        assertEquals(261f, MapLogic.expandedSheetHeight(300f, 118f), 0f)
    }

    @Test
    fun requestGateKeepsOnlyTheLatestRequest() {
        val gate = RequestGate()
        val first = gate.begin()
        assertTrue(gate.isCurrent(first))
        val second = gate.begin()
        assertFalse(gate.isCurrent(first))
        assertTrue(gate.isCurrent(second))
        gate.invalidate()
        assertFalse(gate.isCurrent(second))
    }
}
