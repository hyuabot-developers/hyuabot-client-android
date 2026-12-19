package app.kobuggi.hyuabot.service.appauth

import android.content.Context
import androidx.core.content.edit
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.service.anonymousInstallationId
import com.google.firebase.appcheck.FirebaseAppCheck
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Android wiring for [AppSessionCore]: stores the session in SharedPreferences, gets limited-use
 * App Check tokens from Firebase, and exchanges them at `POST /api/v1/app/session`.
 *
 * The installation ID is the one inquiry, presence and cafeteria reports already share, so it
 * becomes the session's subject.
 */
@Singleton
class AppSessionManager @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()

    private val core =
        AppSessionCore(
            persistence = SharedPreferencesPersistence(appContext),
            now = System::currentTimeMillis,
            obtainSession = ::obtainSession,
        )

    /** The cached app token if it is still valid; never blocks. */
    fun currentToken(): String? = core.currentToken()

    /** Renews the session in the background when due. Safe to call often; never throws. */
    suspend fun refreshIfNeeded() {
        runCatching { core.refreshIfNeeded() }
    }

    private suspend fun obtainSession(): IssuedSession {
        val appCheckToken = limitedUseAppCheckToken()
        return withContext(Dispatchers.IO) {
            val body =
                JSONObject()
                    .put("appCheckToken", appCheckToken)
                    .put("installationId", anonymousInstallationId(appContext))
                    .toString()
                    .toRequestBody(JSON_MEDIA_TYPE)
            val request =
                Request.Builder()
                    .url("${BuildConfig.API_URL}/api/v1/app/session")
                    .header(AppRequestHeadersInterceptor.PLATFORM_HEADER, AppRequestHeadersInterceptor.PLATFORM)
                    .header(AppRequestHeadersInterceptor.VERSION_HEADER, BuildConfig.VERSION_NAME)
                    .post(body)
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("App session request failed: ${response.code}")
                val json = JSONObject(response.body.string())
                IssuedSession(json.getString("token"), Instant.parse(json.getString("expiresAt")).toEpochMilli())
            }
        }
    }

    private suspend fun limitedUseAppCheckToken(): String =
        suspendCancellableCoroutine { continuation ->
            FirebaseAppCheck.getInstance().limitedUseAppCheckToken
                .addOnSuccessListener { continuation.resume(it.token) }
                .addOnFailureListener { continuation.resumeWithException(it) }
        }

    private class SharedPreferencesPersistence(context: Context) : AppSessionPersistence {
        private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

        override fun load() =
            AppSessionState(
                token = preferences.getString(KEY_TOKEN, null),
                expiresAt = preferences.getLong(KEY_EXPIRES_AT, 0),
                renewAt = preferences.getLong(KEY_RENEW_AT, 0),
                nextAttemptAt = preferences.getLong(KEY_NEXT_ATTEMPT_AT, 0),
                consecutiveFailures = preferences.getInt(KEY_FAILURES, 0),
            )

        override fun save(state: AppSessionState) {
            preferences.edit {
                putString(KEY_TOKEN, state.token)
                putLong(KEY_EXPIRES_AT, state.expiresAt)
                putLong(KEY_RENEW_AT, state.renewAt)
                putLong(KEY_NEXT_ATTEMPT_AT, state.nextAttemptAt)
                putInt(KEY_FAILURES, state.consecutiveFailures)
            }
        }
    }

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        const val PREFERENCES_NAME = "app_session"
        const val KEY_TOKEN = "token"
        const val KEY_EXPIRES_AT = "expires_at"
        const val KEY_RENEW_AT = "renew_at"
        const val KEY_NEXT_ATTEMPT_AT = "next_attempt_at"
        const val KEY_FAILURES = "consecutive_failures"
    }
}
