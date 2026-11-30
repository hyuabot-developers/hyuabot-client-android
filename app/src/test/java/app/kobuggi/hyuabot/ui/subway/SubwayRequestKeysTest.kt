package app.kobuggi.hyuabot.ui.subway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubwayRequestKeysTest {
    @Test
    fun `request includes the stations every tab needs`() {
        val keys = subwayRequestKeys("weekends")
        assertEquals(listOf("K449", "K251", "K258", "K456"), keys.map { it.stationID })
        assertEquals(
            listOf(listOf("up", "down"), listOf("up", "down"), listOf("up", "down"), listOf("up")),
            keys.map { it.direction },
        )
        keys.forEach { assertEquals(listOf("weekends"), it.weekdays) }
        assertEquals(4, keys[0].limit.getOrNull())
        assertEquals(4, keys[1].limit.getOrNull())
        assertNull(keys[2].limit.getOrNull())
        assertNull(keys[3].limit.getOrNull())
    }
}
