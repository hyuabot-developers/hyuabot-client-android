package app.kobuggi.hyuabot.ui.bus

import app.kobuggi.hyuabot.ui.bus.realtime.BusSeoulTargetStop
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusLayoutTest {
    private val gangnamTarget = BusSeoulTargetStop.GANGNAM

    @Test
    fun `default layout matches the spec cards`() {
        val layout = BusRealtimeLayout.forGroup(null, BusSeoulTargetStop.SEOCHO)
        assertEquals(BusTab.City, layout.defaultTab)
        assertEquals(listOf(216000379 to "10-1", 216000138 to "10-1"), layout.city.map { it.stopId to it.routeNames.single() })
        assertEquals(listOf(216000379, 216000719), layout.seoul.map { it.stopId })
        assertEquals(listOf("3100", "3101", "3100N"), layout.seoul[1].routeNames)
        assertEquals(121000060, layout.seoul[0].destinationStopId)
        assertEquals(listOf("7070", "9090"), layout.suwon.single().routeNames)
        assertEquals(5, layout.allSections.size)
    }

    @Test
    fun `route ids follow ios`() {
        val family = BusRealtimeLayout.forGroup(null, gangnamTarget).seoul[1]
        assertEquals(listOf(216000026, 216000043, 216000096), family.routeIds)
    }

    @Test
    fun `gangnam group opens the seoul tab with remote destinations`() {
        val layout = BusRealtimeLayout.forGroup(BusLocationGroup.Gangnam, BusSeoulTargetStop.SEOCHO)
        assertEquals(BusTab.Seoul, layout.defaultTab)
        assertEquals(listOf(121000974, 121000974), layout.seoul.map { it.stopId })
        assertEquals(listOf(216000378, 216000048), layout.seoul.map { it.destinationStopId })
    }

    @Test
    fun `campus group replaces only the city cards`() {
        val base = BusRealtimeLayout.forGroup(null, gangnamTarget)
        val layout = BusRealtimeLayout.forGroup(BusLocationGroup.Campus, gangnamTarget)
        assertEquals(BusTab.City, layout.defaultTab)
        assertEquals(listOf("10-1", "62"), layout.city.map { it.routeNames.single() })
        assertEquals(base.seoul, layout.seoul)
        assertEquals(base.suwon, layout.suwon)
    }

    @Test
    fun `other groups produce the expected tabs`() {
        assertEquals(BusTab.Suwon, BusRealtimeLayout.forGroup(BusLocationGroup.SuwonStation, gangnamTarget).defaultTab)
        assertEquals(202000106, BusRealtimeLayout.forGroup(BusLocationGroup.SuwonStation, gangnamTarget).suwon.single().stopId)
        val uiwang = BusRealtimeLayout.forGroup(BusLocationGroup.UiwangTollgate, gangnamTarget)
        assertEquals(BusTab.Seoul, uiwang.defaultTab)
        assertEquals(listOf("3100", "3100N"), uiwang.seoul[1].routeNames)
        assertEquals(listOf("50", "62", "80B"), BusRealtimeLayout.forGroup(BusLocationGroup.Artist, gangnamTarget).city.map { it.routeNames.single() })
        assertEquals(2, BusRealtimeLayout.forGroup(BusLocationGroup.Jungang, gangnamTarget).city.size)
        assertEquals(listOf("10-1", "4-1"), BusRealtimeLayout.forGroup(BusLocationGroup.SangnoksuHandae, gangnamTarget).city.map { it.routeNames.single() })
        val kitech = BusRealtimeLayout.forGroup(BusLocationGroup.Kitech, BusSeoulTargetStop.GYODAE)
        assertEquals(216000381, kitech.seoul[0].stopId)
        assertEquals(121000929, kitech.seoul[0].destinationStopId)
        assertEquals(listOf("10-1", "80A"), BusRealtimeLayout.forGroup(BusLocationGroup.Dormitory, gangnamTarget).city.map { it.routeNames.single() })
        assertEquals(213000487, BusRealtimeLayout.forGroup(BusLocationGroup.Gwangmyeong, gangnamTarget).city.single().stopId)
        for (group in listOf(BusLocationGroup.Seocho, BusLocationGroup.Yangjae, BusLocationGroup.Gyodae, BusLocationGroup.YangjaeForest)) {
            assertEquals(BusTab.Seoul, BusRealtimeLayout.forGroup(group, gangnamTarget).defaultTab)
        }
        assertEquals(BusLocationGroup.entries.size, 14)
    }

    @Test
    fun `sections returns each tab`() {
        val layout = BusRealtimeLayout.forGroup(null, gangnamTarget)
        assertEquals(layout.city, layout.sections(BusTab.City))
        assertEquals(layout.seoul, layout.sections(BusTab.Seoul))
        assertEquals(layout.suwon, layout.sections(BusTab.Suwon))
    }

    @Test
    fun `location resolves the nearest group within 2_5km`() {
        assertEquals(BusLocationGroup.Gangnam, BusLocationGroup.resolve(37.4960, 127.0285))
        assertEquals(BusLocationGroup.Campus, BusLocationGroup.resolve(37.3000, 126.8375))
        assertEquals(BusLocationGroup.Dormitory, BusLocationGroup.resolve(37.2940, 126.8354))
        assertNull(BusLocationGroup.resolve(35.1796, 129.0756))
        // 기준점에서 약 2.2km → 일치, 약 3.3km → 없음.
        assertEquals(BusLocationGroup.Gwangmyeong, BusLocationGroup.resolve(37.41755 + 0.02, 126.8843167))
        assertNull(BusLocationGroup.resolve(37.41755 + 0.03, 126.8843167))
    }

    @Test
    fun `location events pick the next group`() {
        val current = BusLocationGroup.Campus
        assertEquals(BusLocationGroup.Gangnam, BusLocationEvent.Located(BusLocationGroup.Gangnam).nextGroup(current))
        assertNull(BusLocationEvent.Located(null).nextGroup(current))
        assertNull(BusLocationEvent.AuthorizationUnavailable.nextGroup(current))
        assertEquals(current, BusLocationEvent.Failed(isTransient = true).nextGroup(current))
        assertNull(BusLocationEvent.Failed(isTransient = false).nextGroup(current))
    }

    @Test
    fun `stop names resolve for known stops only`() {
        assertTrue(BusStopNames.stopNameRes(216000379) != null)
        assertNull(BusStopNames.stopNameRes(1))
        assertTrue(BusStopNames.destinationNameRes(216000378) != null)
        assertTrue(BusStopNames.destinationNameRes(216000117) != null)
        assertTrue(BusStopNames.destinationNameRes(216000048) != null)
        assertNull(BusStopNames.destinationNameRes(2))
    }

    // region 공휴일

    private val noon = LocalDateTime.of(2026, 11, 30, 12, 0)

    @Test
    fun `holiday calendar loads once per day and reports change`() = runBlocking {
        var calls = 0
        var range: Pair<LocalDate, LocalDate>? = null
        val calendar = BusHolidayCalendar { start, end ->
            calls++
            range = start to end
            listOf(LocalDate.of(2026, 10, 9))
        }
        assertTrue(calendar.holidays.value.isEmpty())
        assertTrue(calendar.refreshIfNeeded(noon))
        assertEquals(setOf(LocalDate.of(2026, 10, 9)), calendar.holidays.value)
        assertEquals(LocalDate.of(2026, 10, 25) to LocalDate.of(2026, 12, 1), range)
        assertFalse(calendar.refreshIfNeeded(noon.plusHours(3)))
        assertEquals(1, calls)
        assertFalse(calendar.refreshIfNeeded(noon.plusDays(1)))
        assertEquals(2, calls)
    }

    @Test
    fun `holiday calendar retries failures only after five minutes`() = runBlocking {
        var calls = 0
        var fail = true
        val calendar = BusHolidayCalendar { _, _ ->
            calls++
            if (fail) error("down") else listOf(LocalDate.of(2026, 12, 25))
        }
        assertFalse(calendar.refreshIfNeeded(noon))
        assertFalse(calendar.refreshIfNeeded(noon.plusMinutes(4)))
        assertEquals(1, calls)
        fail = false
        assertTrue(calendar.refreshIfNeeded(noon.plusMinutes(5)))
        assertEquals(2, calls)
        assertEquals(setOf(LocalDate.of(2026, 12, 25)), calendar.holidays.value)
    }

    // endregion
}
