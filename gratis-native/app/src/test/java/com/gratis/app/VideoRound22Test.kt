// ROUND 22 (owner, 2026-12-31): VIDEO PREVIEW.
//   D1  ONE fixed 9:16 rectangle (~30 px side margins) from the first frame of the slide-up, the same
//       in the playing state; while loading it is black with the spinner inside it; no size jump.
//   D2  a drag on the header OR the video moves the whole sheet (header + video + controls) as one
//       layer; the video keeps playing; a short drag springs back; a long drag / fast swipe closes;
//       taps still work.
//   D3  the Download button stays at its screen place and fades out when a drag starts, fading back
//       in on a spring-back.
//   D4  the controls (play/pause, time, fullscreen, seek) fade out 3 s after playback starts; a tap on
//       the video shows them again with a light dark overlay; while paused they stay visible.
//   D5  X closes with a fast slide down (~150 ms) — covered in VideoPreviewRound11Test.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewPlayingKey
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

private var video22Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoRound22Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private val dismissed = mutableStateOf(0)
    private val closeReason = mutableStateOf("")

    private fun poster(): ImageBitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF00CC66.toInt())
        return bmp.asImageBitmap()
    }

    private fun videoItem() = PreviewAttachment(
        id = "v1",
        kind = ComposerAttachmentKind.VIDEO,
        name = "clip.mp4",
        mimeType = "video/mp4",
        bytes = ByteArray(2048) { 2 },
        bitmap = poster(),
        durationMs = 25_000L,
        durationLabel = "0:25",
        typeLabel = "Video",
    )

    private fun render() {
        opened.value = true
        dismissed.value = 0
        closeReason.value = ""
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                        // ROUND 22 CI FIX: the production host removes the overlay when onDismiss fires
                        // (ImagePreviewHostOverlay keeps `item` in state and clears it). The harness must
                        // do the same, otherwise `preview_overlay` can never disappear and the long-drag
                        // close assertion reads the stale composable instead of the dismissed state.
                        if (opened.value) {
                            AttachmentPreviewOverlay(
                                item = videoItem(),
                                onDismiss = {
                                    opened.value = false
                                    dismissed.value++
                                },
                                onCloseReason = { closeReason.value = it },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun playing(): Boolean =
        compose.onNodeWithTag("preview_play", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPlayingKey]

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "video-r22-${video22Shot++}.png")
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
    fun theVideoAreaHasOneFixed9by16RectangleFromTheFirstSlideFrame() {
        compose.mainClock.autoAdvance = false
        render()
        // First frame of the slide-up: the fixed rectangle already exists at its final size/place.
        val early = bounds("preview_video_frame")
        advance(32)
        val early2 = bounds("preview_video_frame")
        advance(400)
        val rest = bounds("preview_video_frame")

        assertEquals("the frame width never changes", early.width, rest.width, 0.5f)
        assertEquals("the frame height never changes", early.height, rest.height, 0.5f)
        assertEquals("the frame left never changes", early.left, rest.left, 0.5f)
        assertEquals("the frame left stays fixed on the second frame too", early2.left, rest.left, 0.5f)
        assertEquals("the frame is 9:16", 9f / 16f, rest.width / rest.height, 0.005f)
        assertEquals("about 30 px black margin on the left", 30.375f, rest.left, 1f)
        assertEquals("about 30 px black margin on the right", 1049.625f, rest.right, 1f)
        assertEquals("frame top is the video area top (302)", 302f, rest.top, 2f)
        assertEquals("frame bottom is the video area bottom (2114)", 2114f, rest.bottom, 2f)
        compose.mainClock.autoAdvance = true
    }

    // ROUND 23 PART 2 (owner, 2026-01-02): "The sheet moves only for a new finger drag that starts at
    // the text top, or on the header." The video sheet has no text, so ONLY a header drag moves it;
    // a drag on the video area must not move the sheet at all.
    @Test
    fun draggingTheHeaderMovesTheWholeSheetWhileItKeepsPlayingAndTheVideoAreaDragDoesNot() {
        compose.mainClock.autoAdvance = false
        render()
        advance(400)
        val restTop = bounds("preview_video_page").top
        assertEquals("resting sheet top y=126", 126f, restTop, 2f)
        val headerOffset = bounds("preview_video_header").top - restTop
        val areaOffset = bounds("preview_video_area").top - restTop

        // Start playback.
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(100)
        assertTrue("the video must be playing", playing())

        // Drag DOWN on the HEADER and hold the finger at +240 px.
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 120f), delayMillis = 50)
            moveBy(Offset(0f, 120f), delayMillis = 50)
            advanceEventTime(400)
        }
        compose.waitForIdle()
        advance(100)
        val draggedTop = bounds("preview_video_page").top
        println("D2 header drag: sheet top $draggedTop (rest $restTop)")
        assertTrue("the header drag moves the sheet down (top $draggedTop)", draggedTop in restTop + 200f..restTop + 280f)
        assertEquals("the header moves with the sheet", draggedTop, bounds("preview_video_header").top, 2f)
        assertEquals("the video area moves with the sheet", draggedTop + areaOffset, bounds("preview_video_area").top, 2f)
        assertEquals("the header keeps its offset from the sheet top", headerOffset, bounds("preview_video_header").top - draggedTop, 1f)
        assertEquals("the video area keeps its offset from the sheet top", areaOffset, bounds("preview_video_area").top - draggedTop, 1f)
        assertTrue("the video keeps playing during the drag", playing())

        // Release: a short drag springs back to y=126.
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        advance(500)
        assertEquals("a short drag springs back to y=126", 126f, bounds("preview_video_page").top, 2f)
        assertTrue("the video is still playing after the spring back", playing())

        // ROUND 23 PART 2: a drag on the VIDEO AREA (not the header) must NOT move the sheet.
        compose.onNodeWithTag("preview_video_frame", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, 300f))
            moveBy(Offset(0f, 120f), delayMillis = 50)
            moveBy(Offset(0f, 120f), delayMillis = 50)
            advanceEventTime(400)
        }
        compose.waitForIdle()
        advance(100)
        val videoDragTop = bounds("preview_video_page").top
        println("D2 video drag: sheet top $videoDragTop (rest $restTop)")
        assertEquals("a drag on the video area does NOT move the sheet", restTop, videoDragTop, 2f)
        assertEquals("the video area stays where it is", restTop + areaOffset, bounds("preview_video_area").top, 2f)
        assertTrue("the video keeps playing during the video-area drag", playing())
        compose.onNodeWithTag("preview_video_frame", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        advance(500)
        assertEquals("the sheet is still at y=126 after the video-area drag", 126f, bounds("preview_video_page").top, 2f)

        // A long drag down (or a fast swipe) closes the preview.
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 600f), delayMillis = 16)
            moveBy(Offset(0f, 700f), delayMillis = 16)
            up()
        }
        compose.waitForIdle()
        advance(400)
        assertTrue("a long drag closes the preview", !exists("preview_overlay"))
        assertEquals("the preview is dismissed once", 1, dismissed.value)
        assertEquals("the drag-close reports the DRAG reason", "DRAG", closeReason.value)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun theDownloadButtonStaysInPlaceAndFadesOutDuringADragThenBackIn() {
        compose.mainClock.autoAdvance = false
        render()
        advance(400)
        val rest = bounds("preview_download")
        assertEquals("Download left x=333", 333f, rest.left, 2f)
        assertEquals("Download top y=2159", 2159f, rest.top, 2f)
        val before = capture()
        assertEquals(
            "the Download button is its grey #2A2A2A before the drag",
            0x2A2A2A, before.getPixel(360, 2235) and 0xFFFFFF,
        )

        // Drag the header down 240 px and hold.
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 120f), delayMillis = 50)
            moveBy(Offset(0f, 120f), delayMillis = 50)
            advanceEventTime(400)
        }
        compose.waitForIdle()
        advance(200)
        assertEquals("the Download button keeps its screen top during the drag", 2159f, bounds("preview_download").top, 2f)
        assertEquals("the Download button keeps its screen left during the drag", 333f, bounds("preview_download").left, 2f)
        val during = capture()
        val duringPixel = during.getPixel(360, 2235) and 0xFFFFFF
        assertTrue(
            "the Download button must have faded out during the drag (pixel ${Integer.toHexString(duringPixel)})",
            duringPixel != 0x2A2A2A,
        )

        // Release: the sheet springs back and the button fades back in.
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        advance(600)
        val after = capture()
        assertEquals(
            "the Download button fades back in after the spring back",
            0x2A2A2A, after.getPixel(360, 2235) and 0xFFFFFF,
        )
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun controlsFadeAfter3sOfPlaybackATapShowsThemWithTheOverlayAndPauseKeepsThem() {
        compose.mainClock.autoAdvance = false
        render()
        advance(400)
        assertTrue(
            "controls are shown at open (paused)",
            exists("preview_play") && exists("preview_time") && exists("preview_seek") && exists("preview_fullscreen"),
        )
        assertTrue("no dark controls overlay while paused", !exists("preview_video_controls_scrim"))

        // Play: the controls stay for 3 s and then fade out.
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(400)
        assertTrue("playing", playing())
        assertTrue("controls are still shown shortly after play starts", exists("preview_time") && exists("preview_play"))
        advance(3200)
        assertTrue(
            "the controls fade out 3 s after playback starts",
            !exists("preview_play") && !exists("preview_time") && !exists("preview_seek") && !exists("preview_fullscreen"),
        )
        assertTrue("the overlay is gone with the controls", !exists("preview_video_controls_scrim"))

        // Tap on the video: controls come back with the light dark overlay.
        compose.onNodeWithTag("preview_video_area", useUnmergedTree = true).performTouchInput {
            click(Offset(540f, 400f))
        }
        compose.waitForIdle()
        advance(300)
        assertTrue(
            "a tap on the video shows the controls again",
            exists("preview_play") && exists("preview_time") && exists("preview_seek") && exists("preview_fullscreen"),
        )
        assertTrue("the controls come with the light dark overlay", exists("preview_video_controls_scrim"))

        // Pause: the controls stay visible and the 3 s timer does not hide them.
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(400)
        assertTrue("paused", !playing())
        advance(3500)
        assertTrue(
            "the controls stay visible while paused",
            exists("preview_play") && exists("preview_time") && exists("preview_seek") && exists("preview_fullscreen"),
        )
        compose.mainClock.autoAdvance = true
    }

    // ROUND 23 PART 2.2 (owner, 2026-01-02): "Test: fast fling up and down 20 times. The sheet must
    // never move or close." On the video preview there is no text to scroll, so the flings land on
    // the video area, which must never move the sheet; the preview stays open.
    @Test
    fun fastFlingsUpAndDownTwentyTimesNeverMoveOrCloseTheVideoSheet() {
        compose.mainClock.autoAdvance = false
        render()
        advance(400)
        val restTop = bounds("preview_video_page").top
        assertEquals("resting sheet top y=126", 126f, restTop, 2f)
        var flings = 0
        repeat(20) { i ->
            val up = i % 2 == 0
            compose.onNodeWithTag("preview_video_frame", useUnmergedTree = true).performTouchInput {
                down(Offset(centerX, 500f))
                repeat(5) { moveBy(Offset(0f, if (up) -90f else 90f), delayMillis = 8) }
                up()
            }
            flings++
            compose.waitForIdle()
            advance(120)
            assertEquals("after fling #$flings the sheet must not move", restTop, bounds("preview_video_page").top, 2f)
            assertTrue("after fling #$flings the preview must still be open", exists("preview_overlay"))
        }
        assertEquals("20 flings were performed", 20, flings)
        compose.mainClock.autoAdvance = true
    }

    // ROUND 23 PART 2.1 (owner, 2026-01-02): release rules — a quick flick down ON THE HEADER closes.
    @Test
    fun aQuickFlickDownOnTheVideoHeaderClosesThePreview() {
        compose.mainClock.autoAdvance = false
        render()
        advance(400)
        compose.onNodeWithTag("preview_video_header", useUnmergedTree = true).performTouchInput {
            down(Offset(centerX, centerY))
            moveBy(Offset(0f, 120f), delayMillis = 8)
            moveBy(Offset(0f, 120f), delayMillis = 8)
            up()
        }
        compose.waitForIdle()
        advance(400)
        assertTrue("a quick flick down on the video header closes the preview", !exists("preview_overlay"))
        assertEquals("the drag-close reports the DRAG reason", "DRAG", closeReason.value)
        compose.mainClock.autoAdvance = true
    }
}
