// ROUND 10 ITEM 2 (owner, 2026-12-25): DARK SHADING OVER THE IMAGE, UNDER THE HEADER.
//
// Top:    black 70 % from y 0 to 200, fading smoothly to 0 % at y 380, and 0 % below.
// Bottom: 0 % at y 2120, increasing smoothly to black 58 % at y 2350, then 58 % down to y 2400.
//
// A 1080x2400 pure-white image makes the shading alpha readable directly: at a point with shading s the
// pixel is 255 * (1 - s). The white image fills the full window, so the top and bottom rows show the
// shading over the image (not over black). The header stays ABOVE the shading: the white X glyph at
// (976,165) must stay pure white while its neighbours at the same row are shaded.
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
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var shadeRound10Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound10ShadeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val dismissed = mutableStateOf(false)

    private fun whiteImage(): Bitmap =
        Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFFFFFF.toInt()) }

    private fun render() {
        val item = PreviewAttachment(
            id = "white",
            kind = ComposerAttachmentKind.IMAGE,
            name = "white.png",
            mimeType = "image/png",
            bitmap = whiteImage().asImageBitmap(),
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

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "r10-shade-${shadeRound10Shot++}.png")
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "shade capture was not written" }
    }

    /** The owner's shading curve, computed independently of the app: black alpha at screen row y. */
    private fun shadeAt(y: Int): Float {
        val top = when {
            y <= 200 -> 0.70f
            y < 380 -> 0.70f * (380 - y) / 180f
            else -> 0f
        }
        val bottom = when {
            y <= 2120 -> 0f
            y < 2350 -> 0.58f * (y - 2120) / 230f
            else -> 0.58f
        }
        return maxOf(top, bottom)
    }

    private fun y(c: Int) = (c shr 8) and 0xFF

    @Test
    fun theTopAndBottomShadingsMatchTheOwnersCurveOverTheImageAndStayUnderTheHeader() {
        compose.mainClock.autoAdvance = false
        render()
        compose.mainClock.advanceTimeBy(250) // finish the 100 ms preview fade
        compose.waitForIdle()
        val shot = capture()
        assertTrue("capture must cover 1080x2400 (was ${shot.width}x${shot.height})", shot.width >= 1080 && shot.height >= 2400)

        fun checkRow(row: Int, x: Int) {
            val expected = (255f * (1f - shadeAt(row))).toInt().coerceIn(0, 255)
            val actual = y(shot.getPixel(x, row))
            assertTrue(
                "shading at ($x,$row): expected about $expected (shade ${shadeAt(row)}), was $actual",
                abs(actual - expected) <= 6
            )
        }

        // TOP: 70 % black from 0 to 200, fading to 0 at 380; the top is the image (white), not black
        // backdrop: with NO shading (hidden chrome, item 3) these rows read 255, so the curve is decisive.
        for (x in listOf(30, 1060)) {
            for (row in listOf(0, 60, 100, 160, 199)) checkRow(row, x)       // 70 % -> ~77
            for (row in listOf(250, 290, 330, 370)) checkRow(row, x)         // the fade: ~126, ~166, ~205, ~245
            for (row in listOf(380, 400, 800)) checkRow(row, x)              // 0 % -> 255
        }
        // MIDDLE: no shading at all over the white image.
        for (x in listOf(30, 540, 1060)) {
            for (row in listOf(500, 1200, 1800, 2100)) {
                val actual = y(shot.getPixel(x, row))
                assertTrue("the middle ($x,$row) must be unshaded white, was $actual", actual >= 250)
            }
        }
        // BOTTOM: 0 % at 2120, rising to 58 % at 2350, then 58 % to 2400.
        for (x in listOf(30, 540, 1060)) {
            for (row in listOf(2120, 2125)) checkRow(row, x)                 // 0 % -> 255
            for (row in listOf(2180, 2235, 2298, 2345)) checkRow(row, x)     // ramp: ~216, ~181, ~146, ~109
            for (row in listOf(2350, 2380, 2399)) checkRow(row, x)           // 58 % -> ~107
        }

        // UNDER THE HEADER: the white X glyph sits ABOVE the shading. At the X centre (976,165) the pixel
        // is the crossing of the two white strokes (255); the shaded background same row at x=1060 is ~77.
        val xInk = shot.getPixel(976, 165)
        assertTrue(
            "the X must stay pure white above the shading (was ${(xInk shr 16) and 0xFF},${(xInk shr 8) and 0xFF},${xInk and 0xFF})",
            ((xInk shr 16) and 0xFF) >= 250 && ((xInk shr 8) and 0xFF) >= 250 && (xInk and 0xFF) >= 250
        )
        val beside = y(shot.getPixel(1060, 165))
        assertTrue("the header row beside the X must be shaded (~77), was $beside", abs(beside - 77) <= 8)
    }
}
