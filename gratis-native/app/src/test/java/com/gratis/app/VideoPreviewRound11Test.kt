package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewPlayingKey
import com.gratis.app.ui.PreviewTextSizeSpKey
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.theme.GratisTheme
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

/**
 * ROUND 11 ITEM 4 (owner, 2026-12-25): THE VIDEO PREVIEW, PIXEL BY PIXEL.
 *
 * The owner's sheet on the 1080 x 2400 screen:
 *   top y=126, header ends y=302;
 *   X centre (105,231) 45 px; title centre y=231, 1.1x (17.6 sp); share tray+arrow 50 px at (975,231);
 *   video area y 302..2114 (contain-fit, black sides);
 *   play/pause circle 175 px at (540,1208); opens PAUSED;
 *   OVER the video: time text left x=78, centre y=1916, 1.3x (16.9 sp); fullscreen (980,1916) 50 px;
 *   seek thumb 39 px centre y=2048, track x 30..1041, thumb starts at x=44;
 *   footer: Download button x 333..747, y 2159..2311 (414 x 152, NOT full width), arrow + "Download"
 *   at 1.08x (17.28 sp); 200 ms slide up and down, fully opaque (no see-through fade).
 *
 * Every number is read from the real layout / drawn pixels, not from our own constants.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoPreviewRound11Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private var dismissed = 0

    private fun videoItem() = PreviewAttachment(
        id = "v1", kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(2048) { 2 }, durationMs = 25_000L, durationLabel = "0:25", typeLabel = "Video",
    )

    private fun render(item: PreviewAttachment = videoItem()) {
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

    private fun settle() {
        compose.mainClock.advanceTimeBy(340)
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "video11-${System.nanoTime()}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    /** Save the whole 1080 x 2400 screen as one of the run's published screenshots. */
    private fun publishScreen(name: String) {
        val file = File("build/screenshots/$name")
        file.parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(file.absolutePath)
    }

    private fun rgb(bmp: Bitmap, x: Int, y: Int): Triple<Int, Int, Int> {
        val p = bmp.getPixel(x, y)
        return Triple((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
    }

    private fun isWhite(bmp: Bitmap, x: Int, y: Int): Boolean {
        val c = rgb(bmp, x, y)
        return c.first > 200 && c.second > 200 && c.third > 200
    }

    /** Bounding box of white ink inside a screen rectangle (null when nothing white is there). */
    private fun inkBox(bmp: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Rect? {
        var l = Int.MAX_VALUE
        var t = Int.MAX_VALUE
        var r = -1
        var b = -1
        for (y in top..bottom) for (x in left..right) {
            if (isWhite(bmp, x, y)) {
                if (x < l) l = x
                if (x > r) r = x
                if (y < t) t = y
                if (y > b) b = y
            }
        }
        return if (r < 0) null else Rect(l.toFloat(), t.toFloat(), (r + 1).toFloat(), (b + 1).toFloat())
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 2f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    private fun fontSize(tag: String): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[PreviewTextSizeSpKey]

    private fun playing(): Boolean =
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).fetchSemanticsNode().config[PreviewPlayingKey]

    /** The play state, or null when the play node is not in the tree (used to diagnose a missing node). */
    private fun playingOrNull(): Boolean? {
        val node = compose.onAllNodesWithTag("preview_play", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: return null
        return runCatching { node.config[PreviewPlayingKey] }.getOrNull()
    }

    @Test
    fun theVideoSheetUsesTheOwnersExactPxGeometryAndOpensPaused() {
        compose.mainClock.autoAdvance = false
        render()
        settle()

        // ---- sheet: top 126, header ends 302, footer to 2400 ----
        val page = boundsPx("preview_video_page")
        assertNear("sheet top", 126f, page.top, 2f)
        assertNear("sheet bottom", 2400f, page.bottom, 2f)
        assertNear("sheet left", 0f, page.left, 2f)
        assertNear("sheet right", 1080f, page.right, 2f)
        val header = boundsPx("preview_video_header")
        assertNear("header top", 126f, header.top, 2f)
        assertNear("header bottom (ends y=302)", 302f, header.bottom, 2f)

        // ---- X: centre (105,231), 45 px glyph; title centre y=231 at 1.1x; share 50 px at (975,231) ----
        val xTarget = boundsPx("preview_close")
        assertNear("X target centre x", 105f, xTarget.center.x, 2f)
        assertNear("X target centre y", 231f, xTarget.center.y, 2f)
        assertNear("X target is a 48 dp target", 130f, xTarget.width, 2f)
        val xGlyph = boundsPx("preview_close_glyph")
        assertNear("X glyph is 45 px wide", 45f, xGlyph.width, 2f)
        assertNear("X glyph is 45 px tall", 45f, xGlyph.height, 2f)
        assertNear("X glyph centre x", 105f, xGlyph.center.x, 2f)
        assertNear("X glyph centre y", 231f, xGlyph.center.y, 2f)

        val title = boundsPx("preview_name")
        assertNear("title centre y", 231f, title.center.y, 2f)
        assertNear("title centre x", 540f, title.center.x, 3f)
        assertNear("title is 1.1x the old 16 sp", 17.6f, fontSize("preview_name"), 0.05f)
        compose.onNodeWithText("clip.mp4", useUnmergedTree = true).assertExists()

        val shareTarget = boundsPx("preview_share")
        assertNear("share target centre x", 975f, shareTarget.center.x, 2f)
        assertNear("share target centre y", 231f, shareTarget.center.y, 2f)
        val shareGlyph = boundsPx("preview_share_glyph")
        assertNear("share glyph is 50 px wide", 50f, shareGlyph.width, 2f)
        assertNear("share glyph is 50 px tall", 50f, shareGlyph.height, 2f)
        assertNear("share glyph centre x", 975f, shareGlyph.center.x, 2f)
        assertNear("share glyph centre y", 231f, shareGlyph.center.y, 2f)

        // ---- video area y 302..2114, black sides ----
        val area = boundsPx("preview_video_area")
        assertNear("video area top", 302f, area.top, 2f)
        assertNear("video area bottom", 2114f, area.bottom, 2f)
        assertNear("video area left", 0f, area.left, 2f)
        assertNear("video area right", 1080f, area.right, 2f)

        // ---- play/pause circle: 175 px, centre (540,1208) ----
        val play = boundsPx("preview_play")
        assertNear("play circle width", 175f, play.width, 2f)
        assertNear("play circle height", 175f, play.height, 2f)
        assertNear("play circle centre x", 540f, play.center.x, 2f)
        assertNear("play circle centre y", 1208f, play.center.y, 2f)

        // ---- time pill: text left x=78, centre y=1916, 1.3x = 16.9 sp ----
        val timePill = boundsPx("preview_time")
        assertNear("time pill centre y", 1916f, timePill.center.y, 2f)
        val timeText = boundsPx("preview_time_text")
        assertNear("time text left", 78f, timeText.left, 2f)
        assertNear("time text centre y", 1916f, timeText.center.y, 2f)
        assertNear("time text is 1.3x the old 13 sp", 16.9f, fontSize("preview_time_text"), 0.05f)
        compose.onNodeWithText("00:00 / 00:25", useUnmergedTree = true).assertExists()

        // ---- fullscreen (ROUND 23 ITEM 3.4): 108 px dark see-through disc behind the 50 px corner icon,
        // centre x=981, y=1916 ----
        val fsTarget = boundsPx("preview_fullscreen")
        assertNear("fullscreen target centre x", 981f, fsTarget.center.x, 2f)
        assertNear("fullscreen target centre y", 1916f, fsTarget.center.y, 2f)
        val fsDisc = boundsPx("preview_fullscreen_disc")
        assertNear("fullscreen disc is 108 px wide", 108f, fsDisc.width, 2f)
        assertNear("fullscreen disc is 108 px tall", 108f, fsDisc.height, 2f)
        assertNear("fullscreen disc centre x", 981f, fsDisc.center.x, 2f)
        assertNear("fullscreen disc centre y", 1916f, fsDisc.center.y, 2f)
        val fsGlyph = boundsPx("video_fullscreen_glyph")
        assertNear("fullscreen glyph is 50 px wide", 50f, fsGlyph.width, 2f)
        assertNear("fullscreen glyph is 50 px tall", 50f, fsGlyph.height, 2f)
        assertNear("fullscreen glyph centre x", 981f, fsGlyph.center.x, 2f)
        assertNear("fullscreen glyph centre y", 1916f, fsGlyph.center.y, 2f)

        // ---- seek (ROUND 23 ITEM 3.1/3.2): track x 37..1043 at centre y 2044, 15 px tall; thumb is a
        // 41 px orange circle with a 2 px dark outline, its LEFT edge at x=37 at 0 % ----
        val seek = boundsPx("preview_seek")
        assertNear("seek touch strip left", 0f, seek.left, 2f)
        assertNear("seek touch strip right", 1080f, seek.right, 2f)
        assertNear("seek touch strip centre y", 2044f, seek.center.y, 2f)
        assertNear("seek touch strip bottom (footer top)", 2114f, seek.bottom, 2f)
        val track = boundsPx("preview_seek_track")
        assertNear("track left (x=37)", 37f, track.left, 2f)
        assertNear("track right (x=1043)", 1043f, track.right, 2f)
        assertNear("track centre y", 2044f, track.center.y, 2f)
        assertNear("track is 15 px tall", 15f, track.height, 2f)
        val thumb = boundsPx("preview_seek_thumb")
        assertNear("seek thumb is 41 px wide", 41f, thumb.width, 2f)
        assertNear("seek thumb is 41 px tall", 41f, thumb.height, 2f)
        assertNear("seek thumb centre y", 2044f, thumb.center.y, 2f)
        assertNear("seek thumb starts at x=37 (its left edge, the track's left end)", 37f, thumb.left, 2f)
        assertNear("seek thumb centre x at the start (37 + 20.5)", 57.5f, thumb.center.x, 2f)

        // ---- Download: x 333..747, y 2159..2311 (414 x 152, NOT full width), 1.08x = 17.28 sp ----
        val download = boundsPx("preview_download")
        assertNear("Download left (x=333)", 333f, download.left, 2f)
        assertNear("Download right (x=747)", 747f, download.right, 2f)
        assertNear("Download top (y=2159)", 2159f, download.top, 2f)
        assertNear("Download bottom (y=2311)", 2311f, download.bottom, 2f)
        assertNear("Download is 414 px wide", 414f, download.width, 2f)
        assertNear("Download is 152 px tall", 152f, download.height, 2f)
        assertTrue("Download must NOT be full width (was ${download.width} of 1080)", download.width < 700f)
        assertNear("Download text is 1.08x the old 16 sp", 17.28f, fontSize("preview_download_text"), 0.05f)
        compose.onNodeWithText("Download", useUnmergedTree = true).assertExists()
        val dlIcon = boundsPx("preview_download_icon")
        assertNear("download icon is 48 px wide (round 23 item 3.5)", 48f, dlIcon.width, 2f)
        assertNear("download icon is 48 px tall (round 23 item 3.5)", 48f, dlIcon.height, 2f)
        // ROUND 23 ITEM 3.5: 32 px gap between the icon and the "Download" text.
        val dlText = boundsPx("preview_download_text")
        assertNear("32 px gap between the download icon and the text", 32f, dlText.left - dlIcon.right, 2f)

        // ---- paused, before any screenshot capture (a capture while the sheet is live can disturb the
        // test clock's animation timing; the pixel checks come last, after every timing assertion) ----
        assertTrue("the video opens PAUSED with the play button", playingOrNull() == false)
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
        val stillPaused = playingOrNull()
        assertTrue(
            "the video must NOT autoplay (still paused after 1 s; play=$stillPaused, " +
                "page=${exists("preview_video_page")}, overlay=${exists("preview_overlay")}, dismissed=$dismissed)",
            stillPaused == false,
        )

        // The owner's review picture: the new video sheet at rest on the 1080 x 2400 screen.
        publishScreen("video-preview-round11.png")
        val bmp = capture()
        val xInk = inkBox(bmp, 60, 190, 150, 270) ?: error("the X must be drawn as white ink")
        assertNear("X visible ink width", 45f, xInk.width, 3f)
        assertNear("X visible ink height", 45f, xInk.height, 3f)
        assertNear("X ink centre x", 105f, xInk.center.x, 2f)
        assertNear("X ink centre y", 231f, xInk.center.y, 2f)

        val shareInk = inkBox(bmp, 930, 190, 1020, 272) ?: error("the share glyph must be drawn as white ink")
        assertNear("share visible ink width (50 px)", 50f, shareInk.width, 3f)
        assertNear("share visible ink height (50 px)", 50f, shareInk.height, 3f)
        assertNear("share ink centre x", 975f, shareInk.center.x, 2f)
        assertNear("share ink centre y", 231f, shareInk.center.y, 2f)
        // The share ink is a TRAY with an UP ARROW: the arrow tip is at the top centre, the tray at the
        // bottom left/right, and the middle of the box is empty (no filled disc).
        assertTrue("share arrow tip at the top centre", isWhite(bmp, 975, 209) || isWhite(bmp, 975, 210))
        assertTrue("share tray at the bottom centre", isWhite(bmp, 975, 253) || isWhite(bmp, 975, 254))
        assertTrue("share ink on the left tray wall", isWhite(bmp, 953, 245) || isWhite(bmp, 954, 245))
        assertTrue("share ink on the right tray wall", isWhite(bmp, 996, 245) || isWhite(bmp, 997, 245))
        assertTrue("the share box centre is empty (a tray + arrow, not a filled mark)", !isWhite(bmp, 962, 236) && !isWhite(bmp, 988, 236))

        val fsInk = inkBox(bmp, 940, 1880, 1020, 1956) ?: error("the fullscreen glyph must be drawn as white ink")
        assertNear("fullscreen visible ink width (50 px)", 50f, fsInk.width, 3f)
        assertNear("fullscreen visible ink height (50 px)", 50f, fsInk.height, 3f)
        assertNear("fullscreen ink centre x", 981f, fsInk.center.x, 2f)
        assertNear("fullscreen ink centre y", 1916f, fsInk.center.y, 2f)

        val dlInk = inkBox(bmp, dlIcon.left.toInt() - 2, dlIcon.top.toInt() - 2, dlIcon.right.toInt() + 2, dlIcon.bottom.toInt() + 2)
            ?: error("the download arrow icon must be drawn as white ink")
        assertNear("download icon visible ink width (48 px)", 48f, dlInk.width, 3f)
        assertNear("download icon visible ink height (48 px)", 48f, dlInk.height, 3f)

        // black sides of the video area, opaque page fill, and (ROUND 15 ITEM 2) the CHAT above the sheet
        val side = rgb(bmp, 6, 1500)
        assertTrue("the video area's side must be black, got $side", side.first < 8 && side.second < 8 && side.third < 8)
        val pageFill = rgb(bmp, 540, 140)
        assertTrue("the sheet header fill must be the opaque #181818, got $pageFill", pageFill.first in 22..27 && pageFill.second in 22..27 && pageFill.third in 22..27)
        val above = rgb(bmp, 10, 10)
        assertTrue(
            "ROUND 15 ITEM 2: the area above the settled sheet must be the CHAT (#101010), not a black layer, got $above",
            above.first in 14..18 && above.second in 14..18 && above.third in 14..18,
        )
        val footer = rgb(bmp, 100, 2350)
        assertTrue("the footer must be the opaque page fill, got $footer", footer.first in 22..27 && footer.second in 22..27 && footer.third in 22..27)
    }

    @Test
    fun theSheetSlidesUpIn200MsAndClosesIn150Ms() {
        compose.mainClock.autoAdvance = false
        render()
        compose.waitForIdle()

        // Sample the sheet's top every 16 ms while it opens. The animation's own start is DERIVED from
        // the data (the first frame that moves), so a one-frame launch delay cannot make this flaky.
        val openTops = mutableListOf<Float>()
        for (i in 0 until 32) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            openTops += boundsPx("preview_video_page").top
        }
        assertTrue("the sheet starts at/below the screen bottom (top ${openTops[0]})", openTops[0] >= 2388f)
        for (i in 1 until openTops.size) {
            assertTrue("the sheet must only move upward while opening (frame $i: ${openTops[i - 1]} -> ${openTops[i]})", openTops[i] <= openTops[i - 1] + 0.5f)
        }
        val openStart = openTops.indexOfFirst { it < 2388f }
        val openDone = openTops.indexOfFirst { it <= 127f }
        assertTrue("the sheet must start sliding up", openStart >= 0)
        assertTrue("the sheet must reach y=126", openDone > 0)
        assertTrue("the sheet must show intermediate positions while sliding", openTops.any { it > 200f && it < 2300f })
        val openMs = (openDone - openStart) * 16
        assertTrue("the slide up must take about 200 ms (measured $openMs ms)", openMs in 160..280)
        assertNear("the sheet settles at y=126", 126f, openTops.last(), 2f)

        // Closing: ROUND 22 ITEM D5 — X slides the sheet down in ~150 ms and only then dismisses it.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val closeTops = mutableListOf<Float>()
        val closeDismissed = mutableListOf<Int>()
        for (i in 0 until 32) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val pageVisible = exists("preview_video_page")
            closeTops += if (pageVisible) boundsPx("preview_video_page").top else 2400f
            closeDismissed += dismissed
        }
        val closeStart = closeTops.indexOfFirst { it > 128f }
        val closeDone = closeDismissed.indexOfFirst { it == 1 }
        assertTrue("the sheet must start sliding down", closeStart > 0)
        assertTrue("the sheet must show intermediate positions while sliding down", closeTops.any { it > 300f && it < 2380f })
        assertTrue("the preview must be dismissed once the sliding sheet is gone", closeDone > 0)
        val closeMs = (closeDone - closeStart) * 16
        assertTrue("the slide down must take about 150 ms (measured $closeMs ms)", closeMs in 100..220)
        assertTrue("at ~96 ms after the close starts the sheet must still be visible (dismissed=${closeDismissed[closeStart + 6]})", closeDismissed.getOrNull(closeStart + 6) == 0)
        assertTrue("by ~176 ms after the close starts the preview must be dismissed (dismissed=${closeDismissed.getOrNull(closeStart + 11)})", closeDismissed.getOrNull(closeStart + 11) == 1)
        assertTrue("the overlay must be gone at the end", !exists("preview_overlay"))
        assertEquals("the video preview must be dismissed exactly once", 1, dismissed)
    }

    @Test
    fun theChatStaysVisibleAboveTheMovingSheetAndTheSheetItselfIsOpaque() {
        compose.mainClock.autoAdvance = false
        render()
        compose.waitForIdle()
        // ROUND 15 ITEM 2 (owner, 2026-12-28): while the sheet slides up the chat stays visible ABOVE it
        // (no black layer over the whole screen) and the moving sheet itself is solid #181818 — never a
        // blend with the chat behind. Advance to a mid-slide position with NO screenshot beforehand (so
        // the capture cannot disturb the animation's clock), then read the drawn pixels.
        var mid = 2400f
        var frames = 0
        while (frames < 40 && (mid >= 2300f || mid <= 130f)) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            mid = boundsPx("preview_video_page").top
            frames++
        }
        assertTrue("the sheet must be seen sliding (mid top $mid after $frames frames)", mid > 130f && mid < 2300f)
        val bmp = capture()
        val above = rgb(bmp, 10, 10)
        assertTrue("the chat must be visible above the moving sheet (no black layer), got $above", above.first in 14..18 && above.second in 14..18 && above.third in 14..18)
        val fill = rgb(bmp, 540, (mid + 50f).toInt())
        assertTrue("the moving sheet must be fully opaque #181818, got $fill", fill.first in 22..27 && fill.second in 22..27 && fill.third in 22..27)
        var chatPixels = 0
        var blackPixels = 0
        for (y in 0 until (mid - 2f).toInt().coerceAtMost(1200)) {
            for (x in 0 until 1080 step 40) {
                val c = rgb(bmp, x, y)
                if (c.first in 14..18 && c.second in 14..18 && c.third in 14..18) chatPixels++
                if (c.first < 4 && c.second < 4 && c.third < 4) blackPixels++
            }
        }
        assertTrue("the chat colour (#101010) must be visible above the moving sheet (got $chatPixels chat pixels)", chatPixels > 0)
        assertEquals("no black layer may sit above the moving sheet", 0, blackPixels)
        // A hard edge: just above the sheet's top edge is the chat, just below it the opaque sheet.
        val edge = (mid - 1f).toInt().coerceAtLeast(1)
        val aboveEdge = rgb(bmp, 540, (edge - 3).coerceAtLeast(0))
        assertTrue("just above the sheet edge must be the chat, got $aboveEdge", aboveEdge.first in 14..18 && aboveEdge.second in 14..18 && aboveEdge.third in 14..18)
        val belowEdge = rgb(bmp, 540, (edge + 6).coerceAtMost(2399))
        assertTrue("just below the sheet edge must be the opaque sheet, got $belowEdge", belowEdge.first in 22..27 && belowEdge.second in 22..27 && belowEdge.third in 22..27)
    }

    @Test
    fun theChatStaysVisibleAboveTheSheetWhileItSlidesDown() {
        compose.mainClock.autoAdvance = false
        render()
        compose.waitForIdle()
        settle()
        // ROUND 15 ITEM 2: the close slide (200 ms) also moves over a VISIBLE chat, with no black layer.
        // Start the close BEFORE any capture (so the capture cannot disturb the clock), advance to a mid
        // position, then read the drawn pixels once.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        var mid = 126f
        var frames = 0
        while (frames < 40 && (mid <= 130f || mid >= 2300f)) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            mid = boundsPx("preview_video_page").top
            frames++
        }
        assertTrue("the sheet must be seen sliding down (mid top $mid after $frames frames)", mid > 130f && mid < 2300f)
        val bmp = capture()
        val above = rgb(bmp, 10, 10)
        assertTrue("the chat must be visible above the sheet sliding down (no black layer), got $above", above.first in 14..18 && above.second in 14..18 && above.third in 14..18)
        val fill = rgb(bmp, 540, (mid + 50f).toInt())
        assertTrue("the sheet sliding down must stay fully opaque #181818, got $fill", fill.first in 22..27 && fill.second in 22..27 && fill.third in 22..27)
        var blackPixels = 0
        for (y in 0 until (mid - 2f).toInt().coerceAtMost(1200)) {
            for (x in 0 until 1080 step 40) {
                val c = rgb(bmp, x, y)
                if (c.first < 4 && c.second < 4 && c.third < 4) blackPixels++
            }
        }
        assertEquals("no black layer may sit above the sheet while it slides down", 0, blackPixels)
    }

    @Test
    fun theTimeFullscreenAndSeekAreOverTheVideoAndPlayPauseAndSeekWork() {
        compose.mainClock.autoAdvance = false
        render()
        settle()

        // The time, fullscreen and seek ARE over the video: their centres are inside y 302..2114.
        val area = boundsPx("preview_video_area")
        val timeCentre = boundsPx("preview_time").center.y
        val fsCentre = boundsPx("preview_fullscreen").center.y
        val seekCentre = boundsPx("preview_seek").center.y
        assertTrue("the time pill must be over the video (y $timeCentre in ${area.top}..${area.bottom})", timeCentre > area.top && timeCentre < area.bottom)
        assertTrue("fullscreen must be over the video (y $fsCentre)", fsCentre > area.top && fsCentre < area.bottom)
        assertTrue("the seek must be over the video (y $seekCentre)", seekCentre > area.top && seekCentre < area.bottom)

        // Play/pause toggles (paused at open).
        assertTrue("the video must open paused", !playing())
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertTrue("tapping play must start it (state true)", playing())
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertTrue("tapping again must pause it (state false)", !playing())

        // Seek: tap the middle of the track -> ~12.5 s -> "00:12 / 00:25"; thumb centre moves to x~535.
        compose.onNodeWithTag("preview_seek", useUnmergedTree = true).performTouchInput { click(Offset(535f, 66f)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        compose.onNodeWithText("00:12 / 00:25", useUnmergedTree = true).assertExists()
        val midThumb = boundsPx("preview_seek_thumb")
        assertNear("the thumb must follow the seek (centre x 535)", 535f, midThumb.center.x, 6f)
        assertNear("the thumb height stays 41 px", 41f, midThumb.height, 2f)
        assertNear("the thumb centre y stays 2044", 2044f, midThumb.center.y, 2f)

        // Tap the left end of the track -> back to the start; thumb at x=44.
        compose.onNodeWithTag("preview_seek", useUnmergedTree = true).performTouchInput { click(Offset(30f, 66f)) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        compose.onNodeWithText("00:00 / 00:25", useUnmergedTree = true).assertExists()
        assertNear("the thumb must be back at its start (left edge x=37)", 37f, boundsPx("preview_seek_thumb").left, 2f)

        // Fullscreen still works: the sheet fills the screen, the header goes, and it comes back.
        compose.onNodeWithTag("preview_fullscreen", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val fsPage = boundsPx("preview_video_page")
        assertNear("fullscreen sheet top", 0f, fsPage.top, 2f)
        assertNear("fullscreen sheet bottom", 2400f, fsPage.bottom, 2f)
        assertTrue("the header is hidden in fullscreen", !exists("preview_video_header"))
        assertNear("the video area starts at the top in fullscreen", 0f, boundsPx("preview_video_area").top, 2f)
        assertNear("the Download button stays at y=2159 in fullscreen", 2159f, boundsPx("preview_download").top, 2f)
        compose.onNodeWithTag("preview_fullscreen", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertNear("leaving fullscreen returns the sheet to y=126", 126f, boundsPx("preview_video_page").top, 2f)
        assertTrue("the header comes back", exists("preview_video_header"))
    }
}
