// ROUND 9 ITEM 1 (owner, 2026-12-25): THE WHOLE IMAGE-PREVIEW LAYER FADES AS ONE ALPHA.
//
// Old bug: the root was `.background(Color.Black).graphicsLayer { alpha = ... }`, so the black was painted
// OUTSIDE the fading layer. On open it was opaque black on the first frame; on close only image/header
// faded while the black stayed opaque and then vanished in one frame.
//
// This test renders the REAL ChatScreen with a seeded conversation, the REAL top-level image host above it,
// holds the compose clock, and reads ROOT pixels at the first frame, mid-open, late-open and mid-close:
//   - at alpha 0 the chat page must already be visible (the old code was opaque #000000 on frame one);
//   - at mid-open / late-open / mid-close the chat page (#181818) must be visible THROUGH the layer, with
//     the expected blend (not 0), both in the page area and under the preview's header band;
//   - the chat behind (composer top) must not move while the layer fades.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.LocalImagePreviewHost
import com.gratis.app.ui.PreviewAlphaKey
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var fadeRound9Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound9FadeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val host = ImagePreviewHostState()
    private var set = false
    private var chatId: String = ""

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun imageBitmap(): ImageBitmap {
        val bmp = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFCC3333.toInt())
        return bmp.asImageBitmap()
    }

    private fun imageItem() = PreviewAttachment(
        id = "fade-image",
        kind = ComposerAttachmentKind.IMAGE,
        name = "fade.png",
        mimeType = "image/png",
        bitmap = imageBitmap(),
        bytes = ByteArray(32) { 1 },
    )

    private fun setScreen() {
        if (set) return
        set = true
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chat = repository.create()
        chatId = chat.id
        repository.addMessage(chat.id, "user", "Hello there")
        repository.addMessage(chat.id, "assistant", "A reply that stays behind the fading preview.")
        host.item = imageItem()
        compose.setContent {
            GratisTheme(darkTheme = true) {
                CompositionLocalProvider(LocalImagePreviewHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        ChatScreen(
                            initialChatId = chatId,
                            repository = repository,
                            onChatCreated = {},
                            onChanged = {},
                        )
                        ImagePreviewHostOverlay(host)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun captureRoot(label: String): Bitmap {
        val file = File(compose.activity.cacheDir, "r9-fade-$label-${fadeRound9Shot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture $label was not written" }
    }

    private fun red(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 16) and 0xFF

    private fun alpha(): Float =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewAlphaKey]

    private fun rootWidth(bmp: Bitmap, what: String) {
        assertTrue("$what capture must be at least 1080x2400 (was ${bmp.width}x${bmp.height})", bmp.width >= 1080 && bmp.height >= 2400)
    }

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    /** The chat's own page fill behind the preview is #181818 (red 24) at these clear edge points. */
    private fun assertPageShowsThrough(bmp: Bitmap, alphaNow: Float, where: String) {
        rootWidth(bmp, where)
        val page = red(bmp, 1060, 2300)
        val headerBand = red(bmp, 540, 250)
        // New: page * (1 - alpha) is visible through the black layer. Old bug: opaque black -> 0.
        val expectedPage = 24f * (1f - alphaNow)
        assertTrue(
            "$where: the chat page must be visible through the black at alpha $alphaNow " +
                "(expected about ${expectedPage.toInt()}, was red $page)",
            page >= 2 && abs(page - expectedPage) <= 8f
        )
        assertTrue(
            "$where: under the preview header band the chat page must ALSO show through " +
                "(expected about ${expectedPage.toInt()}, was red $headerBand)",
            headerBand >= 2 && abs(headerBand - expectedPage) <= 8f
        )
        // And it is not the opaque black of the old bug.
        assertTrue("$where: the page must not be painted opaque black through the layer", page > 0 || alphaNow >= 0.999f)
    }

    @Test
    fun theWholePreviewLayerFadesAsOneAlphaAndTheChatShowsThroughOnOpenAndClose() {
        compose.mainClock.autoAdvance = false
        setScreen()
        compose.waitForIdle()

        val restComposerTop = compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        val tops = mutableListOf(restComposerTop)

        // ---- OPEN: first frame at alpha 0 -------------------------------------------------------
        val a0 = alpha()
        assertTrue("the preview must start transparent (alpha $a0)", a0 < 0.05f)
        val shot0 = captureRoot("open-0")
        rootWidth(shot0, "first open frame")
        val page0 = red(shot0, 1060, 2300)
        assertTrue(
            "on the FIRST frame the chat must already be visible, not opaque black (was red $page0)",
            page0 >= 16
        )
        near("first frame page is the chat's own #181818", 24f, page0.toFloat(), 8f)
        tops += compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top

        // ---- OPEN: 32 ms (~16 %), then 96 ms (~80 %) ---------------------------------------------
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val a32 = alpha()
        assertTrue("the 100 ms open fade is ~16 % in at 32 ms (alpha $a32)", a32 in 0.10f..0.22f)
        val shot32 = captureRoot("open-32")
        assertPageShowsThrough(shot32, a32, "open 32 ms")
        tops += compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top

        compose.mainClock.advanceTimeBy(64) // 96 ms
        compose.waitForIdle()
        val a96 = alpha()
        assertTrue("the 100 ms open fade is 80 % in at 96 ms (alpha $a96)", a96 in 0.70f..0.90f)
        val shot96 = captureRoot("open-96")
        assertPageShowsThrough(shot96, a96, "open 96 ms")
        tops += compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top

        // Finish the open fade (112, 128 ms).
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertTrue("the open fade must reach full alpha", alpha() >= 0.99f)

        // ---- CLOSE: click X, step to 96 ms into the 130 ms close (alpha ~0.26) --------------------
        compose.onNodeWithTag("preview_close", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        near("close starts fully opaque", 1f, alpha(), 0.02f)
        compose.mainClock.advanceTimeBy(16) // close animation frame 0 (still alpha 1)
        compose.waitForIdle()
        near("the first close frame is the fade's frame 0", 1f, alpha(), 0.02f)
        compose.mainClock.advanceTimeBy(16) // 16 ms into the fade
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80) // 96 ms into the fade
        compose.waitForIdle()
        val c96 = alpha()
        assertTrue("at 96 ms into the 130 ms close there is ~26 % left (alpha $c96)", c96 in 0.20f..0.34f)
        val shotClose = captureRoot("close-96")
        assertPageShowsThrough(shotClose, c96, "close 96 ms")
        tops += compose.onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top

        // Finish the close; the overlay goes away after 130 ms.
        compose.mainClock.advanceTimeBy(48)
        compose.waitForIdle()
        assertTrue("the image preview must be dismissed after its 130 ms close", host.item == null)

        // The chat did not move in any sampled frame of either fade.
        for (top in tops) {
            near("the chat behind must not move while the preview fades", restComposerTop, top, 0.6f)
        }
        // Sanity: the image really was painted (its solid red is present at full alpha before closing was
        // not captured after disposal, so re-check the settled header band was black at alpha 1 via the
        // open-fade end state is covered by rounds 7/8; this test's job is the layer alpha).
        assertTrue("the alpha at the first frame must be below the later one", a0 < a32)
    }
}
