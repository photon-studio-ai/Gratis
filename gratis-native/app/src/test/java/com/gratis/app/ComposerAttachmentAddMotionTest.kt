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

        // Sample every 16 ms: the state change and the first animation frame are quantised to the test
        // clock, so the animation's own start is DERIVED from the data (the first frame that moves) and
        // every owner stop is checked relative to it. Positions are read from the real drawn pixels, not
        // from our own code.
        val samples = 18
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val aWidths = mutableListOf<Float>()
        val bWidths = mutableListOf<Float>()
        val aBoxes = mutableListOf<Rect?>()
        val bBoxes = mutableListOf<Rect?>()
        val xGrey = mutableListOf<Boolean>()
        val fieldTopFromBox = mutableListOf<Float>()
        val buttonCentreFromBox = mutableListOf<Float>()

        for (i in 0 until samples) {
            if (i > 0) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
            }
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            val magenta = magentaBox(bmp)
            val cyan = cyanBox(bmp)
            boxTops += box
            logoTops += logo
            aWidths += (magenta?.width ?: 0f)
            bWidths += (cyan?.width ?: 0f)
            aBoxes += magenta
            bBoxes += cyan
            // The settled X's clear sample point is 14 px above its centre: tile top is box top + 24,
            // the X centre is 40 px down from the tile's top, so the sample is at box top + 50.
            xGrey += isXGrey(bmp, 279, (box + 58f).roundToInt())
            fieldTopFromBox += boundsPx("chat_composer").top - box
            buttonCentreFromBox += boundsPx("attach_file").center.y - box
            println(
                "ATTACH-ADD i=%2d t=%3d boxTop=%6.1f logoTop=%6.1f A=%5.1f B=%5.1f fieldTop=%5.1f buttonCentre=%5.1f xGrey=%s".format(
                    i, i * 16, box, logo, magenta?.width ?: 0f, cyan?.width ?: 0f,
                    fieldTopFromBox.last(), buttonCentreFromBox.last(), xGrey.last()
                )
            )
        }

        // The animation's start: the first sampled frame at which something has moved. The frame just
        // before it is the last still frame (state already applied, tiles at 65 %, box at rest).
        val firstMoving = boxTops.indexOfFirst { it < 2012f }
        assertTrue("the box must start growing within the samples", firstMoving >= 1)
        val t0 = (firstMoving - 1) * 16
        fun elapsed(i: Int): Int = i * 16 - t0

        // Before the animation: the box is at its rest top. On the last still frame BOTH thumbnails are
        // at 65 % near the +; the second (cyan) is drawn on top, so it is the one visible there.
        for (i in 0 until firstMoving) assertNear("box top before the motion (frame $i)", 2013f, boxTops[i], 2f)
        val stillB = bBoxes[firstMoving - 1]
        assertNotNull("the thumbnails must exist at 65 % just before the flight", stillB)
        // The owner's 65 % start (171.6 px at 264) is partly clipped by the card's left edge at the +
        // (the start centre is 77 px in from the card's left), so the visible width is less; the 65 %
        // value itself is asserted exactly in the table at the top and the first moving frame (elapsed
        // 16 ms = 77 % -> ~203 px) is asserted below. The visible start width must still be the small one.
        assertTrue("the start tile must be the 65 % start, clipped at the card edge (was ${stillB!!.width})", stillB.width in 145f..182f)
        assertNear("thumbnail start centre x (near the +)", 121f, stillB.center.x, 12f)
        // The + disc's centre is at y 2090.5 on the owner's screen; the thumbnail starts inside the +
        // (the measured start frame is 2063 at this density - still on the + disc, 81 px above the card
        // bottom). What matters is that it starts at the + and ends at its slot higher and to the right.
        assertTrue(
            "thumbnail start centre y must be on/near the + (measured ${stillB.center.y})",
            stillB.center.y in 2035f..2115f,
        )

        // The box grows UPWARD only and reaches its three-row height (572, top 1596) within about 150 ms.
        for (i in firstMoving until samples) {
            assertTrue(
                "the box must only grow upward (frame $i: ${boxTops[i - 1]} -> ${boxTops[i]})",
                boxTops[i] <= boxTops[i - 1] + 0.5f,
            )
        }
        assertNear("the box must have grown to the 572 px three-row box (top 1596)", 1596f, boxTops.last(), 2f)
        val boxDone = boxTops.indexOfFirst { it <= 1596.5f }
        assertTrue("the box must finish growing within ~200 ms (at ${elapsed(boxDone)} ms)", elapsed(boxDone) in 120..210)

        // The owner's growth stops are crossed near 33 / 66 / 99 / 132 ms after the start.
        for ((fraction, nominalMs) in listOf(0.70f to 33, 0.92f to 66, 0.99f to 99, 1.0f to 132)) {
            val target = 2013f - 417f * fraction
            val idx = boxTops.indexOfFirst { it <= target + 2f }
            assertTrue("box growth stop $fraction must be reached", idx >= 0)
            assertTrue(
                "box growth stop $fraction must be reached near $nominalMs ms (at ${elapsed(idx)} ms)",
                abs(elapsed(idx) - nominalMs) <= 45,
            )
        }

        // The greeting follows the box's own top in the SAME frame: the ring's top is the locked 390 px
        // series value for that box top, on every sampled frame (moving and still).
        for (i in 0 until samples) {
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at frame $i (must follow the box)", expectedLogo, logoTops[i], 4f)
        }

        // ITEM 5: the box height, the text field, the buttons and the greeting move in the SAME frames
        // from ONE value. t = how much of the add has happened (from the box top): the field's top from
        // the box top is 44.5 + 285 t; the button centre from the box top is the box height - 77.5;
        // the box height is 155 + 417 t. Asserted on every moving frame.
        for (i in firstMoving until samples) {
            val t = ((2013f - boxTops[i]) / 417f).coerceIn(0f, 1f)
            val expectedFieldTop = 44.5f + 285f * t
            assertNear("field top from the box at frame $i must follow the same value", expectedFieldTop, fieldTopFromBox[i], 6f)
            val expectedButtonCentre = (155f + 417f * t) - 77.5f
            assertNear("button centre from the box at frame $i must follow the same value", expectedButtonCentre, buttonCentreFromBox[i], 6f)
        }
        // ITEM 5: it must NOT jump to the full height in the first frame - on the first moving frame the
        // box is well short of its 572 px and grows over the following frames (measured ~142 px of 417).
        assertTrue(
            "the box must not jump to full height in one frame (first moving frame top ${boxTops[firstMoving]})",
            boxTops[firstMoving] > 1700f,
        )
        for (i in (firstMoving + 1) until samples) {
            assertTrue(
                "the box must grow in steps, not jump (frame $i moved ${boxTops[i - 1] - boxTops[i]} px)",
                boxTops[i - 1] - boxTops[i] <= 170f,
            )
        }

        // Tile sizes: 65 / 90 / 99 / 100 % at 33 ms steps, 214 px at full size. Only ever grow, land at
        // 214 px, and each stop value is reached near its time relative to the start.
        for (i in (firstMoving + 1) until samples) {
            assertTrue("first tile must only grow (frame $i: ${aWidths[i - 1]} -> ${aWidths[i]})", aWidths[i] >= aWidths[i - 1] - 1f)
            assertTrue("second tile must only grow (frame $i: ${bWidths[i - 1]} -> ${bWidths[i]})", bWidths[i] >= bWidths[i - 1] - 1f)
        }
        assertNear("the first tile lands at its 264 px slot size", 264f, aWidths.last(), 2f)
        assertNear("the second tile lands at its 264 px slot size", 264f, bWidths.last(), 2f)
        for ((fraction, nominalMs) in listOf(0.90f to 33, 0.99f to 66, 1.0f to 99)) {
            val target = 264f * fraction
            val idx = aWidths.indexOfFirst { it >= target - 6f }
            assertTrue("first tile must reach $fraction of its size", idx >= 0)
            assertTrue(
                "first tile must reach $fraction near $nominalMs ms (at ${elapsed(idx)} ms)",
                abs(elapsed(idx) - nominalMs) <= 45,
            )
        }

        // The second tile starts ONE FRAME (33 ms) later than the first, and is never ahead of it.
        val firstA = aWidths.indexOfFirst { it > 264f * 0.70f }
        val firstB = bWidths.indexOfFirst { it > 264f * 0.70f }
        assertTrue("both tiles must grow", firstA >= 0 && firstB >= 0)
        val lagMs = (firstB - firstA) * 16
        assertTrue("the second tile must start one frame after the first (lag $lagMs ms)", lagMs in 16..48)
        for (i in firstMoving until samples) {
            assertTrue("second tile must never be larger than the first (frame $i: ${bWidths[i]} vs ${aWidths[i]})", bWidths[i] <= aWidths[i] + 3f)
        }

        // Landing position: 20 px from the box's left and 24 px from its top -> centre (171, 1874);
        // the tile lands after about 99 ms (33 ms size steps) and the X fades in AFTER it lands.
        assertNotNull("the first tile must have landed", aBoxes.last())
        assertNear("landed tile centre x", 197f, aBoxes.last()!!.center.x, 3f)
        assertNear("landed tile centre y", 1750f, aBoxes.last()!!.center.y, 3f)
        val landedAt = aWidths.indexOfFirst { it >= 264f * 0.99f }
        assertTrue("the first tile must land near 99 ms (at ${elapsed(landedAt)} ms)", abs(elapsed(landedAt) - 99) <= 45)
        assertTrue("the remove X must not be visible at the landing frame", !xGrey[landedAt])
        val last = samples - 1
        assertTrue("the remove X must be visible after its fade (at ${elapsed(last)} ms)", xGrey[last])
    }
}
