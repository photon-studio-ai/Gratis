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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatMessageAttachment
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.PickedVideoInfo
import com.gratis.app.ui.theme.GratisTheme
import java.io.ByteArrayOutputStream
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

/**
 * ROUND 11 ITEM 3 (owner, 2026-12-25): THE SENT VIDEO.
 *
 * THE BUG: a sent video showed a grey "Video 0:20" card (a play triangle, the word "Video" and the
 * duration) because MessageAttachmentsRow only decoded a bitmap for images; a sent video never read its
 * first frame.
 * THE FIX: the sent video shows its first frame in the SAME 264 x 264 / 44 px-corner tile as a sent
 * image, with the duration chip bottom-left, and tapping it opens the video preview.
 *
 * The test seeds a real user message with an image + a video (the video's first frame is stated through
 * the JVM seam because Robolectric has no video decoder), then reads the DRAWN PIXELS.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class SentVideoRound11Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var contentSet = false
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
    }

    private fun pngBytes(color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private fun videoFrame(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00CCCC.toInt()) }

    private fun capture(): Bitmap {
        val shot = 0
        val file = File(compose.activity.cacheDir, "sentVideo-$shot-${System.nanoTime()}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun rgb(bmp: Bitmap, x: Int, y: Int): Triple<Int, Int, Int> {
        val p = bmp.getPixel(x, y)
        return Triple((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
    }

    private fun waitUntil(label: String, timeoutMs: Long = 15000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(50)
            if (cond()) return
            Thread.sleep(30)
        }
        assertTrue("$label (timed out after ${timeoutMs}ms)", cond())
    }

    private fun assertNear(what: String, expected: Float, actual: Float, tolerance: Float = 2f) {
        assertEquals("$what: expected $expected, measured $actual", expected, actual, tolerance)
    }

    @Test
    fun aSentVideoShowsItsFirstFrameWithADurationChipAndOpensTheVideoPreview() {
        clearStore()
        val repo = ChatRepository(context)
        val store = ChatAttachmentStore(context)
        val chat = repo.create("Video test")
        val imageBytes = pngBytes(0xFFFF00FF.toInt())
        val videoBytes = ByteArray(2048) { 7 }
        val imagePath = store.saveAny(chat.id, "img", imageBytes, "image/png", "photo.png")
        val videoPath = store.saveAny(chat.id, "vid", videoBytes, "video/mp4", "clip.mp4")
        repo.addMessage(
            chat.id, "user", "", null, null,
            listOf(
                ChatMessageAttachment(imagePath, "image/png", ChatMessageAttachment.KIND_IMAGE, "photo.png", imageBytes.size.toLong(), null),
                ChatMessageAttachment(videoPath, "video/mp4", ChatMessageAttachment.KIND_VIDEO, "clip.mp4", videoBytes.size.toLong(), 20_000L),
            ),
        )

        // Hold the clock so a loading spinner can never keep waitForIdle waiting; waitUntil below
        // advances it in small steps while the private frame reader runs on the IO dispatcher.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = chat.id,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        // Robolectric has no video decoder: state the first frame a real
                        // MediaMetadataRetriever would return for the sent video.
                        videoInfoOverride = { PickedVideoInfo(20_000L, videoFrame()) },
                    )
                }
            }
        }
        compose.waitForIdle()
        waitUntil("the sent image and video tiles must be on screen") {
            exists("message_attachment_0") && exists("message_attachment_1")
        }
        // The video's first frame arrives from the IO reader; wait for it to be drawn.
        waitUntil("the sent video's first frame must be drawn") { exists("message_attachment_frame_1") }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()

        val imageTile = boundsPx("message_attachment_0")
        val videoTile = boundsPx("message_attachment_1")
        // Same size as a sent image: 264 x 264 px.
        assertNear("video tile width (same as a sent image)", 264f, videoTile.width, 2f)
        assertNear("video tile height", 264f, videoTile.height, 2f)
        assertNear("image tile width for comparison", 264f, imageTile.width, 2f)
        assertNear("the study image tile and video tile are the same height", imageTile.height, videoTile.height, 2f)

        // The old grey card is gone: no "Video" text and no "0:20"-as-card text; the duration is in the
        // bottom-left chip instead.
        assertTrue(
            "a sent video must NOT show the old grey 'Video' card text",
            compose.onAllNodesWithText("Video", useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        )
        val chip = boundsPx("message_attachment_duration_1")
        assertNear("sent video chip width", 86f, chip.width, 2f)
        assertNear("sent video chip height", 52f, chip.height, 2f)
        assertNear("sent video chip left inset (22)", 22f, chip.left - videoTile.left, 2f)
        assertNear("sent video chip bottom inset (22)", 22f, videoTile.bottom - chip.bottom, 2f)
        assertTrue(
            "the sent video's duration must read 0:20 in the chip",
            compose.onAllNodesWithText("0:20", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
        )
        // The first frame is the cyan bitmap; the chip is dark.
        val bmp = capture()
        val frame = rgb(bmp, (videoTile.left + 190f).toInt(), (videoTile.top + 60f).toInt())
        assertTrue("the sent video must show its cyan first frame, got $frame", frame.first < 80 && frame.second > 170 && frame.third > 170)
        val chipFill = rgb(bmp, (chip.left + 6f).toInt(), chip.center.y.toInt())
        assertTrue("the duration chip must be dark, got $chipFill", chipFill.first < 120 && chipFill.second < 120 && chipFill.third < 120)
        // The image tile shows its own magenta image (the comparison tile).
        val imagePixel = rgb(bmp, (imageTile.left + 190f).toInt(), (imageTile.top + 60f).toInt())
        assertTrue("the sent image must show its magenta image, got $imagePixel", imagePixel.first > 170 && imagePixel.second < 90 && imagePixel.third > 170)

        // SAME CORNERS as a sent image: on the first drawn row of each tile, the media starts after the
        // same rounded-corner inset (44 px corner radius) for the image and for the video.
        fun firstMediaInTopRow(tile: Rect, isVideo: Boolean): Int {
            val y = (tile.top + 2f).toInt()
            for (x in tile.left.toInt() until tile.right.toInt()) {
                val c = rgb(bmp, x, y)
                val media = if (isVideo) c.first < 80 && c.second > 170 && c.third > 170
                else c.first > 170 && c.second < 90 && c.third > 170
                if (media) return x
            }
            return -1
        }
        val imageInset = firstMediaInTopRow(imageTile, false) - imageTile.left
        val videoInset = firstMediaInTopRow(videoTile, true) - videoTile.left
        assertTrue("the image's top row must start after its rounded corner (inset $imageInset)", imageInset in 20f..48f)
        assertTrue("the video's top row must start after its rounded corner (inset $videoInset)", videoInset in 20f..48f)
        assertTrue("the video and the image must have the SAME corner radius (image $imageInset, video $videoInset)", abs(imageInset - videoInset) <= 2f)

        // Tapping the sent video opens the video preview; closing it keeps the tile.
        compose.onNodeWithTag("message_attachment_1", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue("tapping a sent video must open the video preview", exists("preview_video_page"))
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        assertTrue("the video preview must close", !exists("preview_video_page"))
        assertTrue("the sent video tile must still be there", exists("message_attachment_1"))
    }
}
