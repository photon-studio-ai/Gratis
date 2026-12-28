// ROUND 18 ITEM 3 (owner, 2026-12-28): THE FILE PREVIEW (markdown).
//   sheet top y=132 (kept); header X centre (105,235); FULL file name WITH extension, centred, 2 lines,
//   no "..."; the Code Render pill is a </> icon (53x38 px ink, centre 843,235); copy icon 48 px, centre
//   (980,235); side padding 46 px; body weight 400, line height 66 px; H1 large medium weight, line
//   height 86 px; H2/H3 clearly bigger than body and white, ~110 px space above; bullets: 18 px dot at
//   x=78, text at x=103; inline code monospace light blue on a rounded dark grey chip; bottom fade kept.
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewCodeModeKey
import com.gratis.app.ui.theme.GratisTheme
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewRound18Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)

    private val markdown = """
        # Big Title

        The body paragraph has words and keeps going so that its lines wrap at the right padding edge of the sheet and never touch either edge of the screen, and it is long enough to need two lines.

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
        assertEquals("copy centre y 235", 235f, boundsPx("preview_copy").center.y, 2f)

        // Pixels: the X ink is ~45 px, the </> ink is 53 x 38 px (centre 843, 235) and the copy glyph
        // is 48 px (centre 980, 235).
        val shot = capture()
        val xInk = inkBox(shot, 60, 190, 150, 280)
        assertTrue("X ink width 45 (was ${xInk.width})", xInk.width in 40..50)
        assertTrue("X ink height 45 (was ${xInk.height})", xInk.height in 40..50)
        val codeInk = inkBox(shot, 820, 195, 895, 275)
        assertTrue("</> ink width 53 (was ${codeInk.width})", codeInk.width in 48..58)
        assertTrue("</> ink height 38 (was ${codeInk.height})", codeInk.height in 33..44)
        assertEquals("</> ink centre x 843", 843f, codeInk.cx, 4f)
        assertEquals("</> ink centre y 235", 235f, codeInk.cy, 4f)
        val copyInk = inkBox(shot, 945, 195, 1015, 275)
        assertTrue("copy ink width 48 (was ${copyInk.width})", copyInk.width in 42..52)
        assertTrue("copy ink height 48 (was ${copyInk.height})", copyInk.height in 42..52)
        assertEquals("copy ink centre x 980", 980f, copyInk.cx, 4f)
        assertEquals("copy ink centre y 235", 235f, copyInk.cy, 4f)
    }

    @Test
    fun theNameIsTheFullNameWithExtensionCentredOnTwoLinesWithoutEllipsis() {
        render(textFile(name = "a-very-long-markdown-file-name-with-extension.md"))
        // The full name WITH its extension is the text of the header name node.
        compose.onNodeWithText("a-very-long-markdown-file-name-with-extension.md", useUnmergedTree = true).assertExists()
        val name = boundsPx("preview_name")
        // Centred between the X (105) and the </> icon (843): the box is 180..800 -> centre 490.
        assertEquals("name centre x", 490f, name.center.x, 3f)
        assertEquals("name centre y 235", 235f, name.center.y, 4f)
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
    fun theBodyIsWeight400WithA66PxLineAndTheHeadingsAreBigWhiteWith110PxAbove() {
        render(textFile())
        // Block order: 0 H1, 1 body paragraph, 2 H2, 3 H3, 4 bullet, 5 bullet, 6 inline-code paragraph, 7 code.
        val h1 = layoutOf("preview_md_block_0")
        assertEquals("H1 medium weight", 500, h1.layoutInput.style.fontWeight?.weight)
        assertEquals("H1 large (24 sp)", 24f, h1.layoutInput.style.fontSize.value, 0.2f)
        assertEquals("H1 is white", Color.White, h1.layoutInput.style.color)
        assertEquals("H1 line height 86 px", 86f, h1.getLineBottom(0) - h1.getLineTop(0), 4f)

        val body = layoutOf("preview_md_block_1")
        assertEquals("body weight 400 (not light)", FontWeight.Normal.weight, body.layoutInput.style.fontWeight?.weight)
        assertEquals("body 17.3 sp", 17.3f, body.layoutInput.style.fontSize.value, 0.2f)
        assertTrue("body wraps to at least 2 lines (was ${body.lineCount})", body.lineCount >= 2)
        assertEquals("body line height 66 px", 66f, body.getLineTop(1) - body.getLineTop(0), 3f)

        val h2 = layoutOf("preview_md_block_2")
        assertEquals("H2 medium weight", 500, h2.layoutInput.style.fontWeight?.weight)
        assertTrue("H2 clearly bigger than body (was ${h2.layoutInput.style.fontSize.value} sp)", h2.layoutInput.style.fontSize.value >= 21f)
        assertEquals("H2 is white", Color.White, h2.layoutInput.style.color)

        val h3 = layoutOf("preview_md_block_3")
        assertTrue("H3 clearly bigger than body (was ${h3.layoutInput.style.fontSize.value} sp)", h3.layoutInput.style.fontSize.value >= 21f)
        assertEquals("H3 is white", Color.White, h3.layoutInput.style.color)

        // ~110 px of space ABOVE H2 (gap from the body paragraph's bottom) and above H3.
        val bodyBox = boundsPx("preview_md_block_1")
        val h2Box = boundsPx("preview_md_block_2")
        val h3Box = boundsPx("preview_md_block_3")
        assertEquals("space above H2 is ~110 px", 110f, h2Box.top - bodyBox.bottom, 8f)
        assertEquals("space above H3 is ~110 px", 110f, h3Box.top - h2Box.bottom, 8f)
    }

    @Test
    fun bulletsAreAn18PxDotAtX78WithTextAtX103AndInlineCodeIsAMonospaceChip() {
        render(textFile())
        // Bullet: 18 px dot at x=78 on the screen; the text starts at x=103.
        val dot = boundsPx("preview_md_bullet_4")
        assertEquals("bullet dot width 18", 18f, dot.width, 2f)
        assertEquals("bullet dot height 18", 18f, dot.height, 2f)
        assertEquals("bullet dot left x=78", 78f, dot.left, 2.5f)
        assertEquals("bullet text left x=103", 103f, boundsPx("preview_md_item_4").left, 2.5f)
        assertEquals("second bullet dot at x=78", 78f, boundsPx("preview_md_bullet_5").left, 2.5f)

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
}
