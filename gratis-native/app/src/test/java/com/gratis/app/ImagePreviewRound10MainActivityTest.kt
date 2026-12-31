// ROUND 10 ITEM 3 (owner, 2026-12-25): TAP TO HIDE/SHOW ON THE REAL ACTIVITY + STATUS BAR + CHAT.
//
// This is the end-to-end proof on MainActivity's top-level image host:
//   - the preview opens with everything shown and the status bar shown;
//   - one tap anywhere hides the name/pencil/X/both shadings AND the Android status bar (the status-bar
//     controller call is recorded by PreviewSystemBars; the real call is the same function);
//   - the image does NOT move or resize when the status bar hides/shows (bounds + a mid-image pixel);
//   - hidden buttons take no taps: tapping where the X was SHOWS the chrome instead of closing;
//   - taps never reach the chat: tapping where the composer's + button sits toggles the chrome and does NOT
//     open the add-to-chat sheet or focus the composer;
//   - Back while hidden closes the preview and restores the status bar;
//   - reopening always opens with everything shown again.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatMessageAttachment
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.PreviewChromeHiddenKey
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var mainRound10Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound10MainActivityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
        PreviewSystemBars.lastStatusBarHidden = null
    }

    private fun bandBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(1080 * 2400)
        for (y in 0 until 2400) {
            val colour = when {
                y < 200 -> 0xFF00FFFF.toInt()
                y < 2200 -> 0xFF0000FF.toInt()
                else -> 0xFF00FF00.toInt()
            }
            for (x in 0 until 1080) pixels[y * 1080 + x] = colour
        }
        bmp.setPixels(pixels, 0, 1080, 0, 0, 1080, 2400)
        return bmp
    }

    private fun pngBytes(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    /** Seeds one chat with a 1080x2400 image attachment and a reply. Returns the chat id. */
    private fun seedImageChat(): String {
        val repository = ChatRepository(context)
        val chat = repository.create()
        val store = ChatAttachmentStore(context)
        val bytes = pngBytes(bandBitmap())
        val path = store.saveAny(chat.id, "img", bytes, "image/png", "bands.png")
        val attachments = listOf(
            ChatMessageAttachment(
                path = path,
                mimeType = "image/png",
                kind = ChatMessageAttachment.KIND_IMAGE,
                name = "bands.png",
                sizeBytes = bytes.size.toLong(),
            )
        )
        repository.addMessage(chat.id, "user", "look at this", attachments = attachments)
        repository.addMessage(chat.id, "assistant", "A reply that stays behind the preview.")
        return chat.id
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun count(tag: String): Int =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun chromeHidden(): Boolean =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewChromeHiddenKey]

    private fun chromeAlpha(): Float =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[com.gratis.app.ui.PreviewChromeAlphaKey]

    private fun step() {
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
    }

    private fun advance(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun waitUntil(label: String, frames: Int = 80, cond: () -> Boolean) {
        var ok = cond()
        var i = 0
        while (!ok && i < frames) {
            i++
            step()
            ok = cond()
        }
        assertTrue("$label (waited $i frames)", ok)
    }

    private fun tapAt(x: Float, y: Float) {
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .performTouchInput { click(Offset(x, y)) }
        compose.waitForIdle()
    }

    private fun capture(label: String): Bitmap {
        val file = File(compose.activity.cacheDir, "r10-main-$label-${mainRound10Shot++}.png")
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture $label was not written" }
    }

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    private fun composerFocused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    @Test
    fun tappingThePreviewTogglesTheChromeStatusBarAndNeverTouchesTheChat() {
        clearStore()
        seedImageChat()

        // Launch home is already composed. Open the drawer, create one new chat (bumps the chat list's
        // revision), then open our seeded chat (second most recent).
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        advance(400)
        compose.onNodeWithTag("drawer_new_chat").performClick()
        compose.waitForIdle()
        advance(500)
        compose.onNodeWithTag("menu_button").performClick()
        compose.waitForIdle()
        advance(400)
        compose.onNodeWithTag("drawer_recent_1").performClick()
        compose.waitForIdle()
        advance(500)
        waitUntil("the seeded chat's image attachment must be on screen", 80) { exists("message_attachment_0") }
        assertTrue("the composer's + button must exist before the preview opens", exists("attach_file"))
        val plus = bounds("attach_file")
        val plusX = plus.center.x
        val plusY = plus.center.y
        assertTrue("the composer's + button sits in the lower part of the screen (y=$plusY)", plusY > 1800f)

        // Open the image preview from the sent attachment thumbnail.
        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(80)
        advance(200)
        waitUntil("the image preview must open", 40) { exists("preview_overlay") && chromeAlpha() >= 0.99f }

        // Opens with everything shown and the status bar shown.
        assertTrue("the preview opens with its header shown", exists("preview_header"))
        assertTrue("the preview opens with the name/pencil/X", exists("preview_name") && exists("preview_edit") && exists("preview_close"))
        assertEquals("the preview opens with chrome shown", false, chromeHidden())
        assertEquals("the preview opens with the status bar shown", false, PreviewSystemBars.lastStatusBarHidden)
        // ROUND 22 ITEM B1: the black overlay covers the full window: the navigation-bar strip is
        // opaque black for the whole preview, so the chat's bottom bar cannot show through under it.
        assertEquals(
            "the preview paints the navigation bar black",
            android.graphics.Color.BLACK,
            compose.activity.window.navigationBarColor,
        )

        val imageBefore = bounds("preview_image")
        near("image fills the window (left)", 0f, imageBefore.left, 1f)
        near("image fills the window (top)", 0f, imageBefore.top, 1f)
        near("image width", 1080f, imageBefore.width, 1f)
        near("image height", 2400f, imageBefore.height, 1f)

        // Switch to a held clock for the tap choreography.
        compose.mainClock.autoAdvance = false

        // ---- TAP ANYWHERE (middle of the image) HIDES ------------------------------------------
        tapAt(540f, 1200f)
        waitUntil("one tap must hide the chrome", 100) { chromeHidden() }
        waitUntil("the chrome hide fade must finish", 30) { !exists("preview_header") && chromeAlpha() <= 0.002f }
        assertEquals("hiding the chrome must hide the Android status bar", true, PreviewSystemBars.lastStatusBarHidden)
        assertTrue("hidden: name/pencil/X are gone", !exists("preview_name") && !exists("preview_edit") && !exists("preview_close"))
        assertTrue("hidden: the preview stays open", exists("preview_overlay"))

        // The image did not move or resize when the chrome/status bar hid: bounds and a mid-image pixel.
        val imageHidden = bounds("preview_image")
        near("image left while hidden", imageBefore.left, imageHidden.left, 0.6f)
        near("image top while hidden", imageBefore.top, imageHidden.top, 0.6f)
        near("image width while hidden", imageBefore.width, imageHidden.width, 0.6f)
        near("image height while hidden", imageBefore.height, imageHidden.height, 0.6f)
        val hiddenShot = capture("hidden")
        val midHidden = hiddenShot.getPixel(30, 1200)
        assertTrue("hidden: the middle blue image is unchanged (was ${b(midHidden)})", b(midHidden) >= 240 && r(midHidden) <= 10 && g(midHidden) <= 10)
        val topHidden = hiddenShot.getPixel(30, 60)
        assertTrue(
            "hidden: the top must be the UNSHADED cyan image (was ${r(topHidden)},${g(topHidden)},${b(topHidden)})",
            r(topHidden) <= 30 && g(topHidden) >= 200 && b(topHidden) >= 200
        )
        val bottomHidden = hiddenShot.getPixel(30, 2380)
        assertTrue(
            "hidden: the bottom must be the UNSHADED green image (was ${r(bottomHidden)},${g(bottomHidden)},${b(bottomHidden)})",
            g(bottomHidden) >= 200 && b(bottomHidden) <= 30
        )

        // ---- HIDDEN BUTTONS TAKE NO TAPS: tapping the X position SHOWS, never closes ---------------
        tapAt(976f, 165f)
        waitUntil("tapping the hidden X area must show the chrome", 100) { !chromeHidden() }
        waitUntil("the chrome show fade must finish", 30) { chromeAlpha() >= 0.999f && exists("preview_header") }
        assertEquals("showing the chrome must restore the Android status bar", false, PreviewSystemBars.lastStatusBarHidden)
        assertTrue("the hidden X must not have closed the preview", exists("preview_overlay"))
        val shownShot = capture("shown")
        val topShown = shownShot.getPixel(30, 60)
        assertTrue(
            "shown: the top is shaded again (~77), was (${r(topShown)},${g(topShown)},${b(topShown)})",
            r(topShown) <= 40 && g(topShown) in 50..115 && b(topShown) in 50..115
        )

        // ---- TAPS NEVER REACH THE CHAT: tapping the composer's + position toggles the chrome -------
        tapAt(540f, 1200f) // hide
        waitUntil("second tap hides again", 100) { chromeHidden() }
        waitUntil("second hide fade finishes", 30) { !exists("preview_header") }
        tapAt(plusX, plusY) // where the chat's + button is, behind the preview
        waitUntil("a tap on the + position toggles the chrome, not the chat", 100) { !chromeHidden() }
        waitUntil("show fade finishes after the + tap", 30) { exists("preview_header") }
        assertEquals("the + tap must not open the add-to-chat sheet", 0, count("add_menu_sheet"))
        assertTrue("the + tap must not focus the composer", !composerFocused())
        assertEquals("the + tap must not open message actions", 0, count("message_action_bar"))
        assertTrue("the preview stays open after the + tap", exists("preview_overlay"))

        // ---- BACK WHILE HIDDEN closes the preview and restores the status bar ----------------------
        tapAt(540f, 1200f) // hide
        waitUntil("third tap hides the chrome", 100) { chromeHidden() }
        waitUntil("third hide fade finishes", 30) { !exists("preview_header") }
        assertEquals("hidden before Back", true, PreviewSystemBars.lastStatusBarHidden)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        // The status bar must be requested visible as soon as the close starts, while still hidden.
        waitUntil("Back while hidden must restore the status bar", 20) { PreviewSystemBars.lastStatusBarHidden == false }
        waitUntil("the preview must close after Back", 30) { !exists("preview_overlay") }
        assertEquals("after Back the status bar is visible", false, PreviewSystemBars.lastStatusBarHidden)

        // ---- REOPENING ALWAYS SHOWS EVERYTHING AGAIN ---------------------------------------------
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(80)
        advance(200)
        waitUntil("the preview must reopen", 40) { exists("preview_overlay") && chromeAlpha() >= 0.99f }
        assertTrue("reopened: the chrome is shown again", exists("preview_header") && exists("preview_close"))
        assertEquals("reopened: chrome hidden flag is false", false, chromeHidden())
        assertEquals("reopened: status bar is shown", false, PreviewSystemBars.lastStatusBarHidden)

        // Close with X while shown; the status bar stays visible.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        advance(300)
        assertTrue("the preview must close with X", !exists("preview_overlay"))
        assertEquals("after closing with X the status bar is visible", false, PreviewSystemBars.lastStatusBarHidden)
        // ROUND 22 ITEM B1: the normal navigation-bar colour comes back when the preview closes.
        assertTrue(
            "the navigation bar colour is restored after the preview closes",
            compose.activity.window.navigationBarColor != android.graphics.Color.BLACK,
        )
        assertTrue("the chat is visible again", exists("message_attachment_0"))
    }
}
