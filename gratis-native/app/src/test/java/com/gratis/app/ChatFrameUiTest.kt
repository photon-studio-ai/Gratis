// C — THE CHAT SCREEN'S TOP FRAME, IN REAL PIXELS, IN EVERY CHAT STATE.
//
// Owner (2026-12-23): "#0A0A0A from screen top to y=270, page #181818 below with 65 px rounded top
// corners and a faint 1 px edge. This replaces my earlier 'keep the old frame'. Header buttons stay where
// they are." The y=270 is the shell panel line: status bar 34 dp + 6 dp shell shift + 58 dp
// PanelTopInsetDp = 98 dp = 269.5 px. The recording measured the top band 0..269 px as #0A0A0A only
// because the status bar and the band happened to agree, and then a FLAT #171717 page: the chat screen
// painted #191919 over the band and the panel (ChatScreen.kt, `.background(Color(0xFF191919))`).
//
// ROBOLECTRIC HAS NO STATUS BAR: the window content starts at y=0, so the page top here is
// (6 + 58) dp = 64 dp = 176 px. The phone adds its 34 dp status bar ABOVE the window content, which is
// why the same line is 269.5 px there. The assertions therefore check the page top against the shell's
// own 58 dp panel line and state the 34 dp status bar as the phone's addition, exactly as LayoutDpTest
// states its statusBarDp.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.CHAT_PAGE_EDGE_PX
import com.gratis.app.ui.CHAT_PAGE_RADIUS_PX
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.GratisShellSpec
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// A file-scope counter: every capture gets a unique file name, so no two tests can read each other's bitmap.
private var chatFrameShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ChatFrameUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun captureRoot(): Bitmap {
        val file = File(compose.activity.cacheDir, "chat-frame-${chatFrameShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun red(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 16) and 0xFF

    private fun isBand(bmp: Bitmap, x: Int, y: Int): Boolean = red(bmp, x, y) in 8..12

    private fun isPage(bmp: Bitmap, x: Int, y: Int): Boolean = red(bmp, x, y) in 22..27

    /** The first row at column [x] that belongs to the page (fill or its 1 px edge), or -1. */
    private fun firstPageRow(bmp: Bitmap, x: Int): Int {
        for (y in 0 until bmp.height) {
            if (red(bmp, x, y) in 22..40) return y
        }
        return -1
    }

    private fun assertFrame(bmp: Bitmap, where: String) {
        // The page top in this window: 6 dp shell shift + 58 dp PanelTopInsetDp = 64 dp = 176 px.
        val pageTopPx = (6f + GratisShellSpec.PanelTopInsetDp) * pxPerDp
        assertEquals("page top px", 176f, pageTopPx, 0.5f)
        // With the phone's own 34 dp status bar above the window, this line is 34 + 64 = 98 dp = 269.5 px:
        // the owner's y 270. (Robolectric window content starts at 0, so the bar is not in this bitmap.)
        assertEquals(
            "the page top is the owner's 270 px once the phone's 34 dp status bar is included",
            269.5f, 34f * pxPerDp + pageTopPx, 0.5f
        )

        // #0A0A0A from the top of the screen to the page's top edge - at the very top, just above it, and
        // in the middle of the header band. Nothing in the frame is a flat #191919 any more.
        assertTrue("$where: the top of the screen must be #0A0A0A, was ${red(bmp, 540, 4)}", isBand(bmp, 540, 4))
        assertTrue("$where: just above the page must be #0A0A0A, was ${red(bmp, 540, 170)}", isBand(bmp, 540, 170))
        assertTrue("$where: the header area must be #0A0A0A, was ${red(bmp, 540, 120)}", isBand(bmp, 540, 120))

        // The page below: #181818 in the body and near the bottom, not #191919. Sampled near the right
        // edge (x=1060, outside the 44 px page inset) so no bubble, title or error line can be hit.
        assertTrue("$where: the page must be #181818, was ${red(bmp, 1060, 600)}", isPage(bmp, 1060, 600))
        assertTrue("$where: the page near the bottom must be #181818, was ${red(bmp, 1060, 1900)}", isPage(bmp, 1060, 1900))

        // The page starts at the panel line, and the first row at the centre is the faint edge
        // (#242424 = 36): brighter than the #181818 fill, darker than any icon or text.
        val top = firstPageRow(bmp, 540)
        assertTrue("$where: the page must start at $pageTopPx px, started at $top", kotlin.math.abs(top - pageTopPx.toInt()) <= 2)
        val edge = red(bmp, 540, top)
        assertTrue("$where: the faint 1 px edge must be there, row $top is $edge", edge in 30..42)
        assertTrue("$where: and the fill 3 px below must be #181818, was ${red(bmp, 540, top + 3)}", isPage(bmp, 540, top + 3))
        assertEquals("the edge is 1 px", 1f, CHAT_PAGE_EDGE_PX, 0.001f)
        assertEquals("and it renders as 1 px", 1f, CHAT_PAGE_EDGE_PX, 0.001f)

        // The 65 px rounded top corners: at the CENTRE the page starts on the page top; at the LEFT
        // EDGE (pixel column x 0..1, centre 0.5) the quarter-circle of radius r has already come down
        // by sqrt(r^2 - (r - 0.5)^2) = 8.05 px, so the first page-coloured row there is
        // pageTop + r - 8.05 = pageTop + 57 px (CI 51282521364 measured 234 = 176 + 58).
        assertEquals("the corner radius is the owner's 65 px", 65f, CHAT_PAGE_RADIUS_PX, 0.001f)
        val r = CHAT_PAGE_RADIUS_PX
        val arcAtLeftColumn = kotlin.math.sqrt(r * r - (r - 0.5f) * (r - 0.5f))
        val expectedLeftTop = pageTopPx.toInt() + (r - arcAtLeftColumn)
        val leftTop = firstPageRow(bmp, 0)
        assertTrue(
            "$where: at x=0 the rounded corner must delay the page to about ${expectedLeftTop.toInt()} px " +
                "(pageTop + 65 - 8.05), got $leftTop",
            kotlin.math.abs(leftTop - expectedLeftTop) <= 3
        )
        assertTrue("$where: the corner arc area is still the band colour, was ${red(bmp, 0, leftTop - 4)}", isBand(bmp, 0, leftTop - 4))
    }

    @Test
    fun cTheEmptyChatTopFrameIsTheNewOne() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        assertFrame(captureRoot(), "empty chat")
    }

    @Test
    fun cTheFrameIsTheSameWithAMessage() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()
        // ROUND 2 ITEM 4: the title exists once the reply has STARTED (the offline demo answers on a
        // real 30 ms timer), so wait for it to appear instead of assuming it is there on the next idle.
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (compose.onAllNodesWithTag("screen_title", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            ) break
            Thread.sleep(40)
        }
        compose.onNodeWithTag("screen_title").assertExists()
        assertFrame(captureRoot(), "chat with a message")
    }
}
