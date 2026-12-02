package app.kobuggi.hyuabot.service.alarm

import android.content.Context
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.service.preferences.UserPreferencesRepository
import app.kobuggi.hyuabot.ui.readingRoom.ReadingRoomLogic
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first

/**
 * Reading room extension reminder. The trigger time and hours are persisted in [UserPreferencesRepository]
 * when scheduled and cleared when cancelled or fired, so the alarm can be re-registered after a reboot.
 */
object ReadingRoomExtendAlarm {
    /** Every request code an extension alarm may use, for cancelling. */
    val requestCodes: List<Int> = listOf(R.string.reading_room_alarm_3_hour, R.string.reading_room_alarm_4_hour)

    fun requestCode(hours: Int): Int =
        if (hours == 3) R.string.reading_room_alarm_3_hour else R.string.reading_room_alarm_4_hour

    /** What to do with a stored extension alarm on boot. */
    sealed interface Restore {
        /** Nothing stored. */
        data object None : Restore

        /** Stored but already passed or unreadable: drop it. */
        data object Clear : Restore

        data class Schedule(val at: LocalDateTime, val requestCode: Int) : Restore
    }

    fun restoreDecision(
        storedTime: String?,
        hours: Int,
        now: LocalDateTime,
    ): Restore {
        if (storedTime.isNullOrBlank()) return Restore.None
        val at = ReadingRoomLogic.restoreAlarm(storedTime, now) ?: return Restore.Clear
        return Restore.Schedule(at, requestCode(hours))
    }

    fun schedule(
        context: Context,
        at: LocalDateTime,
        requestCode: Int,
    ) {
        AlarmFunction(context).callAlarm(
            at.format(ReadingRoomLogic.STORED_TIME),
            requestCode,
            context.getString(R.string.reading_room_alarm_extend),
        )
    }

    /** Re-registers the stored extension alarm if it is still in the future; a past one is cleared. */
    suspend fun rescheduleStored(
        context: Context,
        preferences: UserPreferencesRepository,
    ) = rescheduleStored(preferences, LocalDateTime.now(ReadingRoomLogic.ZONE)) { at, requestCode ->
        schedule(context, at, requestCode)
    }

    internal suspend fun rescheduleStored(
        preferences: UserPreferencesRepository,
        now: LocalDateTime,
        schedule: (LocalDateTime, Int) -> Unit,
    ) {
        val stored = preferences.readingRoomExtendNotification.first()
        val hours = preferences.readingRoomExtendHours.first()
        when (val decision = restoreDecision(stored, hours, now)) {
            Restore.None -> Unit
            Restore.Clear -> preferences.setReadingRoomExtend(null, null)
            is Restore.Schedule -> schedule(decision.at, decision.requestCode)
        }
    }
}
