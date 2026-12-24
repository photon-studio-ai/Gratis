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

private var removeMotionShot = 0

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

    @Test
    fun removingAMiddleAttachmentSlidesTheRestLeftAndKeepsTheBoxHeight() {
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
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        val restBox = boxTopPx()
        val restLogo = logoInkTopPx(capture())
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        // t = 0: the first tile is gone at once, its X is still a full light-grey circle in its old slot,
        // and the second tile is still at the old second slot (+242 px).
        val t0 = capture()
        val cyan0 = cyanBox(t0)
        assertNotNull("second tile must remain", cyan0)
        assertNear("second tile left at t=0", 64f + 242f, cyan0!!.left, 3f)
        assertTrue("the removed X is a full light-grey circle at t=0", isLightGrey(t0, 238, 1807))
        assertNear("box top must not move (middle removal)", restBox, boxTopPx(), 2f)

        val shiftFrames = listOf(33 to 0.40f, 66 to 0.62f, 99 to 0.74f, 132 to 0.90f, 165 to 1.0f)
        for ((ms, progress) in shiftFrames) {
            advance(1)
            val bmp = capture()
            val cyan = cyanBox(bmp)
            assertNotNull("second tile must be visible at $ms ms", cyan)
            assertNear("second tile left at $ms ms", 64f + 242f * (1f - progress), cyan!!.left, 4f)
            assertNear("box top at $ms ms", restBox, boxTopPx(), 2f)
            assertNear("greeting top at $ms ms", restLogo, logoInkTopPx(bmp), 2f)
        }

        // After the 200 ms ghost fade the old slot no longer shows the light-grey X.
        advance(2)
        val late = capture()
        assertTrue("the old X must have faded by ~231 ms", !isLightGrey(late, 238, 1807))
        assertNear("box top after the slide", restBox, boxTopPx(), 2f)
        assertNear("greeting top after the slide", restLogo, logoInkTopPx(late), 2f)
    }

    @Test
    fun removingTheLastAttachmentShrinksTheBoxAndGreetingOnTheOwnersFrames() {
        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        assertNear("rest box top with one item", 1743f, boxTopPx())
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val frames = listOf(0, 33, 66, 99, 132, 165, 198, 231, 264, 297)
        val fractions = listOf(0f) + AttachmentMotion.LAST_BOX_FRACTIONS.toList()
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        var firstShrink: Rect? = null
        var contentGoneAt132 = false
        var xAtZero = false
        var xAtEnd = false
        var pillAtZero = false
        var pillAtEnd = false
        var sendAtZero = false
        var voiceAt132 = false

        for ((i, ms) in frames.withIndex()) {
            if (i > 0) advance(1)
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            boxTops += box
            logoTops += logo
            val magenta = magentaBox(bmp)
            println(
                "ATTACH-REMOVE t=%3d boxTop=%6.1f logoTop=%6.1f magenta=%s".format(ms, box, logo, magenta)
            )
            if (ms == 33) firstShrink = magenta
            if (ms == 132) contentGoneAt132 = magenta == null
            if (ms == 0) {
                xAtZero = isLightGrey(bmp, 238, (box + 64f).toInt())
                pillAtZero = isPillColour(bmp, 210, 2090)
                sendAtZero = compose.onAllNodes(androidx.compose.ui.test.hasTestTag("send_message")).fetchSemanticsNodes().isNotEmpty()
            }
            if (ms == 132) {
                voiceAt132 = compose.onAllNodes(androidx.compose.ui.test.hasTestTag("voice_mode")).fetchSemanticsNodes().isNotEmpty()
            }
            if (ms == 297) {
                xAtEnd = isLightGrey(bmp, 238, (box + 64f).toInt())
                pillAtEnd = isPillColour(bmp, 210, 2090)
            }
        }

        // 7, 27, 41, 63, 79, 90, 96, 99, 100 % at 33 ms steps: box top = 2013 - 270 * (1 - fraction).
        for (i in frames.indices) {
            val expectedBox = if (i == 0) 1743f else 2013f - 270f * (1f - fractions[i])
            assertNear("box top at ${frames[i]} ms", expectedBox, boxTops[i], 3f)
            // Greeting moves down in the same frames, from the same value.
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at ${frames[i]} ms", expectedLogo, logoTops[i], 3f)
        }
        assertNear("final box top", 2013f, boxTops.last(), 2f)
        assertNear("final greeting top", 980f, logoTops.last(), 2f)

        // The last thumbnail shrinks to nothing toward its top-left in ~100 ms: left and top (relative to
        // the box) stay at 20 / 24 px while its size falls.
        assertNotNull("the last thumbnail must still be drawn at 33 ms", firstShrink)
        assertNear("shrinking tile left from box left", 64f, firstShrink!!.left, 3f)
        assertNear("shrinking tile top from box top at 33 ms", 24f, firstShrink!!.top - boxTops[1], 3f)
        assertTrue(
            "the shrinking tile must be smaller at 33 ms (was ${firstShrink!!.width} px)",
            firstShrink!!.width < 180f
        )
        assertTrue("the last thumbnail must be gone by 132 ms", contentGoneAt132)

        // Its X: full at t=0, faded out by the end (200 ms).
        assertTrue("the X must be a light-grey circle at t=0", xAtZero)
        assertTrue("the X must be gone at 297 ms", !xAtEnd)

        // With no text: the model pill fades out and the send arrow cross-fades to the voice button.
        assertTrue("the model pill must be visible while the attachment is still there", pillAtZero)
        assertTrue("the model pill must be gone at the end", !pillAtEnd)
        assertTrue("the send arrow must be shown with an attachment and no text", sendAtZero)
        assertTrue("the voice button must have taken over by 132 ms", voiceAt132)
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
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        compose.waitForIdle()
        // With text the box keeps the open height (287) + 270; the greeting maps 270 / 646 of its travel.
        assertNear("box top with text and one item", 2168f - (287f + 270f), boxTopPx(), 3f)
        assertNear(
            "greeting top with text and one item",
            980f - 390f * 270f / 646f,
            logoInkTopPx(capture()),
            3f,
        )

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        advance(9)
        val bmp = capture()
        // The box shrinks to the open height with text (287), top 1881; the greeting is back at 980.
        assertNear("box top after removing the last item with text", 1881f, boxTopPx(), 3f)
        assertNear("greeting top after removing the last item with text", 980f, logoInkTopPx(bmp), 3f)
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
