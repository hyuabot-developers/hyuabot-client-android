package app.kobuggi.hyuabot.ui.map

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapBuildingCatalogTest {
    private val first = listOf(CatalogBuilding("305", "제5공학관", 37.29, 126.83, null, listOf(CatalogRoom("강의실", "301"))))
    private val second = first + CatalogBuilding("303", "제3공학관", 37.29, 126.83, null, emptyList())

    @Test
    fun loadsOnceAndRefreshesAfterADay() = runTest {
        var now = 1_000L
        var calls = 0
        val catalog = MapBuildingCatalog({ if (++calls == 1) first else second }, { now })
        assertNull(catalog.buildings.value)

        catalog.refreshIfNeeded()
        catalog.refreshIfNeeded()
        assertEquals(1, calls)
        assertEquals(first, catalog.buildings.value)

        now += MapCatalogLogic.CATALOG_TTL_MS - 1
        catalog.refreshIfNeeded()
        assertEquals(1, calls)

        now += 1
        catalog.refreshIfNeeded()
        assertEquals(2, calls)
        assertEquals(second, catalog.buildings.value)
    }

    @Test
    fun failedLoadIsRetriedAndKeepsTheOldCopy() = runTest {
        var now = 0L
        var calls = 0
        var fail = true
        val catalog = MapBuildingCatalog({ calls += 1; if (fail) error("offline") else first }, { now })

        catalog.refreshIfNeeded()
        assertNull(catalog.buildings.value)
        fail = false
        catalog.refreshIfNeeded()
        assertEquals(2, calls)
        assertEquals(first, catalog.buildings.value)

        now += MapCatalogLogic.CATALOG_TTL_MS
        fail = true
        catalog.refreshIfNeeded()
        assertEquals(3, calls)
        assertEquals("다시 받다가 실패하면 가지고 있던 목록을 쓴다", first, catalog.buildings.value)
        catalog.refreshIfNeeded()
        assertEquals("실패한 뒤에는 다음 기회에 다시 받는다", 4, calls)
    }
}
