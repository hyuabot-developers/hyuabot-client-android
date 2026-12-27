package app.kobuggi.hyuabot.service.cafeteria

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import coil3.ColorImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class MenuPhotoLoaderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var reply = 200 to ByteArray(0)
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val (code, body) = reply
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody("image/jpeg".toMediaType())).build()
    }.build()

    @Test
    fun onlyReadablePhotosAreStored() {
        val photo = "photo".toByteArray()
        // Robolectric cannot decode JPEG, so a stand-in decoder accepts only the photo's bytes.
        val decoder = Decoder.Factory { result, _, _ ->
            Decoder {
                check(result.source.source().readByteArray().contentEquals(photo)) { "not an image" }
                DecodeResult(ColorImage(), isSampled = false)
            }
        }
        val loader = MenuPhotoLoader.create(context, client)

        // Without the memory cache every load reads the stored file or the server.
        fun load() = runBlocking {
            loader.memoryCache?.clear()
            loader.execute(ImageRequest.Builder(context).data("https://example.com/menu.jpg").decoderFactory(decoder).build())
        }
        reply = 404 to photo
        assertTrue(load() is ErrorResult)
        reply = 200 to "maintenance".toByteArray()
        assertTrue(load() is ErrorResult)
        reply = 200 to photo
        assertTrue("a bad answer must not be remembered", load() is SuccessResult)
        reply = 500 to ByteArray(0)
        assertTrue("a stored photo needs no server", load() is SuccessResult)
    }
}
