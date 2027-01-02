// ROUND 18 ITEM 3 (owner, 2026-12-28), ROUND 19 (owner, 2026-12-29) and ROUND 20 (owner, 2026-12-30):
// THE FILE PREVIEW (markdown).
// ROUND 20: body 18.19 sp / H1 26.55 sp / H2 21.82 sp / header 17.82 sp, all TRUE weight 400, matched
// to the owner's rendered-width probes in FilePreviewRound20Test. Round 19's bullet dot x=78/text x=103,
// visible heading gap ~110 px and title top 25 px lower stay locked.
//   sheet top y=132 (kept); header X centre (105,235); FULL file name WITH extension, centred, 2 lines,
//   no "..."; the Code Render pill is a </> icon (round 23: 52x48 px ink, centre 843,235; round 18 was 53x38); copy icon 48 px, centre
//   (980,235); side padding 46 px; body weight 400, line height 66 px; H1 large medium weight, line
//   height 86 px; H2/H3 clearly bigger than body and white, ~110 px space above; bullets: 18 px dot at
//   x=78, text at x=103; inline code monospace light blue on a rounded dark grey chip; bottom fade kept.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewBodyFont
import com.gratis.app.ui.PreviewCodeModeKey
import com.gratis.app.ui.theme.GratisTheme
import com.gratis.app.ui.theme.InterTight
import com.gratis.app.ui.theme.JetBrainsMono
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var preview18Shot = 0

