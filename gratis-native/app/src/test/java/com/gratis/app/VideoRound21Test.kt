// ROUND 21 ITEM 6 (owner, 2026-12-30): VIDEO.
//
// THE BUGS:
//   1. a recorded clip was titled "Video" instead of its real file name (e.g. 20261230_114031.mp4);
//   2. while the player was loading, the preview drew the ring spinner AND the play button on top of
//      each other;
//   3. the video area was pure black until the player's first frame.
//
// FIX: the recorded clip is named yyyyMMdd_HHmmss.mp4 and attached under that name; the preview shows
// ONLY the spinner while loading (the play button exists only once the player is prepared); and the
// thumbnail (poster) is drawn over the black area until the first frame.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.PreviewAttachment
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

private var videoShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoRound21Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun poster(): ImageBitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF00CC66.toInt())
        return bmp.asImageBitmap()
    }

    private fun videoItem(name: String = "20261230_114031.mp4", withPoster: Boolean = true) = PreviewAttachment(
        id = "v1",
        kind = ComposerAttachmentKind.VIDEO,
        name = name,
        mimeType = "video/mp4",
        bytes = ByteArray(2048) { 2 },
        bitmap = if (withPoster) poster() else null,
        durationMs = 25_000L,
        durationLabel = "0:25",
        typeLabel = "Video",
    )

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "video-r21-${videoShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun advance(ms: Int) {
        var left = ms
        while (left > 0) {
            val d = minOf(16, left)
            compose.mainClock.advanceTimeBy(d.toLong())
            compose.waitForIdle()
            left -= d
        }
    }

    @Test
    fun whileLoadingTheFixedRectangleShowsBlackWithTheSpinnerAndNoPlayButton() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = videoItem(), onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        advance(360) // the 198 ms slide + player mount

        assertTrue("the loading spinner must be shown", exists("preview_spinner"))
        assertTrue("the play button must NOT be shown while loading", !exists("preview_play"))
        // ROUND 22 ITEM D1: while loading the ONE fixed 9:16 rectangle is black with the spinner
        // inside it; there is no edge-to-edge video and no thumbnail over the black.
        assertTrue("the fixed 9:16 video frame must exist while loading", exists("preview_video_frame"))
        assertTrue("no thumbnail may cover the black loading rectangle", !exists("preview_video_thumb"))
        val frame = bounds("preview_video_frame")
        assertTrue("the fixed frame is 9:16 inside the video area (left ${frame.left}, right ${frame.right})", frame.left > 25f && frame.right < 1055f)
        assertTrue("the fixed frame top is the video area top", kotlin.math.abs(frame.top - 302f) <= 2f)
        assertTrue("the fixed frame bottom is the video area bottom", kotlin.math.abs(frame.bottom - 2114f) <= 2f)

        // Pixels: the loading rectangle is black (the spinner is drawn over it).
        val shot = capture()
        val area = bounds("preview_video_area")
        val p = shot.getPixel((area.left + 40f).toInt(), (area.top + 60f).toInt())
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        assertTrue("the loading video area must be black (got r=$r g=$g b=$b)", r < 20 && g < 20 && b < 20)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun oncePreparedThePlayButtonReplacesTheSpinnerAndThePoster() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                        AttachmentPreviewOverlay(item = videoItem(), onDismiss = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        advance(360)
        assertTrue("the play button must be shown once prepared", exists("preview_play"))
        assertTrue("the spinner must be gone once prepared", !exists("preview_spinner"))
        assertTrue("the loading poster must be gone once prepared", !exists("preview_video_thumb"))
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aRecordedVideoIsTitledWithItsRealFileName() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = videoItem(name = "20261230_114031.mp4"), onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        advance(360)
        assertTrue(
            "the video header must show the real file name",
            compose.onAllNodesWithText("20261230_114031.mp4", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "the placeholder title 'Video' must not be shown",
            compose.onAllNodesWithText("Video", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        compose.mainClock.autoAdvance = true
    }
}
