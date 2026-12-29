package app.kobuggi.hyuabot.ui.map

import android.content.Context
import app.kobuggi.hyuabot.util.CrashlyticsManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Opens a bundled indoor file by its path under the indoor folder (`campus.json`, `buildings/303.json`). */
fun interface IndoorSource {
    fun open(path: String): InputStream
}

/**
 * The bundled indoor map data: read from the app's assets, never from a server. Files are parsed once and kept in
 * memory (the whole set is about 1.7 MB of JSON). A file that is missing or cannot be parsed reads as null, is read
 * again the next time it is asked for, and is told to [report] once.
 */
@Singleton
class IndoorRepository(private val source: IndoorSource, private val report: (Throwable) -> Unit) {
    /** Without anywhere to report to: for tests. */
    constructor(source: IndoorSource) : this(source, {})

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(IndoorSource { context.assets.open("$ASSET_FOLDER/$it") }, CrashlyticsManager::recordNonFatal)

    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private var campus: IndoorCampus? = null
    private val buildings = HashMap<String, IndoorBuilding>()

    /** The files whose failure has been reported: a file that stays broken is reported once, not on every read. */
    private val reported = HashSet<String>()

    /** The building list and the outdoor paths. */
    fun campusNow(): IndoorCampus? = synchronized(lock) {
        // A failure is not kept: the file is read again the next time.
        campus ?: read(CAMPUS_FILE) { json.decodeFromString<IndoorCampus>(it) }.also { campus = it }
    }

    /** The drawings of building [id], or null when it has none. */
    fun buildingNow(id: String): IndoorBuilding? = synchronized(lock) {
        buildings[id]?.let { return it }
        val listed = campusNow()?.buildings?.any { it.id == id && it.indoor } == true
        if (!listed) return null
        read("$BUILDING_FOLDER/$id.json") { json.decodeFromString<IndoorBuilding>(it) }?.also { buildings[id] = it }
    }

    /** The room-to-room route between two places, or null when there is no way. The route screen shows [walkNow]. */
    fun routeNow(from: RoutePlace, to: RoutePlace): IndoorRouteResult? {
        val campus = campusNow() ?: return null
        return IndoorRouter(campus, ::buildingNow).route(from, to)
    }

    /**
     * The walk between the buildings of two places: rooms are left out, see [IndoorLogic.routePlace]. Null when there
     * is no way. A building is walked to its door, so no drawing is read for it.
     */
    fun walkNow(from: RoutePlace, to: RoutePlace): IndoorRouteResult? {
        val campus = campusNow() ?: return null
        return IndoorRouter(campus) { null }.route(IndoorLogic.routePlace(from), IndoorLogic.routePlace(to))
    }

    suspend fun campus(): IndoorCampus? = withContext(Dispatchers.IO) { campusNow() }

    suspend fun building(id: String): IndoorBuilding? = withContext(Dispatchers.IO) { buildingNow(id) }

    suspend fun walk(from: RoutePlace, to: RoutePlace): IndoorRouteResult? =
        withContext(Dispatchers.Default) { walkNow(from, to) }

    private fun <T> read(path: String, decode: (String) -> T): T? = try {
        decode(source.open(path).use { it.readBytes().decodeToString() })
    } catch (error: Exception) {
        if (reported.add(path)) report(IllegalStateException("indoor data: $path cannot be read", error))
        null
    }

    companion object {
        const val ASSET_FOLDER = "indoor"
        const val CAMPUS_FILE = "campus.json"
        const val BUILDING_FOLDER = "buildings"
    }
}
