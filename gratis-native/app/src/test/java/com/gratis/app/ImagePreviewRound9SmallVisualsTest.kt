// ROUND 9 ITEM 4b/4c (owner, 2026-12-25): PREVIEW FILE NAME SIZE + PENCIL ERASER BAND.
//
// 4b: the file name is x0.9 of 17.92 sp = 16.128 sp (digit height 33 px, was 37), weight 400, pure white,
//     left edge x=88 and centre y=165 unchanged.
// 4c: the preview pencil gets a short diagonal band near its top (eraser end); its visible 50 x 50 box,
//     centre (832,165), 5 px stroke and empty centre stay unchanged.
//
// The measurements below are taken from the REAL captured header bitmap (1080 x 260), not from constants.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewNameArgbKey
import com.gratis.app.ui.PreviewNameSizeSpKey
import com.gratis.app.ui.PreviewNameWeightKey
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

private var smallRound9Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound9SmallVisualsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun bitmap(): ImageBitmap {
        val bmp = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF3355AA.toInt())
        return bmp.asImageBitmap()
    }

    private fun renderDigitsName() {
        // A digits-only name so the measured ink height IS the digit height the owner gave (33 px).
        val item = PreviewAttachment(
            id = "digits",
            kind = ComposerAttachmentKind.IMAGE,
            name = "0123456789",
            mimeType = "image/png",
            bitmap = bitmap(),
            bytes = ByteArray(32) { 1 },
        )
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = item, onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun captureHeader(): Bitmap {
        val file = File(compose.activity.cacheDir, "r9-small-${smallRound9Shot++}.png")
        compose.onNodeWithTag("preview_header", useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "header capture was not written" }
    }

    private fun rgb(c: Int): Triple<Int, Int, Int> =
        Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)

    private fun luma(bmp: Bitmap, x: Int, y: Int): Int {
        val c = rgb(bmp.getPixel(x, y))
        return (c.first + c.second + c.third) / 3
    }

    private fun maxLuma3(bmp: Bitmap, x: Int, y: Int): Int {
        var m = 0
        for (dy in -1..1) for (dx in -1..1) {
            val v = luma(bmp, x + dx, y + dy)
            if (v > m) m = v
        }
        return m
    }

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    @Test
    fun theNameDigitsAre33PxAndThePencilHasItsEraserBand() {
        renderDigitsName()
        compose.waitForIdle()

        val header = captureHeader()
        assertEquals("header capture width", 1080, header.width)
        assertEquals("header capture height", 260, header.height)

        // ---- 4b: name size x0.9 = 16.128 sp, weight 400, white, left 88, centre 165 --------------
        val name = compose.onNodeWithTag("preview_name", useUnmergedTree = true).fetchSemanticsNode()
        near("name left edge", 88f, name.boundsInRoot.left, 1f)
        near("name centre y", 165f, name.boundsInRoot.center.y, 1f)
        near("name size 17.92 x 0.9 = 16.128 sp", 16.128f, name.config[PreviewNameSizeSpKey], 0.01f)
        assertEquals("name weight regular 400", 400, name.config[PreviewNameWeightKey])
        assertEquals("name colour pure white", Color.White.toArgb(), name.config[PreviewNameArgbKey])
        val text = name.config[SemanticsProperties.Text].joinToString("") { it.text }
        assertEquals("the digits-only name is kept", "0123456789", text)

        // Measured digit INK height in the captured header: scan the name area (left of the pencil target).
        var top = Int.MAX_VALUE
        var bottom = -1
        var left = Int.MAX_VALUE
        var right = -1
        for (y in 100 until 230) for (x in 80 until 760) {
            if (luma(header, x, y) >= 128) {
                if (y < top) top = y
                if (y > bottom) bottom = y
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        assertTrue("the name ink must be found (left=$left right=$right top=$top bottom=$bottom)", right >= left)
        val digitHeight = bottom - top + 1
        assertTrue(
            "the name digit height must be 33 px (was 37) ±2, measured $digitHeight (rows $top..$bottom)",
            digitHeight in 31..35
        )
        assertTrue("the name must stay before the pencil target (right=$right)", right <= 760)
        assertTrue("the name must stay above the image area (bottom=$bottom)", bottom <= 260)

        // ---- 4c: pencil visible box stays 50 x 50 at (832,165); centre still empty ----------------
        var pL = Int.MAX_VALUE
        var pT = Int.MAX_VALUE
        var pR = -1
        var pB = -1
        for (y in 110 until 220) for (x in 780 until 884) {
            if (luma(header, x, y) >= 100) {
                if (x < pL) pL = x
                if (x > pR) pR = x
                if (y < pT) pT = y
                if (y > pB) pB = y
            }
        }
        assertTrue("the pencil ink must be found", pR >= pL)
        near("pencil visible width", 50f, (pR - pL + 1).toFloat(), 2f)
        near("pencil visible height", 50f, (pB - pT + 1).toFloat(), 2f)
        near("pencil visible centre x", 832f, (pL + pR) / 2f, 2f)
        near("pencil visible centre y", 165f, (pT + pB) / 2f, 2f)
        assertTrue(
            "the pencil centre (832,165) must stay empty (no fill), luma ${luma(header, 832, 165)}",
            luma(header, 832, 165) <= 20
        )

        // ROUND 23 PART 5 (owner, 2026-01-02): the pencil is the Lucide `pencil` vector drawable (24 unit
        // grid, stroke 2, round caps), normalised so its ink fills the owner's 50 x 50 px box at
        // (807,140). Lucide's own "eraser band" stroke `m15 5 4 4` runs from (15,5) to (19,9) in the
        // 24-unit grid -> after the normalising group (scale 1.0909, translate -1.091) and the 50/24 px
        // scale it lies on screen from (838.8, 149.1) to (847.9, 158.2). These points sit on that band.
        val bandPoints = listOf(841 to 151, 844 to 154, 847 to 157)
        for ((x, y) in bandPoints) {
            val m = maxLuma3(header, x, y)
            assertTrue(
                "the eraser band must be white at ($x,$y): 3x3 max luma was $m (the old icon had black here)",
                m >= 150
            )
        }
        // It is a SHORT band near the top, not a fill: a point on the body below the band and the centre
        // stay empty black.
        for ((x, y) in listOf(836 to 160, 832 to 165, 827 to 170)) {
            val m = maxLuma3(header, x, y)
            assertTrue("the pencil body below the band must stay empty at ($x,$y), 3x3 max luma $m", m <= 40)
        }
    }
}
