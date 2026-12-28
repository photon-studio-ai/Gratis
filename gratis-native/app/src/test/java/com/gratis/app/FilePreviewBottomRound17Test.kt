// ROUND 17 ITEM 3 (owner, 2026-12-28): THE FILE PREVIEW BOTTOM.
//
// THE CAUSE (logged here before the fix):
//   2. The file sheet is its own overlay (a Dialog before, in-window now) - it is NOT inside the app's
//      Scaffold, so Compose's LocalContentColor was left at its default BLACK. MarkdownContent's Text
//      elements set no colour of their own, so every body line, bullet, heading, number, table row and
//      code line was drawn #000000 on the #181818 sheet: invisible. The chat reply looks light because
//      the Scaffold provides LocalContentColor = onBackground (#FAF8F7 in dark). The body now provides
//      the SAME colour, and the text column is padded 67 px on both sides.
//   3. The file sheet ran in a separate Dialog window, which the platform may keep clear of the bottom
//      system-bar area, so the chat's bottom bar showed under the sheet. The sheet is now drawn in the
//      activity window (like the video preview), covers to the screen bottom, has NO Download button
//      (the reference has none) and its text fades out at the bottom.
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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

private var fileShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewBottomRound17Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private var dismissed = 0

    private val markdown = """
        # Small heading

        The body paragraph has words.

        - first bullet
        - second bullet

        1. first number
        2. second number

        | a | b |
        | - | - |

        ```kotlin
        val total = 42
        ```
    """.trimIndent()

    private fun textFile(content: String = markdown) = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = "notes.md", mimeType = "text/markdown",
        bytes = content.toByteArray(), typeLabel = "MD", textContent = content,
    )

    private fun render(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened.value) {
                        AttachmentPreviewOverlay(item = item, onDismiss = {
                            opened.value = false
                            dismissed++
                        })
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

    private fun textBounds(text: String, substring: Boolean = false) =
        compose.onNodeWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "file-preview-r17-${fileShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun countInk(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Int {
        var n = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val p = bmp.getPixel(x, y)
                val r = android.graphics.Color.red(p); val g = android.graphics.Color.green(p); val b = android.graphics.Color.blue(p)
                if (r > 170 && g > 170 && b > 170) n++
            }
        }
        return n
    }

    private fun mostCommonBright(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Int {
        val counts = HashMap<Int, Int>()
        var best = 0
        var bestCount = 0
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val p = bmp.getPixel(x, y) and 0xFFFFFF
                val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
                if (r > 200 && g > 200 && b > 200) {
                    val c = (counts[p] ?: 0) + 1
                    counts[p] = c
                    if (c > bestCount) { bestCount = c; best = p }
                }
            }
        }
        return best
    }

    @Test
    fun item3TheSheetCoversToTheBottomOfTheScreenAndHasNoDownloadButton() {
        render(textFile())
        // No Download button anywhere (the reference has none).
        assertTrue("the file sheet must not have a Download button", !exists("preview_download"))
        assertTrue(
            "no Download text must be drawn",
            compose.onAllNodesWithText("Download", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
        // The sheet reaches the bottom of the screen (y = 2400) - not a Dialog shortened by the system bars.
        val sheet = boundsPx("preview_file_page")
        assertEquals("file sheet top", 132f, sheet.top, 2f)
        assertEquals("file sheet right", 1080f, sheet.right, 1f)
        assertEquals("file sheet bottom must be the screen bottom", 2400f, sheet.bottom, 1f)
        val shot = capture()
        // The bottom rows are the sheet's own #181818 in left, middle and right: the chat behind
        // (#101010 here) can never show through under the sheet.
        for ((label, x) in listOf("left" to 30, "middle" to 540, "right" to 1050)) {
            val p = shot.getPixel(x, 2392)
            assertEquals(
                "bottom $label pixel must be the sheet fill #181818 (was ${Integer.toHexString(p)})",
                0x181818, p and 0xFFFFFF
            )
            val p2 = shot.getPixel(x, 2380)
            assertEquals("row 2380 $label must be the sheet fill #181818", 0x181818, p2 and 0xFFFFFF)
        }
        // Text fades out at the bottom: the fade overlays the last 140 px down to the screen bottom.
        assertTrue("the bottom fade must exist", exists("preview_file_fade"))
        val fade = boundsPx("preview_file_fade")
        assertEquals("the fade ends at the screen bottom", 2400f, fade.bottom, 2f)
        assertEquals("the fade is the last 140 px", 140f, fade.height, 2f)
    }

    @Test
    fun item3TheLastTextScrollsUnderTheBottomFade() {
        val long = (1..80).joinToString("\n\n") { "Line $it of a long file that has to scroll." }
        render(textFile(long))
        compose.onNodeWithTag("preview_file_content_markdown", useUnmergedTree = true).performTouchInput {
            swipeUp()
        }
        compose.waitForIdle()
        // The fade is still drawn at the bottom; the sheet still reaches 2400 after scrolling.
        assertTrue(exists("preview_file_fade"))
        assertEquals(2400f, boundsPx("preview_file_page").bottom, 1f)
        val shot = capture()
        val p = shot.getPixel(540, 2396)
        assertEquals("bottom pixel stays the sheet fill", 0x181818, p and 0xFFFFFF)
    }
}
