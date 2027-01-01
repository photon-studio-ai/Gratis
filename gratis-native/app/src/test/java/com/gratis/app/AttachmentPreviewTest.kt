// ROUND 5 ITEM 4 (owner, 2026-12-24): EACH PREVIEW OPENS AND CLOSES, AND THE TIMED MOTION.
//
// Rendered directly (the overlay is a full-screen Dialog, so its own root is the 1080 x 2400 screen). The
// harness removes the overlay when onDismiss fires, exactly as ChatScreen does.
//   IMAGE: full-screen black cross-fade-in 100 ms (whole preview), name top-left, pencil + X top-right,
//          "Coming soon" from the pencil, pinch/double-tap zoom (round 6; was 200 ms in round 5).
//   VIDEO (ROUND 11 ITEM 4): an in-window, fully opaque sheet from y=126 to y=2400 that slides up and
//          down in 200 ms, opens PAUSED; header X / name / share; play/pause + time pill
//          ("00:00 / 00:25") + fullscreen + orange seek over the video; Download at x 333..747.
//   FILE:  the locked round-5 page with the text content (or the name and type) and Download.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAlphaKey
import com.gratis.app.ui.PreviewFillArgbKey
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewPlayingKey
import com.gratis.app.ui.formatClock
import com.gratis.app.ui.formatTotal
import com.gratis.app.ui.LocalPreviewVideoPrepared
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
class AttachmentPreviewTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private var dismissed = 0

    private fun bitmap(): ImageBitmap {
        val bmp = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF5588CC.toInt())
        return bmp.asImageBitmap()
    }

    private fun imageItem() = PreviewAttachment(
        id = "i1", kind = ComposerAttachmentKind.IMAGE, name = "photo.jpg", mimeType = "image/jpeg",
        bitmap = bitmap(), bytes = ByteArray(16) { 1 },
    )

    private fun videoItem(ready: Boolean = true) = PreviewAttachment(
        id = "v1", kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(128) { 2 }, durationMs = 25_000L, durationLabel = "0:25", typeLabel = "Video",
    )

    private fun textFileItem() = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = "notes.txt", mimeType = "text/plain",
        bytes = "hello from notes".toByteArray(), typeLabel = "TXT", textContent = "hello from notes",
    )

    private fun binaryFileItem() = PreviewAttachment(
        id = "f2", kind = ComposerAttachmentKind.FILE, name = "report.pdf", mimeType = "application/pdf",
        bytes = ByteArray(2048) { 3 }, typeLabel = "PDF",
    )

    private fun render(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened.value) {
                        AttachmentPreviewOverlay(item = item, onDismiss = {
                            opened.value = false
                            dismissed++
                        })
                    }
                }
            
                }}
        }
        compose.waitForIdle()
    }

    private fun pressBack() {
        // ROUND 8: the image preview is an in-window overlay (no Dialog), so Back goes through the
        // ACTIVITY dispatcher; video/file previews still use a Dialog, so support both.
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        compose.runOnUiThread {
            if (dialog != null) {
                val owner = dialog as? androidx.activity.OnBackPressedDispatcherOwner
                if (owner != null) owner.onBackPressedDispatcher.onBackPressed() else dialog.onBackPressed()
            } else {
                compose.activity.onBackPressedDispatcher.onBackPressed()
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun anImagePreviewOpensWithItsChromeShowsComingSoonAndCloses() {
        dismissed = 0
        render(imageItem())

        assertTrue("the overlay must be shown", exists("preview_overlay"))
        assertTrue("the image must be shown", exists("preview_image"))
        assertTrue("the file name must be shown", exists("preview_name"))
        compose.onNodeWithText("photo.jpg", useUnmergedTree = true).assertExists()
        assertTrue("the pencil must be shown", exists("preview_edit"))
        assertTrue("the X must be shown", exists("preview_close"))
        assertTrue("Coming soon must not show before the pencil is tapped", !exists("preview_coming_soon"))

        compose.onNodeWithTag("preview_edit", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("the pencil must show Coming soon", exists("preview_coming_soon"))
        compose.onNodeWithText("Coming soon", useUnmergedTree = true).assertExists()

        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("X closes the preview once", 1, dismissed)
        assertTrue("the overlay must be gone", !exists("preview_overlay"))
    }

    @Test
    fun theImageFadesInOver100Ms() {
        // ROUND 6: the alpha is published on the overlay node and is now ONE alpha for the whole preview
        // (black + image + header). It is linear over 100 ms: ~96 % at the 96 ms frame, fully opaque on
        // the first frame at/after 100 ms. (Round 5's 200 ms value is replaced by the owner's 100 ms.)
        compose.mainClock.autoAdvance = false
        render(imageItem())
        compose.waitForIdle()
        fun alpha(): Float =
            compose.onNodeWithTag("preview_overlay", useUnmergedTree = true).fetchSemanticsNode().config[PreviewAlphaKey]
        val a0 = alpha()
        assertTrue("the image preview starts transparent (alpha $a0)", a0 < 0.05f)
        // On the 16 ms test frame the 100 ms tween starts on the first frame (t=16) and reaches 1 on the
        // first frame at/after 100 ms: 96 ms -> 0.80, 112 ms -> 0.96, 128 ms -> 1.00.
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        val mid = alpha()
        assertTrue("the 100 ms open fade is 80 % done at 96 ms (alpha $mid)", mid in 0.70f..0.90f)
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        val a112 = alpha()
        assertTrue("the 100 ms open fade is 96 % done at 112 ms (alpha $a112)", a112 in 0.88f..0.999f)
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        val a1 = alpha()
        assertTrue("the image preview must be fully opaque on the first frame at/after 100 ms (alpha $a1)", a1 >= 0.99f)
        val fill = compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewFillArgbKey]
        assertTrue(
            "the image and header must be inside the SAME fade: the root fill is #000000 (${Integer.toHexString(fill)})",
            fill == android.graphics.Color.BLACK
        )
    }

    @Test
    fun aVideoPreviewShowsItsControlsPlaysAndCloses() {
        dismissed = 0
        // The white ring spinner is an endless animation while the player is loading: hold the clock, so
        // waitForIdle does not wait for an animation that never ends in a JVM sandbox.
        compose.mainClock.autoAdvance = false
        render(videoItem(ready = true))
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()

        assertTrue("the video page must be shown", exists("preview_video_page"))
        compose.onNodeWithText("clip.mp4", useUnmergedTree = true).assertExists()
        assertTrue("X must be shown", exists("preview_close"))
        assertTrue("share must be shown", exists("preview_share"))
        assertTrue("the play/pause circle must be shown", exists("preview_play"))
        assertTrue("the time pill must be shown", exists("preview_time"))
        assertTrue("fullscreen must be shown", exists("preview_fullscreen"))
        assertTrue("the seek bar must be shown", exists("preview_seek"))
        assertTrue("Download must be shown", exists("preview_download"))
        compose.onNodeWithText("Download", useUnmergedTree = true).assertExists()
        // The time pill reads "00:00 / 00:25".
        val timeTexts = compose.onAllNodesWithTag("preview_time", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("the time pill must exist", timeTexts.isNotEmpty())
        compose.onNodeWithText("00:00 / 00:25", useUnmergedTree = true).assertExists()

        // ROUND 11 ITEM 4: the video OPENS PAUSED; the play button is what starts it.
        val before = compose.onNodeWithTag("preview_play", useUnmergedTree = true).fetchSemanticsNode().config[PreviewPlayingKey]
        assertTrue("the video must open paused (no autoplay)", !before)
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        // autoAdvance is off in this test: let the click's state change land on the next frame.
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val after = compose.onNodeWithTag("preview_play", useUnmergedTree = true).fetchSemanticsNode().config[PreviewPlayingKey]
        assertTrue("the play/pause button must toggle (before $before, after $after)", before != after)

        // X closes with the 200 ms slide-down.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("X closes the video preview once", 1, dismissed)
        assertTrue("the overlay must be gone", !exists("preview_video_page"))
    }

    @Test
    fun theVideoSheetSlidesUpAndDownIn200Ms() {
        dismissed = 0
        compose.mainClock.autoAdvance = false
        render(videoItem())
        compose.waitForIdle()
        // ROUND 11 ITEM 4: a bottom-anchored sheet of height 2274 px (top y=126): at the start its top
        // is at the screen bottom (2400); it slides to 126 over 200 ms (no see-through fade).
        val top0 = boundsPx("preview_video_page").top
        assertTrue("the video sheet starts at/below the screen bottom (top $top0)", top0 >= 2388f)
        compose.mainClock.advanceTimeBy(96)
        compose.waitForIdle()
        val mid = boundsPx("preview_video_page").top
        assertTrue("the sheet is sliding up at ~100 ms (top $mid)", mid > 130f && mid < 2300f)
        compose.mainClock.advanceTimeBy(160)
        compose.waitForIdle()
        val end = boundsPx("preview_video_page").top
        assertNear("the sheet settles at y=126 after 200 ms", 126f, end, 2f)

        // Close: the sheet slides fully down in 200 ms and onDismiss fires after it.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(160)
        compose.waitForIdle()
        assertTrue("at 160 ms the sheet is still sliding down", exists("preview_video_page"))
        assertEquals("the preview must not be dismissed before its 200 ms slide", 0, dismissed)
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        assertEquals("the video preview must be dismissed after its 200 ms slide-down", 1, dismissed)
        assertTrue("the overlay must be gone", !exists("preview_overlay"))
    }

    @Test
    fun aTextFilePreviewIsASheetAt132WithRenderedMarkdownACodeToggleAndCopy() {
        // ROUND 16 ITEM C (owner, 2026-12-28): sheet top y=132; X left; name centred on 2 lines; the
        // code/rendered toggle and copy at right; markdown rendered by default, scrolls, bottom fade.
        dismissed = 0
        render(textFileItem())
        assertTrue("the file page must be shown", exists("preview_file_page"))
        assertNear("file sheet top y=132", 132f, boundsPx("preview_file_page").top, 2f)
        compose.onNodeWithTag("preview_file_content_markdown", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("hello from notes", useUnmergedTree = true).assertExists()
        assertTrue("X must be shown", exists("preview_close"))
        // ROUND 18 ITEM 3: the Code Render pill is one </> icon (preview_code_toggle) at 843, 235.
        assertTrue("the </> code toggle must be shown for a text file", exists("preview_code_toggle"))
        assertTrue("copy must be shown for a text file", exists("preview_copy"))
        // ROUND 17 ITEM 3: the Download button is gone (the reference has none) and the sheet covers to
        // the bottom of the screen.
        assertTrue("the file sheet must NOT have a Download button", !exists("preview_download"))
        assertTrue("the bottom fade must be there", exists("preview_file_fade"))
        assertNear("file sheet bottom reaches the screen bottom", 2400f, boundsPx("preview_file_page").bottom, 1f)
        // Switch to Code: the raw text is shown in the code view.
        compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("preview_file_content", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("hello from notes", useUnmergedTree = true).assertExists()
        // ROUND 22 ITEM A2 (owner, 2026-12-31): the two-line title block is centred on x=474 (was
        // 490): box 164..784, 620 px wide.
        val name = boundsPx("preview_name")
        assertNear("file name centre x", 474f, name.center.x, 3f)
        // The code toggle is the </> icon with its centre at (843, 235) and the copy at (980, 235).
        assertNear("</> icon centre x", 843f, boundsPx("preview_code_toggle").center.x, 2f)
        assertNear("</> icon centre y", 235f, boundsPx("preview_code_toggle").center.y, 2f)
        assertNear("copy icon centre x", 980f, boundsPx("preview_copy").center.x, 2f)
        assertNear("copy icon centre y", 235f, boundsPx("preview_copy").center.y, 2f)

        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("X closes the file preview once", 1, dismissed)
        assertTrue("the overlay must be gone", !exists("preview_file_page"))
    }

    @Test
    fun aBinaryFilePreviewShowsNameTypeAndSizeWithoutTheToggle() {
        render(binaryFileItem())
        assertTrue("the file page must be shown", exists("preview_file_page"))
        assertNear("file sheet top y=132", 132f, boundsPx("preview_file_page").top, 2f)
        compose.onNodeWithTag("preview_file_name", useUnmergedTree = true).assertExists()
        // The name appears twice (header + body), so look for at least one node with that text.
        assertTrue(
            "the body must show the file name",
            compose.onAllNodesWithText("report.pdf", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
        compose.onNodeWithTag("preview_file_type", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("PDF", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("preview_file_content", useUnmergedTree = true).assertDoesNotExist()
        // ROUND 16 ITEM C: only text files have the code/rendered toggle and copy.
        assertTrue("a binary file must hide the </> code toggle", !exists("preview_code_toggle"))
        assertTrue("a binary file must hide copy", !exists("preview_copy"))
        // ROUND 17 ITEM 3: no Download button, and the sheet reaches the screen bottom.
        assertTrue("the file sheet must NOT have a Download button", !exists("preview_download"))
        assertNear("file sheet bottom reaches the screen bottom", 2400f, boundsPx("preview_file_page").bottom, 1f)
    }

    @Test
    fun backClosesEveryPreview() {
        dismissed = 0
        render(imageItem())
        pressBack()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("Back closes the image preview", 1, dismissed)
        assertTrue("the overlay must be gone", !exists("preview_overlay"))
    }

    @Test
    fun theTimeHelpersFormatTheOwnersPill() {
        assertEquals("00:00", formatClock(0))
        assertEquals("00:25", formatClock(25_000))
        assertEquals("01:05", formatClock(65_000))
        assertEquals("00:30", formatTotal(0, "0:30"))
        assertEquals("00:25", formatTotal(25_000, "0:25"))
        assertEquals("00:00", formatTotal(0, null))
    }
}
