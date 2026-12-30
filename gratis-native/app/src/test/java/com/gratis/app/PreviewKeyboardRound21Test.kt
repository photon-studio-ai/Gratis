// ROUND 21 ITEM 1 (owner, 2026-12-30): PREVIEW WITH KEYBOARD OPEN.
//
// THE BUG: tapping a file/video/image card composed the sheet at once and only cleared focus, so the
// sheet slid UNDER a keyboard that was still leaving, and keyboard pixels covered the preview.
//
// FIX: the keyboard is hidden FIRST (focus cleared + keyboard.hide in the tap), the preview is held
// until the live IME inset and its animation target are both 0, and only then is the sheet composed
// at the top of the activity window. Closing the preview never asks the keyboard to come back.
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ComposerKeyboardShowCountKey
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
class PreviewKeyboardRound21Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(0)
    private var hideRequests = 0
    private var contentSet = false

    private fun solid(color: Int): ImageBitmap {
        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return bmp.asImageBitmap()
    }

    private fun image(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.IMAGE, name = "$id.png", mimeType = "image/png",
        bytes = ByteArray(64) { 1 }, bitmap = solid(0xFFFF00FF.toInt()), typeLabel = "Image",
    )

    private fun video(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(64) { 2 }, typeLabel = "Video", durationMs = 25_000L, durationLabel = "0:25",
    )

    private fun file(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.FILE, name = "notes.md", mimeType = "text/markdown",
        bytes = "# hello".toByteArray(), typeLabel = "MD", textContent = "# hello",
    )

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun showCount(): Int =
        compose.onNodeWithTag("composer_surface", useUnmergedTree = true)
            .fetchSemanticsNode().config[ComposerKeyboardShowCountKey]

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        clearStore()
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = imeTarget.value,
                        attachmentStateOverride = pending,
                        previewKeyboardHideOverride = { hideRequests++ },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun advance(ms: Int, step: Int = 16) {
        var left = ms
        while (left > 0) {
            val d = minOf(step, left)
            compose.mainClock.advanceTimeBy(d.toLong())
            compose.waitForIdle()
            left -= d
        }
    }

    private fun openKeyboardAndSettle() {
        compose.runOnUiThread {
            ime.value = 832
            imeTarget.value = 832
        }
        compose.waitForIdle()
        advance(200)
    }

    private fun hideKeyboard() {
        compose.runOnUiThread {
            ime.value = 0
            imeTarget.value = 0
        }
        compose.waitForIdle()
    }

    private fun waitFor(tag: String, present: Boolean, maxMs: Int = 600) {
        var waited = 0
        while (waited < maxMs && exists(tag) != present) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            waited += 16
        }
        assertEquals("$tag present=$present after ${waited}ms", present, exists(tag))
    }

    private fun closePreview(tag: String) {
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        waitFor(tag, present = false, maxMs = 800)
    }

    @Test
    fun fileVideoAndImagePreviewsWaitForTheKeyboardAndKeepItClosedAfter() {
        setScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        val showsBefore = showCount()

        // ---- IMAGE: the 60 ms press circle delays openPreview; then the hide is requested at once. ----
        compose.runOnUiThread { pending.value = listOf(image("img")) }
        compose.waitForIdle()
        advance(200)
        val imageBaseTop = boundsPx("composer_pill").top
        openKeyboardAndSettle()
        assertTrue("keyboard lifts the box", boundsPx("composer_pill").top < imageBaseTop - 300f)
        hideRequests = 0
        compose.onNodeWithTag("attachment_tile_img", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(16)
        assertTrue("press circle shows first", exists("preview_press_circle"))
        assertTrue("no preview before the press circle ends", !exists("preview_overlay"))
        advance(64)
        assertEquals("image tap requests the keyboard hide once", 1, hideRequests)
        assertTrue("no image preview while the keyboard is still open", !exists("preview_overlay"))

        hideKeyboard()
        waitFor("preview_overlay", present = true)
        assertTrue("the image preview shows once the keyboard is gone", exists("preview_image"))
        assertEquals("the composer is at its keyboard-closed place when the preview appears", imageBaseTop, boundsPx("composer_pill").top, 2f)
        closePreview("preview_overlay")
        assertEquals("closing the image preview requests no keyboard action", 1, hideRequests)
        assertEquals("closing the image preview does not reopen the keyboard", showsBefore, showCount())
        assertEquals("the composer stays at its keyboard-closed place", imageBaseTop, boundsPx("composer_pill").top, 2f)

        // ---- FILE ----
        compose.runOnUiThread { pending.value = listOf(file("doc")) }
        compose.waitForIdle()
        advance(200)
        val fileBaseTop = boundsPx("composer_pill").top
        openKeyboardAndSettle()
        hideRequests = 0
        compose.onNodeWithTag("attachment_tile_doc", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(16)
        assertEquals("file tap requests the keyboard hide at once", 1, hideRequests)
        assertTrue("no file preview while the keyboard is still open", !exists("preview_file_page"))
        hideKeyboard()
        waitFor("preview_file_page", present = true)
        // The sheet begins its 198 ms slide at 10 %; let it settle before reading its resting top.
        advance(260)
        assertEquals("file preview waits for IME=0 and then sits at top y=132", 132f, boundsPx("preview_file_page").top, 2f)
        assertEquals("the composer is at its keyboard-closed place when the file preview appears", fileBaseTop, boundsPx("composer_pill").top, 2f)
        closePreview("preview_file_page")
        assertEquals("closing the file preview requests no keyboard action", 1, hideRequests)
        assertEquals("closing the file preview does not reopen the keyboard", showsBefore, showCount())
        assertEquals("the composer stays at its keyboard-closed place", fileBaseTop, boundsPx("composer_pill").top, 2f)

        // ---- VIDEO ----
        compose.runOnUiThread { pending.value = listOf(video("vid")) }
        compose.waitForIdle()
        advance(200)
        val videoBaseTop = boundsPx("composer_pill").top
        openKeyboardAndSettle()
        hideRequests = 0
        compose.onNodeWithTag("attachment_tile_vid", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(16)
        assertEquals("video tap requests the keyboard hide at once", 1, hideRequests)
        assertTrue("no video preview while the keyboard is still open", !exists("preview_video_page"))
        hideKeyboard()
        waitFor("preview_video_page", present = true)
        closePreview("preview_video_page")
        assertEquals("closing the video preview requests no keyboard action", 1, hideRequests)
        assertEquals("closing the video preview does not reopen the keyboard", showsBefore, showCount())
        assertEquals("the composer stays at its keyboard-closed place", videoBaseTop, boundsPx("composer_pill").top, 2f)
        compose.mainClock.autoAdvance = true
    }
}
