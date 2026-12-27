package app.kobuggi.hyuabot.ui.cafeteria

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "ko-w411dp-h891dp")
class CafeteriaMenuPhotoTest {
    @get:Rule
    val compose = createComposeRule()

    // An unknown scheme fails without touching the network.
    private val url = "none://photo"
    private val opened = mutableListOf<Pair<String, String>>()

    private fun show(vararg rows: CafeteriaMenuRow) = compose.setContent {
        HyuabotTheme {
            CafeteriaMenuCard(CafeteriaCard(13, null, null, rows.toList()), "중식", 0.dp, onInfo = {}, onPhoto = { url, title -> opened += url to title })
        }
    }

    private fun row(main: String, photoUrl: String?) = CafeteriaMenuRow(null, main, "쌀밥", "${main}원", photoUrl)

    @Test
    fun onlyRowsWithAPhotoShowAndOpenIt() {
        show(row("돈카츠동", url), row("잔치국수", null))

        val photos = compose.onAllNodesWithTag(MENU_PHOTO_TAG, useUnmergedTree = true)
        photos.assertCountEquals(1)
        photos[0].assertWidthIsEqualTo(96.dp).assertHeightIsEqualTo(72.dp).performClick()
        assertEquals(listOf(url to "돈카츠동"), opened)

        fun actions(main: String) = compose.onNode(hasContentDescription(main, substring = true))
            .fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()
        assertTrue(actions("잔치국수").isEmpty())
        actions("돈카츠동").single().action()
        assertEquals(2, opened.size)
    }

    @Test
    fun priceStaysInOnePlaceWithOrWithoutAPhoto() {
        show(row("돈카츠동", url), row("잔치국수", null))

        val prices = listOf("돈카츠동원", "잔치국수원").map { compose.onNodeWithText(it, useUnmergedTree = true).getBoundsInRoot() }
        val names = listOf("돈카츠동", "잔치국수").map { compose.onNodeWithText(it, useUnmergedTree = true).getBoundsInRoot() }
        assertEquals(prices[0].left, prices[1].left)
        assertEquals(names[0].left, prices[0].left)
        assertTrue(prices.zip(names).all { (price, name) -> price.top > name.bottom })
    }

    /** Width of the viewer's image on screen, zoom included. */
    private fun shownWidth(): Float {
        val image = compose.onNodeWithContentDescription("돈카츠동").fetchSemanticsNode().layoutInfo.coordinates
        return image.localToRoot(Offset(image.size.width.toFloat(), 0f)).x - image.localToRoot(Offset.Zero).x
    }

    @Test
    fun viewerZoomsByDoubleTapAndPinchAndCloses() {
        var dismissed = false
        compose.setContent { HyuabotTheme { CafeteriaPhotoViewer(url, "돈카츠동", onDismiss = { dismissed = true }) } }
        val image = compose.onNodeWithContentDescription("돈카츠동")
        val width = shownWidth()

        image.performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(width * 2.5f, shownWidth(), 1f)
        image.performTouchInput { doubleClick() }
        compose.waitForIdle()
        assertEquals(width, shownWidth(), 1f)

        image.performTouchInput { pinch(center - Offset(20f, 0f), center - Offset(150f, 0f), center + Offset(20f, 0f), center + Offset(150f, 0f)) }
        compose.waitForIdle()
        assertTrue(shownWidth() > width * 1.5f)

        compose.onNodeWithContentDescription("닫기").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun zoomKeepsTheTouchedPointAndTheEdges() {
        val size = Size(400f, 800f)
        // The point 100 right of the centre stays put when it moves 100 further out at twice the size.
        assertEquals(Offset(-100f, 0f), zoomOffset(Offset.Zero, Offset(300f, 400f), size, 1f, 2f))
        assertEquals(Offset(200f, -400f), limitOffset(Offset(999f, -999f), size, 2f))
        assertEquals(0f, limitOffset(Offset(50f, 50f), size, 1f).getDistance())
    }
}
