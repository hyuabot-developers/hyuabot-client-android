package app.kobuggi.hyuabot.ui.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CalendarCacheVersionTest {
    @Test
    fun keyCombinesServerVersionLanguageAndSchema() {
        assertEquals("42:en-US:$CALENDAR_CACHE_SCHEMA", calendarCacheVersion("42", "en-US"))
    }

    @Test
    fun keyDiffersFromLegacyFormatSoOldCachesRefetch() {
        // Before category names were translated, the stored key was "<server>:<language>".
        assertNotEquals("42:en-US", calendarCacheVersion("42", "en-US"))
        assertNotEquals("42:ja", calendarCacheVersion("42", "ja"))
    }

    @Test
    fun keyStillDependsOnLanguage() {
        assertNotEquals(calendarCacheVersion("42", "ko-KR"), calendarCacheVersion("42", "en-US"))
    }

    @Test
    fun missingServerVersionIsEmpty() {
        assertEquals(":ko-KR:$CALENDAR_CACHE_SCHEMA", calendarCacheVersion(null, "ko-KR"))
    }
}
