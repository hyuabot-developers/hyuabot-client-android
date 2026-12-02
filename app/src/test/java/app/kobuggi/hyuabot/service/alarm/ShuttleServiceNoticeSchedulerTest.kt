package app.kobuggi.hyuabot.service.alarm

import app.kobuggi.hyuabot.service.alarm.ShuttleServiceNoticeScheduler.StoredNotice
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShuttleServiceNoticeSchedulerTest {
    private val seoul = ZoneId.of("Asia/Seoul")
    private val noticeDate = LocalDate.of(2026, 3, 10)

    @Test
    fun triggerTimeIsNineTheDayBefore() {
        val now = ZonedDateTime.of(2026, 3, 8, 12, 0, 0, 0, seoul)
        assertEquals(
            ZonedDateTime.of(2026, 3, 9, 9, 0, 0, 0, seoul),
            ShuttleServiceNoticeScheduler.triggerTime(noticeDate, now),
        )
    }

    @Test
    fun triggerTimeFallsBackToEightOnTheDayAfterNineTheDayBeforePassed() {
        // A reboot at 10:00 the day before still gets the reminder on the day.
        val now = ZonedDateTime.of(2026, 3, 9, 10, 0, 0, 0, seoul)
        assertEquals(
            ZonedDateTime.of(2026, 3, 10, 8, 0, 0, 0, seoul),
            ShuttleServiceNoticeScheduler.triggerTime(noticeDate, now),
        )
    }

    @Test
    fun triggerTimeIsNullOnceBothRemindersPassed() {
        val now = ZonedDateTime.of(2026, 3, 10, 8, 0, 0, 0, seoul)
        assertNull(ShuttleServiceNoticeScheduler.triggerTime(noticeDate, now))
    }

    @Test
    fun storedNoticesRoundTrip() {
        val notices = listOf(
            StoredNotice("1", "2026-03-10", "Shuttle runs on the holiday timetable"),
            StoredNotice("2", "2026-03-11", "셔틀 운행 중단"),
        )
        assertEquals(notices, ShuttleServiceNoticeScheduler.decode(ShuttleServiceNoticeScheduler.encode(notices)))
    }

    @Test
    fun decodeToleratesMissingOrBrokenData() {
        assertTrue(ShuttleServiceNoticeScheduler.decode(null).isEmpty())
        assertTrue(ShuttleServiceNoticeScheduler.decode("not json").isEmpty())
    }
}
