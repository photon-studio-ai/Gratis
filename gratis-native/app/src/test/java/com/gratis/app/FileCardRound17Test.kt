// ROUND 17 ITEM 4 (owner, 2026-12-28): THE FILE CARD NAME SITS BELOW THE BADGE AND THE X.
//
// THE CAUSE (logged before the fix): the FILE card's name was ONE centred Text over the whole 264 x 264
// card (`align(Center).fillMaxWidth().padding(22)`), drawn in the same z-order as the badge and the X, so a
// 3-line name ran under the "MD" badge at the top-left and under the remove X at the top-right.
//
// THE FIX: badge top-left 22 px in; the name is LEFT aligned, its box starts 22 px from the left edge
// and 90 px from the card's top (badge ends ~88 px, the X circle ends 83 px), 220 px wide (22 px on the
// right too), max 3 lines with "..." after that.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ComposerAttachmentStrip
import com.gratis.app.ui.theme.GratisTheme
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
class FileCardRound17Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val attachments = mutableStateOf(emptyList<ComposerAttachment>())

    private fun file(id: String, name: String, type: String = "MD") = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = name,
        mimeType = "text/markdown",
        bytes = "hello".toByteArray(),
        typeLabel = type,
        textContent = "hello",
    )

    private fun render() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ComposerAttachmentStrip(
                        attachments = attachments.value,
                        removal = null,
                        onRemove = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun theCardNameStarts22FromTheLeftAtY90BelowTheBadgeAndTheX() {
        attachments.value = listOf(file("f", "meeting-notes.md", "MD"))
        render()
        val tile = bounds("attachment_tile_f")
        val badge = bounds("attachment_file_type_f")
        val x = bounds("attachment_remove_f")
        val name = bounds("attachment_file_name_f")

        // Card 264 x 264; ROUND 18 ITEM 2 moved the badge to 21 px left / 20 px top, 83 x 59 px.
        assertEquals("card width", 264f, tile.width, 2f)
        assertEquals("card height", 264f, tile.height, 2f)
        assertEquals("badge left is 21 px in", tile.left + 21f, badge.left, 2.5f)
        assertEquals("badge top is 20 px in", tile.top + 20f, badge.top, 2.5f)
        // X: 66 px circle, centre 50 px from the top and the right.
        assertEquals("X centre from top", tile.top + 50f, x.center.y, 1.5f)
        assertEquals("X centre from right", tile.right - 50f, x.center.x, 1.5f)

        // Name: LEFT aligned, starting 22 px from the left, first line at ~y=90 inside the card.
        assertEquals("name left is 22 px in", tile.left + 22f, name.left, 2.5f)
        assertEquals("name first line starts at ~90 px down", tile.top + 90f, name.top, 3f)
        assertEquals("name is 22 px from the right too (220 px wide)", 220f, name.width, 3f)
        assertEquals("name ends 22 px from the card's right edge", tile.right - 22f, name.right, 3f)

        // BELOW the badge and BELOW the X - no overlap: the name starts under both of them.
        assertTrue(
            "the name must sit below the badge (name top ${name.top}, badge bottom ${badge.bottom})",
            name.top >= badge.bottom - 3f
        )
        assertTrue(
            "the name must sit below the X circle (name top ${name.top}, X bottom ${x.bottom})",
            name.top >= x.bottom - 1f
        )
        // The X and the badge must not be inside the name's rectangle at all.
        assertTrue("the badge is fully above the name", badge.bottom <= name.top + 3f)
        assertTrue("the X is fully above the name", x.bottom <= name.top + 1f)
    }

    @Test
    fun aLongNameWrapsOverThreeLeftAlignedLinesAndEndsWithEllipsis() {
        attachments.value = listOf(
            file("f", "a-very-long-file-name-that-needs-more-than-three-lines-to-show.md", "MD")
        )
        render()
        val tile = bounds("attachment_tile_f")
        val name = bounds("attachment_file_name_f")
        assertEquals("long name left 22 px in", tile.left + 22f, name.left, 2.5f)
        assertEquals("long name top ~90 px down", tile.top + 90f, name.top, 3f)
        assertEquals("long name column 220 px wide", 220f, name.width, 3f)

        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag("attachment_file_name_f", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals("a long name is clamped to 3 lines", 3, layout.lineCount)
        assertTrue(
            "the 3rd line must end with an ellipsis (the name is longer than 3 lines)",
            layout.isLineEllipsized(2)
        )
        // Each line is left aligned inside the text box: the line left is the box left (the text is not
        // centred: its first line starts where the paragraph starts).
        assertEquals("line 1 starts at the box's left", 0f, layout.getLineLeft(0), 0.5f)
        // The name box ends above the card's bottom edge.
        assertTrue("the 3-line name stays inside the card", name.bottom <= tile.bottom - 2f)
    }
}
