package app.kobuggi.hyuabot.service.appauth

import app.kobuggi.hyuabot.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adds the app platform and version to every backend request, and the app session token when one
 * is cached. A missing token never delays or fails the request: the backend does not require it yet.
 */
@Singleton
class AppRequestHeadersInterceptor @Inject constructor(
    private val sessionManager: AppSessionManager,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val builder =
            chain.request().newBuilder()
                .header(PLATFORM_HEADER, PLATFORM)
                .header(VERSION_HEADER, BuildConfig.VERSION_NAME)
        sessionManager.currentToken()?.let { builder.header("Authorization", "Bearer $it") }
        return chain.proceed(builder.build())
    }

    companion object {
        const val PLATFORM = "android"
        const val PLATFORM_HEADER = "X-App-Platform"
        const val VERSION_HEADER = "X-App-Version"
    }
}
