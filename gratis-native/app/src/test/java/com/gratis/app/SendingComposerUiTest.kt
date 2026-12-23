// ITEM 5 (owner, 2026-12-23): SENDING.
//
// "SENDING: keyboard closes. Box is the small one, placeholder 'Sending...', only plus and a dark circle
// with a small outlined square (stop). No mic, no white button. After the reply, 'Ask Gratis', mic and
// white voice button return."
//
// The REAL app is driven through send: type a message, tap the send circle, and read the live composer
// while the offline demo reply is streaming (a word every 30 ms on a real timer, so this state lasts
// about two seconds - long enough to measure) and again after it has finished.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.GratisApp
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

private var sendingShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class SendingComposerUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val pxPerDp = 2.75f

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun launch() {
        clearStore()
        compose.setContent { GratisTheme(darkTheme = true) { GratisApp() } }
        compose.waitForIdle()
    }

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun count(tag: String): Int =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun capture(tag: String): Bitmap {
        val file = File(compose.activity.cacheDir, "sending-$tag-${sendingShot++}.png")
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun luma(bmp: Bitmap, x: Int, y: Int): Int {
        val p = bmp.getPixel(x, y)
        return (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
    }

    /** Waits (real time) until the streaming reply has finished: the stop circle is gone. */
    private fun waitForReplyDone() {
        val deadline = System.currentTimeMillis() + 12000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (count("stop_stream") == 0) return
            Thread.sleep(60)
        }
        assertEquals("the reply should have finished (stop circle gone)", 0, count("stop_stream"))
    }

    @Test
    fun item5WhileSendingTheBoxIsSmallWithOnlyPlusAndTheDarkStopCircle() {
        launch()

        // Focus the field the way the owner types, so "the keyboard closes" can be checked as its cause:
        // performTextInput focuses the field (proven in ComposerG1TapNoKeyboardRestartUiTest).
        compose.onNodeWithTag("chat_composer").performTextInput("hello there")
        compose.waitForIdle()
        val focusedBefore = compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        assertTrue("the field must be focused before the send, so clearing focus is observable", focusedBefore)

        compose.onNodeWithTag("send_message").performClick()
        compose.waitForIdle()

        // ---- THE SENDING STATE ------------------------------------------------------------------
        assertEquals("the placeholder must read Sending...", "Sending...", placeholderText())
        compose.onNodeWithTag("stop_stream").assertIsDisplayed()
        compose.onNodeWithTag("attach_file").assertIsDisplayed()

        // Only plus and the dark stop circle: no mic, no white voice button, no send arrow, no typed
        // waveform, no model pill.
        listOf("mic_input", "voice_mode", "send_message", "typed_waveform", "model_picker")
            .forEach { tag -> assertEquals("$tag must not exist while sending", 0, count(tag)) }

        // The box is the SMALL one: 155 px tall, at the bottom without the bar.
        val pill = boundsPx("composer_pill")
        assertEquals("the sending box must be the small 155 px box", 155f, pill.height, 2f)
        // In this window there is no gesture bar, so the small box without the dock rests 46 px above
        // the window bottom: 2400 - 46 = 2354 px. (On the phone the same rule gives 2400 - 46 - 44 = 2310.)
        assertEquals(
            "without the bar the small box rests 46 px above the window bottom",
            2400f - 46f, pill.bottom, 2f
        )
        // The bar is gone: a chat with messages never shows it.
        assertEquals("the bottom bar must not exist in a chat with messages", 0, count("chat_bottom_dock"))

        // "keyboard closes": the field's focus is cleared on send (which ends its input session and so
        // hides the IME). A JVM test has no real keyboard; the cleared focus is the cause that is testable.
        val focusedDuring = compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        assertTrue("sending must clear the field's focus (this is what closes the keyboard)", !focusedDuring)

        // ---- THE STOP CIRCLE: dark circle, small OUTLINED square, our own drawing ------------------
        val stop = capture("stop_stream")
        assertEquals("the stop button is 99 px", 99, stop.width)
        // The circle is dark #313131 (about 49), not the old white primary disc (244).
        val fill = luma(stop, 12, 50)
        assertTrue("the stop circle must be dark, sampled luma $fill (the old white disc read 244)", fill in 38..62)
        // The square is an OUTLINE: its centre is the dark fill, its border is white ink.
        val centre = luma(stop, 49, 49)
        assertTrue("the stop square must be an outline, its centre is dark (luma $centre)", centre <= 70)
        // Ink bbox of the square: the owner's 33 px, 4 px stroke.
        var l = Int.MAX_VALUE
        var r = -1
        var top = Int.MAX_VALUE
        var bottom = -1
        for (y in 20 until 80) for (x in 20 until 80) if (luma(stop, x, y) >= 140) {
            if (x < l) l = x
            if (x > r) r = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        assertTrue("the outlined square ink was not found", r >= l)
        assertEquals("the stop square is 33 px wide", 33f, (r - l + 1).toFloat(), 2f)
        assertEquals("the stop square is 33 px tall", 33f, (bottom - top + 1).toFloat(), 2f)
        // The stroke: 4 px across the top edge, measured on the middle column.
        var stroke = 0
        val midX = (l + r) / 2
        for (y in top..bottom) if (luma(stop, midX, y) >= 140) stroke++
        // Two edges counted together (top + bottom): each stroke is 4 px.
        assertEquals("the square outline stroke is 4 px (top + bottom = 8 px on the middle column)", 8f, stroke.toFloat(), 3f)

        // ---- AFTER THE REPLY: Ask Gratis, mic and the white voice button return ---------------------
        waitForReplyDone()
        assertEquals("after the reply the placeholder is Ask Gratis again", "Ask Gratis", placeholderText())
        assertEquals("the stop circle is gone", 0, count("stop_stream"))
        compose.onNodeWithTag("mic_input").assertIsDisplayed()
        compose.onNodeWithTag("voice_mode").assertIsDisplayed()
        assertEquals("the send arrow is not there on an empty draft", 0, count("send_message"))
        assertEquals("the box is still the small one", 155f, boundsPx("composer_pill").height, 2f)
        assertEquals("the bar stays away: this chat has messages", 0, count("chat_bottom_dock"))
    }

    private fun placeholderText(): String {
        val node = compose.onNodeWithTag("composer_placeholder", useUnmergedTree = true).fetchSemanticsNode()
        val text = node.config.getOrNull(SemanticsProperties.Text)
        return text?.joinToString("") { it.text } ?: ""
    }
}