@OptIn(ExperimentalTextApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewRound18Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)

    private val markdown = """
        # Big Title

        The body paragraph has words and keeps going so that its lines wrap at the right padding edge of the sheet and never touch either edge of the screen, and it is long enough to need two lines and end with a descender: gyp.

        ## Second Heading

        ### Third Heading

        - first bullet
        - second bullet

        Use `inline_code` in the middle of this sentence.

        ```kotlin
        val x = 1
        ```
    """.trimIndent()

    private fun textFile(name: String = "notes.md", content: String = markdown) = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = name, mimeType = "text/markdown",
        bytes = content.toByteArray(), typeLabel = "MD", textContent = content,
    )

    private fun render(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened.value) {
                        AttachmentPreviewOverlay(item = item, onDismiss = { opened.value = false })
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "file-preview-r18-${preview18Shot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun isBright(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return r > 140 && g > 140 && b > 140
    }

    /** Ink pixels inside [box] of a captured frame (bright pixels). */
    private fun inkIn(shot: Bitmap, box: Rect): Int {
        var n = 0
        for (y in box.top.toInt() until box.bottom.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                if (isBright(shot.getPixel(x, y))) n++
            }
        }
        return n
    }

    private fun inkTopIn(shot: Bitmap, box: Rect): Int {
        for (y in box.top.toInt() until box.bottom.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                if (isBright(shot.getPixel(x, y))) return y
            }
        }
        return -1
    }

    private fun inkBottomIn(shot: Bitmap, box: Rect): Int {
        for (y in box.bottom.toInt() - 1 downTo box.top.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                if (isBright(shot.getPixel(x, y))) return y
            }
        }
        return -1
    }

    private fun bright(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return r > 150 && g > 150 && b > 150
    }

    /** Ink bounding box of the bright pixels inside a region of a captured frame. */
    private class InkBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
        val cx get() = (left + right) / 2f
        val cy get() = (top + bottom) / 2f
    }

    private fun inkBox(shot: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): InkBox {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in y0 until y1) for (x in x0 until x1) {
            if (bright(shot.getPixel(x, y))) {
                if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
            }
        }
        return InkBox(l, t, r, b)
    }

    @Test
    fun theHeaderXIsAt105And235TheCodeIconIs53By38At843AndCopyIs48At980() {
        render(textFile())
        val sheet = boundsPx("preview_file_page")
        assertEquals("sheet top y=132", 132f, sheet.top, 2f)
        assertEquals("X centre x 105", 105f, boundsPx("preview_close").center.x, 2f)
        assertEquals("X centre y 235", 235f, boundsPx("preview_close").center.y, 2f)
        assertEquals("</> centre x 843", 843f, boundsPx("preview_code_toggle").center.x, 2f)
        assertEquals("</> centre y 235", 235f, boundsPx("preview_code_toggle").center.y, 2f)
        assertEquals("copy centre x 980", 980f, boundsPx("preview_copy").center.x, 2f)
        // ROUND 22 ITEM A3: the copy icon is centred at (980, 236).
        assertEquals("copy centre y 236", 236f, boundsPx("preview_copy").center.y, 2f)

        // Pixels: the X ink is ~45 px, the </> ink is 53 x 38 px (centre 843, 235) and the copy glyph
        // is 48 px (centre 980, 235).
        val shot = capture()
        val xInk = inkBox(shot, 60, 190, 150, 280)
        assertTrue("X ink width 45 (was ${xInk.width})", xInk.width in 40..50)
        assertTrue("X ink height 45 (was ${xInk.height})", xInk.height in 40..50)
        // ROUND 23 ITEM 1.5: the </> is 52 wide x 48 tall now, centred on the same (843, 235); the
        // search window is wide enough for the 52 px glyph (805..885).
        val codeInk = inkBox(shot, 805, 195, 885, 275)
        assertTrue("</> ink width 52 (was ${codeInk.width})", codeInk.width in 47..57)
        assertTrue("</> ink height 48 (was ${codeInk.height})", codeInk.height in 43..54)
        assertEquals("</> ink centre x 843", 843f, codeInk.cx, 4f)
        assertEquals("</> ink centre y 235", 235f, codeInk.cy, 4f)
        val copyInk = inkBox(shot, 945, 195, 1015, 275)
        assertTrue("copy ink width 48 (was ${copyInk.width})", copyInk.width in 42..52)
        assertTrue("copy ink height 48 (was ${copyInk.height})", copyInk.height in 42..52)
        assertEquals("copy ink centre x 980", 980f, copyInk.cx, 4f)
        assertEquals("copy ink centre y 236", 236f, copyInk.cy, 4f)

        // ROUND 22 ITEM A3: two rounded squares, each 33 px visible, offset 14 px diagonally, 5 px
        // stroke. FRONT = UPPER-LEFT (complete); BACK = LOWER-RIGHT, hidden where the front covers it.
        // Canvas top-left is (956, 212) for the 48 px glyph centred at (980, 236).
        assertTrue("front square top edge has ink", bright(shot.getPixel(972, 215)))
        assertTrue("front square left edge has ink", bright(shot.getPixel(959, 228)))
        assertTrue("front square bottom-right corner is complete", bright(shot.getPixel(986, 242)))
        assertTrue("back square lower-right corner is visible", bright(shot.getPixel(1000, 256)))
        assertTrue("back square right edge is visible", bright(shot.getPixel(1000, 236)))
        assertTrue(
            "the back square is hidden where the front covers it",
            !bright(shot.getPixel(973, 229)),
        )
    }

    @Test
    fun theNameIsTheFullNameWithExtensionCentredOnTwoLinesWithoutEllipsis() {
        render(textFile(name = "a-very-long-markdown-file-name-with-extension.md"))
        // The full name WITH its extension is the text of the header name node.
        compose.onNodeWithText("a-very-long-markdown-file-name-with-extension.md", useUnmergedTree = true).assertExists()
        val name = boundsPx("preview_name")
        // ROUND 22 ITEM A2: the title box is 164..784 -> centre 474 (was 490).
        assertEquals("name centre x 474", 474f, name.center.x, 3f)
        // ROUND 22 ITEM A2: the two-line block is centred on the X icon (y=235): box 169..301 -> centre 235.
        assertEquals("name centre y 235 (centred on the X icon)", 235f, name.center.y, 4f)
        // Pixels: line height 24 sp = 66 px, so the first line's ink top is ~186 (it was ~219).
        val shot = capture()
        val inkTop = inkTopIn(shot, name)
        println("ROUND22 title ink top = $inkTop (was ~219, want ~186)")
        assertTrue("the title's ink top is ~28 px higher (~186; was $inkTop)", inkTop in 178..200)
        // ROUND 22 ITEM A2: weight 400 and line height 24 sp (66 px pitch between the two lines).
        assertEquals("title weight 400", 400, layoutOf("preview_name").layoutInput.style.fontWeight?.weight)
        assertEquals("title line height 24 sp", 24f, layoutOf("preview_name").layoutInput.style.lineHeight.value, 0.01f)
        val titleLayout = layoutOf("preview_name")
        assertEquals(
            "title line pitch 66 px (24 sp)",
            66f, titleLayout.getLineTop(1) - titleLayout.getLineTop(0), 3f,
        )
        val layout = layoutOf("preview_name")
        assertTrue("the long name takes two lines (was ${layout.lineCount})", layout.lineCount == 2)
        assertTrue("the name must NOT be ellipsized (no '...')", !layout.isLineEllipsized(layout.lineCount - 1))
        assertEquals("the header text keeps the extension", true, layout.layoutInput.text.text.endsWith(".md"))
    }

    @Test
    fun theCodeIconTogglesTheRawCodeViewAndTheCopyIconCopies() {
        render(textFile())
        assertTrue("rendered view first", exists("preview_file_content_markdown"))
        val toggle = compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true)
        assertEquals("rendered: code mode false", false, toggle.fetchSemanticsNode().config[PreviewCodeModeKey])
        toggle.performClick()
        compose.waitForIdle()
        assertTrue("code view shown after the </> tap", exists("preview_file_content"))
        assertEquals(
            "code mode true after the </> tap",
            true,
            compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true).fetchSemanticsNode().config[PreviewCodeModeKey]
        )
        compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("rendered view back after the second </> tap", exists("preview_file_content_markdown"))
    }

    @Test
    fun theBodyIsWeight400WithA66PxLineAndTheHeadingsAreBigWhiteWith110PxVisibleAbove() {
        render(textFile())
        // Block order: 0 H1, 1 body paragraph, 2 H2, 3 H3, 4 bullet, 5 bullet, 6 inline-code paragraph, 7 code.
        val h1 = layoutOf("preview_md_block_0")
        assertEquals("H1 weight 400", 400, h1.layoutInput.style.fontWeight?.weight)
        assertEquals("H1 23.895 sp (round 23: x0.90)", 23.895f, h1.layoutInput.style.fontSize.value, 0.01f)
        assertEquals("H1 ink #ECECEC (round 23: not pure white)", Color(0xFFECECEC), h1.layoutInput.style.color)
        assertEquals("H1 line height 86 px", 86f, h1.getLineBottom(0) - h1.getLineTop(0), 4f)

        val body = layoutOf("preview_md_block_1")
        assertEquals("body weight 400 (not light)", FontWeight.Normal.weight, body.layoutInput.style.fontWeight?.weight)
        // ROUND 20 ITEM 1: the body is a TRUE weight 400: the preview family selects the bundled Inter
        // Tight file's real wght 400 instance (no synthetic bold, no fallback).
        assertEquals("body uses the preview body font", PreviewBodyFont, body.layoutInput.style.fontFamily)
        val bodyEntry = (PreviewBodyFont as FontListFontFamily).fonts.single() as ResourceFont
        assertEquals("preview body family is declared weight 400", 400, bodyEntry.weight.weight)
        val bodyWght = bodyEntry.variationSettings.settings.single { it.axisName == "wght" }.toVariationValue(null)
        assertEquals("preview body glyphs render at wght 400", 400f, bodyWght, 0.01f)
        assertEquals("body 16.371 sp (round 23: x0.90)", 16.371f, body.layoutInput.style.fontSize.value, 0.01f)
        assertTrue("body wraps to at least 2 lines (was ${body.lineCount})", body.lineCount >= 2)
        assertEquals("body line height 66 px", 66f, body.getLineTop(1) - body.getLineTop(0), 3f)

        val h2 = layoutOf("preview_md_block_2")
        assertEquals("H2 weight 400", 400, h2.layoutInput.style.fontWeight?.weight)
        assertTrue("H2 clearly bigger than body (was ${h2.layoutInput.style.fontSize.value} sp)", h2.layoutInput.style.fontSize.value >= 19f)
        assertEquals("H2 ink #ECECEC (round 23: not pure white)", Color(0xFFECECEC), h2.layoutInput.style.color)

        val h3 = layoutOf("preview_md_block_3")
        assertTrue("H3 clearly bigger than body (was ${h3.layoutInput.style.fontSize.value} sp)", h3.layoutInput.style.fontSize.value >= 19f)
        assertEquals("H3 ink #ECECEC (round 23: not pure white)", Color(0xFFECECEC), h3.layoutInput.style.color)

        // ROUND 19 ITEM 3: the layout gap is 87 px; the VISIBLE gap (last body line's ink bottom to
        // the heading's ink top, which is what the owner measures) is ~110 px.
        val bodyBox = boundsPx("preview_md_block_1")
        val h2Box = boundsPx("preview_md_block_2")
        val h3Box = boundsPx("preview_md_block_3")
        assertEquals("layout gap above H2 is 87 px (visible ~110)", 87f, h2Box.top - bodyBox.bottom, 6f)
        assertEquals("layout gap above H3 is 87 px (visible ~110)", 87f, h3Box.top - h2Box.bottom, 6f)
        val shot = capture()
        val visibleH2 = inkTopIn(shot, h2Box) - inkBottomIn(shot, bodyBox)
        val visibleH3 = inkTopIn(shot, h3Box) - inkBottomIn(shot, h2Box)
        println("ROUND19 heading visible gaps: H2=$visibleH2 H3=$visibleH3 (was ~133, want ~110)")
        assertTrue("visible space above H2 is ~110 px (was $visibleH2)", visibleH2 in 100..120)
        assertTrue("visible space above H3 is ~110 px (was $visibleH3)", visibleH3 in 100..120)
    }

    @Test
    fun bulletsAreAn18PxDotAtX78WithTextAtX103AndInlineCodeIsAMonospaceChip() {
        render(textFile())
        // ROUND 19 ITEM 2: the dot's CENTRE is at x=78 (left edge 69) and the text starts at x=103, so
        // there are ~16 px between the dot's right edge and the text (was 7 px, "almost touching").
        val dot = boundsPx("preview_md_bullet_4")
        assertEquals("bullet dot width 18", 18f, dot.width, 2f)
        assertEquals("bullet dot height 18", 18f, dot.height, 2f)
        assertEquals("bullet dot centre x=78", 78f, dot.center.x, 2f)
        assertEquals("bullet dot left edge 69", 69f, dot.left, 2.5f)
        val item = boundsPx("preview_md_item_4")
        assertEquals("bullet text left x=103", 103f, item.left, 2.5f)
        assertTrue("the dot must not almost touch the text (gap ${item.left - dot.right} px, want ~16)", item.left - dot.right in 12f..20f)
        assertEquals("second bullet dot centre x=78", 78f, boundsPx("preview_md_bullet_5").center.x, 2f)
        // The bullet text uses the same weight-400 preview body font.
        val itemLayout = layoutOf("preview_md_item_4")
        assertEquals("bullet text weight 400", FontWeight.Normal.weight, itemLayout.layoutInput.style.fontWeight?.weight)
        assertEquals("bullet text uses the preview body font", PreviewBodyFont, itemLayout.layoutInput.style.fontFamily)

        // Inline code: the AnnotatedString span is JetBrainsMono and light blue (#6CA9EE).
        val inline = layoutOf("preview_md_block_6")
        val codeSpan = inline.layoutInput.text.spanStyles.firstOrNull { it.item.fontFamily == JetBrainsMono }
        assertTrue("the inline code must be a monospace span", codeSpan != null)
        assertEquals("inline code is light blue #6CA9EE", Color(0xFF6CA9EE), codeSpan!!.item.color)

        // The rounded dark grey chip is drawn behind the inline code: pixels of #2E2E2E inside the block.
        val shot = capture()
        val box = boundsPx("preview_md_block_6")
        var chip = 0
        for (y in box.top.toInt() until box.bottom.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                val p = shot.getPixel(x, y)
                val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
                if (kotlin.math.abs(r - 0x2E) <= 8 && kotlin.math.abs(g - 0x2E) <= 8 && kotlin.math.abs(b - 0x2E) <= 8) chip++
            }
        }
        assertTrue("a dark grey chip must be drawn behind the inline code (found $chip px)", chip > 100)
    }

    /**
     * ROUND 20 ITEM 1: the preview body must be the font's REAL weight 400, not a heavier synthetic
     * face. The SAME sentence in PreviewBodyFont must render the same ink as plain Inter Tight 400
     * (ratio ~1.0), while the family declares weight 400 and selects wght 400 explicitly.
     */
    @Test
    fun theBodyAndBulletTextAreTrueWeight400WithNoFakeBold() {
        val sample = "The quick brown fox jumps over the lazy dog, and the body text should look regular."
        val plainStyle = TextStyle(
            fontFamily = InterTight,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Normal,
            color = Color.White,
        )
        val previewStyle = plainStyle.copy(fontFamily = PreviewBodyFont)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF131313))) {
                    Column {
                        Text(sample, style = plainStyle, modifier = Modifier.testTag("weight_plain"))
                        Text(sample, style = previewStyle, modifier = Modifier.testTag("weight_preview"))
                    }
                }
            }
        }
        compose.waitForIdle()
        val shot = capture()
        val plainInk = inkIn(shot, boundsPx("weight_plain"))
        val previewInk = inkIn(shot, boundsPx("weight_preview"))
        val ratio = previewInk.toFloat() / plainInk.coerceAtLeast(1)
        println("ROUND20 weight ink: plain(400)=$plainInk preview(wght 400)=$previewInk ratio=${"%.3f".format(ratio)}")
        assertTrue("plain regular must render ink (was $plainInk)", plainInk > 500)
        assertTrue("true wght 400 must match plain Inter Tight 400, not fake bold ($previewInk vs $plainInk, ratio ${"%.3f".format(ratio)})", ratio in 0.95f..1.05f)
    }

}
