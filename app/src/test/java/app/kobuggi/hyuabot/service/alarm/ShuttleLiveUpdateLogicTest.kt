package app.kobuggi.hyuabot.service.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuttleLiveUpdateLogicTest {
    private val min = 60_000L
    private val names = listOf("기숙사", "셔틀콕", "한대앞")
    private val times = longArrayOf(0L, 5 * min, 15 * min)

    @Test
    fun minutesRoundUpAndNeverNegative() {
        assertEquals(6, shuttleLiveMinutes(5 * min + 1, 0))
        assertEquals(5, shuttleLiveMinutes(5 * min, 0))
        assertEquals(0, shuttleLiveMinutes(0, 10))
    }

    @Test
    fun boardingIsAlwaysWaitWithZeroProgress() {
        val model = buildShuttleLiveModel(ShuttleLiveKind.BOARDING, 10 * min, emptyList(), LongArray(0), 2 * min, 100)
        assertEquals(ShuttleLivePhase.WAIT, model.phase)
        assertEquals(0, model.progress)
        assertEquals(8, model.minutes)
        assertEquals(listOf(100), model.segments)
        assertTrue(model.points.isEmpty())
    }

    @Test
    fun alightingSwitchesToAlightWithinTwoMinutes() {
        assertEquals(ShuttleLivePhase.RIDE, shuttleLivePhase(ShuttleLiveKind.ALIGHTING, 15 * min, 12 * min))
        assertEquals(ShuttleLivePhase.ALIGHT, shuttleLivePhase(ShuttleLiveKind.ALIGHTING, 15 * min, 13 * min))
        assertEquals(ShuttleLivePhase.ALIGHT, shuttleLivePhase(ShuttleLiveKind.ALIGHTING, 15 * min, 16 * min))
    }

    @Test
    fun rideReportsPassedStopAndProgress() {
        val model = buildShuttleLiveModel(ShuttleLiveKind.ALIGHTING, 15 * min, names, times, 6 * min)
        assertEquals(ShuttleLivePhase.RIDE, model.phase)
        assertEquals("셔틀콕", model.passedStopName)
        assertEquals("한대앞", model.nextStopName)
        assertEquals(40, model.progress)
        assertEquals(listOf(33, 67), model.segments)
        assertEquals(listOf(33), model.points)
        assertEquals(9, model.minutes)
    }

    @Test
    fun beforeFirstCheckpointHasNoPassedStop() {
        val t = longArrayOf(10 * min, 15 * min, 25 * min)
        val model = buildShuttleLiveModel(ShuttleLiveKind.ALIGHTING, 25 * min, names, t, 0)
        assertNull(model.passedStopName)
        assertEquals("기숙사", model.nextStopName)
        assertEquals(0, model.progress)
    }

    @Test
    fun alightNamesNextStop() {
        val model = buildShuttleLiveModel(ShuttleLiveKind.ALIGHTING, 15 * min, names, times, 14 * min)
        assertEquals(ShuttleLivePhase.ALIGHT, model.phase)
        assertEquals("한대앞", model.nextStopName)
        assertEquals(93, model.progress)
        assertEquals(1, model.minutes)
    }

    @Test
    fun withoutScheduleFallsBackToDistance() {
        val model = buildShuttleLiveModel(ShuttleLiveKind.ALIGHTING, 15 * min, emptyList(), LongArray(0), 0, 1_000)
        assertEquals(50, model.progress)
        assertEquals(listOf(100), model.segments)
    }

    @Test
    fun segmentsAlwaysSumToHundred() {
        val t = longArrayOf(0, 1, 2, 1_000_000, 1_000_001)
        val segments = shuttleLiveSegments(t)
        assertEquals(100, segments.sum())
        assertTrue(segments.all { it >= 1 })
        assertEquals(listOf(100), shuttleLiveSegments(LongArray(1)))
    }

    @Test
    fun expiryUsesGracePerKind() {
        assertFalse(shuttleLiveExpired(ShuttleLiveKind.BOARDING, 10 * min, 14 * min))
        assertTrue(shuttleLiveExpired(ShuttleLiveKind.BOARDING, 10 * min, 15 * min))
        assertFalse(shuttleLiveExpired(ShuttleLiveKind.ALIGHTING, 10 * min, 10 * min + 59_000))
        assertTrue(shuttleLiveExpired(ShuttleLiveKind.ALIGHTING, 10 * min, 11 * min))
    }
}
