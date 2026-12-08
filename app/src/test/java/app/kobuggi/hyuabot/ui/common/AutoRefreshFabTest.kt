package app.kobuggi.hyuabot.ui.common

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.kobuggi.hyuabot.R
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshController
import app.kobuggi.hyuabot.ui.common.compose.AutoRefreshFab
import app.kobuggi.hyuabot.ui.common.compose.HyuabotSegmentTone
import app.kobuggi.hyuabot.ui.common.compose.HyuabotTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The refresh FAB stays a named, clickable button for TalkBack and Switch Access while its seconds are hidden. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class AutoRefreshFabTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun fabKeepsItsClickActionForAccessibilityServices() {
        var clicks = 0
        compose.setContent {
            HyuabotTheme {
                AutoRefreshFab(AutoRefreshController(15_000L), HyuabotSegmentTone.Brand, onClick = { clicks++ })
            }
        }
        val label = ApplicationProvider.getApplicationContext<Application>().getString(R.string.auto_refresh_fab)
        compose.onNodeWithContentDescription(label).assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }
}
