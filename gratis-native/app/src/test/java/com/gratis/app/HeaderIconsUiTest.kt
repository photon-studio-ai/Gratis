// D — THE SEARCH AND GHOST GLYPHS: ABOUT 50 px, 5 px ROUNDED WHITE STROKE, GHOST WITH A WAVY BOTTOM.
//
// Owner (2026-12-23), item D. In the recording of the v1.4 build the search glyph measured 66x66 px with
// a 6.6 px stroke and the ghost 51x59 px with a flat rounded bottom. These tests capture the two glyph
// nodes from the real app and measure their INK (bright pixels) in the phone's pixels: the box, the ink
// size, the stroke thickness at the top of the circle / head, the ghost's eyes and the wavy bottom.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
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

// A file-scope counter: every capture gets a unique file name, so no two tests (or two calls) can ever
// read each other's bitmap.
private var headerIconShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class HeaderIconsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "header-icon-${tag}-${headerIconShot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /** Bright ink: the header's #F4F3EE (244,243,238) on the #2E2E2E pill. Antialiasing blends between. */
    private fun ink(bmp: Bitmap, x: Int, y: Int): Boolean = ((bmp.getPixel(x, y) shr 16) and 0xFF) >= 120

    private fun inkBox(bmp: Bitmap): IntArray {
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = -1
        var b = -1
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                if (ink(bmp, x, y)) {
                    if (x < l) l = x
                    if (y < t) t = y
                    if (x > r) r = x
                    if (y > b) b = y
                }
            }
        }
        return intArrayOf(l, t, r, b)
    }

    /** Count consecutive ink rows down [column] starting at its first ink row. */
    private fun topStrokeRows(bmp: Bitmap, column: Int): Int {
        var y = 0
        while (y < bmp.height && !ink(bmp, column, y)) y++
        var n = 0
        while (y < bmp.height && ink(bmp, column, y)) {
            n++
            y++
        }
        return n
    }

    private fun setup() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
    }

    @Test
    fun dTheSearchGlyphIsAboutFiftyPixelsWithAFivePixelRoundStroke() {
        setup()
        val box = compose.onNodeWithTag("chat_top_search_glyph", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        // boundsInRoot is already in pixels on this 2.75 px/dp canvas.
        assertEquals("the search glyph box is the owner's 50 px", 50f, box.width, 1f)
        assertEquals("square", 50f, box.height, 1f)

        val bmp = capture("chat_top_search_glyph")
        assertEquals("capture width px", 50, bmp.width)
        val b = inkBox(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the search ink must be about 50 px across, was $w x $h", w in 44..50)
        assertTrue("the search ink must be about 50 px tall, was $w x $h", h in 44..50)
        // The 5 px stroke at the top of the circle: the centre column crosses the ring's upper arc, where
        // the stroke is vertical, so the ink run there is the stroke width (the old glyph measured 6.6 px).
        val stroke = topStrokeRows(bmp, bmp.width / 2)
        assertTrue("the search stroke must be the owner's 5 px, measured $stroke px", stroke in 4..6)
        // The handle reaches the bottom-right corner: ink is present near (46, 46).
        var handle = false
        for (y in 40 until minOf(50, bmp.height)) {
            for (x in 40 until minOf(50, bmp.width)) {
                if (ink(bmp, x, y)) handle = true
            }
        }
        assertTrue("the handle must reach the bottom-right corner", handle)
        assertEquals("the stroke constant is 5 px", 5f, GratisShellSpec.TopBarGlyphStrokePx, 0.001f)
    }

    @Test
    fun dTheGhostGlyphIsAboutFiftyPixelsWithAFivePixelStrokeAndAWavyBottom() {
        setup()
        val box = compose.onNodeWithTag("chat_top_ghost_glyph", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("the ghost glyph box is the owner's 50 px", 50f, box.width, 1f)

        val bmp = capture("chat_top_ghost_glyph")
        val b = inkBox(bmp)
        val w = b[2] - b[0] + 1
        val h = b[3] - b[1] + 1
        assertTrue("the ghost ink must be about 50 px across, was $w x $h", w in 42..50)
        assertTrue("the ghost ink must be about 50 px tall, was $w x $h", h in 42..50)
        // The 5 px stroke at the top of the head: the centre column crosses the flat apex.
        val stroke = topStrokeRows(bmp, bmp.width / 2)
        assertTrue("the ghost stroke must be the owner's 5 px, measured $stroke px", stroke in 4..6)

        // THE WAVY BOTTOM. The wave stroke occupies y 34..48 only (the body sides are at x 5 and 45, the
        // eyes are above y 30), so for every column the first ink row at/under y=30 is the TOP of the
        // bottom-edge stroke: at a notch (valley) it rises to ~34 px, at a crest it sits at ~42 px.
        // The old flat bottom gives 0-1 px of notch. (An earlier version of this test measured the LOWEST
        // ink row instead - CI 51288119275 showed that envelope varying only 3 px because a 5 px stroke
        // rounds the narrow V valleys, while the drawn wave itself is 8 px deep; the notch depth is the
        // true measure of "wavy".)
        var minWaveTop = Int.MAX_VALUE
        var maxWaveTop = -1
        val waveTops = IntArray(30) { -1 }
        for (x in 10 until 40) {
            var top = -1
            for (y in 30 until bmp.height) {
                if (ink(bmp, x, y)) {
                    top = y
                    break
                }
            }
            waveTops[x - 10] = top
            if (top >= 0) {
                if (top < minWaveTop) minWaveTop = top
                if (top > maxWaveTop) maxWaveTop = top
            }
        }
        val notchDepth = maxWaveTop - minWaveTop
        assertTrue(
            "the ghost's bottom must be wavy: the notch depth of the bottom-edge stroke is only $notchDepth px " +
                "(bitmap ${bmp.width}x${bmp.height}, ink $w x $h, wave tops x=10..39: ${waveTops.joinToString(",")})",
            notchDepth >= 5
        )
        // And the lowest ink does vary too (the crests reach the bottom of the glyph): a flat bottom
        // would give 0-1 px here.
        var minBottom = Int.MAX_VALUE
        var maxBottom = -1
        for (x in 10 until 40) {
            var bottom = -1
            for (y in bmp.height - 1 downTo 0) {
                if (ink(bmp, x, y)) {
                    bottom = y
                    break
                }
            }
            if (bottom >= 0) {
                if (bottom < minBottom) minBottom = bottom
                if (bottom > maxBottom) maxBottom = bottom
            }
        }
        assertTrue(
            "the ghost's lowest ink must still follow the wave: spread ${maxBottom - minBottom} px",
            maxBottom - minBottom >= 3
        )

        // The two eyes: small filled dots around the middle of the body, at ~32 % and ~68 % of the width.
        val eyeLeft = b[0] + ((b[2] - b[0]) * 0.32f).toInt()
        val eyeTop = b[1] + ((b[3] - b[1]) * 0.30f).toInt()
        var eye = false
        for (dy in 0..4) for (dx in 0..4) {
            val x = (eyeLeft + dx).coerceIn(0, bmp.width - 1)
            val y = (eyeTop + dy).coerceIn(0, bmp.height - 1)
            if (ink(bmp, x, y)) eye = true
        }
        assertTrue("the ghost must keep its two eyes", eye)
    }

    @Test
    fun dTheOldBarReturnsWithItsOwnIconsAfterTheFirstMessage() {
        // D is the EMPTY chat's search + ghost; once the reply STARTS the pill swaps to new-chat + dots
        // and the search/ghost glyphs are gone. (ROUND 2 ITEM 4: the swap is at reply start, not at the
        // user's send, and the file button moved into the three-dot menu - the expected tag checked here
        // is header_new_chat instead of header_copy_chat, after waiting for the reply to start.)
        setup()
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message").performClick()
        val deadline = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (compose.onAllNodesWithTag("header_new_chat", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            ) break
            Thread.sleep(40)
        }
        compose.onNodeWithTag("header_new_chat").assertExists()
        compose.onNodeWithTag("header_chat_menu").assertExists()
        compose.onNodeWithTag("chat_top_search_glyph", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("chat_top_ghost_glyph", useUnmergedTree = true).assertDoesNotExist()
    }
}
