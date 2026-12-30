// ROUND 20 ITEM 2 (owner, 2026-12-30): REMOVE GLITCH — a FILE card's X.
//
// THE BUG: when a file card was removed, the generic ghost (photo/video table) shrank the card
// 0..130 ms but kept its X FULL until 130 ms and then shrank the X alone 130..230 ms. The card was
// already gone, so the X floated above the chat box for a moment. The ghost was also drawn outside the
// composer card with no clip, so the pinned X could appear outside the box while the box shrank.
//
// FIX (file cards only; photo/video stay on the locked two-beat table): the file's X uses the SAME
// scale as its card, so both reach 0 on the same frame, and the whole file ghost is clipped to the box.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentGhostTileScaleKey
import com.gratis.app.ui.AttachmentGhostXScaleKey
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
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

private var fileRemove20Shot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class FileCardRemoveRound20Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())

    private fun file(id: String) = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = "Gratis-handoff-context-session8.md",
        mimeType = "text/markdown",
        bytes = "hello".toByteArray(),
        typeLabel = "MD",
        textContent = "hello",
    )

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
    }

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "file-remove-r20-${fileRemove20Shot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun ghostScale(tag: String, key: androidx.compose.ui.semantics.SemanticsPropertyKey<Float>): Float {
        val node = compose.onAllNodesWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull() ?: return -1f
        return runCatching { node.config[key] }.getOrNull() ?: -1f
    }

    private fun isLightGrey(p: Int): Boolean {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r > 190 && g > 190 && b > 185 && abs(r - g) < 18 && abs(g - b) < 24
    }

    /** Light-grey X pixels inside [box] (the 66 px remove disc). */
    private fun xPixelsIn(bmp: Bitmap, box: Rect, yLimit: Float = Float.MAX_VALUE): Int {
        var n = 0
        val bottom = minOf(box.bottom, yLimit).toInt()
        for (y in box.top.toInt() until bottom) {
            for (x in box.left.toInt() until box.right.toInt()) {
                if (isLightGrey(bmp.getPixel(x, y))) n++
            }
        }
        return n
    }

    @Test
    fun fileCardXShrinksAndVanishesWithItsCardAndNeverShowsAboveTheBox() {
        clearStore()
        pending.value = listOf(file("f"))
        compose.mainClock.autoAdvance = false
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = 0,
                        imeTargetOverridePx = 832,
                        attachmentStateOverride = pending,
                    )
                }
            }
        }
        compose.waitForIdle()

        // The X's own old rectangle: its centre is 50 px in from the tile's top-right.
        val xBox = boundsPx("attachment_remove_f")
        assertEquals("the X is the 66 px remove disc", 66f, xBox.width, 2f)
        assertTrue("the X must be visible before the tap (found ${xPixelsIn(capture(), xBox)} grey px)",
            xPixelsIn(capture(), xBox) > 50)

        compose.onNodeWithTag("attachment_remove_touch_f", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        data class Frame(
            val t: Int,
            val tileScale: Float,
            val xScale: Float,
            val boxTop: Float,
            val shot: Bitmap,
        )
        data class AllFrame(val t: Int, val tileScale: Float, val boxTop: Float, val shot: Bitmap)
        val frames = mutableListOf<Frame>()
        val allFrames = mutableListOf<AllFrame>()
        for (i in 0 until 30) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val ts = ghostScale("attachment_ghost_tile", AttachmentGhostTileScaleKey)
            val xs = ghostScale("attachment_ghost_x", AttachmentGhostXScaleKey)
            val shot = capture()
            val boxTop = boundsPx("composer_pill").top
            allFrames += AllFrame(i * 16, ts, boxTop, shot)
            // The ghost is composed on the first frame after the removal event; skip the pre-compose
            // sample instead of calling its absent (-1) semantics a failed animation.
            if (ts < 0f || xs < 0f) continue
            frames += Frame(
                t = i * 16,
                tileScale = ts,
                xScale = xs,
                boxTop = boxTop,
                shot = shot,
            )
        }
        assertTrue("the removal ghost must be sampled", frames.isNotEmpty())

        // 1. The file's X uses the card's OWN scale on every frame (no second 130..230 ms beat).
        for (f in frames) {
            assertTrue("the ghost must publish both scales (t=${f.t})", f.tileScale >= 0f && f.xScale >= 0f)
            assertEquals(
                "the FILE X must follow its card's scale exactly (t=${f.t}: tile ${f.tileScale}, x ${f.xScale})",
                f.tileScale, f.xScale, 0.01f,
            )
        }
        // Both are full at the start, shrink in the middle, and are gone together by ~130 ms.
        assertTrue("the sampled card starts full (was ${frames.first().tileScale})", frames.first().tileScale >= 0.99f)
        val mid = frames.firstOrNull { it.tileScale in 0.2f..0.8f }
        assertTrue("there must be a mid-shrink frame", mid != null)
        assertTrue("the X must also be mid-shrink on that frame (tile ${mid!!.tileScale}, x ${mid.xScale})",
            mid.xScale in 0.2f..0.8f)
        val gone = frames.firstOrNull { it.tileScale <= 0.02f && it.xScale <= 0.02f }
        assertTrue("the X and its card must vanish together", gone != null)
        val startT = frames.first().t
        assertTrue("both must be gone near 130 ms (at ${gone!!.t - startT} ms)", gone.t - startT in 100..190)

        // 2. No part of the X is ever drawn outside (above) the composer box, on every frame including
        // the ones after the ghost has gone while the box finishes shrinking (ROUND 21 ITEM 3: the box
        // waits for the 130 ms card/X beat, so the moving-box frames come after the ghost).
        var clippedFrames = 0
        for (f in allFrames) {
            val outside = xPixelsIn(f.shot, xBox, yLimit = f.boxTop)
            assertEquals("the X must never show above the box at t=${f.t} ms (box top ${f.boxTop})", 0, outside)
            if (f.boxTop > xBox.top + 2f) {
                clippedFrames++
                assertEquals("no X pixels may remain once the box has moved past the old X (t=${f.t} ms)",
                    0, xPixelsIn(f.shot, xBox))
            }
        }
        assertTrue("the box must actually move past the old X position so the clip is exercised ($clippedFrames frames)",
            clippedFrames >= 4)

        // 3. The X is pixel-gone when the card is gone (not floating after it).
        val goneFrame = frames.first { it.tileScale <= 0.02f }
        assertEquals("no X pixels may remain when the card is gone (t=${goneFrame.t} ms)",
            0, xPixelsIn(goneFrame.shot, xBox))
        compose.mainClock.autoAdvance = true
    }
}
