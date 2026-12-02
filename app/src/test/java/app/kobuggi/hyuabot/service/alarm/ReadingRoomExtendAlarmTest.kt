package app.kobuggi.hyuabot.service.alarm

import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.alarm.ReadingRoomExtendAlarm.Restore
import app.kobuggi.hyuabot.test.UserPreferencesRepositoryTestFactory
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingRoomExtendAlarmTest {
    private val now = LocalDateTime.of(2026, 5, 4, 13, 0, 0)

    @Test
    fun storedFutureAlarmIsReRegisteredAndKept() = runTest {
        val factory = UserPreferencesRepositoryTestFactory(this)
        try {
            val preferences = factory.create()
            preferences.setReadingRoomExtend("2026-05-04 15:50:00", 3)
            val scheduled = mutableListOf<Pair<LocalDateTime, Int>>()

            ReadingRoomExtendAlarm.rescheduleStored(preferences, now) { at, code -> scheduled += at to code }

            assertEquals(listOf(LocalDateTime.of(2026, 5, 4, 15, 50, 0) to R.string.reading_room_alarm_3_hour), scheduled)
            assertEquals("2026-05-04 15:50:00", preferences.readingRoomExtendNotification.first())
            assertEquals(3, preferences.readingRoomExtendHours.first())
        } finally {
            factory.cleanUp()
        }
    }

    @Test
    fun storedPastAlarmIsDroppedAndCleared() = runTest {
        val factory = UserPreferencesRepositoryTestFactory(this)
        try {
            val preferences = factory.create()
            preferences.setReadingRoomExtend("2026-05-04 12:00:00", 4)
            val scheduled = mutableListOf<Pair<LocalDateTime, Int>>()

            ReadingRoomExtendAlarm.rescheduleStored(preferences, now) { at, code -> scheduled += at to code }

            assertTrue(scheduled.isEmpty())
            assertEquals("", preferences.readingRoomExtendNotification.first())
            assertEquals(0, preferences.readingRoomExtendHours.first())
        } finally {
            factory.cleanUp()
        }
    }

    @Test
    fun futureAlarmIsRescheduledWithItsRequestCode() {
        assertEquals(
            Restore.Schedule(LocalDateTime.of(2026, 5, 4, 15, 50, 0), R.string.reading_room_alarm_3_hour),
            ReadingRoomExtendAlarm.restoreDecision("2026-05-04 15:50:00", 3, now),
        )
        assertEquals(
            Restore.Schedule(LocalDateTime.of(2026, 5, 4, 16, 50, 0), R.string.reading_room_alarm_4_hour),
            ReadingRoomExtendAlarm.restoreDecision("2026-05-04 16:50:00", 4, now),
        )
    }

    @Test
    fun pastOrDueAlarmIsCleared() {
        assertEquals(Restore.Clear, ReadingRoomExtendAlarm.restoreDecision("2026-05-04 12:59:59", 3, now))
        assertEquals(Restore.Clear, ReadingRoomExtendAlarm.restoreDecision("2026-05-04 13:00:00", 3, now))
    }

    @Test
    fun unreadableAlarmIsCleared() {
        assertEquals(Restore.Clear, ReadingRoomExtendAlarm.restoreDecision("not a time", 3, now))
    }

    @Test
    fun nothingStoredDoesNothing() {
        assertEquals(Restore.None, ReadingRoomExtendAlarm.restoreDecision("", 0, now))
        assertEquals(Restore.None, ReadingRoomExtendAlarm.restoreDecision(null, 0, now))
    }

    @Test
    fun unknownHoursUseFourHourCode() {
        assertEquals(R.string.reading_room_alarm_4_hour, ReadingRoomExtendAlarm.requestCode(0))
        assertEquals(R.string.reading_room_alarm_3_hour, ReadingRoomExtendAlarm.requestCode(3))
        assertNotEquals(ReadingRoomExtendAlarm.requestCode(3), ReadingRoomExtendAlarm.requestCode(4))
        assertEquals(
            listOf(R.string.reading_room_alarm_3_hour, R.string.reading_room_alarm_4_hour),
            ReadingRoomExtendAlarm.requestCodes,
        )
    }
}
