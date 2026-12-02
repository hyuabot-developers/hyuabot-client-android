package app.kobuggi.hyuabot.widget

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.kobuggi.hyuabot.R
import app.kobuggi.hyuabot.ShuttleWidgetQuery
import app.kobuggi.hyuabot.ui.shuttle.ShuttleDisplayLogic
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume

internal enum class ShuttleError { NONE, NO_PERMISSION, NO_LOCATION, NO_DATA }

/** One destination row of a shuttle widget: upcoming departures in service-day order. */
internal data class ShuttleGroup(val destination: String, val departures: List<LocalTime>) {
    val times: List<String> get() = departures.map { it.format(ShuttleWidgetSupport.TIME_FORMAT) }
}

internal object ShuttleWidgetSupport {
    val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    val UPDATED_AT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M/d HH:mm")
    private const val LOCATION_MAX_AGE_MILLIS = 60_000L
    private const val MAX_GROUP_TIMES = 5

    fun hasLocationPermission(context: Context): Boolean {
        val foreground =
            ContextCompat.checkSelfPermission(context, ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!foreground) {
            return false
        }
        return ContextCompat.checkSelfPermission(context, ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun getLocation(
        context: Context,
        priority: Int = Priority.PRIORITY_BALANCED_POWER_ACCURACY,
        maxAgeMillis: Long = LOCATION_MAX_AGE_MILLIS,
        currentTimeoutMillis: Long = 6000L
    ): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val last = withTimeoutOrNull(2000) { awaitTask(client.lastLocation) }
        if (last != null && isFresh(last, maxAgeMillis)) return last
        val tokenSource = CancellationTokenSource()
        val current = withTimeoutOrNull(currentTimeoutMillis) {
            awaitTask(client.getCurrentLocation(priority, tokenSource.token))
        }
        return current ?: last
    }

    private fun isFresh(location: Location, maxAgeMillis: Long): Boolean {
        val ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
        return ageMillis in 0..maxAgeMillis
    }

    private suspend fun <T> awaitTask(task: Task<T>): T? =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { cont.resume(it) }
            task.addOnFailureListener { cont.resume(null) }
            task.addOnCanceledListener { cont.resume(null) }
        }

    fun distanceTo(stop: ShuttleWidgetQuery.Stop, location: Location): Double {
        val dLat = stop.latitude - location.latitude
        val dLng = stop.longitude - location.longitude
        return dLat * dLat + dLng * dLng
    }

    /** Display order of the widget rows for each stop, mirroring the app's destination sections (iOS groupOrder). */
    private val GROUP_ORDER = mapOf(
        "dormitory_o" to listOf("STATION", "TERMINAL", "JUNGANG"),
        "shuttlecock_o" to listOf("STATION", "TERMINAL", "JUNGANG"),
        "station" to listOf("DORMITORY", "SHUTTLECOCK", "CIRCULAR", "JUNGANG"),
        "terminal" to listOf("DORMITORY", "SHUTTLECOCK"),
        "jungang_stn" to listOf("DORMITORY"),
        "shuttlecock_i" to listOf("DORMITORY"),
    )

    /** Leave a little slack after a departure minute before redrawing, so the departed bus is really gone. */
    private const val REFRESH_SLACK_SECONDS = 30L
    private const val MIN_REFRESH_SECONDS = 60L

    /**
     * Maps one server entry to the row it is shown under at [stopName], or null to skip it. Same tag and route-name
     * suffix rules as the app's shuttle screen (iOS ShuttleDepartureMath.groupKey): the station's campus-bound bucket
     * is split into dormitory, shuttlecock (route name ending in S) and circular runs, and shuttlecock-side runs end
     * at shuttlecock_i, so they are not departures there.
     */
    fun groupKey(stopName: String, bucket: String, tag: String, routeName: String): String? {
        val isShuttlecockSide = routeName.endsWith("S")
        return when (stopName) {
            "dormitory_o", "shuttlecock_o" -> bucket
            "station" -> when (bucket) {
                "CAMPUS" -> when (tag) {
                    "C" -> "CIRCULAR"
                    "DJ" -> "JUNGANG"
                    else -> if (isShuttlecockSide) "SHUTTLECOCK" else "DORMITORY"
                }
                "TERMINAL" -> "CIRCULAR"
                "JUNGANG" -> "JUNGANG"
                else -> null
            }
            "terminal" -> if (isShuttlecockSide) "SHUTTLECOCK" else "DORMITORY"
            "jungang_stn" -> "DORMITORY"
            "shuttlecock_i" -> if (isShuttlecockSide) null else "DORMITORY"
            else -> null
        }
    }

