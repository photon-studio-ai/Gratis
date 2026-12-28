// ROUND 5 ITEM 2 (owner, 2026-12-24): THUMBNAILS AND THE RIGHT-HAND BUTTONS.
//
// 264 x 264 px tiles, radius 44 px, 21 px from the box's left, 33 px gaps, centre crop; the remove button
// (round 9 item 4a) is a 66 px SOLID #EEEEEE circle with NO grey ring and a dark 32 px / 4 px X, its
// centre 50 px in from the tile's top and right edges; a video shows the "0:25" chip 86 x 52 px, 22 px in
// from the bottom-left, and a white ring spinner in the centre until ready; a file square shows its name
// and type; the right-hand buttons are voice (five bars), mic and send, all 99 px, and send shows even
// with no text.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var thumbShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerAttachmentThumbnailUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        attachmentStateOverride = pending,
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun solid(color: Int): ImageBitmap {
        val bitmap = Bitmap.createBitmap(264, 264, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return bitmap.asImageBitmap()
    }

    private fun image(id: String, color: Int) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.IMAGE, name = "$id.png", mimeType = "image/png",
        bytes = ByteArray(32) { 1 }, bitmap = solid(color), typeLabel = "Image",
    )

    private fun video(id: String, ready: Boolean, color: Int = 0xFF00FFFF.toInt()) = ComposerAttachment(
        id = id, kind = ComposerAttachmentKind.VIDEO, name = "clip.mp4", mimeType = "video/mp4",
        bytes = ByteArray(32) { 2 }, bitmap = if (ready) solid(color) else null, typeLabel = "Video",
        durationMs = 25_000L, durationLabel = if (ready) "0:25" else null, videoLoading = !ready,
    )

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "thumb-${thumbShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boundsPx(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun rgb(bmp: Bitmap, x: Int, y: Int): Triple<Int, Int, Int> {
        val p = bmp.getPixel(x, y)
        return Triple((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
    }

    private fun near(what: String, expected: Int, actual: Int, tolerance: Int = 8) {
        assertTrue("$what: expected ~$expected, got $actual", abs(expected - actual) <= tolerance)
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 2f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun theTilesUseTheOwners264BoundsAnd33Gap() {
        clearStore()
        pending.value = listOf(image("a", 0xFFFF00FF.toInt()), image("b", 0xFF00FFFF.toInt()), image("c", 0xFF00FF00.toInt()))
        setScreen()

        val box = boundsPx("composer_pill")
        val a = boundsPx("attachment_tile_a")
        val b = boundsPx("attachment_tile_b")
        val c = boundsPx("attachment_tile_c")
        assertNear("tile width", 264f, a.width, 2f)
        assertNear("tile height", 264f, a.height, 2f)
        assertNear("tile 1 left from box left", 21f, a.left - box.left, 2f)
        assertNear("tile 1 top from box top", 22f, a.top - box.top, 2f)
        assertNear("tile 1 bottom from box top", 286f, a.bottom - box.top, 2f)
        assertNear("gap 1", 33f, b.left - a.right, 2f)
        assertNear("gap 2", 33f, c.left - b.right, 2f)
        assertNear("tile 3 right from box left", 21f + 3 * 264f + 2 * 33f, c.right - box.left, 3f)
        assertNear("box height", 572f, box.height, 2f)
    }

    @Test
    fun theRemoveButtonIsA66PxSolidEeeDiscWithA32PxFourPxDarkXAndNoRing() {
        clearStore()
        // A pure white photo: the 32 px dark X is the only dark ink on the light disc; the old grey ring
        // must be gone, so every point inside the rim reads the solid #EEEEEE fill.
        pending.value = listOf(image("a", 0xFFFFFFFF.toInt()))
        setScreen()
        compose.waitForIdle()

        val tile = boundsPx("attachment_tile_a")
        val disc = boundsPx("attachment_remove_a")
        assertNear("remove disc width", 66f, disc.width, 1.5f)
        assertNear("remove disc height", 66f, disc.height, 1.5f)
        assertNear("remove centre x: 50 px in from the tile's right", tile.right - 50f, disc.center.x, 1.5f)
        assertNear("remove centre y: 50 px in from the tile's top", tile.top + 50f, disc.center.y, 1.5f)

        val bmp = capture()
        val cx = disc.center.x.toInt()
        val cy = disc.center.y.toInt()
        fun luma(x: Int, y: Int): Int {
            val c = rgb(bmp, x, y)
            return (c.first + c.second + c.third) / 3
        }

        // The X at the centre is dark.
        val centre = rgb(bmp, cx, cy)
        assertTrue("the X must be dark at the centre, got $centre", centre.first < 110 && centre.second < 110 && centre.third < 110)

        // The disc (clear of the X) is the owner's solid #EEEEEE = 238, with no ring.
        val fill = rgb(bmp, cx, cy - 22)
        near("disc fill red", 238, fill.first, 5)
        near("disc fill green", 238, fill.second, 5)
        near("disc fill blue", 238, fill.third, 5)

        // NO GREY RING: sample 8 points at radius 30 around the centre. The old 3 px ring (radius 30..33,
        // #40000000) made these 140..215; the new disc is solid fill all the way to its edge.
        val ringOffsets = listOf(
            30 to 0, 21 to 21, 0 to 30, -21 to 21,
            -30 to 0, -21 to -21, 0 to -30, 21 to -21,
        )
        for ((dx, dy) in ringOffsets) {
            val c = rgb(bmp, cx + dx, cy + dy)
            assertTrue(
                "no grey ring is allowed at radius 30 ($dx,$dy): expected #EEEEEE, got $c",
                c.first >= 220 && c.second >= 220 && c.third >= 220
            )
        }

        // The dark X's VISIBLE ink is 32 x 32 px (it was ~36 px). Scan the 66 px disc for dark pixels.
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in cy - 33..cy + 33) for (x in cx - 33..cx + 33) {
            if (luma(x, y) < 120) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        assertTrue("the dark X ink was not found", right >= left && bottom >= top)
        assertNear("X visible ink width", 32f, (right - left + 1).toFloat(), 2f)
        assertNear("X visible ink height", 32f, (bottom - top + 1).toFloat(), 2f)
        assertNear("X visible centre x", cx.toFloat(), (left + right) / 2f, 1.5f)
        assertNear("X visible centre y", cy.toFloat(), (top + bottom) / 2f, 1.5f)

        // The X STROKE is 4 px: 12 px above the centre row, a 45-degree arm cuts horizontally at
        // 4 / sin(45) = 5.7 px, so one arm is 4..8 px; two arms = two runs of that width.
        val row = cy - 12
        val runs = mutableListOf<Int>()
        var run = 0
        for (x in cx - 26..cx + 26) {
            if (luma(x, row) < 120) run++ else if (run > 0) { runs += run; run = 0 }
        }
        if (run > 0) runs += run
        assertTrue("row $row must cross two X arms, runs=$runs", runs.size == 2)
        assertTrue("a 4 px X stroke cuts ~5.7 px horizontally, runs=$runs", runs.all { it in 4..8 })
    }

    @Test
    fun aLoadingVideoShowsItsFirstFrameAndDurationChipWithAThinRingSpinner() {
        // ROUND 11 ITEM 2 (owner, 2026-12-25): while a video loads it must show its first frame (when
        // ready), its duration chip (when known) and a THIN ring spinner in the centre — never a grey
        // tile with a play triangle.
        clearStore()
        compose.mainClock.autoAdvance = false
        // 1) Loading, nothing ready yet: thin ring spinner, NO chip, NO play triangle, NO grey card.
        pending.value = listOf(video("v", ready = false))
        setScreen()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val tile0 = boundsPx("attachment_tile_v")
        val spinner0 = boundsPx("attachment_video_spinner_v")
        assertNear("spinner centre x", tile0.center.x, spinner0.center.x, 2f)
        assertNear("spinner centre y", tile0.center.y, spinner0.center.y, 2f)
        assertNear("the spinner is the owner's 72 px ring", 72f, spinner0.width, 2f)
        compose.onNodeWithTag("attachment_duration_v", useUnmergedTree = true).assertDoesNotExist()
        val bmp0 = capture()
        val cx0 = tile0.center.x.toInt()
        val cy0 = tile0.center.y.toInt()
        // The old placeholder drew a play triangle centred on the tile: its fill (AttachmentInk at 55 %
        // over #2A2A2A) was grey ~151. Now the only white ink is the thin ring at radius 32..36, so
        // points 6..8 px from the centre must be the dark tile (#2A2A2A = 42).
        for ((dx, dy) in listOf(-8 to 0, -6 to 8, -6 to -8, 0 to 8)) {
            val c = rgb(bmp0, cx0 + dx, cy0 + dy)
            assertTrue("no play triangle at ($dx,$dy): expected dark tile, got $c", c.first < 90 && c.second < 90 && c.third < 90)
        }

        // 2) Frame + duration ready while the video is STILL loading: show BOTH, with the spinner on top.
        compose.runOnUiThread {
            pending.value = listOf(video("v", ready = true).copy(videoLoading = true))
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val tile = boundsPx("attachment_tile_v")
        val spinner = boundsPx("attachment_video_spinner_v")
        assertNear("spinner centre x", tile.center.x, spinner.center.x, 2f)
        assertNear("spinner centre y", tile.center.y, spinner.center.y, 2f)
        val chip = boundsPx("attachment_duration_v")
        assertNear("chip width", 86f, chip.width, 2f)
        assertNear("chip height", 52f, chip.height, 2f)
        assertNear("chip left inset (22)", 22f, chip.left - tile.left, 2f)
        assertNear("chip bottom inset (22)", 22f, tile.bottom - chip.bottom, 2f)
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
        val bmp = capture()
        // The first frame (cyan) is drawn while loading: sample a point clear of spinner, chip and X.
        val frame = rgb(bmp, (tile.left + 40f).toInt(), (tile.top + 80f).toInt())
        assertTrue("the video's first frame must show while loading, got $frame", frame.first < 80 && frame.second > 200 && frame.third > 200)
        // The ring is THIN: a horizontal cut through the spinner centre crosses ~5 px of white ink (the
        // old spinner stroke was ~8 px).
        val rowY = tile.center.y.toInt()
        val runs = mutableListOf<Int>()
        var run = 0
        for (x in (tile.center.x - 45).toInt()..(tile.center.x + 45).toInt()) {
            val c = rgb(bmp, x, rowY)
            if (c.first > 200 && c.second > 200 && c.third > 200) run++ else if (run > 0) { runs += run; run = 0 }
        }
        if (run > 0) runs += run
        assertTrue("the spinner must cross the centre row (runs=$runs)", runs.isNotEmpty())
        assertTrue("the ring must be THIN (runs=$runs)", runs.all { it in 3..7 })
        assertTrue("the spinner must stay a ring, not a filled disc (runs=$runs)", runs.size <= 2)

        // Ready: the spinner goes, the frame and the chip stay.
        compose.runOnUiThread {
            pending.value = pending.value.map { if (it.id != "v") it else it.copy(videoLoading = false) }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        compose.onNodeWithTag("attachment_video_spinner_v", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("attachment_duration_v", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun theFileSquareShowsItsNameAndType() {
        clearStore()
        pending.value = listOf(
            ComposerAttachment(
                id = "f", kind = ComposerAttachmentKind.FILE, name = "notes.txt", mimeType = "text/plain",
                bytes = "hi".toByteArray(), typeLabel = "TXT", textContent = "hi",
            )
        )
        setScreen()
        compose.onNodeWithTag("attachment_file_name_f", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("attachment_file_type_f", useUnmergedTree = true).assertIsDisplayed()
        // ROUND 16 ITEM C: the file card's name has NO extension ("notes"), the type badge says TXT.
        compose.onNodeWithText("notes", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("TXT", useUnmergedTree = true).assertIsDisplayed()
        val tile = boundsPx("attachment_tile_f")
        assertNear("file tile width", 264f, tile.width, 2f)
        assertNear("file tile height", 264f, tile.height, 2f)
    }

    @Test
    fun theRightHandButtonsAreVoiceMicAndSendAll99WithSendEvenWithNoText() {
        clearStore()
        // With one file and no text: voice (five bars), mic and send are all present, 99 px, on the row.
        pending.value = listOf(image("a", 0xFFFF00FF.toInt()))
        setScreen()
        compose.waitForIdle()
        val box = boundsPx("composer_pill")
        val voice = boundsPx("typed_waveform")
        val mic = boundsPx("mic_input")
        val send = boundsPx("send_message")
        assertNear("voice circle width", 99f, voice.width, 2f)
        assertNear("mic circle width", 99f, mic.width, 2f)
        assertNear("send circle width", 99f, send.width, 2f)
        assertNear("voice circle height", 99f, voice.height, 2f)
        assertNear("button centre from box top (voice)", 494.5f, voice.center.y - box.top, 2f)
        assertNear("button centre from box top (mic)", 494.5f, mic.center.y - box.top, 2f)
        assertNear("button centre from box top (send)", 494.5f, send.center.y - box.top, 2f)
        assertTrue("voice is left of mic", voice.center.x < mic.center.x)
        assertTrue("mic is left of send", mic.center.x < send.center.x)
        // The send disc is right-aligned: its right edge is the row's 10 dp end padding from the card.
        assertNear("send right edge at the row's end", box.right - 27.5f, send.right, 3f)
        // The voice circle is a dark disc with five white bars: at its centre row the bars are white.
        val bmp = capture()
        var brightBars = 0
        for (x in (voice.left + 12f).toInt()..(voice.right - 12f).toInt()) {
            val p = rgb(bmp, x, voice.center.y.toInt())
            if (p.first > 200 && p.second > 200 && p.third > 200) brightBars++
        }
        assertTrue("the voice circle must show white bars (found $brightBars bright px)", brightBars >= 10)

        // No attachment, no text: there is no send arrow and no dark voice circle; the white voice disc is
        // the right-most control (the unchanged empty state).
        compose.runOnUiThread { pending.value = emptyList() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithTag("typed_waveform", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("send_message", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("voice_mode", useUnmergedTree = true).assertIsDisplayed()
    }
}
