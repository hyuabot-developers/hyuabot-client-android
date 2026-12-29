package app.kobuggi.hyuabot.service.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.kobuggi.hyuabot.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class UserPreferencesRepository @Inject constructor(private val userDataStorePreferences: DataStore<Preferences>) : UserPreferencesRepositoryImpl {
    val readingRoomNotifications: Flow<Set<String>> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[READING_ROOM_NOTIFICATIONS_KEY] ?: emptySet()
        }

    val readingRoomExtendNotification: Flow<String> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[READING_ROOM_EXTEND_NOTIFICATION_KEY] ?: ""
        }

    val readingRoomExtendHours: Flow<Int> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[READING_ROOM_EXTEND_HOURS_KEY] ?: 0
        }

    val theme: Flow<String?> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[THEME_KEY]
        }

    val campusID: Flow<Int> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[CAMPUS_ID_KEY] ?: 2
        }

    val contactVersion: Flow<String?> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[CONTACT_KEY]
        }

    val calendarVersion: Flow<String?> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[CALENDAR_KEY]
        }

    val analyticsConsent: Flow<Boolean> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[ANALYTICS_CONSENT_KEY] ?: true
        }

    val startScreen: Flow<String> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[START_SCREEN_KEY] ?: StartScreen.SHUTTLE
        }

    val reviewRequestedAt: Flow<Long> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[REVIEW_REQUESTED_AT_KEY] ?: 0L
        }

    override suspend fun setBusStop(busStopID: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_STOP_ID_KEY] = busStopID
            }
        }
    }

    override suspend fun getBusStop(): Flow<Int> {
        return userDataStorePreferences.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                preferences[BUS_STOP_ID_KEY] ?: R.string.bus_stop_convention
            }
    }

    override suspend fun toggleReadingRoomNotification(readingRoomID: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                val currentNotifications: Set<String> = preferences[READING_ROOM_NOTIFICATIONS_KEY] ?: emptySet()
                if (currentNotifications.contains("reading_room_$readingRoomID")) {
                    preferences[READING_ROOM_NOTIFICATIONS_KEY] = currentNotifications - "reading_room_$readingRoomID"
                } else {
                    preferences[READING_ROOM_NOTIFICATIONS_KEY] = currentNotifications + "reading_room_$readingRoomID"
                }
            }
        }
    }

    override suspend fun turnOffNotification(readingRoomID: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                val currentNotifications: Set<String> = preferences[READING_ROOM_NOTIFICATIONS_KEY] ?: emptySet()
                preferences[READING_ROOM_NOTIFICATIONS_KEY] = currentNotifications - "reading_room_$readingRoomID"
            }
        }
    }

    override suspend fun setReadingRoomExtendNotification(timeString: String?) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[READING_ROOM_EXTEND_NOTIFICATION_KEY] = timeString ?: ""
            }
        }
    }

    override suspend fun setReadingRoomExtendHours(hours: Int?) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                if (hours == null) preferences.remove(READING_ROOM_EXTEND_HOURS_KEY) else preferences[READING_ROOM_EXTEND_HOURS_KEY] = hours
            }
        }
    }

    /** 알림 시각과 시간 수를 한 번에 저장해, 중간 상태가 흘러나와 카드가 깜빡이지 않게 한다. */
    override suspend fun setReadingRoomExtend(timeString: String?, hours: Int?) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[READING_ROOM_EXTEND_NOTIFICATION_KEY] = timeString ?: ""
                if (hours == null) preferences.remove(READING_ROOM_EXTEND_HOURS_KEY) else preferences[READING_ROOM_EXTEND_HOURS_KEY] = hours
            }
        }
    }

    override suspend fun setTheme(theme: String?) {
        Result.runCatching {
            if (theme != null) {
                userDataStorePreferences.edit { preferences ->
                    preferences[THEME_KEY] = theme
                }
            } else {
                userDataStorePreferences.edit { preferences ->
                    preferences.remove(THEME_KEY)
                }
            }
        }
    }

    override suspend fun setCampusID(campusID: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[CAMPUS_ID_KEY] = campusID
            }
        }
    }

    override suspend fun getContactVersion(): Flow<String?> {
        return userDataStorePreferences.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { preferences ->
                preferences[CONTACT_KEY]
            }
    }

    override suspend fun setContactVersion(version: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[CONTACT_KEY] = version
            }
        }
    }

    suspend fun clearContactVersion() {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences.remove(CONTACT_KEY)
            }
        }
    }

    override suspend fun setCalendarVersion(version: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[CALENDAR_KEY] = version
            }
        }
    }

    suspend fun clearCalendarVersion() {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences.remove(CALENDAR_KEY)
            }
        }
    }

    override suspend fun setShowShuttleByDestination(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[SHUTTLE_SHOW_BY_DESTINATION_KEY] = show
            }
        }
    }

    override suspend fun getShowShuttleByDestination(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                // 저장된 값이 없으면 방면별(true)이 기본이다. 출발 순서를 고른 사용자(false)는 그대로 유지된다.
                it[SHUTTLE_SHOW_BY_DESTINATION_KEY] ?: true
            }
    }

    override suspend fun setShowShuttleDepartureTime(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[SHUTTLE_SHOW_DEPARTURE_TIME_KEY] = show
            }
        }
    }

    override suspend fun getShowShuttleDepartureTime(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[SHUTTLE_SHOW_DEPARTURE_TIME_KEY] ?: false
            }
    }

    override suspend fun setShowShuttlePresence(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[SHUTTLE_SHOW_PRESENCE_KEY] = show
            }
        }
    }

    override suspend fun getShowShuttlePresence(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[SHUTTLE_SHOW_PRESENCE_KEY] ?: true
            }
    }

    override suspend fun setShowHomeBus50Transfer(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[HOME_SHOW_BUS50_TRANSFER_KEY] = show
            }
        }
    }

    override suspend fun getShowHomeBus50Transfer(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[HOME_SHOW_BUS50_TRANSFER_KEY] ?: true
            }
    }

    override suspend fun setShowHomeSubwayTransfer(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[HOME_SHOW_SUBWAY_TRANSFER_KEY] = show
            }
        }
    }

    override suspend fun getShowHomeSubwayTransfer(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[HOME_SHOW_SUBWAY_TRANSFER_KEY] ?: true
            }
    }

    override suspend fun setHomeSubwayTransferDestination(destination: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[HOME_SUBWAY_TRANSFER_DESTINATION_KEY] = destination
            }
        }
    }

    override suspend fun getHomeSubwayTransferDestination(): Flow<String> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[HOME_SUBWAY_TRANSFER_DESTINATION_KEY] ?: "seoul"
            }
    }

    override suspend fun setShuttleAlternativeDisplayMode(mode: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[SHUTTLE_ALTERNATIVE_DISPLAY_MODE_KEY] = mode
            }
        }
    }

    /** 셔틀 실시간 즐겨찾기(정류장|방면 키)를 켜거나 끈다. 읽기와 쓰기를 한 번의 edit에서 해 연속 탭에도 값이 섞이지 않는다. */
    override suspend fun toggleShuttleFavorite(key: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                val current: Set<String> = preferences[SHUTTLE_FAVORITES_KEY] ?: emptySet()
                preferences[SHUTTLE_FAVORITES_KEY] = if (key in current) current - key else current + key
            }
        }
    }

    override suspend fun getShuttleFavorites(): Flow<Set<String>> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map { it[SHUTTLE_FAVORITES_KEY] ?: emptySet() }
    }

    override suspend fun getShuttleAlternativeDisplayMode(): Flow<String> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[SHUTTLE_ALTERNATIVE_DISPLAY_MODE_KEY] ?: "automatic"
            }
    }

    override suspend fun setShowBusSecondaryEta(show: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_SHOW_SECONDARY_ETA_KEY] = show
            }
        }
    }

    override suspend fun getShowBusSecondaryEta(): Flow<Boolean> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[BUS_SHOW_SECONDARY_ETA_KEY] ?: true
            }
    }

    override suspend fun setBusSeoulTargetStop(destination: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_SEOUL_TARGET_STOP_KEY] = destination
            }
        }
    }

    override suspend fun getBusSeoulTargetStop(): Flow<String> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[BUS_SEOUL_TARGET_STOP_KEY] ?: "gangnam"
            }
    }

    override suspend fun setBusSeoulFirstStop(stopRes: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_SEOUL_FIRST_STOP_KEY] = stopRes
            }
        }
    }

    override suspend fun getBusSeoulFirstStop(): Flow<Int> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[BUS_SEOUL_FIRST_STOP_KEY] ?: R.string.bus_stop_convention
            }
    }

    override suspend fun setBusSeoulSecondStop(stopRes: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_SEOUL_SECOND_STOP_KEY] = stopRes
            }
        }
    }

    override suspend fun getBusSeoulSecondStop(): Flow<Int> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[BUS_SEOUL_SECOND_STOP_KEY] ?: R.string.bus_stop_main_gate
            }
    }

    override suspend fun setBusSuwonStop(stopRes: Int) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[BUS_SUWON_STOP_KEY] = stopRes
            }
        }
    }

    override suspend fun getBusSuwonStop(): Flow<Int> {
        return userDataStorePreferences.data
            .catch {
                if (it is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw it
                }
            }
            .map {
                it[BUS_SUWON_STOP_KEY] ?: R.string.bus_stop_entrance
            }
    }

    override suspend fun setAnalyticsConsent(enabled: Boolean) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[ANALYTICS_CONSENT_KEY] = enabled
            }
        }
    }

    suspend fun setStartScreen(screen: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[START_SCREEN_KEY] = screen
            }
        }
    }

    override suspend fun incrementLaunchCount(): Int {
        var newCount = 0
        userDataStorePreferences.edit { preferences ->
            newCount = (preferences[LAUNCH_COUNT_KEY] ?: 0) + 1
            preferences[LAUNCH_COUNT_KEY] = newCount
        }
        return newCount
    }

    override suspend fun resetLaunchCount() {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[LAUNCH_COUNT_KEY] = 0
            }
        }
    }

    override suspend fun setReviewRequestedAt(timestamp: Long) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[REVIEW_REQUESTED_AT_KEY] = timestamp
            }
        }
    }

    /** 지도 최근 검색(글자로 묶은 목록). 읽기와 쓰기를 한 번의 edit에서 해 연속으로 골라도 순서가 섞이지 않는다. */
    val mapRecentSearches: Flow<String> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            preferences[MAP_RECENT_SEARCHES_KEY] ?: ""
        }

    suspend fun updateMapRecentSearches(transform: (String) -> String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences[MAP_RECENT_SEARCHES_KEY] = transform(preferences[MAP_RECENT_SEARCHES_KEY] ?: "")
            }
        }
    }

    suspend fun clearMapRecentSearches() {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences.remove(MAP_RECENT_SEARCHES_KEY)
            }
        }
    }

    override fun coachmarkSeen(screen: String): Flow<Boolean> = userDataStorePreferences.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            (preferences[COACHMARKS_SEEN_KEY] ?: emptySet()).contains(screen)
        }

    override suspend fun markCoachmarkSeen(screen: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                val current = preferences[COACHMARKS_SEEN_KEY] ?: emptySet()
                preferences[COACHMARKS_SEEN_KEY] = current + screen
                val resetKeys = preferences[COACHMARK_RESET_KEYS_KEY] ?: emptySet()
                preferences[COACHMARK_RESET_KEYS_KEY] = resetKeys - screen
            }
        }
    }

    override suspend fun resetCoachmark(screen: String) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                val current = preferences[COACHMARKS_SEEN_KEY] ?: emptySet()
                preferences[COACHMARKS_SEEN_KEY] = current - screen
                val resetKeys = preferences[COACHMARK_RESET_KEYS_KEY] ?: emptySet()
                preferences[COACHMARK_RESET_KEYS_KEY] = resetKeys + screen
            }
        }
    }

    override suspend fun resetCoachmarks() {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                preferences.remove(COACHMARKS_SEEN_KEY)
                preferences.remove(COACHMARK_INITIALIZED_KEY)
                preferences.remove(COACHMARK_RESET_KEYS_KEY)
            }
        }
    }

    override suspend fun syncCoachmarkEligibility(isFreshInstall: Boolean, allCoachmarkKeys: Set<String>) {
        Result.runCatching {
            userDataStorePreferences.edit { preferences ->
                if (!isFreshInstall) {
                    val current = preferences[COACHMARKS_SEEN_KEY] ?: emptySet()
                    val resetKeys = preferences[COACHMARK_RESET_KEYS_KEY] ?: emptySet()
                    preferences[COACHMARKS_SEEN_KEY] = current + (allCoachmarkKeys - resetKeys)
                    return@edit
                }
                if (preferences[COACHMARK_INITIALIZED_KEY] != true) {
                    preferences[COACHMARK_INITIALIZED_KEY] = true
                }
            }
        }
    }

    private companion object {
        private val BUS_STOP_ID_KEY = intPreferencesKey("bus_stop_id")
        private val READING_ROOM_NOTIFICATIONS_KEY = stringSetPreferencesKey("reading_room_notifications")
        private val READING_ROOM_EXTEND_NOTIFICATION_KEY = stringPreferencesKey("reading_room_extend_notification")
        private val READING_ROOM_EXTEND_HOURS_KEY = intPreferencesKey("reading_room_extend_hours")
        private val THEME_KEY = stringPreferencesKey("theme")
        private val CAMPUS_ID_KEY = intPreferencesKey("campus_id")
        private val CONTACT_KEY = stringPreferencesKey("contact_version")
        private val CALENDAR_KEY = stringPreferencesKey("calendar_version")
        private val SHUTTLE_SHOW_DEPARTURE_TIME_KEY = booleanPreferencesKey("shuttle_show_departure_time")
        private val SHUTTLE_SHOW_BY_DESTINATION_KEY = booleanPreferencesKey("shuttle_show_by_destination")
        private val SHUTTLE_SHOW_PRESENCE_KEY = booleanPreferencesKey("shuttle_show_presence")
        private val HOME_SHOW_BUS50_TRANSFER_KEY = booleanPreferencesKey("home_show_bus50_transfer")
        private val HOME_SHOW_SUBWAY_TRANSFER_KEY = booleanPreferencesKey("home_show_subway_transfer")
        private val HOME_SUBWAY_TRANSFER_DESTINATION_KEY = stringPreferencesKey("home_subway_transfer_destination")
        private val SHUTTLE_ALTERNATIVE_DISPLAY_MODE_KEY = stringPreferencesKey("shuttle_alternative_display_mode")
        private val SHUTTLE_FAVORITES_KEY = stringSetPreferencesKey("shuttle_favorites")
        private val BUS_SHOW_SECONDARY_ETA_KEY = booleanPreferencesKey("bus_show_secondary_eta")
        private val BUS_SEOUL_TARGET_STOP_KEY = stringPreferencesKey("bus_seoul_target_stop")
        private val BUS_SEOUL_FIRST_STOP_KEY = intPreferencesKey("bus_seoul_first_stop")
        private val BUS_SEOUL_SECOND_STOP_KEY = intPreferencesKey("bus_seoul_second_stop")
        private val BUS_SUWON_STOP_KEY = intPreferencesKey("bus_suwon_stop")
        private val START_SCREEN_KEY = stringPreferencesKey("start_screen")
        private val ANALYTICS_CONSENT_KEY = booleanPreferencesKey("analytics_consent")
        private val LAUNCH_COUNT_KEY = intPreferencesKey("launch_count")
        private val REVIEW_REQUESTED_AT_KEY = longPreferencesKey("review_requested_at")
        private val COACHMARKS_SEEN_KEY = stringSetPreferencesKey("coachmarks_seen")
        private val COACHMARK_INITIALIZED_KEY = booleanPreferencesKey("coachmark_initialized")
        private val COACHMARK_RESET_KEYS_KEY = stringSetPreferencesKey("coachmark_reset_keys")
        private val MAP_RECENT_SEARCHES_KEY = stringPreferencesKey("map_recent_searches")
    }
}

object StartScreen {
    const val SHUTTLE = "shuttle"
    const val BUS = "bus"
    const val SUBWAY = "subway"
    const val CAFETERIA = "cafeteria"
}