    /**
     * Widget rows for one stop. Departures before [now] are dropped (04:00 service-day rule, so a 00:30 run still
     * follows 23:50), times are de-duplicated per row and at most [limit] are kept.
     */
    fun makeGroups(
        context: Context,
        stopName: String,
        timetable: ShuttleWidgetQuery.Timetable,
        now: LocalTime,
        limit: Int = MAX_GROUP_TIMES,
    ): List<ShuttleGroup> {
        val nowSeconds = ShuttleDisplayLogic.serviceSeconds(now)
        val timesByKey = HashMap<String, MutableSet<LocalTime>>()
        timetable.destination.forEach { bucket ->
            bucket.entries.forEach { entry ->
                val key = groupKey(stopName, bucket.destination, entry.route.tag, entry.route.name) ?: return@forEach
                if (ShuttleDisplayLogic.serviceSeconds(entry.time) >= nowSeconds) {
                    timesByKey.getOrPut(key) { HashSet() }.add(entry.time)
                }
            }
        }
        return GROUP_ORDER[stopName].orEmpty().mapNotNull { key ->
            val departures = timesByKey[key].orEmpty().sortedBy(ShuttleDisplayLogic::serviceSeconds).take(limit)
            if (departures.isEmpty()) null else ShuttleGroup(destinationDisplayName(context, key), departures)
        }
    }

    /**
     * When the widget should redraw next: just after the earliest departure it shows, so a departed bus does not stay
     * on screen until the next 30-minute `updatePeriodMillis` update. Null when nothing is shown.
     */
    fun nextRefreshAt(groups: List<ShuttleGroup>, now: LocalDateTime): LocalDateTime? {
        val nowSeconds = ShuttleDisplayLogic.serviceSeconds(now.toLocalTime())
        val next = groups.flatMap { it.departures }
            .map(ShuttleDisplayLogic::serviceSeconds)
            .filter { it >= nowSeconds }
            .minOrNull() ?: return null
        val departure = ShuttleDisplayLogic.serviceDate(now).atStartOfDay().plusSeconds(next.toLong())
        return maxOf(departure.plusSeconds(REFRESH_SLACK_SECONDS), now.plusSeconds(MIN_REFRESH_SECONDS))
    }

    fun stopDisplayName(context: Context, name: String): String = when (name) {
        "dormitory_o", "dormitory_i" -> context.getString(R.string.shuttle_tab_dormitory_out)
        "shuttlecock_o" -> context.getString(R.string.shuttle_tab_shuttlecock_out)
        "station" -> context.getString(R.string.shuttle_tab_station)
        "terminal" -> context.getString(R.string.shuttle_tab_terminal)
        "jungang_stn" -> context.getString(R.string.shuttle_tab_jungang_station)
        "shuttlecock_i" -> context.getString(R.string.shuttle_tab_shuttlecock_in)
        else -> name
    }

    fun destinationDisplayName(context: Context, code: String): String = when (code) {
        "STATION" -> context.getString(R.string.shuttle_bound_for_station)
        "TERMINAL" -> context.getString(R.string.shuttle_bound_for_terminal)
        "JUNGANG" -> context.getString(R.string.shuttle_bound_for_jungang_station)
        "CAMPUS", "DORMITORY" -> context.getString(R.string.shuttle_bound_for_dormitory)
        "SHUTTLECOCK" -> context.getString(R.string.shuttle_type_shuttlecock)
        "CIRCULAR" -> context.getString(R.string.shuttle_type_circular)
        else -> code
    }
}
