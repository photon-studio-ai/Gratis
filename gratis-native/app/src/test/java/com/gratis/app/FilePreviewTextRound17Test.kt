// ROUND 17 ITEMS 2 + 3 (owner, 2026-12-28): THE FILE PREVIEW TEXT AND THE FILE PREVIEW BOTTOM.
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
class FilePreviewRound17Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)
    private var dismissed = 0

    private val markdown = """
        # Small heading

        The body paragraph has words and keeps going so that its lines wrap at the right padding edge of the sheet and never touch either edge of the screen.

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
    fun item2AllMarkdownTextIsTheChatReplyLightInkAndTheColumnIsInset67Px() {
        render(textFile())
        assertTrue("the markdown body must be there", exists("preview_file_content_markdown"))
        // Every markdown element the owner lists has a text node whose LEFT edge is 67 px in:
        // heading, body, both bullets, both numbers, the table row.
        val texts46 = listOf(
            "Small heading",
            "The body paragraph has words",
            "| a | b |",
        )
        // ROUND 18 ITEM 3: the side padding is 46 px (it was 67 in round 17).
        for (t in texts46) {
            val b = textBounds(t, substring = true)
            assertEquals("left edge of \"$t\" must be 46 px in", 46f, b.left, 2.5f)
            assertTrue("\"$t\" must not run past the right edge (right ${b.right})", b.right <= 1080f - 40f)
        }
        // ROUND 18 ITEM 3: the list text sits at x=103 (bullet dot at x=78, text 57 px in from the 46 px margin).
        for (t in listOf("first bullet", "second bullet", "first number", "second number")) {
            val b = textBounds(t, substring = true)
            assertEquals("left edge of \"$t\" must be 103 px in", 46f + 57f, b.left, 2.5f)
            assertTrue("\"$t\" must not run past the right edge (right ${b.right})", b.right <= 1080f - 40f)
        }
        // The code line lives inside the code card (12 dp card padding): it is also at least 46 px in.
        val codeLine = textBounds("val total = 42", substring = true)
        assertTrue("the code line must be at least 46 px in (left ${codeLine.left})", codeLine.left >= 46f)
        assertTrue("the code line must end before the right padding (right ${codeLine.right})", codeLine.right <= 1080f - 46f + 1f)

        // The pixels prove the ink is the SAME LIGHT COLOUR as chat replies (dark theme onBackground
        // #FAF8F7); before the fix the body area had ZERO light pixels (black on the dark sheet).
        val shot = capture()
        val body = boundsPx("preview_file_content_markdown")
        val y0 = body.top.toInt()
        val y1 = (body.bottom - 150f).toInt()
        val ink = countInk(shot, 0, 1080, y0, y1)
        assertTrue("the markdown body must have light ink (found $ink light pixels)", ink > 1500)
        val dominant = mostCommonBright(shot, 0, 1080, y0, y1)
        assertEquals(
            "the markdown ink is #ECECEC (round 23: the one preview ink)",
            0xECECEC, dominant
        )
        // Left and right insets, measured on the pixels: the bullet hangs 13 dp left of the 67 px text
        // column (about 31 px, like the chat's reply bullets) but NO ink touches either screen edge; the
        // wrapped paragraph lines reach the right padding (67 px) and never cross it.
        var leftmost = Int.MAX_VALUE
        var maxInk = 0
        for (y in y0 until y1) {
            for (x in 0 until 200) {
                val p = shot.getPixel(x, y)
                if (android.graphics.Color.red(p) > 170 && android.graphics.Color.green(p) > 170 && android.graphics.Color.blue(p) > 170) {
                    if (x < leftmost) leftmost = x
                    break
                }
            }
            for (x in 1079 downTo 900) {
                val p = shot.getPixel(x, y)
                if (android.graphics.Color.red(p) > 170 && android.graphics.Color.green(p) > 170 && android.graphics.Color.blue(p) > 170) {
                    if (x > maxInk) maxInk = x
                    break
                }
            }
        }
        assertTrue("no markdown ink may touch the left edge (leftmost light x $leftmost)", leftmost >= 42)
        assertTrue("no markdown ink may cross the right padding (rightmost light x $maxInk)", maxInk <= 1080f - 46f + 2f)
        assertTrue("the wrapped body must use the text column up to the right padding (rightmost light x $maxInk)", maxInk >= 930)

        // The Code view (raw text) is the same light ink too, and its first glyph starts 67 px in.
        compose.onNodeWithTag("preview_code_toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val code = boundsPx("preview_file_content")
        val shot2 = capture()
        val codeInk = countInk(shot2, 60, 1020, code.top.toInt(), (code.bottom - 150f).toInt())
        assertTrue("the code view must have light ink (found $codeInk)", codeInk > 200)
        var codeLeft = Int.MAX_VALUE
        for (y in code.top.toInt() until (code.bottom - 150f).toInt()) {
            for (x in 0 until 200) {
                val p = shot2.getPixel(x, y)
                if (android.graphics.Color.red(p) > 170 && android.graphics.Color.green(p) > 170 && android.graphics.Color.blue(p) > 170) {
                    if (x < codeLeft) codeLeft = x
                    break
                }
            }
        }
        assertTrue("the code text must start 46 px in (leftmost light x $codeLeft)", codeLeft in 43..50)
    }
}
