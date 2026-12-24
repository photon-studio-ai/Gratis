// ROUND 4 (owner, 2026-12-24): ATTACHMENTS IN THE CHAT BOX - bounds (D), box and greeting positions with
// 0 / 1 / 2 items, and the timed add (E) and remove (F) frames.
//
// The test drives the REAL ChatScreen at the owner's screen size (1080 x 2400 px, 440 dpi, 1 dp = 2.75 px)
// on a held clock (autoAdvance = false, 33 ms = one frame). Each attachment image is a flat colour
// (magenta = first tile, cyan = second) so its drawn bounding box is readable from the root capture, the
// same way GreetingFollowsBoxUiTest reads the clay ring. The box top comes from the composer card's own
// bounds; the greeting top is the topmost clay pixel. Nothing is measured from our own code at runtime:
// these are test captures.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.NativePreferences
import com.gratis.app.ui.AttachmentMotion
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private var attachmentShot = 0

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ComposerAttachmentUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val keyboardPx = 832
    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(keyboardPx)
    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var repository: ChatRepository? = null
    private var createdChatId = ""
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
                        onChatCreated = { createdChatId = it },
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

    private fun videoAttachment(id: String, ready: Boolean, color: Int = 0xFF00FFFF.toInt()): ComposerAttachment =
        ComposerAttachment(
            id = id,
            kind = ComposerAttachmentKind.VIDEO,
            name = "clip.mp4",
            mimeType = "video/mp4",
            bytes = ByteArray(64) { 2 },
            bitmap = if (ready) solidImage(color) else null,
            typeLabel = "Video",
            durationMs = 25_000L,
            durationLabel = if (ready) "0:25" else null,
            videoLoading = !ready,
        )

    private fun fileAttachment(id: String): ComposerAttachment = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = "notes.txt",
        mimeType = "text/plain",
        bytes = "hello from notes".toByteArray(),
        typeLabel = "TXT",
        textContent = "hello from notes",
    )

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "attachment-${attachmentShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boxTopPx(): Float =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun advance(frames: Int, ms: Int = 33) {
        repeat(frames) {
            compose.mainClock.advanceTimeBy(ms.toLong())
            compose.waitForIdle()
        }
    }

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
        val p = bmp.getPixel(x, y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r > 190 && g > 190 && b > 185 && abs(r - g) < 18 && abs(g - b) < 24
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
                        onChatCreated = { createdChatId = it },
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

    private fun videoAttachment(id: String, ready: Boolean, color: Int = 0xFF00FFFF.toInt()): ComposerAttachment =
        ComposerAttachment(
            id = id,
            kind = ComposerAttachmentKind.VIDEO,
            name = "clip.mp4",
            mimeType = "video/mp4",
            bytes = ByteArray(64) { 2 },
            bitmap = if (ready) solidImage(color) else null,
            typeLabel = "Video",
            durationMs = 25_000L,
            durationLabel = if (ready) "0:25" else null,
            videoLoading = !ready,
        )

    private fun fileAttachment(id: String): ComposerAttachment = ComposerAttachment(
        id = id,
        kind = ComposerAttachmentKind.FILE,
        name = "notes.txt",
        mimeType = "text/plain",
        bytes = "hello from notes".toByteArray(),
        typeLabel = "TXT",
        textContent = "hello from notes",
    )

    private fun capture(): Bitmap {
        val file = File(compose.activity.cacheDir, "attachment-${attachmentShot++}.png")
        compose.onRoot().captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture was not written" }
    }

    private fun boxTopPx(): Float =
        compose.onNodeWithTag("composer_pill", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    private fun boundsPx(tag: String): Rect =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun advance(frames: Int, ms: Int = 33) {
        repeat(frames) {
            compose.mainClock.advanceTimeBy(ms.toLong())
            compose.waitForIdle()
        }
    }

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
        val p = bmp.getPixel(x, y)
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return r > 190 && g > 190 && b > 185 && abs(r - g) < 18 && abs(g - b) < 24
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

    @Test
    fun theBoxAndGreetingFollowTheAttachmentsAtRestAndOpen() {
        clearStore()
        pending.value = emptyList()
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        // 0 items: the locked 2013 / 980 rest.
        assertNear("rest box top with 0 items", 2013f, boxTopPx())
        assertNear("rest ring top with 0 items", 980f, logoInkTopPx(capture()))

        // 1 item: the box is 270 px taller (top 1743); the greeting moves with it by 390 * 270 / 778 = 135.
        compose.runOnUiThread { pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt())) }
        compose.waitForIdle()
        advance(20)
        assertNear("rest box top with 1 item", 1743f, boxTopPx())
        assertNear("rest ring top with 1 item", 980f - 390f * 270f / 778f, logoInkTopPx(capture()))

        // Keyboard open: the box top is 1235 - 270 = 965; the greeting ends 590 - 135 = 455.
        compose.runOnUiThread { ime.value = keyboardPx }
        compose.waitForIdle()
        advance(25)
        assertNear("open box top with 1 item", 965f, boxTopPx())
        assertNear("open ring top with 1 item", 590f - 390f * 270f / 778f, logoInkTopPx(capture()))

        // Keyboard closed again: back to the tall rest box and the same greeting.
        compose.runOnUiThread { ime.value = 0 }
        compose.waitForIdle()
        advance(25)
        assertNear("closed box top with 1 item", 1743f, boxTopPx())
        assertNear("closed ring top with 1 item", 980f - 390f * 270f / 778f, logoInkTopPx(capture()))

        // 2 items: the row is a fixed height, so neither number moves.
        compose.runOnUiThread { pending.value = pending.value + imageAttachment("b", 0xFF00FFFF.toInt()) }
        compose.waitForIdle()
        advance(20)
        assertNear("rest box top with 2 items", 1743f, boxTopPx())
        assertNear("rest ring top with 2 items", 980f - 390f * 270f / 778f, logoInkTopPx(capture()))

        compose.runOnUiThread { ime.value = keyboardPx }
        compose.waitForIdle()
        advance(25)
        assertNear("open box top with 2 items", 965f, boxTopPx())
        assertNear("open ring top with 2 items", 590f - 390f * 270f / 778f, logoInkTopPx(capture()))

        // Back to no items: remove the first (box stays tall), then the last (box shrinks back to 155).
        compose.runOnUiThread { ime.value = 0 }
        compose.waitForIdle()
        advance(25)
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(12)
        assertNear("rest box top with 1 item after removing one", 1743f, boxTopPx())
        compose.onNodeWithTag("attachment_remove_touch_b", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(16)
        assertNear("rest box top with 0 items again", 2013f, boxTopPx())
        assertNear("rest ring top with 0 items again", 980f, logoInkTopPx(capture()))
    }

    @Test
    fun theAttachmentRowUsesTheOwnersBounds() {
        clearStore()
        pending.value = listOf(
            imageAttachment("a", 0xFFFF00FF.toInt()),
            videoAttachment("v", ready = true),
            fileAttachment("f"),
        )
        ime.value = 0
        setScreen()
        compose.waitForIdle()

        val box = boundsPx("composer_pill")
        val first = boundsPx("attachment_tile_a")
        val second = boundsPx("attachment_tile_v")
        val third = boundsPx("attachment_tile_f")

        // 214 px square tiles, 20 px from the box's left, 24 px from its top, 28 px apart.
        assertNear("tile width", 214f, first.width, 2f)
        assertNear("tile height", 214f, first.height, 2f)
        assertNear("tile 1 left from box left", 20f, first.left - box.left, 2f)
        assertNear("tile 1 top from box top", 24f, first.top - box.top, 2f)
        assertNear("gap 1", 28f, second.left - first.right, 2f)
        assertNear("gap 2", 28f, third.left - second.right, 2f)
        assertNear("box height with attachments", 425f, box.height, 2f)

        // Remove circle: 44 px, its centre 40 px in from the tile's top-right corner.
        val remove = boundsPx("attachment_remove_a")
        assertNear("remove circle width", 44f, remove.width, 1.5f)
        assertNear("remove circle height", 44f, remove.height, 1.5f)
        assertNear("remove circle centre x", first.right - 40f, remove.center.x, 1.5f)
        assertNear("remove circle centre y", first.top + 40f, remove.center.y, 1.5f)

        // A video's duration chip and a file's name and type.
        compose.onNodeWithTag("attachment_duration_v", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("attachment_file_name_f", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("attachment_file_type_f", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("notes.txt", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("TXT", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aVideoShowsASpinnerUntilReadyThenItsDurationChip() {
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(videoAttachment("v", ready = false))
        ime.value = 0
        setScreen()
        compose.waitForIdle()
        compose.onNodeWithTag("attachment_video_spinner_v", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("attachment_duration_v", useUnmergedTree = true).assertDoesNotExist()

        compose.runOnUiThread {
            pending.value = pending.value.map {
                if (it.id != "v") it else it.copy(
                    bitmap = solidImage(0xFF00FFFF.toInt()),
                    durationLabel = "0:25",
                    videoLoading = false,
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("attachment_video_spinner_v", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("attachment_duration_v", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aSentMessageCarriesItsAttachmentsAndTheyAreSavedPrivately() {
        clearStore()
        pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<Context>()

        // No text at all: the send arrow is shown and still sends.
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()

        val chat = repository!!.list().firstOrNull()
        assertNotNull("sending must create a chat", chat)
        val user = chat!!.messages.firstOrNull { it.role == "user" }
        assertNotNull("the user message must exist", user)
        assertEquals("Please analyze this image.", user!!.text)
        assertEquals("the message must carry one attachment", 1, user.attachments.size)
        val attachment = user.attachments.first()
        assertEquals("image", attachment.kind)
        assertEquals("a.png", attachment.name)
        assertNotNull("the first image must also be mirrored to the legacy path", user.attachmentPath)
        val store = ChatAttachmentStore(context)
        assertNotNull("the attachment bytes must be in private storage", store.readAny(attachment.path))
        assertTrue(
            "the sent bubble must show the attachment row",
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("message_attachments_row")).fetchSemanticsNodes().isNotEmpty()
        )
        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).assertExists()
    }

    @Test
    fun modelEffortAndWebSearchChoicesSurviveARestart() {
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val preferences = NativePreferences(context)
        preferences.setModel("gemini", "gemini-2.5-pro")
        preferences.setEffort("max")
        preferences.setWebSearchEnabled(true)

        // A fresh instance is what a restart builds: it must read the same three choices back.
        val fresh = NativePreferences(context)
        assertEquals("gemini", fresh.selectedProvider())
        assertEquals("gemini-2.5-pro", fresh.selectedModel())
        assertEquals("max", fresh.effort())
        assertTrue("web search on/off must survive a restart", fresh.webSearchEnabled())

        // Low and Extra are real stored values too (not silently clamped to High).
        fresh.setEffort("low"); assertEquals("low", NativePreferences(context).effort())
        fresh.setEffort("extra"); assertEquals("extra", NativePreferences(context).effort())
    }
}
