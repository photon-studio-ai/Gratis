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

    /** The X is a light-grey disc with a DARK cross through its centre: sample the four clear points. */
    private fun isXGrey(bmp: Bitmap, cx: Int, cy: Int): Boolean =
        isLightGrey(bmp, cx, cy - 14) || isLightGrey(bmp, cx, cy + 14) ||
            isLightGrey(bmp, cx - 14, cy) || isLightGrey(bmp, cx + 14, cy)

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
        assertNear("rest box top with two items", 1596f, restBox, 2f)
        assertNear("rest greeting top with two items", 980f - 390f * 417f / 778f, restLogo, 4f)

        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 16
        val lefts = mutableListOf<Float>()
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val ghostGrey = mutableListOf<Boolean>()

        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            val cyan = cyanBox(bmp)
            boxTops += box
            logoTops += logo
            lefts += (cyan?.left ?: -1f)
            // The X centre is at x 238 and y boxTop+64; sample its clear grey area 14 px above.
            ghostGrey += isXGrey(bmp, 279, (box + 58f).roundToInt())
            println(
                "ATTACH-REMOVE-MID i=%2d t=%3d boxTop=%6.1f cyanLeft=%s xGrey=%s".format(
                    i, i * 16, box, cyan?.left?.roundToInt()?.toString() ?: "null", ghostGrey.last()
                )
            )
        }

        // The state change and the first animation frame are quantised to the test clock, so the start
        // is DERIVED from the data: the last sampled frame at which the remaining tile is still in its
        // old slot (+242 px) is the start of the slide.
        val startIdx = lefts.indexOfLast { it >= 350f }
        assertTrue("the remaining tile's old slot must be seen before the slide", startIdx >= 0)
        val startTime = startIdx * 16
        fun elapsed(i: Int): Int = i * 16 - startTime

        // At the start: the first tile is already GONE, the second is in the old second slot, the removed
        // X is a full light-grey circle in the first slot, and neither the box nor the greeting has moved.
        assertNear("second tile left at the start (old slot)", 362f, lefts[startIdx], 5f)
        assertTrue("the removed X must be a full light-grey circle at the start", ghostGrey[startIdx])
        assertNear("box top at the start", restBox, boxTops[startIdx], 2f)
        assertNear("greeting top at the start", restLogo, logoTops[startIdx], 3f)

        // The second tile slides LEFT to its new slot and never stops halfway or goes back; the box and
        // the greeting stay exactly where they are for the whole removal.
        for (i in (startIdx + 1) until samples) {
            assertTrue("the remaining tile must only slide left", lefts[i] <= lefts[i - 1] + 1f)
            assertTrue("the remaining tile must be visible in every frame", lefts[i] > 0f)
            assertNear("box top at frame $i (must not change)", restBox, boxTops[i], 2f)
            assertNear("greeting top at frame $i (must not change)", restLogo, logoTops[i], 3f)
        }
        assertNear("the remaining tile's final slot", 65f, lefts.last(), 3f)

        // The owner's 40 / 62 / 74 / 90 / 100 % stops, relative to the slide's start.
        for ((fraction, nominalMs) in listOf(0.40f to 33, 0.62f to 66, 0.74f to 99, 0.90f to 132, 1.0f to 165)) {
            val target = 65f + 297f * (1f - fraction)
            // Search only AFTER the animation's start: the transient frame where the tile is still in
            // its old slot (or already snapped) must not count as a reached stop.
            val idx = (startIdx + 1 until samples).firstOrNull { lefts[it] > 0f && lefts[it] <= target + 3f } ?: -1
            assertTrue("shift stop $fraction must be reached", idx >= 0)
            assertTrue(
                "shift stop $fraction must be reached near $nominalMs ms (at ${elapsed(idx)} ms)",
                abs(elapsed(idx) - nominalMs) <= 45,
            )
        }

        // The ghost X fades in its own 200 ms (concurrently with the 165 ms slide): by ~100 ms it is no
        // longer a full light-grey circle (it is a fading disc over the tile), though the remaining tile
        // and its own X later pass through the same spot - so the fade is checked at ~100 ms, not at the end.
        val midFade = (startIdx + 1 until samples).firstOrNull { elapsed(it) >= 90 }
        assertTrue("there must be a sample around 100 ms", midFade != null)
        assertTrue("the old X must be fading by ~100 ms (was full grey at 90+ ms)", !ghostGrey[midFade!!])
    }

    @Test
    fun removingTheLastAttachmentShrinksTheBoxAndGreetingOnTheOwnersFrames() {
        // The owner's tables, tested exactly (the specs are built from the same arrays):
        // box 7, 27, 41, 63, 79, 90, 96, 99, 100 % at 33 ms steps (297 ms); the tile shrinks toward its
        // top-left in ~100 ms; its X shrinks to a dot over ~200 ms; the greeting moves down with the box.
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

        assertNear("rest box top with one item", 1596f, boxTopPx(), 2f)
        compose.onNodeWithTag("attachment_remove_touch_a", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val samples = 24
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val widths = mutableListOf<Float>()
        val shrinkLefts = mutableListOf<Float>()
        val shrinkTopsFromBox = mutableListOf<Float>()
        val xGrey = mutableListOf<Boolean>()
        val pillVisible = mutableListOf<Boolean>()
        val sendTag = mutableListOf<Boolean>()
        val voiceTag = mutableListOf<Boolean>()
        val voiceCircleTag = mutableListOf<Boolean>()

        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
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
            xGrey += isXGrey(bmp, 279, (box + 58f).roundToInt())
            pillVisible += isPillColour(bmp, 210, 2090)
            sendTag += compose.onAllNodes(androidx.compose.ui.test.hasTestTag("send_message")).fetchSemanticsNodes().isNotEmpty()
            voiceTag += compose.onAllNodes(androidx.compose.ui.test.hasTestTag("voice_mode")).fetchSemanticsNodes().isNotEmpty()
            voiceCircleTag += compose.onAllNodes(androidx.compose.ui.test.hasTestTag("typed_waveform")).fetchSemanticsNodes().isNotEmpty()
            println(
                "ATTACH-REMOVE-LAST i=%2d t=%3d boxTop=%6.1f logoTop=%6.1f tileW=%5.1f xGrey=%s pill=%s send=%s voice=%s".format(
                    i, i * 16, box, logo, magenta?.width ?: 0f, xGrey.last(), pillVisible.last(), sendTag.last(), voiceTag.last()
                )
            )
        }

        // The animation's start is DERIVED from the data: the last sampled frame where the last tile is
        // still full size (264 px) is the start of the shrink. Before it the box is still 1596.
        val startIdx = widths.indexOfLast { it >= 263f }
        assertTrue("the last tile must be full size before the shrink", startIdx >= 0)
        val startTime = startIdx * 16
        fun elapsed(i: Int): Int = i * 16 - startTime
        // The box starts at the three-row height (572, top 1596) and shrinks to its 0-attachment rest
        // (155, top 2013), only downward.
        assertNear("box top at the start", 1596f, boxTops[startIdx], 2f)
        for (i in (startIdx + 1) until samples) {
            assertTrue("the box must only shrink downward (frame $i: ${boxTops[i - 1]} -> ${boxTops[i]})", boxTops[i] >= boxTops[i - 1] - 0.5f)
        }
        assertNear("the box must be back at its rest top", 2013f, boxTops.last(), 2f)
        val boxDone = boxTops.indexOfFirst { it >= 2012f }
        assertTrue("the box must finish shrinking near 297 ms (at ${elapsed(boxDone)} ms)", abs(elapsed(boxDone) - 297) <= 50)

        // The owner's nine shrink stops are crossed at about 33 ms steps after the start.
        for ((fraction, nominalMs) in listOf(
            0.07f to 33, 0.27f to 66, 0.41f to 99, 0.63f to 132, 0.79f to 165,
            0.90f to 198, 0.96f to 231, 0.99f to 264, 1.0f to 297,
        )) {
            val target = 2013f - 417f * (1f - fraction)
            val idx = boxTops.indexOfFirst { it >= target - 2f }
            assertTrue("box shrink stop $fraction must be reached", idx >= 0)
            assertTrue(
                "box shrink stop $fraction must be reached near $nominalMs ms (at ${elapsed(idx)} ms)",
                abs(elapsed(idx) - nominalMs) <= 45,
            )
        }

        // The greeting moves DOWN in the same frames, from the same value: on every sampled frame its top
        // is the locked series value for that box top (980 at 2013, 771.0 at 1596).
        for (i in 0 until samples) {
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, logoTops[i], 4f)
        }
        assertNear("greeting back at rest", 980f, logoTops.last(), 3f)

        // The last thumbnail shrinks toward its TOP-LEFT in about 100 ms: while it is drawn, its left stays
        // at the box's 20 px inset (screen 64) and its top at the box's 24 px inset, while its width falls.
        assertNear("the last tile is full size at the start", 264f, widths[startIdx], 3f)
        val firstFade = (startIdx + 1 until samples).firstOrNull { widths[it] > 0f && widths[it] < 264f - 2f }
        assertTrue("the last tile must start shrinking", firstFade != null)
        val vanish = (startIdx + 1 until samples).firstOrNull { widths[it] <= 0f }
        assertTrue("the last tile must be gone in ~100 ms (at ${if (vanish != null) elapsed(vanish) else -1} ms)", vanish != null && elapsed(vanish) in 80..170)
        for (i in (startIdx + 1) until (vanish ?: samples)) {
            if (widths[i] <= 0f) continue
            assertNear("shrinking tile left from the box at frame $i", 65f, shrinkLefts[shrinkLefts.size - 1], 4f)
            assertTrue(
                "shrinking tile top from the box at frame $i (${shrinkTopsFromBox.lastOrNull()})",
                abs((shrinkTopsFromBox.lastOrNull() ?: -99f) - 22f) <= 4f,
            )
            assertTrue("the shrinking tile must only get smaller", widths[i] <= widths[i - 1] + 1f)
        }

        // Its X: a light-grey circle at the start, gone after its concurrent 200 ms shrink to a dot.
        assertTrue("the X must be a light-grey circle at the start", xGrey[startIdx])
        val late = (startIdx + 1 until samples).firstOrNull { elapsed(it) >= 210 }
        assertTrue("there must be a sample after the X's 200 ms", late != null)
        assertTrue("the X must be gone after 200 ms (at ${elapsed(late!!)} ms)", !xGrey[late])

        // With no text: the model pill fades out and the send arrow cross-fades to the voice button.
        assertTrue("the model pill must be visible at the start", pillVisible[startIdx])
        assertTrue("the model pill must be gone at the end", !pillVisible.last())
        assertTrue("the send arrow must be shown at the start with an attachment and no text", sendTag[startIdx])
        assertTrue("the voice button must have taken over by the end", voiceTag.last())
        // ITEM 2/6: the third button at the start is the dark voice circle (five white bars); it fades
        // out with the attachment block and is gone once the last attachment has left.
        assertTrue("the dark voice (five bars) circle must be there while the attachment is", voiceCircleTag[startIdx])
        assertTrue("the dark voice circle must be gone after the last removal", !voiceCircleTag.last())

        // Send and voice never coexist as two clickable discs; the handover happens during the shrink.
        val switchAt = (startIdx until samples).firstOrNull { !sendTag[it] }
        assertTrue("the send arrow must hand over to the voice button during the shrink (at ${if (switchAt != null) elapsed(switchAt) else -1} ms)", switchAt != null && elapsed(switchAt) in 80..220)
        for (i in switchAt!! until samples) assertTrue("after the switch the voice button must stay (frame $i)", voiceTag[i])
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
        // With autoAdvance off, the type has to pass one frame before the layout shows it.
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        // ROUND 5: with text the three-row box is the open one-line box (287) + 285 = 572, top 1596;
        // the greeting's keyboard mapping is 390 / 646, so the 285 px attachment gain moves it 172.1.
        assertNear("box top with text and one item", 2168f - (287f + 285f), boxTopPx(), 3f)
        assertNear(
            "greeting top with text and one item",
            980f - 390f * 285f / 646f,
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
