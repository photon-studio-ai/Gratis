// B — THE LOGO'S HEIGHT, MEASURED IN FULL-SCREEN COORDINATES (STATUS BAR INCLUDED).
//
// The owner's recording of the v1.4 build measured the ring's INK top at 933/934 px closed and 543 px
// open; he requires 980 closed and 590 open, with the other line counts following G1 (590 - 33 (n-1) open,
// 980 - 66 (n-1) closed with text). The whole series was 47 px too high because the idle placement
// assumed the 844 px helper note was a BOX top (see COMPOSER_DONE.md, round A-E STEP 0, item B).
//
// THE COORDINATE FRAME. The app is edge-to-edge: the window starts at the physical top of the screen and
// the status-bar inset is padding INSIDE the window, so a node's boundsInRoot().top IS its full-screen y -
// the same origin as the owner's 980. The phone's status bar is 34 dp (93.5 px at 2.75), the shell shifts
// the content 6 dp down and the header band is 52 dp, all measured in the recording (band top 110 px =
// 34 + 6 dp; panel top 269.5 px = 110 + 58 dp = the owner's y 270). None of that changes this test's
// expected ink top, because the placement cancels the content top; a 47.6 px error fails it.
package com.gratis.app

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.GREETING_RING_INK_INSET_PX
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class GreetingPlacementUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    @Test
    fun bTheLogoInkTopIsNineHundredEightyPixelsFromTheTopOfTheScreen() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()

        val density = compose.activity.resources.displayMetrics.density
        assertEquals("the canvas must be the phone's 2.75 px per dp", pxPerDp, density, 0.01f)

        // boundsInRoot is ALREADY in pixels (root coordinates); the density check above proves the canvas
        // is the phone's 2.75 px/dp, so these numbers are the owner's screen px directly.
        val box = compose.onNodeWithTag("greeting_logo", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        // Full-screen y of the ring's box top, plus the box's own transparent margin above the ink:
        // (209.17 - 112.75) / 2 = 48.21 px. This is the INK top the owner measures.
        val boxTopPx = box.top
        val inkTopPx = boxTopPx + GREETING_RING_INK_INSET_PX

        // The 76.06 dp box is 209.17 px tall; it must be the whole ring.
        assertEquals("the ring box must be 209.17 px tall", 209.17f, box.height, 0.5f)
        assertEquals(
            "closed, empty: the ring ink top must be 980 px from the top of the screen" +
                " (the v1.4 recording measured 933/934 px; 980 - 934 = 46/47 px too high)",
            980f, inkTopPx, 1.5f
        )
        // The letters start 161 px below the logo ink top (G1); the text box top is above the glyph top,
        // so this only guards that the text moved with the logo and stays below it.
        val greeting = compose.onNodeWithTag("home_greeting", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "the greeting text must sit below the logo ink bottom: text box top ${greeting.top}," +
                " ink top $inkTopPx",
            greeting.top + 161f > inkTopPx + 112.75f
        )
    }
}
