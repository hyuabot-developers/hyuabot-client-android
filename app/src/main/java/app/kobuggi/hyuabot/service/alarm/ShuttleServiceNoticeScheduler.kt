package app.kobuggi.hyuabot.service.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ShuttleServiceNoticeQuery
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ShuttleServiceNoticeScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val apolloClient: ApolloClient,
) {
    private val syncMutex = Mutex()

    @Volatile
    private var lastSyncedAtMillis = 0L

    @Volatile
    private var lastSyncedDate: LocalDate? = null

    suspend fun sync() = syncMutex.withLock { syncLocked() }

    /** Skips the network round trip when notices were already synced for today within [SYNC_MIN_INTERVAL_MILLIS]. */
    suspend fun syncIfStale() = syncMutex.withLock {
        val elapsed = System.currentTimeMillis() - lastSyncedAtMillis
        if (lastSyncedDate == LocalDate.now(SERVICE_ZONE) && elapsed in 0 until SYNC_MIN_INTERVAL_MILLIS) return@withLock
        syncLocked()
    }

    private suspend fun syncLocked() = withContext(Dispatchers.IO) {
        val today = LocalDate.now(SERVICE_ZONE)
        val response =
            try {
                apolloClient.query(
                    ShuttleServiceNoticeQuery(
                        start = today,
                        end = today.plusDays(LOOKAHEAD_DAYS),
                    ),
                ).fetchPolicy(FetchPolicy.NetworkOnly).execute()
            } catch (_: Exception) {
                return@withContext
            }
        if (response.exception != null || response.hasErrors()) return@withContext
        val notices = response.data?.shuttle?.serviceNotices ?: return@withContext

        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.getStringSet(KEY_NOTICE_IDS, emptySet()).orEmpty().forEach(::cancel)
        val stored = notices.map { StoredNotice(it.id, it.date.toString(), it.bodyText()) }
        stored.forEach(::schedule)
        // Alarms do not survive a reboot, so keep what was scheduled for AlarmBootReceiver.
        prefs.edit {
            putStringSet(KEY_NOTICE_IDS, notices.map { it.id }.toSet())
            putString(KEY_NOTICES, encode(stored))
        }
        lastSyncedDate = today
        lastSyncedAtMillis = System.currentTimeMillis()
    }

    /**
     * Re-registers the alarms of the last successful sync, without the network. Alarms are cleared on reboot and,
     * on some devices, on app update; notices whose reminder time already passed are skipped.
     */
    suspend fun rescheduleStored() = syncMutex.withLock {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        decode(prefs.getString(KEY_NOTICES, null)).forEach(::schedule)
    }

    private fun schedule(notice: StoredNotice) {
        val date = runCatching { LocalDate.parse(notice.date) }.getOrNull() ?: return
        val triggerAt = triggerTime(date, ZonedDateTime.now(SERVICE_ZONE)) ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ShuttleServiceNoticeReceiver::class.java).apply {
            putExtra(ShuttleServiceNoticeReceiver.EXTRA_NOTICE_ID, notice.id)
            putExtra(ShuttleServiceNoticeReceiver.EXTRA_TITLE, context.getString(R.string.shuttle_service_notice_title))
            putExtra(ShuttleServiceNoticeReceiver.EXTRA_BODY, notice.body)
        }
        val pendingIntent = pendingIntent(notice.id, intent)
        val triggerAtMillis = triggerAt.toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }

    private fun cancel(noticeId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(noticeId, Intent(context, ShuttleServiceNoticeReceiver::class.java)))
    }

    private fun pendingIntent(
        noticeId: String,
        intent: Intent,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        noticeId.hashCode(),
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun ShuttleServiceNoticeQuery.ServiceNotice.bodyText(): String {
        val dateText = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(date)
        return when (kind) {
            "period" -> context.getString(
                R.string.shuttle_service_notice_period_body,
                dateText,
                period?.type?.let(::periodName) ?: context.getString(R.string.shuttle_service_notice_period_unknown),
            )
            "holiday" -> context.getString(
                if (holiday?.type == "halt") {
                    R.string.shuttle_service_notice_halt_body
                } else {
                    R.string.shuttle_service_notice_holiday_body
                },
                dateText,
            )
            else -> context.getString(R.string.shuttle_service_notice_generic_body, dateText)
        }
    }

    private fun periodName(type: String): String = when (type) {
        "semester" -> context.getString(R.string.shuttle_service_notice_period_semester)
        "vacation" -> context.getString(R.string.shuttle_service_notice_period_vacation)
        "vacation_session" -> context.getString(R.string.shuttle_service_notice_period_session)
        else -> type
    }

    /** What is needed to schedule one notice alarm again after a reboot. */
    @Serializable
    internal data class StoredNotice(val id: String, val date: String, val body: String)

    companion object {
        private val SERVICE_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        private const val KEY_NOTICES = "notices"

        /** 09:00 the day before the notice date, or 08:00 on the day when that already passed; null when both passed. */
        internal fun triggerTime(date: LocalDate, now: ZonedDateTime): ZonedDateTime? {
            val preferred = date.minusDays(1).atTime(LocalTime.of(9, 0)).atZone(SERVICE_ZONE)
            val fallback = date.atTime(LocalTime.of(8, 0)).atZone(SERVICE_ZONE)
            return when {
                preferred.isAfter(now) -> preferred
                fallback.isAfter(now) -> fallback
                else -> null
            }
        }

        internal fun encode(notices: List<StoredNotice>): String = Json.encodeToString(notices)

        internal fun decode(json: String?): List<StoredNotice> =
            json?.let { runCatching { Json.decodeFromString<List<StoredNotice>>(it) }.getOrNull() }.orEmpty()
        private const val LOOKAHEAD_DAYS = 30L
        private const val SYNC_MIN_INTERVAL_MILLIS = 30 * 60 * 1000L
        private const val PREF_NAME = "shuttle_service_notice"
        private const val KEY_NOTICE_IDS = "notice_ids"
    }
}
