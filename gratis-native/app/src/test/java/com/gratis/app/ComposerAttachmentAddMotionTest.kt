package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentMotion
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var addMotionShot = 0

/**
 * ROUND 11 ITEM 2 (owner, 2026-12-25): THE ADD.
 *
 * THE BUG: new thumbnails flew in from below, over "Ask Gratis". They started at 65 % at the + disc and
 * flew up-right to their slot; the remaining tile could replay that fly on any list change.
 * THE FIX: a new tile is laid out directly in its own slot at full size (left 21 + 297 * index from the
 * card's left, top 22 from the card's top) and has no scale/offset entrance at all. It moves only with
 * the composer card as the card grows upward over 150 ms. Its X is there at once (no fade-in).
 *
 * ROUND 12 ITEM 3 (owner, 2026-12-27): THE RECORDING. A tile placed at cardTop + 22 while the card was
 * still short painted over the text row, the "+" and "Ask Gratis". The strip is now HARD-CLIPPED to the band
 * above the text row (its bottom is the text row's own top). The tile therefore shows as a clipped sliver at
 * the row's top and is revealed as the row grows upward; its X is clipped with it. The assertions below
 * read the TEXT ROW's real top from `composer_text_row` and prove that no tile pixel (and no X pixel) ever
 * appears below it, and none above the card's top.
 *
 * Everything below is measured from the REAL drawn pixels: magenta = the new photo, cyan = a later photo.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerAttachmentAddMotionTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val keyboardPx = 832
    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(keyboardPx)
    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var repository: ChatRepository? = null
    private var contentSet = false

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        val root = File(context.filesDir, "chat_attachments")
        root.deleteRecursively()
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        repository = repo
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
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

    private fun solidImage(color: Int): ImageBitmap {
        val bitmap = Bitmap.createBitmap(214, 214, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return bitmap.asImageBitmap()
    }

    private fun imageAttachment(id: String, color: Int): ComposerAttachment = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.IMAGE,
        name = "$id.png",
        mimeType = "image/png",
        bytes = ByteArray(64) { 1 },
        bitmap = solidImage(color),
        typeLabel = "Image",
    )

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "addMotion-${addMotionShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boxTopPx(): Float =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun boxBounds(): Rect =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** The text row's real top on screen: the thumbnail row may never paint below this line. */
    private fun textRowTopPx(): Float =
        compose.onNodeWithTag("composer_text_row", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun colorBox(bmp: Bitmap, test: (Int, Int, Int) -> Boolean): Rect? {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (test(r, g, b)) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        return if (right < 0) null else Rect(left.toFloat(), top.toFloat(), (right + 1).toFloat(), (bottom + 1).toFloat())
    }

    private fun magentaBox(bmp: Bitmap): Rect? = colorBox(bmp) { r, g, b -> r > 170 && g < 90 && b > 170 }
    private fun cyanBox(bmp: Bitmap): Rect? = colorBox(bmp) { r, g, b -> g > 170 && r < 90 && b > 170 }

    private fun isLightGrey(bmp: Bitmap, x: Int, y: Int): Boolean {
        if (x < 0 || y < 0 || x >= bmp.width || y >= bmp.height) return false
        val p = bmp.getPixel(x, y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r > 190 && g > 190 && b > 185 && abs(r - g) < 18 && abs(g - b) < 24
    }

    /** The X is a light-grey disc with a dark cross. Sample 14 px above its centre: grey, not dark. */
    private fun isXGrey(bmp: Bitmap, cx: Int, cy: Int): Boolean =
        isLightGrey(bmp, cx, cy - 14) || isLightGrey(bmp, cx, cy + 14) ||
            isLightGrey(bmp, cx - 14, cy) || isLightGrey(bmp, cx + 14, cy)

    private fun logoInkTopPx(bmp: Bitmap): Float {
        var top = Int.MAX_VALUE
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r >= 150 && g in 50..150 && b <= 120 && r - b >= 70) {
                    if (y < top) top = y
                }
            }
        }
        return top.toFloat()
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 3f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun theOwnersAddIsDirectInTheSlotAndMovesOnlyWithTheComposer() {
        // The card's own growth is the only add animation (the locked 150 ms box growth, same frames as
        // the greeting). There is no per-tile entrance table any more: the old 65/90/99/100 % fly and the
        // 100..180 ms X fade are gone from AttachmentMotion.
        assertEquals("box growth starts at rest", 0f, AttachmentMotion.addBoxFractionAt(0), 0.001f)
        assertEquals("box growth is done by 150 ms", 1f, AttachmentMotion.addBoxFractionAt(150), 0.001f)

        clearStore()
        pending.value = emptyList()
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        // Hold the clock AFTER the empty chat has settled, exactly like the old add test, so the add
        // animation's first frame is sampled at t=0.
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        compose.runOnUiThread {
            pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        }
        compose.waitForIdle()

        val samples = 26
        data class Frame(
            val t: Int,
            val boxTop: Float,
            val boxBottom: Float,
            val bandBottom: Float,
            val magenta: Rect?,
            val xGrey: Boolean,
            val logoTop: Float,
        )
        val frames = mutableListOf<Frame>()
        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            val box = boxBounds()
            val bandBottom = textRowTopPx()
            frames += Frame(
                t = i * 16,
                boxTop = box.top,
                boxBottom = box.bottom,
                bandBottom = bandBottom,
                magenta = magentaBox(bmp),
                // ROUND 12 ITEM 3: sample the X at its CENTRE (cardTop + 22 + 50). While the row is
                // shorter than that centre the X must not be drawn there; a 5 px sliver of the disc's top
                // that is still INSIDE the row is fine (it is clipped by the row, not by the text).
                xGrey = isXGrey(bmp, 279, (box.top + 72f).roundToInt()),
                logoTop = logoInkTopPx(bmp),
            )
        }

        // First frame on which the new thumbnail is drawn. It must already be in its OWN slot, full
        // width, with its top 22 px below the card's top (the old code drew it at 65 % near the +).
        val first = frames.indexOfFirst { it.magenta != null }
        assertTrue("the new thumbnail must appear", first >= 0)
        assertNotNull("the new thumbnail must be visible on its first frame", frames[first].magenta)
        val f0 = frames[first]
        val m0 = f0.magenta ?: error("the new thumbnail must be drawn on its first frame")
        // ROUND 12 ITEM 3: on the first frame only the top ~22 px of the tile are inside the row, so the
        // rounded 44 px corners cut the visible width a little (about 253 px): the tile is in its 264 px
        // slot, not at the old 65 % fly. It reaches the full 264 px width when the row is tall enough.
        assertTrue(
            "first frame: tile left is in the owner's 21 px slot (65 on screen; the rounded corner is cut at the row's top): ${m0.left}",
            m0.left in 64f..78f,
        )
        assertTrue(
            "first frame: tile is in its FULL 264 px slot (the old 65 % fly drew ~172 px): visible width ${m0.width}",
            m0.width in 245f..266f,
        )
        assertNear("first frame: tile top is 22 px below the card's top", f0.boxTop + 22f, m0.top, 5f)
        assertNear("first frame: the card is still at its small rest top", 2013f, f0.boxTop, 3f)
        // ROUND 12 ITEM 3: the row is only 44.5 px tall on the first frame, so the tile is a clipped
        // sliver at the row's top - it is NOT drawn over the text row, the "+" or "Ask Gratis".
        assertNear("first frame: the thumbnail row's bottom is the text row's top", f0.bandBottom, 2057.5f, 2f)
        assertTrue(
            "first frame: the tile must be clipped by the thumbnail row (visible bottom ${m0.bottom} <= ${f0.bandBottom})",
            m0.bottom <= f0.bandBottom + 1f,
        )
        assertTrue("first frame: only a sliver of the tile is in the row (height ${m0.height})", m0.height < 60f)
        assertTrue(
            "first frame: the X must NOT be drawn below the row (its centre is clipped with the tile)",
            !f0.xGrey,
        )

        // Every frame: the tile sits in its slot — left constant, full width, top = cardTop + 22 — and
        // the card only grows UPWARD, so the tile only moves up with the composer. A tile that flew in
        // from below would start off-slot (smaller, further right/low) and cross the greeting.
        for (i in first until samples) {
            val m = frames[i].magenta ?: error("the tile must stay visible on frame $i")
            assertNear("frame $i: tile top must be cardTop + 22", frames[i].boxTop + 22f, m.top, 5f)
            if (m.height >= 260f) {
                // The row is tall enough for the whole tile: its full 264 px slot and its 65 px inset.
                assertNear("frame $i: tile left must not move horizontally", 65f, m.left, 2f)
                assertNear("frame $i: tile stays full width", 264f, m.width, 2f)
            } else {
                // Clipped by the rounded top of the row: the visible box is narrower than the slot, never
                // wider, and never starts left of the slot.
                assertTrue("frame $i: clipped tile must stay in its slot (left ${m.left})", m.left >= 64f && m.left <= 78f)
                assertTrue("frame $i: clipped tile must not exceed its 264 px slot (width ${m.width})", m.width >= 240f && m.width <= 266f)
            }
            // ROUND 12 ITEM 3: the tile is clipped by the THUMBNAIL ROW (the text row's top), never by
            // the card's bottom: while the card is still short, the area below the row belongs to the
            // text, the "+" and "Ask Gratis".
            assertEquals(
                "frame $i: tile bottom must be the row's bottom or the tile's own bottom",
                minOf(m.top + 264f, frames[i].bandBottom),
                m.bottom,
                6f,
            )
            assertTrue(
                "frame $i: the tile must never paint below the thumbnail row (tile bottom ${m.bottom}, text row top ${frames[i].bandBottom})",
                m.bottom <= frames[i].bandBottom + 1f,
            )
            assertTrue(
                "frame $i: the tile must never paint above the card (tile top ${m.top}, card top ${frames[i].boxTop})",
                m.top >= frames[i].boxTop - 1f,
            )
        }
        for (i in (first + 1) until samples) {
            assertTrue(
                "the card must only grow upward (frame $i: ${frames[i - 1].boxTop} -> ${frames[i].boxTop})",
                frames[i].boxTop <= frames[i - 1].boxTop + 0.5f,
            )
        }
        assertNear("the card must grow to the 572 px three-row box (top 1596)", 1596f, frames.last().boxTop, 2f)
        val lastBox = frames.last().magenta ?: error("the tile must still be visible at the end")
        assertNear("the tile must have landed at cardTop + 22 (1618)", 1618f, lastBox.top, 4f)
        assertNear("the tile must be fully visible (264 px) at the end", 264f, lastBox.height, 4f)
        assertTrue("by the end the X must be fully inside the row", frames.last().xGrey)
        assertTrue(
            "the tile must have been clipped (not full height) on at least one early frame",
            frames.take(6).any { (it.magenta?.height ?: 264f) < 264f },
        )

        val boxDone = frames.indexOfFirst { it.boxTop <= 1596.5f }
        assertTrue("the box must finish growing in ~150 ms (at ${boxDone * 16} ms)", boxDone > 0 && boxDone * 16 in 120..210)
        val firstMove = frames.indexOfFirst { it.boxTop < 2012f }
        assertTrue("the box must start growing within the samples", firstMove >= 0)

        // The printed growth stops of the locked add (70 / 92 / 99 / 100 % at 33 ms steps) still happen
        // relative to the animation's start; the add itself is unchanged apart from the tile's motion.
        val startIdx = if (firstMove > 0) firstMove - 1 else 0
        assertTrue("the animation must have a start frame", startIdx >= 0)
        fun elapsed(i: Int): Int = (i - startIdx) * 16
        for ((fraction, nominalMs) in listOf(0.70f to 33, 0.92f to 66, 0.99f to 99, 1.0f to 132)) {
            val target = 2013f - 417f * fraction
            val idx = frames.indexOfFirst { it.boxTop <= target + 2f }
            assertTrue("box growth stop $fraction must be reached", idx >= 0)
            assertTrue(
                "box growth stop $fraction must be reached near $nominalMs ms (at ${elapsed(idx)} ms)",
                abs(elapsed(idx) - nominalMs) <= 45,
            )
        }

        // The greeting still follows the box's own top in the same frame (the locked series).
        for (i in 0 until samples) {
            val expectedLogo = 980f - 390f * (2013f - frames[i].boxTop) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, frames[i].logoTop, 4f)
        }
    }

    @Test
    fun aSecondThumbnailAppearsDirectlyInItsOwnSlotWithoutMovingOrGrowingTheBox() {
        clearStore()
        pending.value = emptyList()
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        compose.runOnUiThread {
            pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        }
        compose.waitForIdle()
        repeat(30) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
        val boxBefore = boxBounds()
        assertNear("box top after the first add", 1596f, boxBefore.top, 2f)

        // A second photo arrives. There is no room for a fly: it must be drawn in slot 2 at once.
        compose.runOnUiThread {
            pending.value = pending.value + imageAttachment("b", 0xFF00FFFF.toInt())
        }
        compose.waitForIdle()
        // ROUND 11 ITEM 2: a second thumbnail has NO animation, so the held clock needs one frame for
        // the new tile to be drawn. That frame is the "appears at once" frame the loop starts from.
        compose.mainClock.advanceTimeBy(16)
        compose.waitForIdle()
        val frames = mutableListOf<Pair<Rect?, Rect>>()
        for (i in 0 until 12) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            frames += cyanBox(bmp) to boxBounds()
        }
        val c0 = frames.first().first ?: error("the second tile must appear on the first frame")
        assertNear("second tile left is the owner's second slot (362 on screen)", 362f, c0.left, 4f)
        assertNear("second tile is FULL width (no fly)", 264f, c0.width, 4f)
        assertNear("second tile top is cardTop + 22", frames.first().second.top + 22f, c0.top, 5f)
        assertNear("second tile is fully visible at once", 264f, c0.height, 4f)
        // It does not move at all while the box stays put, and the box does not grow for a second item.
        for (i in 1 until frames.size) {
            val c = frames[i].first ?: error("the second tile must stay visible on frame $i")
            assertNear("second tile left must not move (frame $i)", 362f, c.left, 4f)
            assertNear("second tile top must not move (frame $i)", 1618f, c.top, 4f)
            assertNear("second tile width must not change (frame $i)", 264f, c.width, 4f)
            assertNear("box top must not change for a second item (frame $i)", 1596f, frames[i].second.top, 2f)
            assertNear("box height must not change for a second item (frame $i)", 572f, frames[i].second.height, 2f)
        }
        // Its X is there immediately too: the second tile's X centre is 362 + 214 = 576, y 1668.
        val bmp = capture()
        assertTrue("the second tile's X must be visible at once", isXGrey(bmp, 576, 1668))
    }
}
