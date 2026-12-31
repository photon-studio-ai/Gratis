// ROUND 21 ITEM 5 (owner, 2026-12-30): FILE PREVIEW HEADER.
//
// THE BUG: the file-name title box was 100 px tall while two lines at 17.82 sp / lineHeight 20 sp need
// 110 px, so the second line was measured inside a 100 px constraint and cut in half.
//
// FIX: the title box is 116 px (both 55 px lines fit, centred at screen y=260 as before) and the header
// is 210 px, so the markdown body starts at screen y=342, below the whole header.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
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

private var headerShot = 0
private const val LONG_NAME = "Gratis-handoff-context-session8.md"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewHeaderRound21Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val markdown = """
        # Big heading

        The body paragraph starts below the two-line header and keeps going with enough words to wrap onto a second line cleanly.
    """.trimIndent()

    private fun textFile() = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = LONG_NAME, mimeType = "text/markdown",
        bytes = markdown.toByteArray(), typeLabel = "MD", textContent = markdown,
    )

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "header-r21-${headerShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun bright(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return r > 150 && g > 150 && b > 150
    }

    @Test
    fun theHeaderFitsTwoFullTitleLinesAndTheBodyStartsBelowIt() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = textFile(), onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
        assertTrue("the file preview must be open", exists("preview_file_page"))

        val header = bounds("preview_file_header")
        val name = bounds("preview_name")
        val layout = layoutOf("preview_name")
        val step = layout.getLineTop(1) - layout.getLineTop(0)

        assertEquals("the long title takes 2 lines", 2, layout.lineCount)
        // ROUND 22 ITEM A2: line height is 24 sp = 66 px per line (was 20 sp = 55 px).
        assertTrue("line height is about 66 px (was $step)", step in 62f..70f)
        // The second line is COMPLETELY inside the measured text height (not cut): its bottom is at or
        // before size.height, and the text node is at least two full lines tall.
        assertTrue(
            "the second line must fit inside the title's measured height (line2Bottom=${layout.getLineBottom(1)}, height=${layout.size.height})",
            layout.getLineBottom(1) <= layout.size.height + 0.5f,
        )
        assertTrue("the title node must be at least 2 x 66 px (was ${name.height})", name.height >= 2f * step - 3f)
        // ROUND 22 ITEM A2: the title block is 132 px tall (2 x 66 px lines).
        assertTrue("the title node must fit without clipping (was ${name.height})", name.height <= 132f + 2f)

        // The header is 210 px tall (sheet top 132 -> header bottom 342); the markdown body starts below it.
        assertEquals("header bottom is sheet top 132 + 210", 342f, header.bottom, 2f)
        assertTrue("the body must exist", exists("preview_file_content_markdown"))
        val body = bounds("preview_file_content_markdown")
        assertTrue("the body must start below the header (body top ${body.top}, header bottom ${header.bottom})", body.top >= header.bottom - 0.5f)

        // Pixels: there is real ink in BOTH title lines and none below the header overlaps it.
        val shot = capture()
        var firstLineInk = 0
        var secondLineInk = 0
        var belowHeaderInk = 0
        val split = (name.top + step).toInt()
        for (y in name.top.toInt() until name.bottom.toInt()) {
            for (x in name.left.toInt() until name.right.toInt()) {
                if (bright(shot.getPixel(x, y))) {
                    if (y < split) firstLineInk++ else secondLineInk++
                }
            }
        }
        for (y in header.bottom.toInt() until minOf(shot.height, header.bottom.toInt() + 8)) {
            for (x in 0 until shot.width) {
                if (bright(shot.getPixel(x, y))) belowHeaderInk++
            }
        }
        assertTrue("the first title line must have ink (found $firstLineInk)", firstLineInk > 100)
        assertTrue("the SECOND title line must have full ink, not a half-cut line (found $secondLineInk)", secondLineInk > 100)
        // The 8 px immediately under the header are the gap before the body's 16 px top pad: no title
        // ink may spill there.
        assertTrue("title ink must stay inside the header (found $belowHeaderInk bright px just below it)", belowHeaderInk == 0)
    }
}
