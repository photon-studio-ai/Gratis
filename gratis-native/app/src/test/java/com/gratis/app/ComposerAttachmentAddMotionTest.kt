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

private var addMotionShot = 0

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
        val file = File(compose.activity.cacheDir, "addMotion-${addMotionShot++}.png")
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
    fun theAddMotionFliesTheThumbnailsUpRightWhileTheBoxAndGreetingGrow() {
        // The owner's tables, tested exactly (the specs in AttachmentMotion are built from these):
        //   thumbnail size 65 / 90 / 99 / 100 % at 33 ms steps, the second one frame later;
        //   the box grows over about 150 ms; the box and the greeting move in the same frames.
        assertEquals("size at 0 ms", 0.65f, AttachmentMotion.enterScaleAt(0), 0.01f)
        assertEquals("size at 33 ms", 0.90f, AttachmentMotion.enterScaleAt(33), 0.01f)
        assertEquals("size at 66 ms", 0.99f, AttachmentMotion.enterScaleAt(66), 0.01f)
        assertEquals("size at 99 ms", 1.0f, AttachmentMotion.enterScaleAt(99), 0.01f)
        assertEquals("box growth starts at rest", 0f, AttachmentMotion.addBoxFractionAt(0), 0.001f)
        assertEquals("box growth is done by 150 ms", 1f, AttachmentMotion.addBoxFractionAt(150), 0.001f)
        assertEquals("X is invisible until landing", 0f, AttachmentMotion.xAlphaAt(99), 0.001f)
        assertEquals("X is fully visible after its 80 ms fade", 1f, AttachmentMotion.xAlphaAt(180), 0.001f)

        clearStore()
        pending.value = emptyList()
        ime.value = 0
        imeTarget.value = keyboardPx
        setScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()

        // Two attachments arrive together. First = magenta, second = cyan; the second starts one frame later.
        compose.runOnUiThread {
            pending.value = listOf(
                imageAttachment("a", 0xFFFF00FF.toInt()),
                imageAttachment("b", 0xFF00FFFF.toInt()),
            )
        }
        compose.waitForIdle()

        // Sample every 16 ms so the frame at each owner stop is seen even when the animation's start is
        // quantised to a frame (the clock runs at 16 ms). Nothing here reads our own code for a position:
        // the box top is the real card's bounds and the tile boxes are the real drawn pixel colours.
        val samples = 16
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val sizesA = mutableListOf<Float>()
        val sizesB = mutableListOf<Float>()
        val centresAX = mutableListOf<Float>()
        val centresAY = mutableListOf<Float>()
        var xSeenAtLanding = false
        var xSeenAfterFade = false
        var landedAt = -1
        var firstAbove65At = -1
        var secondAbove65At = -1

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
            val cyan = cyanBox(bmp)
            val wa = magenta?.width ?: 0f
            val wb = cyan?.width ?: 0f
            boxTops += box
            logoTops += logo
            sizesA += wa
            sizesB += wb
            magenta?.let {
                centresAX += it.center.x
                centresAY += it.center.y
            }
            println(
                "ATTACH-ADD t=%3d boxTop=%6.1f logoTop=%6.1f A=%5.1f B=%5.1f aCentre=(%s,%s)".format(
                    ms, box, logo, wa, wb,
                    if (magenta != null) magenta.center.x.roundToInt() else -1,
                    if (magenta != null) magenta.center.y.roundToInt() else -1,
                )
            )
            if (firstAbove65At < 0 && wa > 214f * 0.70f) firstAbove65At = ms
            if (secondAbove65At < 0 && wb > 214f * 0.70f) secondAbove65At = ms
            if (landedAt < 0 && wa >= 214f * 0.985f) {
                landedAt = ms
                // At the landing frame the X has only just started its fade: it must not read as the
                // fully opaque light-grey circle yet.
                xSeenAtLanding = isLightGrey(bmp, 238, 1807)
            }
            if (ms >= 240) xSeenAfterFade = isLightGrey(bmp, 238, 1807)
        }

        // The first frame is the start: the box is at its 0-attachment rest, the tiles are at 65 % near
        // the +, the greeting is at the rest position.
        assertNear("box top at the first add frame", 2013f, boxTops.first(), 2f)
        assertNear("first tile size at the first add frame", 214f * 0.65f, sizesA.first(), 5f)
        assertNear("second tile size at the first add frame", 214f * 0.65f, sizesB.first(), 5f)
        assertTrue("first tile must be visible at the first frame", sizesA.first() > 100f)
        assertTrue("the first tile must start near the + (x was ${centresAX.first()})", abs(centresAX.first() - 121f) <= 12f)
        assertTrue("the first tile must start near the + (y was ${centresAY.first()})", abs(centresAY.first() - 2090.5f) <= 12f)

        // The box grows UPWARD, only: every sample is at or above the previous one, and it reaches exactly
        // 270 px of growth (1743) within about 200 ms.
        for (i in 1 until samples) {
            assertTrue(
                "the box must only grow upward (frame $i: ${boxTops[i - 1]} -> ${boxTops[i]})",
                boxTops[i] <= boxTops[i - 1] + 0.5f,
            )
        }
        assertNear("the box must have grown the full 270 px", 1743f, boxTops.last(), 2f)

        // The owner's growth stops are crossed at about 33 / 66 / 99 / 132 ms (measured by the first frame
        // at or above each stop's value; the 16 ms clock and its frame quantisation allow up to 3 frames).
        val boxStops = listOf(0.70f to 33, 0.92f to 66, 0.99f to 99, 1.0f to 132)
        for ((fraction, nominalMs) in boxStops) {
            val target = 2013f - 270f * fraction
            val idx = boxTops.indexOfFirst { it <= target + 2f }
            assertTrue("box growth stop $fraction must be reached", idx >= 0)
            assertTrue(
                "box growth stop $fraction must be reached near $nominalMs ms (first at ${idx * 16} ms)",
                idx * 16 <= nominalMs + 50,
            )
        }

        // The greeting follows the box's own top in the SAME frame: for every sample, the ring's top is
        // the value the locked 390 px series gives for that box top.
        for (i in 0 until samples) {
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, logoTops[i], 4f)
        }

        // Tile sizes: 65 / 90 / 99 / 100 % at 33 ms steps, 214 px at full size; both tiles only grow, and
        // each stop value is rendered (within 3 px) at a frame near its time.
        for (i in 1 until samples) {
            assertTrue("first tile must only grow (frame $i: ${sizesA[i - 1]} -> ${sizesA[i]})", sizesA[i] >= sizesA[i - 1] - 1f)
            assertTrue("second tile must only grow (frame $i: ${sizesB[i - 1]} -> ${sizesB[i]})", sizesB[i] >= sizesB[i - 1] - 1f)
        }
        assertNear("the first tile lands at its 214 px slot size", 214f, sizesA.last(), 2f)
        assertNear("the second tile lands at its 214 px slot size", 214f, sizesB.last(), 2f)
        for ((fraction, nominalMs) in listOf(0.90f to 33, 0.99f to 66, 1.0f to 99)) {
            val target = 214f * fraction
            val idx = sizesA.indexOfFirst { it >= target - 3f }
            assertTrue("first tile must reach $fraction of its size", idx >= 0)
            assertTrue(
                "first tile must reach $fraction near $nominalMs ms (first at ${idx * 16} ms)",
                idx * 16 <= nominalMs + 50,
            )
        }

        // The second tile starts ONE FRAME LATER than the first: its first visible growth comes 1..3
        // 16 ms frames after the first's, and it is never ahead of the first.
        assertTrue("the first tile must grow during the animation", firstAbove65At >= 0 && secondAbove65At >= 0)
        val lagFrames = (secondAbove65At - firstAbove65At) / 16
        assertTrue("second tile must start 1-2 frames after the first (lag $lagFrames frames)", lagFrames in 1..3)
        for (i in 0 until samples) {
            assertTrue("second tile must never be larger than the first (frame $i: ${sizesB[i]} vs ${sizesA[i]})", sizesB[i] <= sizesA[i] + 3f)
        }

        // Landing position: 20 px from the box's left, 24 px from its top -> screen x 64, y 1767.
        assertTrue("the first tile must land", landedAt >= 0)
        assertTrue("the first tile must land near 99 ms (landed at $landedAt ms)", landedAt in 64..150)
        assertTrue("the remove X must not be fully visible at the landing frame", !xSeenAtLanding)
        assertTrue("the remove X must be visible after its fade (by 240 ms)", xSeenAfterFade)
    }
}
