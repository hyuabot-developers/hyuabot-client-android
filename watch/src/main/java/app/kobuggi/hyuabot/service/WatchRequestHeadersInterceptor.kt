package app.kobuggi.hyuabot.service

import app.kobuggi.hyuabot.BuildConfig
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Identifies Wear OS requests to the backend. The watch has no Firebase, so it cannot get an app
 * session token; its requests stay tokenless, which the backend keeps supporting for reads and analytics.
 */
object WatchRequestHeadersInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                .header("X-App-Platform", "wearos")
                .header("X-App-Version", BuildConfig.VERSION_NAME)
                .build(),
        )
}
