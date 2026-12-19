package app.kobuggi.hyuabot.service

import app.kobuggi.hyuabot.cache.Cache.cache
import app.kobuggi.hyuabot.BuildConfig
import app.kobuggi.hyuabot.SdBuildConfig
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.apollographql.apollo.network.okHttpClient
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

class GraphQLModule {
    companion object {
        val BASE_URL = "${SdBuildConfig.API_URL}/graphql"
        var mInstance: ApolloClient? = null

        private fun apolloClient(): ApolloClient {
            // Body logging only in debug builds: release logs must not carry request or response bodies.
            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
            }

            val okHttpClient = OkHttpClient.Builder()
                .addInterceptor(WatchRequestHeadersInterceptor)
                .addInterceptor(logging)
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS)
                .build()

            return ApolloClient.Builder()
                .serverUrl(BASE_URL)
                .okHttpClient(okHttpClient)
                .cache(MemoryCacheFactory(maxSizeBytes = 10 * 1024 * 1024))
                .build()
        }

        fun getInstance(): ApolloClient {
            if (mInstance == null) {
                mInstance = apolloClient()
            }
            return mInstance!!
        }
    }
}
