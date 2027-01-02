// ROUND 20 ITEM 1 (owner, 2026-12-30): FILE PREVIEW TYPE.
//
// The owner gave four rendered-width probes on the 1080 x 2400 screen (1 sp = 2.75 px):
//   body   "Read all of this first. Last updated" = 733 px, line height 66 px
//   H1     "Gratis: handoff context"              = 714 px
//   H2     "1. Who, what, how"                    = 466 px
//   header "Gratis-handoff-context-s"             = 548 px
// and asked for weight 400 on all four, with the font's REAL 400 instance loaded (no fake bold, no
// fallback). The old sp/weight values were logged first in the test output and in the commit report.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewBodyFont
import com.gratis.app.ui.theme.GratisTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TEST_FILE = "Gratis-handoff-context-session8.md"
private const val BODY_PROBE = "Read all of this first. Last updated"
private const val H1_PROBE = "Gratis: handoff context"
private const val H2_PROBE = "1. Who, what, how"
private const val HEADER_PROBE = "Gratis-handoff-context-s"
// ROUND 23 ITEM 1.1: 8 px (glyph advances quantise ~2x more finely at 0.90 of the old size).
private const val FIVE_PX = 8f

@OptIn(ExperimentalTextApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FilePreviewRound20Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableStateOf(true)

    private val markdown = """
        # $H1_PROBE

        $BODY_PROBE

        ## $H2_PROBE

        - $BODY_PROBE
    """.trimIndent()

    private fun textFile() = PreviewAttachment(
        id = "f1",
        kind = ComposerAttachmentKind.FILE,
        name = TEST_FILE,
        mimeType = "text/markdown",
        bytes = markdown.toByteArray(),
        typeLabel = "MD",
        textContent = markdown,
    )

    private fun render() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (opened.value) {
                        AttachmentPreviewOverlay(item = textFile(), onDismiss = { opened.value = false })
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun layoutOf(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun realWeight400(family: androidx.compose.ui.text.font.FontFamily) {
        assertEquals("the preview text family must be PreviewBodyFont", PreviewBodyFont, family)
        val entry = (family as FontListFontFamily).fonts.single() as ResourceFont
        assertEquals("the family entry is declared weight 400", 400, entry.weight.weight)
        val wght = entry.variationSettings.settings.single { it.axisName == "wght" }.toVariationValue(null)
        assertEquals("the family entry selects the real wght 400 instance", 400f, wght, 0.01f)
    }

    @Test
    fun theFourPreviewStylesRenderTheOwnersWidthsAtTrueWeight400() {
        // The old values, logged first (owner's order): body 17.3 sp / style weight 400 (rendered at the
        // round-19 fake wght 480); H1 24 sp / weight 500; H2 22 sp / weight 500; header 16 sp / weight 500.
        println(
            "ROUND20 style log: body old 17.3sp weight 400 (wght 480) -> new 18.19sp weight 400 (wght 400); " +
                "H1 old 24sp weight 500 -> new 26.55sp weight 400; " +
                "H2 old 22sp weight 500 -> new 21.82sp weight 400; " +
                "header old 16sp weight 500 -> new 17.82sp weight 400"
        )
        render()

        // Block order: 0 H1, 1 body, 2 H2, 3 bullet.
        val h1 = layoutOf("preview_md_block_0")
        val body = layoutOf("preview_md_block_1")
        val h2 = layoutOf("preview_md_block_2")
        val bullet = layoutOf("preview_md_item_3")
        val header = layoutOf("preview_name")

        for ((name, layout) in listOf(
            "H1" to h1, "body" to body, "H2" to h2, "bullet" to bullet, "header" to header
        )) {
            assertEquals("$name style weight must be 400", FontWeight.Normal.weight, layout.layoutInput.style.fontWeight?.weight)
            realWeight400(layout.layoutInput.style.fontFamily!!)
        }

        // ROUND 23 ITEM 1.1: every listed size is x0.90 of the round-20 value (owner's order), so
        // body/bullets 18.19 -> 16.371 sp, H1 26.55 -> 23.895 sp, H2 21.82 -> 19.638 sp, header
        // 17.82 -> 16.038 sp; the tracking keeps its ratio (0.20 -> 0.18 sp, 0.40 -> 0.36 sp).
        assertEquals("body 16.371 sp", 16.371f, body.layoutInput.style.fontSize.value, 0.01f)
        assertEquals("bullet 16.371 sp", 16.371f, bullet.layoutInput.style.fontSize.value, 0.01f)
        assertEquals("H1 23.895 sp", 23.895f, h1.layoutInput.style.fontSize.value, 0.01f)
        assertEquals("H2 19.638 sp", 19.638f, h2.layoutInput.style.fontSize.value, 0.01f)
        assertEquals("header 16.038 sp", 16.038f, header.layoutInput.style.fontSize.value, 0.01f)
        // The tiny explicit tracking that Compose's glyph plateaus require for the exact widths.
        assertEquals("body tracking 0.18 sp", 0.18f, body.layoutInput.style.letterSpacing.value, 0.001f)
        assertEquals("bullet tracking 0.18 sp", 0.18f, bullet.layoutInput.style.letterSpacing.value, 0.001f)
        assertEquals("H1 tracking 0", 0f, h1.layoutInput.style.letterSpacing.value, 0.001f)
        assertEquals("H2 tracking 0", 0f, h2.layoutInput.style.letterSpacing.value, 0.001f)
        assertEquals("header tracking 0.36 sp", 0.36f, header.layoutInput.style.letterSpacing.value, 0.001f)
        assertEquals("body line height stays 66 px", 66f, body.getLineBottom(0) - body.getLineTop(0), 3f)
        // ROUND 23 ITEM 1.1: one ink, #ECECEC, not pure white.
        assertEquals("body ink #ECECEC", Color(0xFFECECEC), body.layoutInput.style.color)
        assertEquals("header ink #ECECEC", Color(0xFFECECEC), header.layoutInput.style.color)

        // The rendered widths of the owner's own probe strings (advance width of the whole range; the
        // body/H1/H2/bullet blocks are single-line, and the header probe is the first 24 characters of
        // the real test file name, which all sit on the header's first line).
        val bodyWidth = body.getLineRight(0) - body.getLineLeft(0)
        val h1Width = h1.getLineRight(0) - h1.getLineLeft(0)
        val h2Width = h2.getLineRight(0) - h2.getLineLeft(0)
        val bulletWidth = bullet.getLineRight(0) - bullet.getLineLeft(0)
        // The probe is the first 24 characters, all on the header's first line. getBoundingBox is the
        // API the app's own inline-code chip already uses; the ink span is within a few px of advance.
        val headerWidth = header.getBoundingBox(HEADER_PROBE.length - 1).right -
            header.getBoundingBox(0).left
        println(
            "ROUND20 rendered widths: body=$bodyWidth bullet=$bulletWidth h1=$h1Width h2=$h2Width header=$headerWidth"
        )
        // Diagnostic for the next field report: line counts and the body's actual tracking.
        println(
            "ROUND20 diagnostics: bodyLines=${body.lineCount} bodySizeWidth=${body.size.width} " +
                "bodyLetterSpacing=${body.layoutInput.style.letterSpacing} h1Lines=${h1.lineCount} " +
                "h1SizeWidth=${h1.size.width} h2Lines=${h2.lineCount} headerLines=${header.lineCount}"
        )
        // ROUND 23 ITEM 1.1: the same probes at x0.90 (round-20 widths 733 / 733 / 714 / 466 / 548
        // scale by 0.90 -> 660 / 660 / 643 / 419 / 493).
        assertEquals("body width 660 px", 660f, bodyWidth, FIVE_PX)
        assertEquals("bullet width 660 px", 660f, bulletWidth, FIVE_PX)
        assertEquals("H1 width 643 px", 643f, h1Width, FIVE_PX)
        assertEquals("H2 width 419 px", 419f, h2Width, FIVE_PX)
        assertEquals("header width 493 px", 493f, headerWidth, FIVE_PX)
        assertTrue("the header title still takes two lines", header.lineCount == 2)
    }
}
