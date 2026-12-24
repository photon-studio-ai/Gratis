// ROUND 6 (owner, 2026-12-24): ONLY THE IMAGE PREVIEW CHANGED.
//
// The owner's checks for this round:
//   - header and image bounds: name left 88 / centre 165 / 17.92 sp; pencil 50 px at (832, 165);
//     X 46 px at (976, 165); both touch targets 130 px; image fit to width, centred at y = 1200;
//   - the whole preview is one cross-fade: 100 ms open, 130 ms close;
//   - the composer (and the page behind) do not move in ANY frame of either fade, with the keyboard
//     open and with it closed;
//   - the image window is full-screen black, edge-to-edge, and has no platform enter/exit animation.
//
// The image preview is a Dialog, so its window setup is checked through the real ShadowDialog window,
// and its alpha / fill / name colour+size are published as semantics by the app (the sampled values are
// the app's real published state, not a copy of its constants).
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PreviewAlphaKey
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewFillArgbKey
import com.gratis.app.ui.PreviewNameArgbKey
import com.gratis.app.ui.PreviewNameSizeSpKey
import com.gratis.app.ui.theme.GratisTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound6Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val overlayShown = mutableStateOf(true)
    private var openedCount = 0
    private var closeStartCount = 0
    private var dismissCount = 0

    private fun bitmap(): ImageBitmap {
        // 600 x 400 = 3:2, so fit-to-width on 1080 px is 1080 x 720 and its centre is exactly 1200.
        val bmp = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF5588CC.toInt())
        return bmp.asImageBitmap()
    }

    private fun imageItem() = PreviewAttachment(
        id = "i1",
        kind = ComposerAttachmentKind.IMAGE,
        name = "photo.jpg",
        mimeType = "image/jpeg",
        bitmap = bitmap(),
        bytes = ByteArray(16) { 1 },
    )

    private fun renderImage() {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    if (overlayShown.value) {
                        AttachmentPreviewOverlay(
                            item = imageItem(),
                            onDismiss = {
                                overlayShown.value = false
                                dismissCount++
                            },
                            onOpened = { openedCount++ },
                            onCloseStart = { closeStartCount++ },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun alpha(): Float =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewAlphaKey]

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue(
            "$label: expected $expected ±$tolerance, was $actual",
            abs(expected - actual) <= tolerance
        )
    }

    // ---- header and image bounds ---------------------------------------------------------------

    @Test
    fun theImageHeaderAndImageHaveTheOwnersBounds() {
        openedCount = 0
        renderImage()
        compose.waitForIdle()

        val overlay = bounds("preview_overlay")
        near("overlay left", 0f, overlay.left, 1f)
        near("overlay top", 0f, overlay.top, 1f)
        near("overlay width", 1080f, overlay.width, 1f)
        near("overlay height", 2400f, overlay.height, 1f)
        val rootFill = compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewFillArgbKey]
        assertTrue(
            "the preview root must be pure #000000 (was ${Integer.toHexString(rootFill)})",
            rootFill == android.graphics.Color.BLACK
        )

        // File name: white, left edge x=88, centre y=165, 12 % bigger than the old 16 sp.
        val name = bounds("preview_name")
        near("name left edge x", 88f, name.left, 1f)
        near("name centre y", 165f, name.center.y, 1f)
        val nameNode = compose.onNodeWithTag("preview_name", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue(
            "name colour white (was ${Integer.toHexString(nameNode.config[PreviewNameArgbKey])})",
            nameNode.config[PreviewNameArgbKey] == Color.White.toArgb()
        )
        near("name size 16 sp x 1.12", 17.92f, nameNode.config[PreviewNameSizeSpKey], 0.01f)

        // Pencil: 50 px glyph, centre (832, 165), 130 px touch target.
        val pencil = bounds("preview_edit")
        near("pencil touch left", 832f - 65f, pencil.left, 1f)
        near("pencil touch top", 165f - 65f, pencil.top, 1f)
        near("pencil touch width", 130f, pencil.width, 1f)
        near("pencil touch height", 130f, pencil.height, 1f)
        near("pencil touch centre x", 832f, pencil.center.x, 1f)
        near("pencil touch centre y", 165f, pencil.center.y, 1f)
        val pencilGlyph = bounds("preview_edit_glyph")
        near("pencil glyph width", 50f, pencilGlyph.width, 1f)
        near("pencil glyph height", 50f, pencilGlyph.height, 1f)
        near("pencil glyph centre x", 832f, pencilGlyph.center.x, 1f)
        near("pencil glyph centre y", 165f, pencilGlyph.center.y, 1f)

        // X: 46 px glyph, centre (976, 165), 130 px touch target.
        val close = bounds("preview_close")
        near("X touch left", 976f - 65f, close.left, 1f)
        near("X touch top", 165f - 65f, close.top, 1f)
        near("X touch width", 130f, close.width, 1f)
        near("X touch height", 130f, close.height, 1f)
        near("X touch centre x", 976f, close.center.x, 1f)
        near("X touch centre y", 165f, close.center.y, 1f)
        val xGlyph = bounds("preview_close_glyph")
        near("X glyph width", 46f, xGlyph.width, 1f)
        near("X glyph height", 46f, xGlyph.height, 1f)
        near("X glyph centre x", 976f, xGlyph.center.x, 1f)
        near("X glyph centre y", 165f, xGlyph.center.y, 1f)

        // Image: fit to width, centred on the FULL screen at y=1200 (not 1220 as before).
        val image = bounds("preview_image")
        near("image left", 0f, image.left, 1f)
        near("image right", 1080f, image.right, 1f)
        near("image width", 1080f, image.width, 1f)
        near("image height for 3:2", 720f, image.height, 1f)
        near("image centre y", 1200f, image.center.y, 1f)
        near("image top", 840f, image.top, 1f)
        near("image bottom", 1560f, image.bottom, 1f)
    }

    @Test
    fun theImageWindowIsFullScreenAndHasNoPlatformAnimation() {
        renderImage()
        compose.waitForIdle()
        val dialog = ShadowDialog.getLatestDialog()
        assertTrue("an image preview dialog must be shown", dialog != null)
        val window = dialog.window
        assertTrue("the dialog must have a window", window != null)
        val attrs = window!!.attributes
        val flags = attrs.flags
        assertTrue(
            "FLAG_DIM_BEHIND must be cleared (only our own black draws behind)",
            flags and android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND == 0
        )
        assertTrue(
            "the preview window must be laid out in screen (edge-to-edge, behind the status bar)",
            flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN != 0
        )
        assertTrue(
            "the preview window must not be bounded by system bars",
            flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS != 0
        )
        assertTrue(
            "the preview window must draw its own system-bar background",
            flags and android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS != 0
        )
        val sysUi = window.decorView.systemUiVisibility
        assertTrue(
            "the decor must lay out behind the status bar (old-API edge-to-edge)",
            sysUi and android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN != 0
        )
        assertTrue(
            "the decor must lay out behind the navigation bar (old-API edge-to-edge)",
            sysUi and android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION != 0
        )
        assertEquals(
            "the platform window animation must be zero (this was the extra ~200 ms on close)",
            0,
            attrs.windowAnimations
        )
    }

    // ---- whole-preview cross-fade: open 100 ms, close 130 ms -----------------------------------

    @Test
    fun theWholePreviewFadesInOver100MsAndOutOver130Ms() {
        openedCount = 0
        closeStartCount = 0
        dismissCount = 0
        compose.mainClock.autoAdvance = false
        renderImage()
        compose.waitForIdle()

        // A 100 ms linear tween on 16 ms test frames starts at t=16 and reaches 1 on the first frame
        // at/after 100 ms: t=32 -> 0.16, t=96 -> 0.80, t=112 -> 0.96, t=128 -> 1.00.
        assertTrue("the image preview must start transparent", alpha() < 0.05f)
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val a32 = alpha()
        assertTrue("the 100 ms open fade is ~16 % in at 32 ms (alpha $a32)", a32 in 0.10f..0.22f)
        compose.mainClock.advanceTimeBy(64) // 96 ms
        compose.waitForIdle()
        val a96 = alpha()
        assertTrue("the 100 ms open fade is 80 % in at 96 ms (alpha $a96)", a96 in 0.70f..0.90f)
        assertEquals("the open fade must not be reported finished before 100 ms", 0, openedCount)
        compose.mainClock.advanceTimeBy(16) // 112 ms
        compose.waitForIdle()
        val a112 = alpha()
        assertTrue("the 100 ms open fade is 96 % in at 112 ms (alpha $a112)", a112 in 0.88f..0.999f)
        assertEquals("the open fade must not be reported finished before 100 ms", 0, openedCount)
        compose.mainClock.advanceTimeBy(16) // 128 ms = first frame at/after 100 ms from the t=16 start
        compose.waitForIdle()
        val a128 = alpha()
        assertTrue("the open fade must be fully opaque on the first frame at/after 100 ms (alpha $a128)", a128 >= 0.99f)
        assertEquals("the open-cover callback fires once, when the fade is done", 1, openedCount)

        // Close: click the X through its own click action so the fade starts at a known clock value,
        // then step 16 ms frames. A 130 ms linear tween: +16 -> 0.877, +96 -> 0.262, +128 -> 0.015,
        // +144 -> 0 and dismissed.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals("close must start before its fade", 1, closeStartCount)
        near("close starts fully opaque", 1f, alpha(), 0.02f)

        // The close animation starts on the next frame (as the open did): the +16 ms frame is the
        // animation's frame 0 (still alpha 1), then +32 ms is 16 ms into the 130 ms fade.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        near("the first close frame is the fade's frame 0 (still opaque)", 1f, alpha(), 0.02f)

        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        val c16 = alpha()
        assertTrue("a 130 ms linear close is ~12 % down 16 ms in (alpha $c16)", c16 in 0.80f..0.93f)

        compose.mainClock.advanceTimeBy(80) // 96 ms into the fade
        compose.waitForIdle()
        val c96 = alpha()
        assertTrue("at 96 ms into the 130 ms close there is ~26 % left (alpha $c96)", c96 in 0.20f..0.34f)
        assertEquals("the preview must still be there at 96 ms", 0, dismissCount)
        assertTrue("the overlay must still exist at 96 ms", exists("preview_overlay"))

        compose.mainClock.advanceTimeBy(32) // 128 ms into the fade: 2 ms before the end
        compose.waitForIdle()
        val c128 = alpha()
        assertTrue("at 128 ms the 130 ms close is nearly but not fully down (alpha $c128)", c128 in 0.0f..0.06f)
        assertEquals("the overlay must still exist at 128 ms (close lasts 130 ms)", 0, dismissCount)
        assertTrue("the overlay must still exist at 128 ms", exists("preview_overlay"))

        compose.mainClock.advanceTimeBy(16) // 144 ms into the fade = first frame at/after 130 ms
        compose.waitForIdle()
        assertEquals("the image preview must be dismissed after its 130 ms close", 1, dismissCount)
        // The Dialog is disposed on the frame after the fade completes; this is window teardown, not fade.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        assertTrue("the overlay must be gone after the close", !exists("preview_overlay"))
    }

    // ---- the chat behind the image preview -----------------------------------------------------

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(0)
    private var screenSet = false

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun imageAttachment(id: String) = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.IMAGE,
        name = "$id.png",
        mimeType = "image/png",
        bytes = ByteArray(64) { 1 },
        bitmap = bitmap(),
        typeLabel = "Image",
    )

    private fun setChatScreen() {
        if (screenSet) return
        screenSet = true
        clearStore()
        pending.value = listOf(imageAttachment("a"))
        val chatRepository = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = chatRepository,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = imeTarget.value,
                        attachmentStateOverride = pending,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun settle(frames: Int = 12) {
        repeat(frames) {
            compose.mainClock.advanceTimeBy(42)
            compose.waitForIdle()
        }
    }

    private fun composerTop(): Float = bounds("composer_pill").top

    private fun allTopsNear(frames: List<Pair<Int, Float>>, expected: Float, label: String) {
        for ((t, top) in frames) {
            assertTrue(
                "$label: the composer moved at ${t} ms (expected $expected, was $top)",
                abs(top - expected) <= 0.6f
            )
        }
    }

    // Use the node's own click action for the held-clock tests: a raw touch tap consumes 16 ms of the
    // test clock and made the press-circle timing depend on the input dispatcher. The real-touch path is
    // covered by AttachmentPreviewIntegrationTest.
    private fun clickAction(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
    }

    // Every frame of the open fade: from alpha 0 until the first frame at alpha 1 (inclusive).
    private fun openFadeTops(): List<Pair<Int, Float>> {
        val frames = mutableListOf<Pair<Int, Float>>()
        var elapsed = 0
        frames += elapsed to composerTop()
        var a = alpha()
        while (a < 0.999f && elapsed < 300) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            elapsed += 16
            a = alpha()
            frames += elapsed to composerTop()
        }
        return frames
    }

    // Every frame of the close fade: from alpha 1 until the overlay is removed (inclusive).
    private fun closeFadeTops(): List<Pair<Int, Float>> {
        val frames = mutableListOf<Pair<Int, Float>>()
        var elapsed = 0
        frames += elapsed to composerTop()
        while (elapsed < 300) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            elapsed += 16
            val stillThere = exists("preview_overlay")
            frames += elapsed to composerTop()
            if (!stillThere) break
        }
        return frames
    }

    @Test
    fun theComposerDoesNotMoveInAnyFrameOfEitherFadeWithTheKeyboardClosed() {
        setChatScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        settle(4)
        val restTop = composerTop()

        clickAction("attachment_tile_a")
        // The click's state lands on the next frame (16 ms), exactly as it does on the phone.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        println(
            "R6-DBG closed after tile click: tile=${exists("attachment_tile_a")} " +
                "removeTouch=${exists("attachment_remove_touch_a")} " +
                "circle=${exists("preview_press_circle")} overlay=${exists("preview_overlay")} " +
                "t=${compose.mainClock.currentTime}"
        )
        assertTrue("the press circle must show on the image thumbnail", exists("preview_press_circle"))
        assertTrue("the preview must not open before the press circle", !exists("preview_overlay"))
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        assertTrue("the press circle stays for about 60 ms", exists("preview_press_circle"))
        assertTrue("the preview must not open 32 ms into the press circle", !exists("preview_overlay"))
        compose.mainClock.advanceTimeBy(32) // 64 ms after the press circle appeared
        compose.waitForIdle()
        assertTrue("the preview must open after the press circle", exists("preview_overlay"))
        assertTrue("the press circle must be gone once the preview opens", !exists("preview_press_circle"))

        val openFrames = openFadeTops()
        println("R6-CLOSED open frames=$openFrames alpha=${alpha()}")
        assertTrue("the open fade must have run through intermediate frames", openFrames.size >= 4)
        assertTrue("the open fade must have reached full black", alpha() >= 0.99f)
        allTopsNear(openFrames, restTop, "keyboard closed, open fade")

        clickAction("preview_close")
        val closeFrames = closeFadeTops()
        println("R6-CLOSED close frames=$closeFrames")
        assertTrue("the close fade must have run through intermediate frames", closeFrames.size >= 4)
        allTopsNear(closeFrames, restTop, "keyboard closed, close fade")
        assertTrue("the preview must be gone after its 130 ms close", !exists("preview_overlay"))
        near("the composer is still at rest after the close", restTop, composerTop(), 0.6f)
    }

    @Test
    fun theComposerIsFrozenThroughBothFadesWhileTheKeyboardClosesUnderThePreview() {
        setChatScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        settle(4)
        val restTop = composerTop()

        // Open the keyboard the same way the round-3/4 tests do: through the live IME seam.
        compose.runOnUiThread {
            ime.value = 832
            imeTarget.value = 832
        }
        compose.waitForIdle()
        settle(12)
        val openTop = composerTop()
        assertTrue(
            "the keyboard must really lift the composer (rest $restTop, open $openTop)",
            openTop < restTop - 300f
        )

        clickAction("attachment_tile_a")
        // One frame for the click state to land, then the 60 ms press circle.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        println(
            "R6-DBG open after press circle: tile=${exists("attachment_tile_a")} " +
                "circle=${exists("preview_press_circle")} overlay=${exists("preview_overlay")} " +
                "t=${compose.mainClock.currentTime}"
        )
        assertTrue("the image preview must be open", exists("preview_overlay"))
        near("the composer must still be at its keyboard-open place when the fade starts", openTop, composerTop(), 0.6f)

        // The keyboard closes UNDER the preview while the open fade runs.
        compose.runOnUiThread {
            ime.value = 0
            imeTarget.value = 0
        }
        compose.waitForIdle()
        near("the composer must stay frozen when the keyboard starts closing under the preview", openTop, composerTop(), 0.6f)

        val openFrames = openFadeTops()
        println("R6-OPEN open frames=$openFrames alpha=${alpha()}")
        assertTrue("the open fade must have run through intermediate frames", openFrames.size >= 4)
        assertTrue("the open fade must have reached full black", alpha() >= 0.99f)
        allTopsNear(openFrames, openTop, "keyboard closing, open fade")

        // Now the black is opaque: the chat may settle to its real final place behind it. Give the
        // release effect (one frame for the cover state + a 33 ms hold) and the keyboard-close layout
        // time to land; the owner's rule is that it IS final before the close fade, not that it lands on
        // a particular frame.
        var settleMs = 0
        while (settleMs < 600 && abs(composerTop() - restTop) > 1.5f) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            settleMs += 16
        }
        println("R6-OPEN settled after ${settleMs}ms: top=${composerTop()} rest=$restTop")
        val finalTop = composerTop()
        near("the chat must settle to its final keyboard-closed place behind the black", restTop, finalTop, 1.5f)

        // The close fade must show the chat already in its final place, frozen in every frame.
        clickAction("preview_close")
        near("the chat must already be final before the close fade starts", finalTop, composerTop(), 0.6f)
        val closeFrames = closeFadeTops()
        println("R6-OPEN close frames=$closeFrames")
        assertTrue("the close fade must have run through intermediate frames", closeFrames.size >= 4)
        allTopsNear(closeFrames, finalTop, "keyboard closed under preview, close fade")
        assertTrue("the preview must be gone after its 130 ms close", !exists("preview_overlay"))
        near("nothing moved after the close either", finalTop, composerTop(), 0.6f)
    }
}
