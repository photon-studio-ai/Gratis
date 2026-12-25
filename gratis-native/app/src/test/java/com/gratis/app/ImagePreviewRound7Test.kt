// ROUND 7 (owner, 2026-12-24): TALL IMAGE / IMAGE AREA / EXACT HEADER VECTORS.
//
// The real-phone failure was a 1080 x 2400 screenshot: the old fit-to-width preview drew it 1080 x 2400
// from y=0, over the header and under both system bars. Round 7 fixes the image to the owner's area
// x 0..1080, y 260..2240 with contain-fit, a solid black header band 0..260 above it, and exact 24x24
// vector icons. These tests use the app's OWN 1080x2400 screenshot (a fixture from the previous green
// run) and a 3000x1000 wide image, and they read the real captured pixels, not our constants.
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewZoomKey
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound7Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val shown = mutableStateOf(true)
    private var dismissed = 0
    private var shotIndex = 0

    private fun fixture(name: String): Bitmap {
        val stream = javaClass.classLoader.getResourceAsStream("images/$name")
            ?: error("missing fixture images/$name")
        return stream.use {
            requireNotNull(BitmapFactory.decodeStream(it)) { "could not decode fixture images/$name" }
        }
    }

    private fun brightTall(): Bitmap =
        Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(0xFFFF00FF.toInt())
        }

    private fun imageItem(bitmap: Bitmap, name: String) = PreviewAttachment(
        id = name,
        kind = ComposerAttachmentKind.IMAGE,
        name = name,
        mimeType = "image/png",
        bitmap = bitmap.asImageBitmap(),
    )

    private fun render(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (shown.value) {
                        AttachmentPreviewOverlay(
                            item = item,
                            onDismiss = {
                                shown.value = false
                                dismissed++
                            },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun cacheFile(prefix: String): File =
        File(compose.activity.cacheDir, "r7-$prefix-${shotIndex++}.png")

    private fun screenFile(name: String): File = File("build/screenshots/$name")

    private fun capture(tag: String, file: File): Bitmap {
        file.parentFile?.mkdirs()
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture of $tag was not written" }
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun zoom(): Float =
        compose.onNodeWithTag("preview_image_area", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewZoomKey]

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF
    private fun alpha(c: Int) = (c ushr 24) and 0xFF

    private fun isOpaqueBlack(c: Int): Boolean =
        alpha(c) == 255 && red(c) == 0 && green(c) == 0 && blue(c) == 0

    /** ROUND 10: the header is transparent over the black backdrop; a node capture may isolate it with
     *  alpha 0, so the header's black is checked on RGB only (RGB black = black either way). */
    private fun isBlackRgb(c: Int): Boolean = red(c) == 0 && green(c) == 0 && blue(c) == 0

    private fun isMagenta(c: Int): Boolean =
        red(c) >= 190 && green(c) <= 80 && blue(c) >= 190

    private fun isInk(c: Int): Boolean = maxOf(red(c), green(c), blue(c)) >= 100

    private fun isWhiteInk(c: Int): Boolean =
        red(c) >= 200 && green(c) >= 200 && blue(c) >= 200

    private fun countMagenta(bmp: Bitmap, y0: Int, y1: Int): Int {
        var n = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(bmp.height)) {
            for (x in 0 until bmp.width) {
                if (isMagenta(bmp.getPixel(x, y))) n++
            }
        }
        return n
    }

    private fun assertAllOpaqueBlack(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int, where: String) {
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val c = bmp.getPixel(x, y)
                assertTrue(
                    "$where: pixel ($x, $y) must be opaque #000000, was " +
                        "a=${alpha(c)} r=${red(c)} g=${green(c)} b=${blue(c)}",
                    isOpaqueBlack(c)
                )
            }
        }
    }

    private fun inkCount(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        var n = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                if (isInk(bmp.getPixel(x, y))) n++
            }
        }
        return n
    }

    private fun whiteCount(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        var n = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                if (isWhiteInk(bmp.getPixel(x, y))) n++
            }
        }
        return n
    }

    // ---- 1. tall 1080x2400 screenshot: ROUND 10 fills the FULL window ----------------------------

    @Test
    fun theTallScreenshotFillsTheFullWindowBehindTheHeader() {
        val tallSource = fixture("tall-screenshot-1080x2400.png")
        render(imageItem(tallSource, "chat-finished-dark.png"))

        val overlay = bounds("preview_overlay")
        near("overlay left", 0f, overlay.left, 1f)
        near("overlay top", 0f, overlay.top, 1f)
        near("overlay width", 1080f, overlay.width, 1f)
        near("overlay height", 2400f, overlay.height, 1f)

        // ROUND 10: the header is drawn OVER the image and keeps its 0..260 box.
        val header = bounds("preview_header")
        near("header left", 0f, header.left, 1f)
        near("header top", 0f, header.top, 1f)
        near("header width", 1080f, header.width, 1f)
        near("header bottom", 260f, header.bottom, 1f)

        // ROUND 10 ITEM 1: the image area is the WHOLE window, x 0..1080, y 0..2400.
        val area = bounds("preview_image_area")
        near("image area left", 0f, area.left, 1f)
        near("image area top", 0f, area.top, 1f)
        near("image area width", 1080f, area.width, 1f)
        near("image area bottom", 2400f, area.bottom, 1f)

        // The 1080x2400 screenshot fills the screen exactly: 1080 x 2400 at (0,0), centre (540,1200).
        val image = bounds("preview_image")
        near("image left", 0f, image.left, 1.2f)
        near("image right", 1080f, image.right, 1.2f)
        near("image top", 0f, image.top, 1.2f)
        near("image bottom", 2400f, image.bottom, 1.2f)
        near("image centre x", 540f, image.center.x, 1.2f)
        near("image centre y", 1200f, image.center.y, 1.2f)
        near("image width", 1080f, image.width, 1.2f)
        near("image height", 2400f, image.height, 1.2f)
        // No crop and no stretch: the shown box has the source's aspect ratio.
        assertEquals("the image keeps its aspect ratio (no stretch)", 1080f / 2400f, image.width / image.height, 0.002f)

        // Real captured pixels: the attached tall-image preview, full window.
        val shot = capture("preview_overlay", screenFile("image-preview-tall.png"))
        assertTrue(
            "captured preview must cover the 1080x2400 screen (was ${shot.width}x${shot.height})",
            shot.width in 1080..1081 && shot.height in 2400..2401
        )

        // The image is drawn 1:1 in the unshaded middle (round 10's shadings only affect y<380 and
        // y>2120), so those pixels must equal the source exactly - this is the whole 1080x2400 frame,
        // not a crop, at the window edges as well as the centre.
        for ((x, y) in listOf(540 to 700, 30 to 1200, 1060 to 1800, 540 to 2100, 30 to 500, 1060 to 500)) {
            val a = shot.getPixel(x, y)
            val b = tallSource.getPixel(x, y)
            assertTrue(
                "the image pixel ($x,$y) must be the source's (${red(b)},${green(b)},${blue(b)}), was (${red(a)},${green(a)},${blue(a)})",
                abs(red(a) - red(b)) <= 3 && abs(green(a) - green(b)) <= 3 && abs(blue(a) - blue(b)) <= 3
            )
        }

        // Behind the STATUS BAR / header area: the source has a bright pixel at (864,64); with item 2's
        // 70 % top shading it is darkened but still clearly visible, never the old black band.
        val topSource = tallSource.getPixel(864, 64)
        val topShown = shot.getPixel(864, 64)
        assertTrue(
            "the image must be visible behind the status-bar/header area at (864,64) " +
                "(source ${red(topSource)}, shown ${red(topShown)}; the old black band showed 0)",
            red(topShown) >= 50
        )

        // Behind the NAVIGATION BAR: the source's bottom row is (31,31,31); with the 58 % bottom shading it
        // shows at about 13, the old black margin at 0. Any value >= 8 proves the image reaches y=2399.
        val bottomShown = shot.getPixel(540, 2399)
        assertTrue(
            "the image must reach the bottom row behind the navigation bar (source 31, shown ${red(bottomShown)})",
            red(bottomShown) >= 8
        )
    }

    // ---- 2. wide image ---------------------------------------------------------------------------

    @Test
    fun theWideImageStaysFullWidthAndCentredAt1200() {
        render(imageItem(fixture("wide-3000x1000.png"), "wide.png"))

        val header = bounds("preview_header")
        val area = bounds("preview_image_area")
        val image = bounds("preview_image")
        near("header bottom", 260f, header.bottom, 1f)
        // ROUND 10: the image area is the whole window; the wide image still fits inside it unchanged.
        near("area left", 0f, area.left, 1f)
        near("area top", 0f, area.top, 1f)
        near("area width", 1080f, area.width, 1f)
        near("area bottom", 2400f, area.bottom, 1f)

        // 3000x1000 contains to 1080 x 360 at full width, centred at y=1200.
        near("wide left", 0f, image.left, 1f)
        near("wide right", 1080f, image.right, 1f)
        near("wide width", 1080f, image.width, 1f)
        near("wide height", 360f, image.height, 1f)
        near("wide top", 1020f, image.top, 1f)
        near("wide bottom", 1380f, image.bottom, 1f)
        near("wide centre x", 540f, image.center.x, 1f)
        near("wide centre y", 1200f, image.center.y, 1f)

        val shot = capture("preview_overlay", screenFile("image-preview-wide.png"))
        assertTrue(
            "captured preview must cover the 1080x2400 screen (was ${shot.width}x${shot.height})",
            shot.width in 1080..1081 && shot.height in 2400..2401
        )

        // Black above and below the wide image inside the image area, and the full nav-bar area.
        assertAllOpaqueBlack(shot, 0, 260, shot.width, 1014, "above the wide image")
        assertAllOpaqueBlack(shot, 0, 1386, shot.width, 2240, "below the wide image inside the area")
        assertAllOpaqueBlack(shot, 0, 2240, shot.width, shot.height, "below the image / nav bar")
        assertAllOpaqueBlack(shot, 0, 0, shot.width, 90, "status-bar/header top")

        // The fixture's three bands are visible full width in the fitted image.
        fun approx(label: String, actual: Int, r: Int, g: Int, b: Int) {
            assertTrue(
                "$label: expected near ($r,$g,$b), was (${red(actual)},${green(actual)},${blue(actual)})",
                abs(red(actual) - r) <= 8 && abs(green(actual) - g) <= 8 && abs(blue(actual) - b) <= 8
            )
        }
        approx("wide top band", shot.getPixel(540, 1080), 255, 40, 40)
        approx("wide middle band", shot.getPixel(540, 1200), 40, 220, 80)
        approx("wide bottom band", shot.getPixel(540, 1320), 40, 80, 255)
    }

    // ---- 3. zoom/pan stay inside the full window -------------------------------------------------

    @Test
    fun pinchDoubleTapAndPanStayInsideTheFullWindow() {
        render(imageItem(brightTall(), "bright-tall.png"))

        // Fitted: the magenta image fills the whole window. Round 10's top/bottom shadings darken y<380 and
        // y>2120, so the unshaded middle (400..2100) must be magenta edge to edge.
        val fit = capture("preview_overlay", cacheFile("fit"))
        assertTrue("the fitted image must fill the window (${countMagenta(fit, 400, 2100)} px)", countMagenta(fit, 400, 2100) > 1_000_000)
        for ((x, y) in listOf(5 to 400, 1075 to 400, 5 to 2100, 1075 to 2100)) {
            assertTrue("the fitted image must reach the window edge at ($x,$y)", isMagenta(fit.getPixel(x, y)))
        }

        val areaNode = compose.onNodeWithTag("preview_image_area", useUnmergedTree = true)

        // Double-tap -> 2x, still clipped to the full window.
        areaNode.performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        near("double-tap zooms to 2x", 2f, zoom(), 0.02f)
        val zoomed = capture("preview_overlay", cacheFile("double-tap-zoom"))
        assertTrue("the zoomed image must fill the window (${countMagenta(zoomed, 400, 2100)} px)", countMagenta(zoomed, 400, 2100) > 1_000_000)
        for ((x, y) in listOf(5 to 400, 1075 to 400, 5 to 2100, 1075 to 2100)) {
            assertTrue("the zoomed image must reach the window edge at ($x,$y)", isMagenta(zoomed.getPixel(x, y)))
        }
        val imageWhileZoomed = bounds("preview_image")
        assertTrue(
            "the image node must stay the full-window box while zoomed (was ${imageWhileZoomed.top}..${imageWhileZoomed.bottom})",
            imageWhileZoomed.top >= -0.5f && imageWhileZoomed.bottom <= 2400.5f
        )

        // Pan far while zoomed: the image centre is clamped inside the window, so the unshaded middle
        // stays covered and no black hole appears at the edges.
        areaNode.performTouchInput {
            swipe(start = Offset(180f, 1200f), end = Offset(980f, 1200f), durationMillis = 200)
        }
        compose.waitForIdle()
        near("panning keeps the zoom", 2f, zoom(), 0.05f)
        val panned = capture("preview_overlay", cacheFile("pan-zoom"))
        assertTrue("pan must keep the window covered (${countMagenta(panned, 400, 2100)} px)", countMagenta(panned, 400, 2100) > 1_000_000)
        for ((x, y) in listOf(5 to 400, 1075 to 400, 5 to 2100, 1075 to 2100)) {
            assertTrue("after panning the image must still cover ($x,$y)", isMagenta(panned.getPixel(x, y)))
        }

        // Double-tap again -> fitted (1x).
        areaNode.performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        near("a second double-tap returns to the fitted size", 1f, zoom(), 0.02f)

        // Pinch out from the centre -> zoom in; still clipped to the full window.
        areaNode.performTouchInput {
            pinch(
                start0 = Offset(440f, 990f),
                end0 = Offset(140f, 990f),
                start1 = Offset(640f, 990f),
                end1 = Offset(940f, 990f),
                durationMillis = 200,
            )
        }
        compose.waitForIdle()
        val pinched = zoom()
        assertTrue("pinch must zoom in (zoom $pinched)", pinched > 1.5f)
        val pinchedShot = capture("preview_overlay", cacheFile("pinch-zoom"))
        assertTrue("the pinch-zoomed image must still fill the window", countMagenta(pinchedShot, 400, 2100) > 1_000_000)
        for ((x, y) in listOf(5 to 400, 1075 to 400, 5 to 2100, 1075 to 2100)) {
            assertTrue("after pinching the image must still cover ($x,$y)", isMagenta(pinchedShot.getPixel(x, y)))
        }

        // And a double-tap while zoomed returns to fitted.
        areaNode.performTouchInput { doubleClick(center) }
        compose.waitForIdle()
        near("double-tap while zoomed returns to fitted", 1f, zoom(), 0.02f)
    }

    // ---- 4. header: exact icons, thin outline, no fill/circle, name ellipsis ---------------------

    @Test
    fun theHeaderIconsAreWhiteThinOutlinesWithNoCircleAndTheNameEllipsizesBefore760() {
        val longName = "Screenshot_2026-12-24-22-00-00-a-very-long-file-name-that-must-ellipsize-before-the-pencil.png"
        render(imageItem(fixture("wide-3000x1000.png"), longName))

        val header = bounds("preview_header")
        val name = bounds("preview_name")
        near("header top", 0f, header.top, 1f)
        near("header bottom", 260f, header.bottom, 1f)
        near("name left edge", 88f, name.left, 1f)
        near("name centre y", 165f, name.center.y, 1f)
        assertTrue("the name must ellipsize before x=760 (right was ${name.right})", name.right <= 760.8f)
        assertTrue("the name must be one short line (height ${name.height})", name.height < 95f)
        assertTrue("the name must stay above the image area (bottom ${name.bottom})", name.bottom <= 260f)
        assertTrue("the name must stay out of the pencil's 130 px target (right ${name.right})", name.right <= 767f)
        val text = compose.onNodeWithTag("preview_name", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        assertEquals("the full file name is kept in semantics (the view ellipsizes it)", longName, text)
        assertTrue("the name must not wrap to a second line", !text.contains("\n"))

        // 130 px targets centred on the owner's points, carrying white 50/46 px glyphs.
        val pencil = bounds("preview_edit")
        near("pencil target left", 767f, pencil.left, 1f)
        near("pencil target top", 100f, pencil.top, 1f)
        near("pencil target width", 130f, pencil.width, 1f)
        near("pencil target height", 130f, pencil.height, 1f)
        near("pencil target centre x", 832f, pencil.center.x, 1f)
        near("pencil target centre y", 165f, pencil.center.y, 1f)
        val xButton = bounds("preview_close")
        near("X target left", 911f, xButton.left, 1f)
        near("X target top", 100f, xButton.top, 1f)
        near("X target width", 130f, xButton.width, 1f)
        near("X target centre x", 976f, xButton.center.x, 1f)
        near("X target centre y", 165f, xButton.center.y, 1f)

        // Header capture (1080x260, solid black) — used for pixel checks and as the golden capture.
        val headerShot = capture("preview_header", screenFile("image-preview-header.png"))
        assertTrue(
            "header capture must be 1080x260 (was ${headerShot.width}x${headerShot.height})",
            headerShot.width in 1080..1081 && headerShot.height in 260..261
        )
        assertMatchesGolden("image-preview-header.png", headerShot)

        // The header background is black apart from the white name and the two white icon glyphs (for the
        // wide fixture the image is at y 1020..1380, so the 0..260 header is over the black backdrop; the
        // round-10 shading is black over black). RGB black: the node capture may isolate the transparent
        // header with alpha 0.
        for ((x, y) in listOf(10 to 10, 540 to 30, 540 to 250, 10 to 200, 1070 to 200, 764 to 250)) {
            val c = headerShot.getPixel(x, y)
            assertTrue(
                "header background ($x,$y) must be black, was a=${alpha(c)} r=${red(c)} g=${green(c)} b=${blue(c)}",
                isBlackRgb(c)
            )
        }

        // Pencil glyph occupies x 807..857, y 140..190 (50 px). Count the white ink and sample rows.
        val pencilInk = inkCount(headerShot, 807, 140, 857, 190)
        val pencilWhite = whiteCount(headerShot, 807, 140, 857, 190)
        assertTrue("pencil must be drawn in white outline (ink $pencilInk, white core $pencilWhite)", pencilInk in 450..1000 && pencilWhite > 40)
        // THIN OUTLINE, NO FILL: the middle of the pencil is empty black, and ink coverage is low.
        assertTrue(
            "the pencil centre (832,165) must be empty (no fill), was r=${red(headerShot.getPixel(832, 165))} g=${green(headerShot.getPixel(832, 165))} b=${blue(headerShot.getPixel(832, 165))}",
            isBlackRgb(headerShot.getPixel(832, 165))
        )
        assertTrue("the pencil must be an outline, not a fill (ink $pencilInk of 2500 px)", pencilInk < 1000)
        // A horizontal cut through the centre hits two thin strokes (left and right outline), each <= 8 px.
        val runs = mutableListOf<Int>()
        var run = 0
        for (x in 807 until 857) {
            if (isInk(headerShot.getPixel(x, 165))) run++ else if (run > 0) { runs += run; run = 0 }
        }
        if (run > 0) runs += run
        assertTrue("the pencil centre row must cross two outline strokes, runs=$runs", runs.size == 2)
        assertTrue("each 5 px pencil outline stroke cuts ~7 px horizontally (runs=$runs)", runs.all { it in 5..10 })

        // X glyph occupies x 953..999, y 142..188 (46 px), thin white strokes crossing at its centre.
        val xInk = inkCount(headerShot, 953, 142, 999, 188)
        val xWhite = whiteCount(headerShot, 953, 142, 999, 188)
        assertTrue("X must be drawn in white (ink $xInk, white core $xWhite)", xInk in 400..800 && xWhite > 30)
        assertTrue(
            "the X centre must be white (the two strokes cross), was r=${red(headerShot.getPixel(976, 165))}",
            isWhiteInk(headerShot.getPixel(976, 165))
        )

        // NO circle and NO background behind either icon: sample the empty 130 px targets around glyphs.
        for ((x, y) in listOf(
            832 to 105, 832 to 225, 775 to 165, 889 to 165,
            976 to 105, 976 to 225, 920 to 165, 1032 to 165,
            770 to 103, 894 to 103, 770 to 227, 894 to 227,
            914 to 103, 1038 to 103, 914 to 227, 1038 to 227,
        )) {
            val c = headerShot.getPixel(x, y)
            assertTrue(
                "icon target ($x,$y) must have no circle/background, was a=${alpha(c)} r=${red(c)} g=${green(c)} b=${blue(c)}",
                isOpaqueBlack(c)
            )
        }

        // Pencil tap still shows Coming soon.
        compose.onNodeWithTag("preview_edit", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("pencil tap must show the Coming soon chip", existsTag("preview_coming_soon"))
        compose.onNodeWithText("Coming soon", useUnmergedTree = true).assertExists()
    }

    /**
     * ROUND 7 GOLDEN: compare the freshly captured header with the committed baseline captured from the
     * previous green run (recorded by Roborazzi; Roborazzi itself is record-only in this repo). The
     * baseline covers the name, both icons and the solid black band; the pixel assertions above prove the
     * pencil/X shapes and the no-fill/no-circle requirements. Tolerance: <= 0.2% of pixels may differ by
     * more than 8/255 in any channel (anti-aliasing only); dimensions must match exactly.
     */
    private fun assertMatchesGolden(name: String, captured: Bitmap) {
        val stream = javaClass.classLoader.getResourceAsStream("goldens/$name")
            ?: error("missing golden baseline goldens/$name")
        val golden = stream.use {
            requireNotNull(BitmapFactory.decodeStream(it)) { "could not decode golden goldens/$name" }
        }
        assertEquals("golden $name width", golden.width, captured.width)
        assertEquals("golden $name height", golden.height, captured.height)
        var different = 0
        var maxDiff = 0
        for (y in 0 until golden.height) {
            for (x in 0 until golden.width) {
                val a = golden.getPixel(x, y)
                val b = captured.getPixel(x, y)
                val d = maxOf(
                    abs(red(a) - red(b)),
                    abs(green(a) - green(b)),
                    abs(blue(a) - blue(b)),
                )
                if (d > 8) {
                    different++
                    if (d > maxDiff) maxDiff = d
                }
            }
        }
        val total = golden.width * golden.height
        val allowed = total / 500 // 0.2 %
        assertTrue(
            "golden $name differs in $different of $total pixels (max channel diff $maxDiff, allowed $allowed)",
            different <= allowed
        )
        println("R7-GOLDEN $name: ${golden.width}x${golden.height}, differing px=$different/$total, maxDiff=$maxDiff")
    }

    private fun existsTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
}
