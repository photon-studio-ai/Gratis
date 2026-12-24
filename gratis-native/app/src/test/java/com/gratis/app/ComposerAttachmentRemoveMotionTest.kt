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
import kotlin.math.roundToInt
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
        val file = File(compose.activity.cacheDir, "removeMotion-${removeMotionShot++}.png")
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
        // The owner's table, tested exactly (the spec is built from the same array):
        // the rest slide left 40, 62, 74, 90, 100 % at 33 ms steps (165 ms).
        assertEquals("shift at 0 ms", 0f, AttachmentMotion.shiftFractionAt(0), 0.001f)
        assertEquals("shift at 33 ms", 0.40f, AttachmentMotion.shiftFractionAt(33), 0.001f)
        assertEquals("shift at 66 ms", 0.62f, AttachmentMotion.shiftFractionAt(66), 0.001f)
        assertEquals("shift at 99 ms", 0.74f, AttachmentMotion.shiftFractionAt(99), 0.001f)
        assertEquals("shift at 132 ms", 0.90f, AttachmentMotion.shiftFractionAt(132), 0.001f)
        assertEquals("shift at 165 ms", 1.0f, AttachmentMotion.shiftFractionAt(165), 0.001f)
        assertEquals("a video's duration chip reads 0:25", "0:25", AttachmentMotion.formatDuration(25_000L))
        assertEquals("a 65 s video reads 1:05", "1:05", AttachmentMotion.formatDuration(65_000L))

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
        val restLogo = logoInkTopPx(capture())
        assertNear("rest box top with two items", 1743f, restBox, 2f)
        assertNear("rest greeting top with two items", 980f - 390f * 270f / 778f, restLogo, 4f)

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 16
        val lefts = mutableListOf<Float>()
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val ghostGrey = mutableListOf<Boolean>()
        var cyanAtZero: Rect? = null
        var ghostAtZero = false

        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val ms = i * 16
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            val cyan = cyanBox(bmp)
            val grey = isLightGrey(bmp, 238, 1807)
            boxTops += box
            logoTops += logo
            ghostGrey += grey
            if (cyan != null) lefts += cyan.left else lefts += -1f
            if (ms == 0) {
                cyanAtZero = cyan
                ghostAtZero = grey
            }
            println(
                "ATTACH-REMOVE-MID t=%3d boxTop=%6.1f cyanLeft=%s ghostGrey=%s".format(
                    ms, box, cyan?.left?.roundToInt()?.toString() ?: "null", grey
                )
            )
        }

        // At t = 0 the first tile is already GONE (its removal is instant), the second is still at the old
        // second slot (+242 px), the removed X is a full light-grey circle in the first slot, and neither
        // the box nor the greeting has moved.
        assertNotNull("the second tile must remain after the middle removal", cyanAtZero)
        assertNear("second tile left at t=0 (old slot)", 64f + 242f, cyanAtZero!!.left, 5f)
        assertTrue("the removed X must be a full light-grey circle at t=0", ghostAtZero)
        assertNear("box top must not move on a middle removal", restBox, boxTops.first(), 2f)
        assertNear("greeting top must not move on a middle removal", restLogo, logoTops.first(), 3f)

        // The second tile slides LEFT to its new slot and never stops halfway or goes back.
        for (i in 1 until samples) {
            assertTrue("the remaining tile must only slide left", lefts[i] <= lefts[i - 1] + 1f)
            assertTrue("the remaining tile must be visible in every frame", lefts[i] > 0f)
            assertNear("box top at frame $i", restBox, boxTops[i], 2f)
            assertNear("greeting top at frame $i", restLogo, logoTops[i], 3f)
        }
        assertNear("the remaining tile's final slot", 64f, lefts.last(), 3f)

        // The owner's 40 / 62 / 74 / 90 / 100 % stops: the first frame at or left of each stop's position
        // comes near that stop's time (33 ms steps; the 16 ms clock allows three frames of quantisation).
        val stops = listOf(0.40f to 33, 0.62f to 66, 0.74f to 99, 0.90f to 132, 1.0f to 165)
        for ((fraction, nominalMs) in stops) {
            val target = 64f + 242f * (1f - fraction)
            val idx = lefts.indexOfFirst { it > 0f && it <= target + 3f }
            assertTrue("shift stop $fraction must be reached", idx >= 0)
            assertTrue(
                "shift stop $fraction must be reached near $nominalMs ms (first at ${idx * 16} ms)",
                idx * 16 <= nominalMs + 55,
            )
        }

        // The ghost X fades away: gone by the end of the 200 ms fade.
        assertTrue("the old X must have faded by the end (was ${ghostGrey.last()})", !ghostGrey.last())
    }

    @Test
    fun removingTheLastAttachmentShrinksTheBoxAndGreetingOnTheOwnersFrames() {
        // The owner's tables, tested exactly (the specs are built from the same arrays):
        // box 7, 27, 41, 63, 79, 90, 96, 99, 100 % at 33 ms steps (297 ms); the box then shrinks "in the
        // same moment", the greeting down from the same value.
        assertEquals("box shrink starts at 0", 0f, AttachmentMotion.lastBoxFractionAt(0), 0.001f)
        assertEquals("box 7 % at 33 ms", 0.07f, AttachmentMotion.lastBoxFractionAt(33), 0.001f)
        assertEquals("box 27 % at 66 ms", 0.27f, AttachmentMotion.lastBoxFractionAt(66), 0.001f)
        assertEquals("box 41 % at 99 ms", 0.41f, AttachmentMotion.lastBoxFractionAt(99), 0.001f)
        assertEquals("box 63 % at 132 ms", 0.63f, AttachmentMotion.lastBoxFractionAt(132), 0.001f)
        assertEquals("box 79 % at 165 ms", 0.79f, AttachmentMotion.lastBoxFractionAt(165), 0.001f)
        assertEquals("box 90 % at 198 ms", 0.90f, AttachmentMotion.lastBoxFractionAt(198), 0.001f)
        assertEquals("box 96 % at 231 ms", 0.96f, AttachmentMotion.lastBoxFractionAt(231), 0.001f)
        assertEquals("box 99 % at 264 ms", 0.99f, AttachmentMotion.lastBoxFractionAt(264), 0.001f)
        assertEquals("box 100 % at 297 ms", 1.0f, AttachmentMotion.lastBoxFractionAt(297), 0.001f)

        clearStore()
        compose.mainClock.autoAdvance = false
        pending.value = listOf(imageAttachment("a", 0xFFFF00FF.toInt()))
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        assertNear("rest box top with one item", 1743f, boxTopPx(), 2f)
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 24
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val widths = mutableListOf<Float>()
        val shrinkLefts = mutableListOf<Float>()
        val shrinkTopsFromBox = mutableListOf<Float>()
        val greyAtX = mutableListOf<Boolean>()
        val pillVisible = mutableListOf<Boolean>()
        val sendTag = mutableListOf<Boolean>()
        val voiceTag = mutableListOf<Boolean>()

        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val ms = i * 16
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            val magenta = magentaBox(bmp)
            boxTops += box
            logoTops += logo
            widths += (magenta?.width ?: 0f)
            if (magenta != null) {
                shrinkLefts += magenta.left
                shrinkTopsFromBox += magenta.top - box
            }
            // The X sits 40 px in from the tile's top-right corner: its centre is at x 238, y boxTop+64.
            greyAtX += isLightGrey(bmp, 238, (box + 64f).roundToInt())
            pillVisible += isPillColour(bmp, 210, 2090)
            sendTag += compose.onAllNodes(androidx.compose.ui.test.hasTestTag("send_message")).fetchSemanticsNodes().isNotEmpty()
            voiceTag += compose.onAllNodes(androidx.compose.ui.test.hasTestTag("voice_mode")).fetchSemanticsNodes().isNotEmpty()
            println(
                "ATTACH-REMOVE-LAST t=%3d boxTop=%6.1f logoTop=%6.1f tileW=%5.1f Xgrey=%s pill=%s send=%s voice=%s".format(
                    ms, box, logo, magenta?.width ?: 0f, greyAtX.last(), pillVisible.last(), sendTag.last(), voiceTag.last()
                )
            )
        }

        // The box starts tall (1743) and shrinks to its 0-attachment rest (2013), only downward, reaching
        // the rest value by about 297 ms plus at most three 16 ms frames.
        assertNear("box top at the first remove frame", 1743f, boxTops.first(), 2f)
        for (i in 1 until samples) {
            assertTrue("the box must only shrink downward (frame $i: ${boxTops[i - 1]} -> ${boxTops[i]})", boxTops[i] >= boxTops[i - 1] - 0.5f)
        }
        assertNear("the box must be back at its rest top", 2013f, boxTops.last(), 2f)

        // The owner's nine shrink stops are crossed near their 33 ms steps.
        val stops = listOf(0.07f to 33, 0.27f to 66, 0.41f to 99, 0.63f to 132, 0.79f to 165, 0.90f to 198, 0.96f to 231, 0.99f to 264, 1.0f to 297)
        for ((fraction, nominalMs) in stops) {
            val target = 2013f - 270f * (1f - fraction)
            val idx = boxTops.indexOfFirst { it >= target - 2f }
            assertTrue("box shrink stop $fraction must be reached", idx >= 0)
            assertTrue(
                "box shrink stop $fraction must be reached near $nominalMs ms (first at ${idx * 16} ms)",
                idx * 16 <= nominalMs + 60,
            )
        }

        // The greeting moves DOWN in the same frames, from the same value: for every sample its top is the
        // locked series value for that box top (980 at 2013, 844.7 at 1743).
        for (i in 0 until samples) {
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, logoTops[i], 4f)
        }
        assertNear("greeting back at rest", 980f, logoTops.last(), 3f)

        // The last thumbnail shrinks toward its TOP-LEFT in about 100 ms: while it is still drawn, its
        // left stays at the box's 20 px inset (screen 64) and its top at the box's 24 px inset, while its
        // width falls. It is gone by about 100 ms plus three frames.
        assertTrue("the last tile must be drawn at the first frame (width ${widths.first()})", widths.first() > 0f)
        val goneAt = widths.indexOfFirst { it <= 0f }
        assertTrue("the last tile must be gone by ~150 ms (gone at ${if (goneAt >= 0) goneAt * 16 else -1} ms)", goneAt in 1..10)
        for (i in 0 until goneAt) {
            assertNear("shrinking tile left from the box at frame $i", 64f, shrinkLefts[i], 4f)
            assertNear("shrinking tile top from the box at frame $i", 24f, shrinkTopsFromBox[i], 4f)
            if (i > 0) assertTrue("the shrinking tile must only get smaller", widths[i] <= widths[i - 1] + 1f)
        }
        assertTrue("the last tile must start below its full size", widths[1] < 214f * 0.95f)

        // Its X: a light-grey circle at t=0, gone after its 200 ms shrink to a dot.
        assertTrue("the X must be a light-grey circle at t=0", greyAtX.first())
        assertTrue("the X must be gone by 240 ms (was ${greyAtX[15]})", !greyAtX[15])

        // With no text: the model pill fades out and the send arrow cross-fades to the voice button.
        assertTrue("the model pill must be visible at t=0", pillVisible.first())
        assertTrue("the model pill must be gone at the end", !pillVisible.last())
        assertTrue("the send arrow must be shown at t=0 with an attachment and no text", sendTag.first())
        assertTrue("the voice button must have taken over by the end", voiceTag.last())

        // Send and voice never coexist as two clickable discs, and the switch happens once, in the second
        // half of the shrink.
        val switchAt = sendTag.indexOfFirst { !it }
        assertTrue("the send arrow must hand over to the voice button (switch at ${switchAt * 16} ms)", switchAt in 1 until samples)
        for (i in switchAt until samples) assertTrue("after the switch the voice button must stay (frame $i)", voiceTag[i])
        assertTrue("the handover must happen in the shrink (at ${switchAt * 16} ms)", switchAt * 16 >= 80)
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
        // With text the box keeps the open height (287) + 270; the greeting maps 270 / 646 of its travel.
        assertNear("box top with text and one item", 2168f - (287f + 270f), boxTopPx(), 3f)
        assertNear(
            "greeting top with text and one item",
            980f - 390f * 270f / 646f,
            logoInkTopPx(capture()),
            4f,
        )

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
