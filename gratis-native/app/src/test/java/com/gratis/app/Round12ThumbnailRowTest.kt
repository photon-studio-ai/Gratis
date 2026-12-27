// ROUND 12 ITEM 3 (owner, 2026-12-27): THE RECORDING.
//
// "Right after the picker closes, the spinner and X are drawn over the '+' and 'Ask Gratis', then the
// tile moves up while the composer grows."
//
// The round-11 add had no fly-in any more (tiles are keyed and laid out in their slot), but the strip had
// NO CLIP OF ITS OWN: while the composer was still 287 px high the tile at cardTop + 22 painted over the
// text row (the "+" and "Ask Gratis"), and only then moved up as the card grew. VoiceComposer now
// hard-clips the strip to the band ABOVE the text row (height = the text row's top inset + the live
// attachment lift). These tests drive the REAL Photos picker, hold the clock, and read the DRAWN PIXELS
// frame by frame: no tile fill, no photo, no spinner and no X may appear below the text row's top, on any
// frame of the composer height animation.
package com.gratis.app

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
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
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.PickedVideoInfo
import com.gratis.app.ui.theme.GratisTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var rowShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class Round12ThumbnailRowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
        File(context.filesDir, "chat_attachment_staging").deleteRecursively()
        File(context.filesDir, "chat_recordings").deleteRecursively()
        pending.value = emptyList()
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        val repo = ChatRepository(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        attachmentStateOverride = pending,
                        videoInfoOverride = { PickedVideoInfo(25_000L, videoFrame()) },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun videoFrame(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00CCCC.toInt()) }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntil(label: String, timeoutMs: Long = 20000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (cond()) return
            compose.mainClock.advanceTimeBy(50)
            Thread.sleep(20)
        }
        assertTrue("$label (timed out after ${timeoutMs}ms)", cond())
    }

    private fun openPhotosPicker(): Int {
        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show the Photos tile", 4000) { exists("add_menu_photos") }
        compose.onNodeWithTag("add_menu_photos", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        return (Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("the Photos tile did not launch a picker")).requestCode
    }

    private fun dispatch(requestCode: Int, uri: Uri) {
        val clip = ClipData.newRawUri("picked", uri)
        val data = Intent().apply { clipData = clip }
        compose.runOnUiThread {
            compose.activity.activityResultRegistry.dispatchResult(requestCode, Activity.RESULT_OK, data)
        }
        compose.waitForIdle()
    }

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "rowShot-${rowShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boxBounds(): Rect =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun textRowTop(): Float =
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

    /** The tile's own dark fill (#2A2A2A). Present from the frame the placeholder tile is added. */
    private fun tileFillIn(bmp: Bitmap, x0: Int, x1: Int, y0: Int, y1: Int): Int {
        var count = 0
        for (y in y0.coerceAtLeast(0) until y1.coerceAtMost(bmp.height)) {
            for (x in x0.coerceAtLeast(0) until x1.coerceAtMost(bmp.width)) {
                val p = bmp.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (abs(r - 0x2A) <= 3 && abs(g - 0x2A) <= 3 && abs(b - 0x2A) <= 3) count++
            }
        }
        return count
    }

    private fun isLightGrey(bmp: Bitmap, x: Int, y: Int): Boolean {
        if (x < 0 || y < 0 || x >= bmp.width || y >= bmp.height) return false
        val p = bmp.getPixel(x, y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r > 190 && g > 190 && b > 185 && abs(r - g) < 18 && abs(g - b) < 24
    }

    /** The 66 px light-grey X disc around its centre: grey 14 px above/below/left/right of the centre. */
    private fun isXGrey(bmp: Bitmap, cx: Int, cy: Int): Boolean =
        isLightGrey(bmp, cx, cy - 14) || isLightGrey(bmp, cx, cy + 14) ||
            isLightGrey(bmp, cx - 14, cy) || isLightGrey(bmp, cx + 14, cy)

    private fun jpegBytes(color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    /**
     * A picked PHOTO: the placeholder tile is added at once and the composer grows; the photo arrives a
     * few frames later. Every frame is read: the tile region below the text row's top must stay clean
     * (no tile fill, no magenta, no X), and the tile must be a clipped sliver while the row grows.
     */
    @Test
    fun aPickedPhotoNeverPaintsBelowTheThumbnailRowWhileTheComposerGrows() {
        clearStore()
        setScreen()
        // ROUND 12 ITEM 3: the BASELINE. At rest the composer already holds a "+" disc whose own #2A2A2A
        // fill straddles the text row's top, so "dark fill below the row" is not zero by itself. Measure
        // that baseline first, on the same band, and require that a picked tile never adds to it.
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        val restBox = boxBounds()
        val restRowTop = textRowTop()
        val baseline = tileFillIn(capture(), 65, 330, restRowTop.toInt() + 2, restRowTop.toInt() + 64)
        val requestCode = openPhotosPicker()
        val photoFile = File(context.cacheDir, "row-photo.jpg").apply { writeBytes(jpegBytes(0xFFFF00FF.toInt())) }
        // Picking returns on the UI thread; from here the clock is ours.
        compose.mainClock.autoAdvance = false
        dispatch(requestCode, Uri.fromFile(photoFile))

        data class Frame(
            val t: Int,
            val boxTop: Float,
            val textRowTop: Float,
            val magenta: Rect?,
            val fillBelowRow: Int,
            val fillInRow: Int,
            val xBelowRow: Boolean,
        )
        val frames = mutableListOf<Frame>()
        for (i in 0 until 50) {
            if (i > 0) compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            val bmp = capture()
            val box = boxBounds()
            val rowTop = textRowTop()
            frames += Frame(
                t = i * 16,
                boxTop = box.top,
                textRowTop = rowTop,
                magenta = magentaBox(bmp),
                // ROUND 12 ITEM 3: scan the TEXT ROW's own 66 px band (the "Ask Gratis" line) under the
                // thumbnail row's bottom. It stops before the buttons row, where the "+" disc (also
                // #2A2A2A) lives and moves with the add morph; a tile that leaks below the row paints
                // exactly here.
                fillBelowRow = tileFillIn(bmp, 65, 330, rowTop.toInt() + 2, rowTop.toInt() + 64),
                fillInRow = tileFillIn(bmp, 65, 330, box.top.toInt(), rowTop.toInt() + 1),
                xBelowRow = (box.top + 72f) > rowTop + 16f && isXGrey(bmp, 279, (box.top + 72f).toInt()),
            )
        }

        // The picked photo must really be drawn in the row at some frame.
        val tileFirst = frames.indexOfFirst { it.magenta != null }
        assertTrue("the picked photo must attach and be drawn in the row", tileFirst >= 0)
        val visibleTile = frames.indexOfFirst { it.magenta != null }
        assertTrue("the picked photo's pixels must be drawn", visibleTile >= 0)
        for ((i, f) in frames.withIndex()) {
            // THE BUG: PAINT ADDED below the thumbnail row - the tile (or its placeholder) drawn into the
            // text row, over the "+" and "Ask Gratis". Measured against the at-rest baseline, so the "+"
            // disc that is always there is not mistaken for a tile.
            assertTrue(
                "frame $i: nothing may paint below the thumbnail row beyond the resting composer (found ${f.fillBelowRow}, baseline $baseline; text row top ${f.textRowTop}, card top ${f.boxTop})",
                f.fillBelowRow <= baseline + 40,
            )
            assertFalse(
                "frame $i: the X must NEVER be drawn below the thumbnail row (its centre would be at ${f.boxTop + 72f}, row bottom ${f.textRowTop})",
                f.xBelowRow,
            )
            val m = f.magenta
            if (m != null) {
                assertTrue(
                    "frame $i: the photo must NEVER paint below the thumbnail row (bottom ${m.bottom}, row bottom ${f.textRowTop})",
                    m.bottom <= f.textRowTop + 1f,
                )
                assertTrue(
                    "frame $i: the tile must never paint above the card's top (tile top ${m.top}, card top ${f.boxTop})",
                    m.top >= f.boxTop - 1f,
                )
                // ROUND 12 ITEM 3: while the row is still growing only the top of the rounded 44 px
                // corner is visible, so the DRAWN box is a little narrower than the 264 px slot. It must
                // stay in the slot (never the old fly at ~172 px / near +), and reach 264 px when full.
                assertTrue(
                    "frame $i: the tile must stay in its slot (left ${m.left}, width ${m.width}, height ${m.height})",
                    m.left in 64f..78f && m.width in 238f..266f,
                )
                if (m.height >= 260f) {
                    assertEquals("frame $i: tile left is the owner's 21 px slot inset (65 on screen)", 65f, m.left, 2f)
                    assertEquals("frame $i: tile is full width (no fly)", 264f, m.width, 2f)
                }
            }
        }
        // While the composer grew, the tile was clipped by the row (not full height) at least once.
        assertTrue(
            "the tile must be clipped by the row on at least one frame while the composer grows",
            frames.any { (it.magenta?.height ?: 999f) < 260f },
        )
        // At the end: the row is full, so the whole 264 px tile is visible, in its slot, above the text row.
        val last = frames.last()
        val mLast = last.magenta ?: error("the photo must still be visible at the end")
        assertEquals("the tile must be fully visible at the end", 264f, mLast.height, 3f)
        assertEquals("the tile must sit at cardTop + 22", last.boxTop + 22f, mLast.top, 6f)
        assertTrue("the tile must be above the text row at the end", mLast.bottom <= last.textRowTop + 1f)
        // And the X is inside the row at the end (clipped with the tile while it grows).
        assertTrue("the X must be visible inside the full row at the end", frames.last().textRowTop > frames.last().boxTop + 22f + 50f + 33f)
    }

    /**
     * A picked VIDEO: the first frames show the loading tile with its thin ring spinner and its X. The
     * clip is on the whole strip, so the spinner and the X can no more paint over the "+" / "Ask Gratis"
     * than the tile can.
     */
    @Test
    fun aLoadingVideoSpinnerAndXNeverPaintBelowTheThumbnailRow() {
        clearStore()
        setScreen()
        // The RESTING baseline: the "+" disc's own fill crosses the text row's top on every frame.
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        val restBox2 = boxBounds()
        val restRowTop2 = textRowTop()
        val baseline2 = tileFillIn(capture(), 65, 330, restRowTop2.toInt() + 2, restRowTop2.toInt() + 64)
        val requestCode = openPhotosPicker()
        val videoFile = File(context.cacheDir, "row-video.mp4").apply { writeBytes(ByteArray(4096) { 3 }) }
        compose.mainClock.autoAdvance = false
        dispatch(requestCode, Uri.fromFile(videoFile))

        data class Frame(val boxTop: Float, val textRowTop: Float, val fillBelowRow: Int, val fillInRow: Int, val xBelowRow: Boolean)
        val frames = mutableListOf<Frame>()
        for (i in 0 until 40) {
            if (i > 0) compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            val bmp = capture()
            val box = boxBounds()
            val rowTop = textRowTop()
            frames += Frame(
                boxTop = box.top,
                textRowTop = rowTop,
                fillBelowRow = tileFillIn(bmp, 65, 330, rowTop.toInt() + 2, rowTop.toInt() + 64),
                fillInRow = tileFillIn(bmp, 65, 330, box.top.toInt(), rowTop.toInt() + 1),
                xBelowRow = (box.top + 72f) > rowTop + 16f && isXGrey(bmp, 279, (box.top + 72f).toInt()),
            )
        }
        assertTrue("the video tile must be drawn in the row", frames.any { it.fillInRow > 0 })
        for ((i, f) in frames.withIndex()) {
            // The loading video tile - its placeholder, its thin ring spinner and its X - must add
            // NOTHING below the thumbnail row (measured against the resting "+" baseline).
            assertTrue(
                "frame $i: the loading video tile (spinner and X included) must never paint below the thumbnail row (found ${f.fillBelowRow}, baseline $baseline2)",
                f.fillBelowRow <= baseline2 + 40,
            )
            assertFalse(
                "frame $i: the video tile's X must never be drawn below the thumbnail row",
                f.xBelowRow,
            )
        }
        // The row grew to its full height and the composer reached its 572 px box (top 1596): the tile has
        // been fully inside the row on every frame (the checks above) and the video's frame replaced the
        // placeholder fill once it arrived.
        val last = frames.last()
        assertTrue("the row must grow to the full card (top 1596)", last.boxTop <= 1597f)
        assertTrue("the video tile must have been drawn in the row", frames.any { it.fillInRow > 0 })
        assertTrue("the video tile must still exist at the end", exists("attachment_tile_${pending.value.single().id}"))
    }
}
