// ITEM 1 (owner, 2026-12-23): THE CHAT TEXT IS CLIPPED INSIDE THE PAGE.
//
// "Chat text must be clipped inside the page (top y=270, 65px rounded corners). No text or floating item
// may ever show in the dark top area, while scrolling or animating."
//
// This renders the REAL app with a long conversation on a 1080 x 2400 px window (Robolectric has no
// status bar, so in THIS window the page top is the shell's own 6 + 58 dp = 64 dp = 176 px; with the
// phone's 34 dp status bar above the window it is 34 + 64 = 98 dp = 269.5 px, the owner's y 270).
// It scrolls the list deterministically (semantics ScrollBy), then reads the captured ROOT bitmap:
//   - the dark band rows just above the page top hold NO bright ink anywhere (no text, no glyph);
//   - the rounded corner region (pageTop .. pageTop + 65) at the left edge is still the band colour,
//     so no text is painted over the corner arc;
//   - the page itself DOES show the scrolled text right at its top edge, proving the content really
//     reached the clip while this check was made (otherwise the test would pass on an empty list).
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.CHAT_PAGE_RADIUS_PX
import com.gratis.app.ui.GratisApp
import com.gratis.app.ui.GratisShellSpec
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var clipShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ChatScrollClipUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f
    private val pageTopPx = (6f + GratisShellSpec.PanelTopInsetDp) * pxPerDp // 176 px in this window

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** A long conversation: the reply wraps into many lines so the list can be scrolled under the top. */
    private fun seedLongChat() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        repository.addMessage(chat.id, "user", "Please explain the page clipping to me in simple words.")
        repository.addMessage(
            chat.id,
            "assistant",
            "The page is a rounded card below the dark band. " +
                "Every line of chat text lives inside that card and is cut at its edge. " +
                "When old words scroll up they disappear at the rounded top instead of sliding into the black area. " +
                "The jump to the end disc is inside the card too, so it can never float in the dark band. " +
                "This reply keeps going so there are many lines to scroll through. " +
                "One more sentence makes the list tall enough for the check. " +
                "And the final line ends the reply here."
        )
        // Three more long answers, so the list is taller than the window and can really scroll.
        repeat(3) { round ->
            repository.addMessage(chat.id, "user", "A follow-up question number $round that adds a bubble to the list.")
            repository.addMessage(
                chat.id,
                "assistant",
                "Answer $round keeps the list growing so there are many lines to scroll through. " +
                    "Every sentence here wraps onto the next line inside the page. " +
                    "The content is now taller than the phone window and the list can scroll. " +
                    "Old lines travel up and must disappear at the rounded page top. " +
                    "Nothing of them may stay visible in the dark band above the page. " +
                    "This is the end of answer $round and the list goes on below it."
            )
        }
    }

    private fun captureRoot(): Bitmap {
        val file = File(compose.activity.cacheDir, "scroll-clip-${clipShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun red(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 16) and 0xFF

    private fun luma(bmp: Bitmap, x: Int, y: Int): Int {
        val p = bmp.getPixel(x, y)
        return (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
    }

    private fun maxLuma(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Int {
        var m = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            val v = luma(bmp, x, y)
            if (v > m) m = v
        }
        return m
    }

    private fun openSeededChat() {
        clearStore()
        seedLongChat()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_recent_0").performClick()
        compose.waitForIdle()
    }

    private fun assertBandAndCornerClean(bmp: Bitmap, where: String) {
        // 1. The dark band rows just above the page top: NO bright ink, at ANY x. The header band ends
        //    at 52 dp below the 6 dp shell shift = 159.5 px, so rows from 161 to the page top belong to no
        //    control at all: without the clip this is exactly where scrolled text used to appear.
        val bandMax = maxLuma(bmp, 0, bmp.width, 162, pageTopPx.toInt() - 1)
        assertTrue(
            "$where: the dark top area rows 162..${pageTopPx.toInt() - 1} must hold no ink at all, " +
                "brightest pixel was $bandMax",
            bandMax <= 20
        )
        // 2. The rounded corner: at the very left columns the page has not started yet (the quarter
        //    circle of radius 65 px reaches the left edge 57 px below the page top), and that whole corner
        //    area must still be the band colour - no text painted over the arc.
        // Columns 0..2 are inside the band for the first 40 rows: the arc reaches the left edge only
        // 8 px below the page top (65 - sqrt(65^2 - 64.5^2) = 8.05), and at row +40 the arc boundary is
        // at x = 5, so x 0..2 is safely band. (At x 6 the boundary pixel is a band/page blend, which is
        // the frame itself, not text.)
        for (y in pageTopPx.toInt() until pageTopPx.toInt() + 40) {
            for (x in 0..2) {
                val r = red(bmp, x, y)
                assertTrue(
                    "$where: the corner area at ($x, $y) must still be the #0A0A0A band, was red $r",
                    r in 6..14
                )
            }
        }
        // 3. The page's own first row at column 0 is the same arc as the frame test: pageTop + 65 - 8.05.
        var firstPage = -1
        for (y in 0 until bmp.height) {
            if (red(bmp, 0, y) in 22..40) { firstPage = y; break }
        }
        val r = CHAT_PAGE_RADIUS_PX
        val expected = pageTopPx.toInt() + (r - kotlin.math.sqrt(r * r - (r - 0.5f) * (r - 0.5f))).toInt()
        assertTrue(
            "$where: the page's top-left corner starts at about $expected px for a $r px radius, got $firstPage",
            kotlin.math.abs(firstPage - expected) <= 3
        )
    }

    @Test
    fun scrollClipTheTextIsCutAtTheRoundedPageTop() {
        openSeededChat()

        // Scroll the list down so old text travels up into (and past) the page top. The amount is chosen
        // to put text lines right at the page top: the first bubble starts 70 dp = 192.5 px from the
        // window top and the scroll moves the content up.
        compose.onNodeWithTag("chat_list").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 420f) }
        compose.waitForIdle()
        val bmp = captureRoot()
        assertBandAndCornerClean(bmp, "scrolled 420 px")

        // The page under the top edge DOES carry scrolled text now, so the clean band above is the CLIP
        // and not an empty list: bright ink exists in the first 90 px of the page just below the edge.
        val pageInk = maxLuma(bmp, 60, 1020, pageTopPx.toInt() + 4, pageTopPx.toInt() + 90)
        assertTrue(
            "the scrolled text must be visible inside the page just below its top edge (max luma $pageInk); " +
                "if this fails the scroll did not move the content and the band check proves nothing",
            pageInk >= 120
        )

        // Scroll further: the same rule must hold at every position, not only one.
        compose.onNodeWithTag("chat_list").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 380f) }
        compose.waitForIdle()
        val bmp2 = captureRoot()
        assertBandAndCornerClean(bmp2, "scrolled 800 px")
        val pageInk2 = maxLuma(bmp2, 60, 1020, pageTopPx.toInt() + 4, pageTopPx.toInt() + 120)
        assertTrue(
            "the page must still show text under its top after the second scroll (max luma $pageInk2)",
            pageInk2 >= 120
        )

        // And the empty-chat state is clean too (the greeting is inside the page as well).
        openSeededChatNewEmpty()
        assertBandAndCornerClean(captureRoot(), "empty chat")
    }

    private fun openSeededChatNewEmpty() {
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
    }
}
