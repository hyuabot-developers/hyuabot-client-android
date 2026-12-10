package app.kobuggi.hyuabot.ui.shuttle

import app.kobuggi.hyuabot.service.time.CampusTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class ShuttleWeatherLogicTest {
    // 서울 2026-12-10 10:00
    private val now = ZonedDateTime.of(2026, 12, 10, 10, 0, 0, 0, CampusTime.ZONE)

    private fun make(
        expiresAt: ZonedDateTime = now.plusHours(1),
        temperature: Double? = 3.6,
        current: String? = null,
        primary: String = "CLEAR",
        startAt: ZonedDateTime? = null,
        type: String = "NONE",
        at: ZonedDateTime = now,
    ) = ShuttleWeatherLogic.make(expiresAt, temperature, current, primary, startAt, type, at)

    @Test
    fun clearDayRoundsTemperatureAndIsQuiet() {
        val weather = make()!!
        assertEquals(ShuttleWeather.Condition.Clear, weather.condition)
        assertEquals(ShuttleWeather.Precipitation.None, weather.precipitation)
        assertEquals(4, weather.temperature)
        assertFalse(weather.isNight)
        assertFalse(weather.isEmphasized)
    }

    @Test
    fun expiredWeatherIsDropped() {
        assertNull(make(expiresAt = now))
        assertNull(make(expiresAt = now.minusMinutes(1)))
    }

    @Test
    fun currentPrecipitationWins() {
        val weather = make(current = "SNOW", primary = "RAIN", startAt = now.plusHours(2), type = "RAIN")!!
        assertEquals(ShuttleWeather.Condition.Snow, weather.condition)
        assertEquals(ShuttleWeather.Precipitation.Now, weather.precipitation)
        assertTrue(weather.isEmphasized)
    }

    @Test
    fun futureStartReadsSeoulHour() {
        val start = ZonedDateTime.parse("2026-12-10T06:00:00Z")
        val weather = make(primary = "RAIN", startAt = start, type = "RAIN")!!
        assertEquals(ShuttleWeather.Precipitation.StartsAt(15), weather.precipitation)
    }

    @Test
    fun pastStartFallsBackToExpected() {
        val weather = make(primary = "RAIN", startAt = now.minusHours(1), type = "RAIN")!!
        assertEquals(ShuttleWeather.Precipitation.Expected, weather.precipitation)
    }

    @Test
    fun mostlyCloudyIsKnownAndQuietEvenWithoutTemperature() {
        val weather = make(temperature = null, primary = "MOSTLY_CLOUDY")!!
        assertEquals(ShuttleWeather.Condition.MostlyCloudy, weather.condition)
        assertEquals(ShuttleWeather.Precipitation.None, weather.precipitation)
        assertFalse(weather.isEmphasized)
    }

    @Test
    fun unknownConditionKeepsTemperatureOrHides() {
        assertEquals(ShuttleWeather.Condition.Cloudy, make(primary = "FOG")!!.condition)
        assertNull(make(temperature = null, primary = "FOG"))
    }

    @Test
    fun eveningIsNight() {
        assertTrue(make(at = now.withHour(19), expiresAt = now.plusHours(12))!!.isNight)
    }
}
