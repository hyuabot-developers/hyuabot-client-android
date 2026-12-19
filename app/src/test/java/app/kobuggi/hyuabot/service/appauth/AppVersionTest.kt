package app.kobuggi.hyuabot.service.appauth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun comparesComponentsAsNumbers() {
        assertTrue(AppVersion.isBelow("26.12.01", "26.12.17"))
        assertTrue(AppVersion.isBelow("26.9.30", "26.10.1"))
        assertTrue(AppVersion.isBelow("25.12.31", "26.01.01"))
        assertFalse(AppVersion.isBelow("26.12.17", "26.12.17"))
        assertFalse(AppVersion.isBelow("26.12.18", "26.12.17"))
        assertFalse(AppVersion.isBelow("26.10.1", "26.9.30"))
    }

    @Test
    fun theDefaultMinimumNeverForcesAnUpdate() {
        assertFalse(AppVersion.isBelow("26.12.01", "00.00.00"))
    }

    @Test
    fun malformedVersionsNeverForceAnUpdate() {
        assertFalse(AppVersion.isBelow("26.12.01-debug", "27.01.01"))
        assertFalse(AppVersion.isBelow("26.12.01", ""))
        assertFalse(AppVersion.isBelow("26.12.01", "latest"))
    }

    @Test
    fun missingComponentsCountAsZero() {
        assertTrue(AppVersion.isBelow("26.12", "26.12.1"))
        assertFalse(AppVersion.isBelow("26.12.0", "26.12"))
    }
}
