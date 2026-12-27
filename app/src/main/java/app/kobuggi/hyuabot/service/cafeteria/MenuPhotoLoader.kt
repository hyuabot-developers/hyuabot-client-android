package app.kobuggi.hyuabot.service.cafeteria

import android.content.Context
import coil3.EventListener
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.crossfade
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** 학교 식당 사이트가 올린 메뉴 사진을 받는 [ImageLoader]. 사진 주소의 내용은 바뀌지 않아 저장한 것을 계속 쓴다. */
object MenuPhotoLoader {
    private const val DISK_BYTES = 64L * 1024 * 1024

    fun create(context: Context, client: OkHttpClient = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()): ImageLoader {
        val files by lazy {
            DiskCache.Builder().directory(context.cacheDir.resolve("menu_photos")).maxSizeBytes(DISK_BYTES).build()
        }
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .diskCache { files }
            .crossfade(true)
            .eventListener(ForgetUnreadablePhoto { files })
            .build()
    }

    /** 점검 안내 페이지처럼 200으로 온 사진 아닌 응답도 저장되므로, 열지 못한 것은 지워서 다음에 다시 받게 한다. */
    private class ForgetUnreadablePhoto(private val files: () -> DiskCache) : EventListener() {
        override fun onError(request: ImageRequest, result: ErrorResult) {
            files().remove(request.data.toString())
        }
    }
}
