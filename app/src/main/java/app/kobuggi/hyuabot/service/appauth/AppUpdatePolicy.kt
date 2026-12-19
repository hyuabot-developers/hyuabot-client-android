package app.kobuggi.hyuabot.service.appauth

import app.kobuggi.hyuabot.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Compares the apps' `YY.MM.DD` versions component by component, as numbers. */
object AppVersion {
    fun isBelow(
        current: String,
        minimum: String,
    ): Boolean {
        val currentParts = parse(current) ?: return false
        val minimumParts = parse(minimum) ?: return false
        for (index in 0 until maxOf(currentParts.size, minimumParts.size)) {
            val a = currentParts.getOrElse(index) { 0 }
            val b = minimumParts.getOrElse(index) { 0 }
            if (a != b) return a < b
        }
        return false
    }

    private fun parse(version: String): List<Int>? = version.trim().split('.').map { it.toIntOrNull() ?: return null }
}

/**
 * Asks the backend whether this version must update. Fails open: any error, a malformed response
 * or a missing store URL means "no update required", and the answer is never stored.
 */
@Singleton
class AppUpdatePolicy @Inject constructor(
    private val headersInterceptor: AppRequestHeadersInterceptor,
) {
    private val client by lazy {
        OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).addInterceptor(headersInterceptor).build()
    }

    /** Returns the store URL when this version is below the minimum, otherwise null. */
    suspend fun requiredUpdateUrl(): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder().url("${BuildConfig.API_URL}/api/v1/app/config").get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val android = JSONObject(response.body.string()).getJSONObject("android")
                    val url = android.optString("updateUrl").takeIf { it.isNotBlank() } ?: return@use null
                    url.takeIf { AppVersion.isBelow(BuildConfig.VERSION_NAME, android.getString("minimumVersion")) }
                }
            }.getOrNull()
        }
}
