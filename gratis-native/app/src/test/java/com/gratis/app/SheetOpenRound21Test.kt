// ROUND 21 ITEM 4 (owner, 2026-12-30): SHEET OPENING.
//
// THE BUG: every sheet started its slide at 78 % (the first visible frame was already ~75 % up, it
// "lagged, then jumped"), the model sheet used a different 22/46/88 curve, and the file preview parsed
// and laid out its markdown during the slide's first frame so that frame arrived late and the next frame
// was already far along.
//
// FIX: ALL sheets use one ease-out table — 10, 40, 75, 87, 95, 99, 100 % at 33 ms steps over 198 ms —
// the dim is a pure function of the sheet top (so it fades with the same table), and each sheet is
// composed/measured/drawn once BEFORE its slide clock starts (one warm-up frame). The file preview
// parses its markdown before the sheet is composed at all.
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
import com.gratis.app.ui.MODEL_OPEN_MS
import com.gratis.app.ui.MODEL_OPEN_P
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.SHEET_OPEN_DURATION_MS
import com.gratis.app.ui.SHEET_OPEN_MS
import com.gratis.app.ui.SHEET_OPEN_P
import com.gratis.app.ui.SheetScrimAlphaKey
import com.gratis.app.ui.modelOpenProgressAt
import com.gratis.app.ui.sheetProgressAt
import com.gratis.app.ui.sheetScrimAlphaAt
import com.gratis.app.ui.sheetTopAt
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

private var sheetOpenShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class SheetOpenRound21Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val markdown = """
        # Big heading

        A paragraph long enough to wrap across more than one line and prove the markdown was laid out before the slide started and never jumped.

        - first bullet
        - second bullet
    """.trimIndent()

    private fun textFile() = PreviewAttachment(
        id = "f1", kind = ComposerAttachmentKind.FILE, name = "notes.md", mimeType = "text/markdown",
        bytes = markdown.toByteArray(), typeLabel = "MD", textContent = markdown,
    )

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "sheet-open-r21-${sheetOpenShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    @Test
    fun allSheetsShareTheOwnersEaseOutTable() {
        // ROUND 21 ITEM 4: 10, 40, 75, 87, 95, 99, 100 % at 33 ms steps, ~200 ms (198 ms).
        assertEquals(198, SHEET_OPEN_DURATION_MS)
        assertTrue(SHEET_OPEN_MS.contentEquals(longArrayOf(0L, 33L, 66L, 99L, 132L, 165L, 198L)))
        assertTrue(SHEET_OPEN_P.contentEquals(floatArrayOf(0.10f, 0.40f, 0.75f, 0.87f, 0.95f, 0.99f, 1f)))
        val expected = floatArrayOf(0.10f, 0.40f, 0.75f, 0.87f, 0.95f, 0.99f, 1f)
        for (i in expected.indices) {
            assertEquals("sheet progress at ${SHEET_OPEN_MS[i]} ms", expected[i], sheetProgressAt(SHEET_OPEN_MS[i]), 0.001f)
            assertEquals("model sheet uses the same table at ${MODEL_OPEN_MS[i]} ms", expected[i], modelOpenProgressAt(MODEL_OPEN_MS[i]), 0.001f)
            assertTrue("the model table is the shared table", MODEL_OPEN_P[i] == SHEET_OPEN_P[i] && MODEL_OPEN_MS[i] == SHEET_OPEN_MS[i])
        }
        // The dim is a pure function of the sheet top: 60 % at rest and 0 at the screen bottom, so it
        // follows the same 10/40/75/87/95/99/100 table on every frame.
        for (p in expected) {
            val top = sheetTopAt(2400f, 1263f, p)
            assertEquals("scrim alpha follows the sheet top at p=$p", 0.6f * p, sheetScrimAlphaAt(top, 1263f, 2400f), 0.01f)
        }
    }

    @Test
    fun theFilePreviewFirstFrameIsTenPercentUpWithMarkdownAlreadyLaidOut() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = textFile(), onDismiss = {})
                }
            }
        }
        compose.waitForIdle()

        // First visible frame: 10 % of the 2400 -> 132 travel = top 2173.2, never ~75 % up.
        val firstTop = bounds("preview_file_page").top
        val tenPercentTop = sheetTopAt(2400f, 132f, 0.10f)
        assertEquals("the first frame is at 10 % of the travel (top $firstTop)", tenPercentTop, firstTop, 8f)
        val scrim = compose.onNodeWithTag("preview_file_scrim", useUnmergedTree = true)
            .fetchSemanticsNode().config[SheetScrimAlphaKey]
        assertEquals("the dim at the first frame is 60 % x 10 %", 0.6f * 0.10f, scrim, 0.02f)

        // The markdown is ALREADY parsed and laid out on that first frame (not during the slide).
        // Its on-screen bounds at 10 % are clipped by the still-short sheet (the block is below the
        // visible 227 px), so the proof is the TEXT LAYOUT RESULT: the block has its full measured size
        // before any slide frame runs.
        assertTrue("the markdown content must already be composed", exists("preview_file_content_markdown"))
        assertTrue("the first markdown block must already be laid out", exists("preview_md_block_0"))
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("preview_md_block_0", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val blockLayout = results.single()
        assertTrue(
            "the first markdown block must be fully laid out before the slide (lines=${blockLayout.lineCount}, height=${blockLayout.size.height})",
            blockLayout.lineCount >= 1 && blockLayout.size.height > 20f,
        )
        assertTrue("the first markdown block must span the content width (${blockLayout.size.width})", blockLayout.size.width > 500f)

        // Step the clock and read every frame: monotonic upward, intermediate frames, ~198 ms total.
        val tops = mutableListOf(firstTop)
        var t = 0
        while (t < 340 && bounds("preview_file_page").top > 133f) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            t += 16
            if (exists("preview_file_page")) tops += bounds("preview_file_page").top
        }
        for (i in 1 until tops.size) {
            assertTrue("the sheet must only move up (frame $i: ${tops[i - 1]} -> ${tops[i]})", tops[i] <= tops[i - 1] + 0.5f)
        }
        assertTrue("the slide must show intermediate positions", tops.any { it > 200f && it < 2200f })
        assertEquals("the sheet settles at y=132", 132f, tops.last(), 2f)
        assertTrue("the open slide must take about 200 ms (measured ${t}ms)", t in 160..300)
        compose.mainClock.autoAdvance = true
    }
}
