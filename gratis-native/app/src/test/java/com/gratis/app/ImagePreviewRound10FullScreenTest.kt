// ROUND 10 ITEM 1 (owner, 2026-12-25): THE IMAGE PREVIEW FITS THE FULL WINDOW.
//
// Old bug: the image was contain-fitted inside x 0..1080, y 260..2240 (the header was an opaque black band
// 0..260). A 1080x2400 screenshot fitted to 891x1980 and left black margins, never behind the status or
// navigation bars. Now the image fits x 0..1080, y 0..2400, centred at (540,1200), and the header is drawn
// over it.
//
// The synthetic image has three hue bands (cyan 0..199, blue 200..2199, green 2200..2399) so a hue check
// can tell the image from any black band or chat pixel; the round-10 dark shading only darkens these hues,
// so the same checks also hold once item 2 is added.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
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

private var fullRound10Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound10FullScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dismissed = mutableStateOf(false)

    private fun bandImage(width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val colour = when {
                y < height / 12 -> 0xFF00FFFF.toInt()      // cyan top band
                y >= height - height / 12 -> 0xFF00FF00.toInt() // green bottom band
                else -> 0xFF0000FF.toInt()                  // blue body
            }
            for (x in 0 until width) pixels[y * width + x] = colour
        }
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }

    private fun render(bmp: Bitmap, name: String) {
        dismissed.value = false
        val item = PreviewAttachment(
            id = "full",
            kind = ComposerAttachmentKind.IMAGE,
            name = name,
            mimeType = "image/png",
            bitmap = bmp.asImageBitmap(),
            bytes = ByteArray(32) { 1 },
        )
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (!dismissed.value) {
                        AttachmentPreviewOverlay(item = item, onDismiss = { dismissed.value = true })
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun capture(label: String): Bitmap {
        val file = File(compose.activity.cacheDir, "r10-full-$label-${fullRound10Shot++}.png")
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture $label was not written" }
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test
    fun a1080x2400ScreenshotFillsTheWholeWindowBehindTheHeader() {
        render(bandImage(1080, 2400), "screenshot.png")

        val overlay = bounds("preview_overlay")
        near("overlay left", 0f, overlay.left, 1f)
        near("overlay top", 0f, overlay.top, 1f)
        near("overlay width", 1080f, overlay.width, 1f)
        near("overlay height", 2400f, overlay.height, 1f)

        val header = bounds("preview_header")
        near("header top", 0f, header.top, 1f)
        near("header bottom", 260f, header.bottom, 1f)
        near("name left", 88f, bounds("preview_name").left, 1f)
        near("name centre y", 165f, bounds("preview_name").center.y, 1f)
        near("pencil centre x", 832f, bounds("preview_edit").center.x, 1f)
        near("X centre x", 976f, bounds("preview_close").center.x, 1f)

        val image = bounds("preview_image")
        near("image left", 0f, image.left, 1f)
        near("image right", 1080f, image.right, 1f)
        near("image top", 0f, image.top, 1f)
        near("image bottom", 2400f, image.bottom, 1f)
        near("image centre x", 540f, image.center.x, 1f)
        near("image centre y", 1200f, image.center.y, 1f)
        near("image width", 1080f, image.width, 1f)
        near("image height", 2400f, image.height, 1f)
        assertEquals("no stretch: 1080x2400 keeps 9:16", 1080f / 2400f, image.width / image.height, 0.001f)

        val shot = capture("screenshot")
        assertTrue("capture must be at least 1080x2400 (was ${shot.width}x${shot.height})", shot.width >= 1080 && shot.height >= 2400)

        // The cyan top band is the image BEHIND the status-bar/header area (x=30 and x=1060 clear the
        // name/pencil/X). A black band would fail; the item-2 70 % top shading only darkens cyan.
        for ((x, y) in listOf(30 to 10, 1060 to 10, 30 to 100, 1060 to 100, 30 to 160, 1060 to 160)) {
            val c = shot.getPixel(x, y)
            assertTrue(
                "the status-bar/header area ($x,$y) must show the cyan image top, was (${r(c)},${g(c)},${b(c)})",
                r(c) <= 40 && g(c) >= 60 && b(c) >= 60 && abs(g(c) - b(c)) <= 12
            )
        }
        // The blue body covers the full width and the unshaded middle.
        for ((x, y) in listOf(30 to 500, 1060 to 500, 30 to 1200, 540 to 1200, 1060 to 1200, 30 to 2000, 1060 to 2000)) {
            val c = shot.getPixel(x, y)
            assertTrue(
                "the image body ($x,$y) must be blue, was (${r(c)},${g(c)},${b(c)})",
                b(c) >= 240 && r(c) <= 10 && g(c) <= 10
            )
        }
        // The green bottom band reaches the navigation-bar area and the very bottom row.
        for ((x, y) in listOf(30 to 2300, 1060 to 2300, 30 to 2399, 540 to 2399, 1060 to 2399)) {
            val c = shot.getPixel(x, y)
            assertTrue(
                "the navigation-bar area ($x,$y) must show the green image bottom, was (${r(c)},${g(c)},${b(c)})",
                g(c) >= 80 && g(c) >= r(c) + 50 && g(c) >= b(c) + 50
            )
        }
    }

    @Test
    fun a600x400ImageIsContainedCentredAndKeepsItsAspectRatio() {
        render(bandImage(600, 400), "photo.png")

        // 600x400 contain-fits the 1080x2400 window at 1080x720, centred at (540,1200): y 840..1560.
        val image = bounds("preview_image")
        near("image left", 0f, image.left, 1f)
        near("image right", 1080f, image.right, 1f)
        near("image top", 840f, image.top, 1.2f)
        near("image bottom", 1560f, image.bottom, 1.2f)
        near("image centre x", 540f, image.center.x, 1f)
        near("image centre y", 1200f, image.center.y, 1f)
        near("image width", 1080f, image.width, 1f)
        near("image height", 720f, image.height, 1f)
        assertEquals("no stretch: 3:2 stays 3:2", 600f / 400f, image.width / image.height, 0.002f)

        val shot = capture("600x400")
        // Above and below the image the window is the black backdrop (the shading is black over black).
        for ((x, y) in listOf(30 to 100, 1060 to 100, 540 to 400, 30 to 2000, 1060 to 2300, 540 to 2399)) {
            val c = shot.getPixel(x, y)
            assertTrue(
                "the area outside the contained image ($x,$y) must be opaque black, was (${r(c)},${g(c)},${b(c)})",
                r(c) == 0 && g(c) == 0 && b(c) == 0
            )
        }
        // The image itself is really drawn: cyan top at y=860, blue body at y=1200, green bottom at y=1540.
        val top = shot.getPixel(540, 860)
        assertTrue("the image's cyan top must be visible at y=860, was (${r(top)},${g(top)},${b(top)})", r(top) <= 40 && g(top) >= 60 && b(top) >= 60)
        val mid = shot.getPixel(540, 1200)
        assertTrue("the image's blue body must be visible at y=1200, was (${r(mid)},${g(mid)},${b(mid)})", b(mid) >= 240 && r(mid) <= 10 && g(mid) <= 10)
        val bottom = shot.getPixel(540, 1540)
        assertTrue("the image's green bottom must be visible at y=1540, was (${r(bottom)},${g(bottom)},${b(bottom)})", g(bottom) >= 60)
    }

    @Test
    fun a3000x1000WideImageStaysFullWidthCentredAt1200() {
        render(bandImage(3000, 1000), "wide.png")

        // 3000x1000 contain-fits at 1080x360, full width, centred at (540,1200): y 1020..1380.
        val image = bounds("preview_image")
        near("wide left", 0f, image.left, 1f)
        near("wide right", 1080f, image.right, 1f)
        near("wide top", 1020f, image.top, 1.2f)
        near("wide bottom", 1380f, image.bottom, 1.2f)
        near("wide centre x", 540f, image.center.x, 1f)
        near("wide centre y", 1200f, image.center.y, 1f)
        near("wide width", 1080f, image.width, 1f)
        near("wide height", 360f, image.height, 1f)
        assertEquals("no stretch: 3:1 stays 3:1", 3000f / 1000f, image.width / image.height, 0.003f)

        val shot = capture("wide")
        for ((x, y) in listOf(30 to 100, 1060 to 100, 540 to 400, 30 to 2100, 1060 to 2300, 540 to 2399)) {
            val c = shot.getPixel(x, y)
            assertTrue(
                "the area outside the wide image ($x,$y) must be opaque black, was (${r(c)},${g(c)},${b(c)})",
                r(c) == 0 && g(c) == 0 && b(c) == 0
            )
        }
        val mid = shot.getPixel(540, 1200)
        assertTrue("the wide image body must show at y=1200, was (${r(mid)},${g(mid)},${b(mid)})", b(mid) >= 240 && r(mid) <= 10 && g(mid) <= 10)
    }
}
