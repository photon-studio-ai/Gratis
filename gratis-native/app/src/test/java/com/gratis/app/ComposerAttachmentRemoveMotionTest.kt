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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentGhostTileAlphaKey
import com.gratis.app.ui.AttachmentGhostTileScaleKey
import com.gratis.app.ui.AttachmentGhostXAlphaKey
import com.gratis.app.ui.AttachmentGhostXScaleKey
import com.gratis.app.ui.AttachmentMotion
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.theme.GratisTheme
import androidx.compose.ui.semantics.SemanticsPropertyKey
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

private var removeMotionShot = 0

/**
 * ROUND 11 ITEM 1 (owner, 2026-12-25): THE REMOVE MOTION.
 *
 * The owner's table (AttachmentMotion, the same numbers the composables read):
 *   0..130 ms    the removed thumbnail shrinks to 0, pivot = centre of its X button;
 *   130..230 ms  its X button shrinks to 0;
 *   170..380 ms  the thumbnails to the right slide LEFT into place, horizontal only;
 *   last item:   the SAME shrink, while the composer height animates down over 300 ms; the shrinking
 *                tile and its X stay where they were on screen, so nothing is carried down through the
 *                text or the buttons.
 *
 * Positions are read from the DRAWN PIXELS (magenta = the removed photo, cyan = the remaining photo) and
 * from the real composer bounds, not from our own animation state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerAttachmentRemoveMotionTest {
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
        val file = File(compose.activity.cacheDir, "removeMotion-${removeMotionShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boxTopPx(): Float =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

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

    /**
     * The X is a 66 px light-grey disc (#EEEEEE) with a dark X. At the owner's X centre (279, 1668),
     * the point 24 px to the right of the centre is grey while the disc is FULL (radius 33) and is not
     * grey once the disc has shrunk below radius 24; the dark arms are only 32 px square, so they never
     * reach that point. This is how the test tells "full size" from "shrinking".
     */
    private fun xFullAt(bmp: Bitmap, cx: Int, cy: Int): Boolean =
        isLightGrey(bmp, cx + 24, cy) || isLightGrey(bmp, cx - 24, cy)

    private fun xGoneAt(bmp: Bitmap, cx: Int, cy: Int): Boolean =
        !isLightGrey(bmp, cx + 24, cy) && !isLightGrey(bmp, cx - 24, cy) &&
            !isLightGrey(bmp, cx, cy + 24) && !isLightGrey(bmp, cx, cy - 24)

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

    /** The published remove-ghost scale (1 = full .. 0 = gone); -1 when the node is not composed yet. */
    private fun ghostScale(tag: String, key: SemanticsPropertyKey<Float>): Float {
        val node = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: return -1f
        return runCatching { node.config[key] }.getOrNull() ?: -1f
    }

    private fun isPillColour(bmp: Bitmap, x: Int, y: Int): Boolean {
        val p = bmp.getPixel(x, y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return abs(r - 49) <= 8 && abs(g - 49) <= 8 && abs(b - 49) <= 8
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 3f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    /**
     * The tile's shrink pivot is the centre of its X button: tile-local (264 - 50, 50) = (214, 50).
     * The full 264 px tile sits at x 65..329, y 1618..1882 (box left 44, left inset 21, top 22), so its
     * centre is (197, 1750) and the pivot is screen (279, 1668). At scale s the magenta bbox's centre is
     *   pivot + (fullCentre - pivot) * s = (279 - 82 s, 1668 + 82 s)
     * and its width is 264 s. Checking that invariant on DRAWN pixels proves the pivot, and doing it on
     * every frame also proves the pivot does not travel downward when the card shrinks.
     */
    private fun assertTileShrinksAboutItsX(bbox: Rect, what: String) {
        val s = bbox.width / 264f
        val expectedCx = 279f - 82f * s
        val expectedCy = 1668f + 82f * s
        assertNear("$what: shrinking tile centre x follows the X pivot", expectedCx, bbox.center.x, 5f)
        assertNear("$what: shrinking tile centre y follows the X pivot", expectedCy, bbox.center.y, 5f)
        assertNear("$what: shrinking tile stays square", bbox.width, bbox.height, 5f)
    }

    @Test
    fun theOwnersRemoveTableIsTheOneTheComposablesRead() {
        // ROUND 21 ITEM 3 — the owner's phases, asserted exactly from the shared table. The composables
        // read the same specs (AttachmentMotion.removeTileSpec / shiftSpec / lastBoxSpec).
        assertEquals("card and X shrink+fade together 0..130 ms", 130, AttachmentMotion.REMOVE_TILE_MS)
        assertEquals("X starts WITH the card", 0, AttachmentMotion.REMOVE_X_DELAY_MS)
        assertEquals("X shrink is the card's 130 ms", 130, AttachmentMotion.REMOVE_X_MS)
        assertEquals("slide starts at 170 ms", 170, AttachmentMotion.REMOVE_SHIFT_DELAY_MS)
        assertEquals("slide ends at 380 ms", 380, AttachmentMotion.REMOVE_SHIFT_DELAY_MS + AttachmentMotion.REMOVE_SHIFT_MS)
        assertEquals("box starts after the card beat at 130 ms", 130, AttachmentMotion.REMOVE_BOX_START_MS)
        assertEquals("box shrinks 140 ms, finished by 270 ms", 270, AttachmentMotion.REMOVE_BOX_START_MS + AttachmentMotion.REMOVE_LAST_BOX_MS)
        assertEquals("a video's duration chip reads 0:25", "0:25", AttachmentMotion.formatDuration(25_000L))
        assertEquals("a 65 s video reads 1:05", "1:05", AttachmentMotion.formatDuration(65_000L))
    }

    @Test
    fun removingOneOfTwoNeverRecreatesOrReportsTheRemainingTile() {
        // THE BUG: removing one of two attachments made the other drop out and rise from below. Cause:
        // the tile was unkeyed and its entrance effect was keyed on the changing index/delay, so it
        // restarted its fly-in. FIX: tiles are keyed by attachment id and the entrance runs once per id.
        // Both items are added AFTER the screen appeared, so both were "new" and both did fly in once.
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = emptyList()
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()

        compose.runOnUiThread {
            pending.value = listOf(
                imageAttachment("a", 0xFFFF00FF.toInt()),
                imageAttachment("b", 0xFF00FFFF.toInt()),
            )
        }
        compose.waitForIdle()
        // Let the one-time add fly and the box growth finish (add box ~150 ms, fly ~132 ms).
        repeat(30) { compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
        assertNear("box top with two added items", 1596f, boxTopPx(), 2f)
        val before = cyanBox(capture())
        assertNotNull("the cyan tile must be settled before the removal", before)
        assertNear("settled cyan tile width", 264f, before!!.width, 3f)
        assertNear("settled cyan tile left (second slot)", 362f, before.left, 3f)
        assertNear("settled cyan tile top", 1618f, before.top, 3f)

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 30
        val cyanWidths = mutableListOf<Float>()
        val cyanTops = mutableListOf<Float>()
        val cyanLefts = mutableListOf<Float>()
        val boxTops = mutableListOf<Float>()
        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            val cyan = cyanBox(bmp)
            cyanWidths += (cyan?.width ?: 0f)
            cyanTops += (cyan?.top ?: -1f)
            cyanLefts += (cyan?.left ?: -1f)
            boxTops += boxTopPx()
        }
        // The remaining tile is NEVER re-created/re-flown: full 264 px and at its old top on EVERY frame.
        for (i in 0 until samples) {
            assertTrue("the remaining tile must stay full size on every frame (frame $i: ${cyanWidths[i]})", cyanWidths[i] in 260f..268f)
            assertNear("the remaining tile must not move vertically (frame $i)", 1618f, cyanTops[i], 3f)
            assertNear("the box must stay at its height (frame $i)", 1596f, boxTops[i], 2f)
        }
        // It stays in the OLD slot until the slide starts at 170 ms, then moves only LEFT to its new slot.
        val slideStart = cyanLefts.indexOfFirst { it < 358f }
        assertTrue("the remaining tile must slide left", slideStart > 0)
        assertTrue("the slide must not start before 170 ms (started at frame $slideStart = ${slideStart * 16} ms)", slideStart * 16 >= 160)
        for (i in 1 until samples) assertTrue("the remaining tile must only slide left (frame $i)", cyanLefts[i] <= cyanLefts[i - 1] + 1f)
        assertNear("the remaining tile's old slot before the slide", 362f, cyanLefts[0], 4f)
        assertNear("the remaining tile's new slot", 65f, cyanLefts.last(), 4f)
    }

    @Test
    fun removingAMiddleAttachmentShrinksTheTileAboutItsXThenTheXThenSlidesTheRestLeft() {
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(
            imageAttachment("a", 0xFFFF00FF.toInt()),
            imageAttachment("b", 0xFF00FFFF.toInt()),
        )
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()

        val restBox = boxTopPx()
        assertNear("rest box top with two items", 1596f, restBox, 2f)

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 36
        data class Frame(
            val t: Int,
            val magenta: Rect?,
            val cyanLeft: Float,
            val cyanTop: Float,
            val boxTop: Float,
            val xFull: Boolean,
            val xGone: Boolean,
            val tileScale: Float,
            val xScale: Float,
            val tileAlpha: Float,
            val xAlpha: Float,
        )
        val frames = mutableListOf<Frame>()
        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            frames += Frame(
                t = i * 16,
                magenta = magentaBox(bmp),
                cyanLeft = cyanBox(bmp)?.left ?: -1f,
                cyanTop = cyanBox(bmp)?.top ?: -1f,
                boxTop = boxTopPx(),
                xFull = xFullAt(bmp, 279, 1668),
                xGone = xGoneAt(bmp, 279, 1668),
                tileScale = ghostScale("attachment_ghost_tile", AttachmentGhostTileScaleKey),
                xScale = ghostScale("attachment_ghost_x", AttachmentGhostXScaleKey),
                tileAlpha = ghostScale("attachment_ghost_tile", AttachmentGhostTileAlphaKey),
                xAlpha = ghostScale("attachment_ghost_x", AttachmentGhostXAlphaKey),
            )
        }

        // The animation's start is DERIVED from the data: the last frame where the removed tile's
        // published scale is still 1. Its next frame is the first shrink frame (0 ms = the start).
        val stillIdx = frames.indexOfLast { it.tileScale >= 0.99f }
        assertTrue("the removed tile must start at full scale (was ${frames.map { it.tileScale }.take(3)})", stillIdx >= 0)
        val startTime = frames[stillIdx].t
        fun elapsed(i: Int): Int = frames[i].t - startTime

        // 0..130 ms: THE THUMBNAIL SHRINKS TO 0 (published scale, read each frame).
        for (i in (stillIdx + 1) until samples) {
            assertTrue(
                "the thumbnail's scale must only decrease (frame ${elapsed(i)} ms: ${frames[i - 1].tileScale} -> ${frames[i].tileScale})",
                frames[i].tileScale <= frames[i - 1].tileScale + 0.01f,
            )
        }
        val halfTile = (stillIdx + 1 until samples).firstOrNull { frames[it].tileScale <= 0.5f } ?: -1
        assertTrue("the thumbnail must be half way near 55 ms (at ${elapsed(halfTile)} ms)", halfTile > 0 && elapsed(halfTile) in 25..100)
        val tileZero = (stillIdx + 1 until samples).firstOrNull { frames[it].tileScale <= 0.02f } ?: -1
        assertTrue("the thumbnail must reach 0 near 130 ms (at ${elapsed(tileZero)} ms)", tileZero > 0 && elapsed(tileZero) in 105..180)

        // ROUND 21 ITEM 3: card and X shrink AND fade TOGETHER over the SAME 130 ms. The X must follow
        // the card's scale and alpha on every sampled frame (never stay full while the card collapses).
        for (i in (stillIdx + 1) until samples) {
            if (frames[i].tileScale < 0f) continue
            assertNear("the X follows the card's scale (frame ${elapsed(i)} ms)", frames[i].tileScale, frames[i].xScale, 0.01f)
            assertNear("the card fades with its shrink (frame ${elapsed(i)} ms)", frames[i].tileScale, frames[i].tileAlpha, 0.01f)
            assertNear("the X fades with the card (frame ${elapsed(i)} ms)", frames[i].tileScale, frames[i].xAlpha, 0.01f)
        }
        val xZero = (stillIdx + 1 until samples).firstOrNull { frames[it].xScale <= 0.02f } ?: -1
        assertTrue("card and X vanish together near 130 ms (card at ${elapsed(tileZero)} ms, X at ${elapsed(xZero)} ms)",
            xZero > 0 && kotlin.math.abs(elapsed(xZero) - elapsed(tileZero)) <= 32)

        // PIVOT = THE CENTRE OF THE X BUTTON: on the drawn pixels, the magenta tile's centre is
        //   pivot + (fullCentre - pivot) * s   with pivot (279, 1668) and fullCentre (197, 1750),
        // so its centre is (279 - 82 s, 1668 + 82 s). Checked on every frame where the picture is still
        // visible beside the X.
        var pivotFrames = 0
        for (i in (stillIdx + 1) until samples) {
            val m = frames[i].magenta ?: continue
            if (m.width < 80f || m.width > 262f) continue
            assertTileShrinksAboutItsX(m, "middle removal frame ${elapsed(i)} ms")
            assertTrue("the picture must only get smaller (frame ${elapsed(i)} ms)", m.width <= (frames[i - 1].magenta?.width ?: 264f) + 2f)
            pivotFrames++
        }
        assertTrue("the shrink must be sampled beside the X (only $pivotFrames frames)", pivotFrames >= 2)
        val midShrink = (stillIdx + 1 until samples).firstOrNull { (frames[it].magenta?.width ?: 0f) in 80f..220f }
        assertTrue("there must be a mid-shrink frame", midShrink != null)
        // The X is shrinking WITH the card, so the point 24 px off its centre is no longer full-size grey.
        assertTrue("the X must already be shrinking in pixels while the card shrinks", !frames[midShrink!!].xFull)
        val xAt185 = (stillIdx + 1 until samples).firstOrNull { elapsed(it) >= 185 } ?: -1
        assertTrue("the X must be pixel-gone by ~185 ms", xAt185 > 0 && frames[xAt185].xGone)
        // By 135 ms card and X are both gone together.
        val at135 = (stillIdx + 1 until samples).firstOrNull { elapsed(it) >= 135 } ?: -1
        assertTrue("by ~135 ms the card and its X are gone (frame ${elapsed(at135)} ms)",
            at135 > 0 && (frames[at135].magenta?.width ?: 0f) <= 70f && frames[at135].xGone)

        // 170..380 ms: the remaining tile slides LEFT into place, horizontal only. Before 170 ms its left
        // edge is still at the old second slot (362); the shift is done by ~380 ms at 65.
        val beforeShiftIdx = (stillIdx + 1 until samples).firstOrNull { elapsed(it) in 130..160 } ?: -1
        assertTrue("there must be a sample just before the slide", beforeShiftIdx > 0)
        assertNear("the remaining tile stays in the old slot until the slide starts", 362f, frames[beforeShiftIdx].cyanLeft, 5f)
        val slideStartIdx = (stillIdx + 1 until samples).firstOrNull { elapsed(it) >= 160 && frames[it].cyanLeft < 358f } ?: -1
        assertTrue("the remaining tile must start sliding", slideStartIdx > 0)
        assertTrue("the slide must start near 170 ms (at ${elapsed(slideStartIdx)} ms)", elapsed(slideStartIdx) in 150..230)
        val slideDoneIdx = (stillIdx + 1 until samples).firstOrNull { frames[it].cyanLeft in 64f..67f } ?: -1
        assertTrue("the remaining tile must reach its new slot", slideDoneIdx > 0)
        assertTrue("the slide must finish near 380 ms (at ${elapsed(slideDoneIdx)} ms)", elapsed(slideDoneIdx) in 350..445)
        for (i in (stillIdx + 1) until samples) {
            assertNear("the remaining tile must not move vertically (frame ${elapsed(i)} ms)", 1618f, frames[i].cyanTop, 3f)
            assertNear("the box must not change height on a middle removal (frame ${elapsed(i)} ms)", restBox, frames[i].boxTop, 2f)
        }
        for (i in 1 until samples) {
            assertTrue("the remaining tile must only slide left (frame $i)", frames[i].cyanLeft <= frames[i - 1].cyanLeft + 1f)
        }
        // The slide must not begin before 170 ms: while the thumbnail/X beat runs, the survivor is still
        // in its old slot.
        for (i in (stillIdx + 1) until samples) {
            if (elapsed(i) in 0..150) assertNear("the remaining tile must stay put until 170 ms (frame ${elapsed(i)} ms)", 362f, frames[i].cyanLeft, 8f)
        }
    }

    @Test
    fun removingTheLastAttachmentShrinksTheCardAndXTogetherThenAnimatesTheBoxTo270Ms() {
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()

        assertNear("rest box top with one item", 1596f, boxTopPx(), 2f)
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        data class Frame(
            val t: Int,
            val magenta: Rect?,
            val boxTop: Float,
            val boxBottom: Float,
            val textTop: Float,
            val buttonTop: Float,
            val logoTop: Float,
            val tileScale: Float,
            val xScale: Float,
            val tileAlpha: Float,
            val xAlpha: Float,
            val ghostX: Rect?,
            val placeholder: Rect?,
            val pill: Rect?,
            val pillAlpha: Float,
            val send: Boolean,
            val voice: Boolean,
        )
        val frames = mutableListOf<Frame>()
        for (i in 0 until 30) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            val xs = ghostScale("attachment_ghost_x", AttachmentGhostXScaleKey)
            val placeholder = runCatching { boundsPx("composer_placeholder") }.getOrNull()
            val pill = runCatching { boundsPx("model_pill") }.getOrNull()
            val pillAlpha = runCatching {
                compose.onNodeWithTag("model_pill", useUnmergedTree = true).fetchSemanticsNode()
                    .config[com.gratis.app.ui.ComposerPillAlphaKey]
            }.getOrDefault(0f)
            val ghostRect = runCatching { boundsPx("attachment_ghost_x") }.getOrNull()
            frames += Frame(
                t = i * 16,
                magenta = magentaBox(bmp),
                boxTop = boxTopPx(),
                boxBottom = boundsPx("composer_pill").bottom,
                textTop = boundsPx("composer_text_row").top,
                buttonTop = boundsPx("mic_input").top,
                logoTop = logoInkTopPx(bmp),
                tileScale = ghostScale("attachment_ghost_tile", AttachmentGhostTileScaleKey),
                xScale = xs,
                tileAlpha = ghostScale("attachment_ghost_tile", AttachmentGhostTileAlphaKey),
                xAlpha = ghostScale("attachment_ghost_x", AttachmentGhostXAlphaKey),
                ghostX = ghostRect,
                placeholder = placeholder,
                pill = pill,
                pillAlpha = pillAlpha,
                send = compose.onAllNodes(androidx.compose.ui.test.hasTestTag("send_message")).fetchSemanticsNodes().isNotEmpty(),
                voice = compose.onAllNodes(androidx.compose.ui.test.hasTestTag("voice_mode")).fetchSemanticsNodes().isNotEmpty(),
            )
        }

        val stillIdx = frames.indexOfLast { it.tileScale >= 0.99f }
        assertTrue("the last tile must start at full scale", stillIdx >= 0)
        val startTime = frames[stillIdx].t
        fun elapsed(i: Int): Int = frames[i].t - startTime

        // ---- 0..130 ms: CARD AND X SHRINK AND FADE TOGETHER, INSIDE THE BOX ----
        // The removal EVENT stays alive until 400 ms (the survivors' slide needs it), but the ghost is
        // already transparent at scale 0 from ~130 ms; only frames where it still draws are its beat.
        val ghostFrames = (stillIdx until frames.size).filter { frames[it].tileScale > 0.001f }
        assertTrue("the ghost must be sampled for several frames", ghostFrames.size >= 3)
        for (i in ghostFrames) {
            val f = frames[i]
            assertNear("the X follows the card's scale (frame ${elapsed(i)} ms)", f.tileScale, f.xScale, 0.01f)
            assertNear("the card fades with its shrink (frame ${elapsed(i)} ms)", f.tileScale, f.tileAlpha, 0.01f)
            assertNear("the X fades with its card (frame ${elapsed(i)} ms)", f.tileScale, f.xAlpha, 0.01f)
            // The box does NOT move during the card/X beat: the ghost stays wholly inside the box.
            assertNear("the box height holds during the card beat (frame ${elapsed(i)} ms)", 1596f, f.boxTop, 2f)
            val gx = f.ghostX ?: error("the ghost X must have bounds while it is composed")
            assertTrue(
                "the X must stay inside the box (frame ${elapsed(i)} ms: x ${gx.left}..${gx.right}, box bottom ${f.boxBottom})",
                gx.left >= 0f && gx.right <= 1080f && gx.top >= f.boxTop - 1f && gx.bottom <= f.boxBottom + 1f,
            )
        }
        for (i in (stillIdx + 1) until frames.size) {
            if (frames[i].tileScale >= 0f) {
                assertTrue("the card's scale must only decrease (frame ${elapsed(i)} ms)",
                    frames[i].tileScale <= frames[i - 1].tileScale + 0.01f)
            }
        }
        val halfTile = (stillIdx + 1 until frames.size).firstOrNull { frames[it].tileScale in 0f..0.5f } ?: -1
        assertTrue("the card must be half way around 55 ms (at ${elapsed(halfTile)} ms)", halfTile > 0 && elapsed(halfTile) in 25..100)
        val tileZero = (stillIdx + 1 until frames.size).firstOrNull { frames[it].tileScale in 0f..0.02f } ?: -1
        assertTrue("card and X must vanish near 130 ms (at ${elapsed(tileZero)} ms)", tileZero > 0 && elapsed(tileZero) in 105..180)

        // ---- 130..270 ms: THE BOX, TEXT AND BUTTONS ANIMATE IN ONE SMOOTH MOTION ----
        assertNear("the box top at the start", 1596f, frames[stillIdx].boxTop, 2f)
        for (i in (stillIdx + 1) until frames.size) {
            assertTrue("the box top must only move downward (frame $i: ${frames[i - 1].boxTop} -> ${frames[i].boxTop})",
                frames[i].boxTop >= frames[i - 1].boxTop - 0.5f)
        }
        val firstBoxMove = (stillIdx + 1 until frames.size).firstOrNull { frames[it].boxTop > 1596.5f } ?: -1
        assertTrue("the box must start AFTER the 130 ms card beat (at ${elapsed(firstBoxMove)} ms)",
            firstBoxMove > 0 && elapsed(firstBoxMove) in 110..190)
        val boxDone = frames.indexOfFirst { it.boxTop >= 2011.5f }
        assertTrue("the box must finish by ~270 ms (at ${elapsed(boxDone)} ms)", boxDone > 0 && elapsed(boxDone) in 240..320)
        // One smooth motion: no single 16 ms frame jumps a large part of the 417 px travel.
        var maxStep = 0f
        for (i in (stillIdx + 1) until frames.size) maxStep = maxOf(maxStep, frames[i].boxTop - frames[i - 1].boxTop)
        assertTrue("the box must move smoothly (max 16 ms step was $maxStep px of 417)", maxStep <= 140f)
        assertNear("the box must be back at its rest top", 2013f, frames.last().boxTop, 2f)

        // ---- NO OVERLAP, NO CLIP: on every frame the placeholder is inside the box and never overlaps
        // a VISIBLE model pill; the pill is already invisible before the text reaches its row. ----
        var overlapFrames = 0
        var visiblePillFrames = 0
        for (i in stillIdx until frames.size) {
            val f = frames[i]
            val pl = f.placeholder
            if (pl != null) {
                assertTrue(
                    "the text must stay inside the box (frame ${elapsed(i)} ms: text ${pl.top}..${pl.bottom}, box ${f.boxTop}..${f.boxBottom})",
                    pl.top >= f.boxTop - 1f && pl.bottom <= f.boxBottom + 1f && pl.left >= 0f && pl.right <= 1080f,
                )
                if (f.pillAlpha > 0.02f && f.pill != null) {
                    visiblePillFrames++
                    if (pl.overlaps(f.pill)) overlapFrames++
                }
            }
        }
        assertEquals("a visible model pill must NEVER overlap the Ask Gratis text on any frame", 0, overlapFrames)
        assertTrue("the test must actually see the pill before it fades ($visiblePillFrames frames)", visiblePillFrames >= 1)

        // The greeting follows the box's own top in the SAME frame (the locked 980..771 series).
        for (i in stillIdx until frames.size) {
            val expectedLogo = 980f - 390f * (2013f - frames[i].boxTop) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, frames[i].logoTop, 4f)
        }

        // With no text: the send arrow hands over to the voice button as the last item goes, and the model
        // pill fades out (nothing about that locked behaviour changed).
        assertTrue("the send arrow must be shown at the start with an attachment and no text", frames[stillIdx].send)
        assertTrue("the voice button must be there at the end", frames.last().voice)
        val lastBmp = capture()
        assertTrue("the model pill must be gone at the end", !isPillColour(lastBmp, 210, 2090))
    }

    @Test
    fun removingTheLastAttachmentWithTextKeepsTheSendArrowAndThePill() {
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()

        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        // With autoAdvance off, the type has to pass one frame before the layout shows it.
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        // ROUND 5: with text the three-row box is the open one-line box (287) + 285 = 572, top 1596.
        assertNear("box top with text and one item", 2168f - (287f + 285f), boxTopPx(), 3f)

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val bmp = capture()
        // The box shrinks back to the open height with text (287), top 1881; the greeting is back at 980.
        assertNear("box top after removing the last item with text", 1881f, boxTopPx(), 3f)
        assertNear("greeting top after removing the last item with text", 980f, logoInkTopPx(bmp), 4f)
        assertTrue(
            "with text the send arrow must stay",
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("send_message")).fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            "with text the voice button must not appear",
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("voice_mode")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue("with text the model pill must stay visible", isPillColour(bmp, 210, 2090))
    }
}
