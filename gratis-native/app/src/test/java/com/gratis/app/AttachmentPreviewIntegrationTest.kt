// ROUND 5 ITEM 4 (owner, 2026-12-24): THE PREVIEW OPENS FROM THE BOX AND FROM A SENT MESSAGE, THE X
// STILL REMOVES, AND CLOSING THE PREVIEW CHANGES NOTHING ELSE (box, files, typed text).
package com.gratis.app

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentMotion
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.LocalPreviewVideoPrepared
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
class AttachmentPreviewIntegrationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private var repo: ChatRepository? = null

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        repo = ChatRepository(ApplicationProvider.getApplicationContext())
        val repository = repo!!
        compose.setContent {
            GratisTheme(darkTheme = true) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repository,
                        onChatCreated = {},
                        onChanged = {},
                        attachmentStateOverride = pending,
                    )
                }
            
                }}
        }
        compose.waitForIdle()
    }

    private fun solid(color: Int): ImageBitmap {
        val bmp = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return bmp.asImageBitmap()
    }

    private fun image(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.IMAGE, name = "$id.png", mimeType = "image/png",
        bytes = ByteArray(64) { 1 }, bitmap = solid(0xFFFF00FF.toInt()), typeLabel = "Image",
    )

    private fun video(id: String) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(64) { 2 }, typeLabel = "Video", durationMs = 25_000L, durationLabel = "0:25",
    )

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun fieldText(): String =
        compose.onNodeWithTag("chat_composer").fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    private fun closePreview() {
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    @Test
    fun tappingTheBoxThumbnailPreviewsAndClosingLeavesTheBoxAndTypedTextAlone() {
        clearStore()
        pending.value = listOf(image("a"))
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        assertEquals("hello", fieldText())
        val boxBefore = compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

        // Tap the tile (its centre is away from the X): the image preview opens.
        compose.onNodeWithTag("attachment_tile_a", useUnmergedTree = true).performClick()
        // ROUND 6: an IMAGE thumbnail shows its 60 ms press circle before the preview opens.
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        assertTrue("tapping the thumbnail must open the preview", exists("preview_overlay"))
        assertTrue("the image preview must show the image", exists("preview_image"))
        compose.onNodeWithText("a.png", useUnmergedTree = true).assertExists()

        // Close: the box, the file and the typed text are exactly as they were.
        closePreview()
        assertTrue("the preview must be gone", !exists("preview_overlay"))
        assertTrue("the attachment must still be there", exists("attachment_tile_a"))
        assertEquals("the typed text must be unchanged", "hello", fieldText())
        val boxAfter = compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("the box top must be unchanged", boxBefore.top, boxAfter.top, 2f)
        assertEquals("the box height must be unchanged", boxBefore.height, boxAfter.height, 2f)
        assertEquals("the box bottom must be unchanged", boxBefore.bottom, boxAfter.bottom, 2f)
    }

    @Test
    fun theXStillRemovesInsteadOfPreviewing() {
        clearStore()
        pending.value = listOf(image("a"), image("b"))
        setScreen()
        // Tap the X on the first tile: it removes (no preview opens).
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertTrue("the X must not open a preview", !exists("preview_overlay"))
        assertTrue("the first attachment must be removed", !exists("attachment_tile_a"))
        assertTrue("the second attachment must remain", exists("attachment_tile_b"))
    }

    @Test
    fun aVideoTileOpensTheVideoPage() {
        clearStore()
        pending.value = listOf(video("v"))
        setScreen()
        // The video preview's white ring spinner is an endless animation while the player loads: hold
        // the clock so the test does not wait for it.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("attachment_tile_v", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        assertTrue("tapping a video thumbnail must open the video page", exists("preview_video_page"))
        compose.onNodeWithText("clip.mp4", useUnmergedTree = true).assertExists()
        assertTrue("the video controls must be there", exists("preview_play") && exists("preview_time") && exists("preview_share"))
        closePreview()
        assertTrue("the preview must be gone", !exists("preview_video_page"))
        assertTrue("the video tile must still be there", exists("attachment_tile_v"))
        // The video tile still shows its 0:25 chip.
        assertTrue("the duration chip must still be there", exists("attachment_duration_v"))
    }

    @Test
    fun aSentMessageThumbnailPreviewsToo() {
        clearStore()
        pending.value = listOf(image("a"))
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("look")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue("the sent attachment must be on screen", exists("message_attachment_0"))

        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).performClick()
        // ROUND 6: an IMAGE thumbnail shows its 60 ms press circle before the preview opens.
        compose.mainClock.advanceTimeBy(80)
        compose.waitForIdle()
        assertTrue("tapping a sent attachment must open the preview", exists("preview_overlay"))
        // The name appears in the sent tile and in the preview (and, with no decoded bitmap, in the
        // image fallback), so look for at least one node with that text.
        assertTrue(
            "the preview must show the file name",
            compose.onAllNodesWithText("a.png", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        )
        closePreview()
        assertTrue("the preview must be gone", !exists("preview_overlay"))
        assertTrue("the sent attachment must still be there", exists("message_attachment_0"))
        assertTrue("the sent message must still be there", exists("message_user"))
    }
}
