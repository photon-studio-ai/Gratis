// ROUND 16 ITEM C (owner, 2026-12-28): THE FILE CARD — layout and entrance motion.
//
// After the file picker returns the FILE card scales up from small at its bottom-left in ~170 ms, then
// its X fades in. The card itself: 264 x 264, 22 px inside the box (x=67 on the screen), radius 48,
// 2 px #555 outline, NO fill; a thin outlined type badge ("MD", "PDF") top-left; the name in white,
// 3 lines, WITHOUT the extension.
package com.gratis.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import com.gratis.app.ui.AttachmentEnterScaleKey
import com.gratis.app.ui.AttachmentRemoveAlphaKey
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
class FileCardRound16Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val attachments = mutableStateOf(emptyList<ComposerAttachment>())
    private val entering = mutableStateOf<String?>(null)

    private fun file(id: String, name: String = "report.md", type: String = "MD") = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = name,
        mimeType = "text/markdown",
        bytes = "hello".toByteArray(),
        typeLabel = type,
        textContent = "hello",
    )

    private fun image(id: String) = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.IMAGE,
        name = "$id.png",
        mimeType = "image/png",
        bytes = ByteArray(32) { 1 },
        bitmap = null,
        typeLabel = "Image",
    )

    private fun render() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ComposerAttachmentStrip(
                        attachments = attachments.value,
                        removal = null,
                        onRemove = {},
                        enteringFileId = entering.value,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun floatKey(tag: String, key: androidx.compose.ui.semantics.SemanticsPropertyKey<Float>): Float =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config[key]

    private fun existsText(text: String) =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theFileCardIs22InsideTheBoxWithoutFillAndWithABadgeAndNoExtension() {
        attachments.value = listOf(image("a"), file("f", name = "report.md", type = "MD"))
        render()
        val imageTile = bounds("attachment_tile_a")
        val fileTile = bounds("attachment_tile_f")
        // image: 21 px inside the box; file: 22 px inside the box (x=67 with the box at 44-45).
        assertEquals("image tile left", 21f, imageTile.left, 2f)
        assertEquals("file tile left", 22f + 297f, fileTile.left, 3f)
        assertEquals("file tile width", 264f, fileTile.width, 2f)
        assertEquals("file tile height", 264f, fileTile.height, 2f)
        assertEquals("file tile top", 22f, fileTile.top, 2f)
        // The thin outlined type badge top-left says MD; the name has no extension, in white.
        compose.onNodeWithTag("attachment_file_type_f", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("the badge must show the type (MD)", existsText("MD"))
        assertTrue("the name is shown without its extension", existsText("report"))
        assertTrue("the extension must NOT be part of the card name", !existsText("report.md"))
        // The X: a 66 px light circle, centre 50 px from the top and right.
        val remove = bounds("attachment_remove_f")
        assertEquals("remove circle size", 66f, remove.width, 2f)
        assertEquals("remove centre x", fileTile.right - 50f, remove.center.x, 2f)
        assertEquals("remove centre y", fileTile.top + 50f, remove.center.y, 2f)
    }

    @Test
    fun theFileCardScalesUpFromItsBottomLeftIn170MsThenItsXFadesIn() {
        attachments.value = listOf(file("f"))
        entering.value = "f"
        compose.mainClock.autoAdvance = false
        render()

        // t=0: small, X invisible.
        val s0 = floatKey("attachment_tile_f", AttachmentEnterScaleKey)
        val a0 = floatKey("attachment_remove_touch_f", AttachmentRemoveAlphaKey)
        assertEquals("the card starts small", 0.28f, s0, 0.02f)
        assertEquals("the X starts invisible", 0f, a0, 0.02f)

        // 80 ms: still scaling, X still invisible (its fade starts at 170 ms).
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        val s80 = floatKey("attachment_tile_f", AttachmentEnterScaleKey)
        assertTrue("the card is scaling at 80 ms (scale $s80)", s80 > 0.3f && s80 < 0.999f)
        val a80 = floatKey("attachment_remove_touch_f", AttachmentRemoveAlphaKey)
        assertTrue("the X is still invisible while the card scales (alpha $a80)", a80 < 0.05f)

        // 180 ms: the card has landed (scale 1), the X is fading in.
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        val s180 = floatKey("attachment_tile_f", AttachmentEnterScaleKey)
        assertEquals("the card has landed by ~180 ms", 1f, s180, 0.01f)
        val a180 = floatKey("attachment_remove_touch_f", AttachmentRemoveAlphaKey)
        assertTrue("the X is not yet fully in at ~180 ms (alpha $a180)", a180 >= 0f && a180 < 1f)

        // 320 ms: the X is fully in.
        compose.mainClock.advanceTimeBy(140)
        compose.waitForIdle()
        assertEquals("the X is fully visible", 1f, floatKey("attachment_remove_touch_f", AttachmentRemoveAlphaKey), 0.01f)
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aRestoredFileCardDoesNotReplayTheEntrance() {
        attachments.value = listOf(file("f"))
        entering.value = null
        render()
        assertEquals("a card that was not just added is full size", 1f, floatKey("attachment_tile_f", AttachmentEnterScaleKey), 0.01f)
        assertEquals("and its X is visible", 1f, floatKey("attachment_remove_touch_f", AttachmentRemoveAlphaKey), 0.01f)
    }
}
