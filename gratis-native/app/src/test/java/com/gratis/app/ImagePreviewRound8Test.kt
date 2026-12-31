// ROUND 8 (owner, 2026-12-25): IMAGE PREVIEW ONLY — BOTTOM LEAK, VISIBLE ICON SIZE, REGULAR NAME.
//
// 1. The chat's bottom tab bar leaked under the preview at y≈2260-2340 because the preview was a separate
//    Dialog window. The image preview now lives in the activity window's top-level overlay. These tests
//    render ChatScreen under the SAME host the activity uses, with the tab bar present and absent and with
//    the keyboard closed and open, and scan EVERY pixel of the captured full window: only the fitted image
//    and the header's name/pencil/X content may be non-black; the bottom row and the y 2260..2340 band
//    must be opaque #000000.
// 2. The owner measures VISIBLE strokes, not the icon box: the pencil's white ink must be 50x50 px and the
//    X's 46x46 px, centred on (832,165)/(976,165), both with a 5 px on-screen stroke (thin outline, no fill).
// 3. The file name is regular weight 400, pure white, same position (x=88, centre y=165); round 9 sizes it 16.128 sp.
package com.gratis.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.AttachmentPreviewOverlay
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ImagePreviewHostOverlay
import com.gratis.app.ui.ImagePreviewHostState
import com.gratis.app.ui.LocalImagePreviewHost
import com.gratis.app.ui.PreviewAlphaKey
import com.gratis.app.ui.PreviewAttachment
import com.gratis.app.ui.PreviewNameArgbKey
import com.gratis.app.ui.PreviewNameSizeSpKey
import com.gratis.app.ui.PreviewNameWeightKey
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class ImagePreviewRound8Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(0)
    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var screenSet = false
    private var shotIndex = 0

    private fun fixture(name: String): Bitmap {
        val stream = javaClass.classLoader.getResourceAsStream("images/$name")
            ?: error("missing fixture images/$name")
        return stream.use {
            requireNotNull(BitmapFactory.decodeStream(it)) { "could not decode fixture images/$name" }
        }
    }

    /**
     * ROUND 10: a full-window 1080x2400 synthetic image with five hue bands, so a pixel check can tell
     * the image (and its colours under the dark shading) from the grey/dark chat behind:
     *   cyan 0..199, yellow 200..379, blue 380..2119, orange 2120..2299, green 2300..2399.
     */
    private fun coverBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(1080 * 2400)
        for (y in 0 until 2400) {
            val colour = when {
                y < 200 -> 0xFF00FFFF.toInt()
                y < 380 -> 0xFFFFFF00.toInt()
                y < 2120 -> 0xFF0000FF.toInt()
                y < 2300 -> 0xFFFF8000.toInt()
                else -> 0xFF00FF00.toInt()
            }
            for (x in 0 until 1080) pixels[y * 1080 + x] = colour
        }
        bmp.setPixels(pixels, 0, 1080, 0, 0, 1080, 2400)
        return bmp
    }

    private fun tallImageAttachment(): ComposerAttachment = ComposerAttachment(
        id = "a",
        kind = ComposerAttachmentKind.IMAGE,
        name = "chat-finished-dark.png",
        mimeType = "image/png",
        bytes = ByteArray(64) { 1 },
        bitmap = coverBitmap().asImageBitmap(),
        typeLabel = "Image",
    )

    private fun clearStore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        listOf("gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences")
            .forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    private fun cacheFile(prefix: String): File =
        File(compose.activity.cacheDir, "r8-$prefix-${shotIndex++}.png")

    private fun screenFile(name: String): File = File("build/screenshots/$name")

    /**
     * Renders ChatScreen under the SAME top-level host MainActivity provides, with the host's overlay
     * drawn as the last child of the full-window Box (above the chat and its bottom tab bar).
     */
    private fun setScreen(seedMessage: Boolean) {
        if (screenSet) return
        screenSet = true
        clearStore()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ChatRepository(context)
        val chatId = if (seedMessage) {
            val chat = repository.create()
            repository.addMessage(chat.id, "user", "Hello")
            repository.addMessage(chat.id, "assistant", "Hi there.")
            chat.id
        } else {
            null
        }
        pending.value = listOf(tallImageAttachment())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                val host = remember { ImagePreviewHostState() }
                CompositionLocalProvider(LocalImagePreviewHost provides host) {
                    Box(Modifier.fillMaxSize()) {
                        ChatScreen(
                            initialChatId = chatId,
                            repository = repository,
                            onChatCreated = {},
                            onChanged = {},
                            imeOverridePx = ime.value,
                            imeTargetOverridePx = imeTarget.value,
                            attachmentStateOverride = pending,
                        )
                        ImagePreviewHostOverlay(host)
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String) =
        compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun composerTop(): Float = bounds("composer_pill").top

    private fun dockExists(): Boolean = exists("chat_bottom_dock")

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun setKeyboard(open: Boolean) {
        val value = if (open) 832 else 0
        compose.runOnUiThread {
            ime.value = value
            imeTarget.value = value
        }
        settle()
    }

    private fun capture(tag: String, file: File): Bitmap {
        file.parentFile?.mkdirs()
        compose.onNodeWithTag(tag, useUnmergedTree = true).captureRoboImage(file.absolutePath)
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath)) { "capture of $tag was not written" }
    }

    private fun alpha(): Float =
        compose.onNodeWithTag("preview_overlay", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewAlphaKey]

    private fun openPreview() {
        // The node's own click action starts the 60 ms press circle deterministically; advancing the
        // clock then opens the preview and finishes its 100 ms fade.
        compose.onNodeWithTag("attachment_tile_a", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(80) // press circle 60 ms + one frame
        compose.waitForIdle()
        // ROUND 21 ITEM 1: a preview tapped while the keyboard is open waits for the platform's hide
        // (focus clear + keyboard.hide) to finish. Robolectric has no real IME, so state that completion
        // here exactly as the platform would report it — and first prove the sheet is NOT up under it.
        if (ime.value > 0) {
            assertTrue("the preview must NOT show while the keyboard is still open", !exists("preview_overlay"))
            compose.runOnUiThread {
                ime.value = 0
                imeTarget.value = 0
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(200) // 100 ms fade + settle
        compose.waitForIdle()
        assertTrue("the image preview must be open", exists("preview_overlay"))
        assertTrue("the image preview must have finished its fade (alpha ${alpha()})", alpha() >= 0.99f)
        // ROUND 10 ITEM 1: the image fills the FULL window (behind status/nav bars and the header).
        val image = bounds("preview_image")
        near("image left", 0f, image.left, 1f)
        near("image top", 0f, image.top, 1f)
        near("image width", 1080f, image.width, 1f)
        near("image height", 2400f, image.height, 1f)
        val area = bounds("preview_image_area")
        near("area top", 0f, area.top, 1f)
        near("area bottom", 2400f, area.bottom, 1f)
    }

    private fun closePreview() {
        compose.onNodeWithTag("preview_close", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200) // 130 ms fade + dismissal frame
        compose.waitForIdle()
        assertTrue("the image preview must be gone after closing", !exists("preview_overlay"))
    }

    private fun red(c: Int) = (c shr 16) and 0xFF
    private fun green(c: Int) = (c shr 8) and 0xFF
    private fun blue(c: Int) = c and 0xFF
    private fun alpha(c: Int) = (c ushr 24) and 0xFF

    private fun isOpaqueBlack(c: Int): Boolean =
        alpha(c) == 255 && red(c) == 0 && green(c) == 0 && blue(c) == 0

    private fun isInk(c: Int): Boolean = maxOf(red(c), green(c), blue(c)) >= 100

    /**
     * ROUND 10 ITEM 1: the full-window image must cover the chat, including the status-bar area, the old
     * tab-bar leak band (y 2260..2340), the old navigation-bar area and the very bottom row. The fixture
     * carries distinctive hues that the grey/dark chat behind does not have; the dark shading (item 2)
     * only darkens them, so the hue checks hold with and without the shading. A leaked chat pixel - e.g.
     * a grey tab-bar icon at (216,2298) - would fail them.
     */
    private fun assertFullWindowImageCoversTheChat(shot: Bitmap, label: String) {
        assertTrue(
            "$label: capture must cover at least the 1080x2400 screen (was ${shot.width}x${shot.height})",
            shot.width >= 1080 && shot.height >= 2400
        )
        fun c(x: Int, y: Int): Int = shot.getPixel(x, y)
        fun isCyan(x: Int, y: Int): Boolean {
            val p = c(x, y)
            return red(p) <= 40 && green(p) >= 60 && blue(p) >= 60 && abs(green(p) - blue(p)) <= 12
        }
        fun isYellow(x: Int, y: Int): Boolean {
            val p = c(x, y)
            return red(p) >= 100 && green(p) >= 100 && blue(p) <= 30
        }
        fun isBlue(x: Int, y: Int): Boolean {
            val p = c(x, y)
            return blue(p) >= 240 && red(p) <= 10 && green(p) <= 10
        }
        fun isOrange(x: Int, y: Int, minRed: Int = 110): Boolean {
            val p = c(x, y)
            return red(p) >= minRed && red(p) >= blue(p) + 60 && green(p) >= 30 && blue(p) <= 25
        }
        fun isGreen(x: Int, y: Int): Boolean {
            val p = c(x, y)
            return green(p) >= 80 && green(p) >= red(p) + 50 && green(p) >= blue(p) + 50
        }

        // Top: image behind the status-bar/header area (cyan band, 70 % shaded when the shading is on).
        for (x in listOf(30, 1060)) {
            for (y in listOf(5, 60, 100, 160)) {
                assertTrue("$label: the status-bar/header area ($x,$y) must show the cyan image top, was ${c(x, y)}", isCyan(x, y))
            }
            assertTrue("$label: the yellow band ($x,290) must be the image, was ${c(x, 290)}", isYellow(x, 290))
        }
        // Middle: the unshaded full-window image (blue band) at the edges and the centre.
        for (x in listOf(30, 540, 1060)) {
            for (y in listOf(380, 400, 800, 1200, 1800, 2100)) {
                assertTrue("$label: the image middle ($x,$y) must be the blue band, was ${c(x, y)}", isBlue(x, y))
            }
        }
        // Bottom ramp + the old leak band: orange at 2120..2299, green at 2300..2399.
        for (x in listOf(30, 1060)) {
            assertTrue("$label: the bottom ramp starts unshaded at ($x,2120), was ${c(x, 2120)}", isOrange(x, 2120, 235))
            assertTrue("$label: the bottom ramp at ($x,2200) must be the image, was ${c(x, 2200)}", isOrange(x, 2200, 150))
            assertTrue("$label: the bottom ramp at ($x,2260) must be the image, was ${c(x, 2260)}", isOrange(x, 2260, 110))
        }
        // The four old tab-bar icon centres at y=2298 are where a leaked tab bar was brightest.
        for (x in listOf(216, 432, 648, 864)) {
            assertTrue("$label: the old tab-bar icon position ($x,2298) must show the orange image, was ${c(x, 2298)}", isOrange(x, 2298, 95))
        }
        // The bottom of the screen (old tab bar / navigation bar): the green band, shaded 58 % at most.
        for (x in listOf(30, 216, 432, 540, 648, 864, 1060)) {
            for (y in listOf(2310, 2350, 2399)) {
                assertTrue("$label: the bottom row area ($x,$y) must show the green image, was ${c(x, y)}", isGreen(x, y))
            }
        }
    }

    private fun inkCount(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Int {
        var n = 0
        for (y in y0 until y1.coerceAtMost(bmp.height)) {
            for (x in x0 until x1.coerceAtMost(bmp.width)) {
                if (isInk(bmp.getPixel(x, y))) n++
            }
        }
        return n
    }

    // ---- 1/2. tab bar present + keyboard closed/open -------------------------------------------

    @Test
    fun thePreviewCoversTheTabBarWithTheKeyboardClosedAndOpen() {
        setScreen(seedMessage = false)
        assertTrue("the empty chat must show its bottom tab bar before the preview", dockExists())
        val dock = bounds("chat_bottom_dock")
        assertTrue("the tab bar must sit in the bottom of the screen (top ${dock.top})", dock.top > 2100f)
        val closedTop = composerTop()
        assertTrue("the keyboard-closed composer must sit low (top $closedTop)", closedTop > 1500f)

        // Keyboard CLOSED, tab bar visible.
        openPreview()
        val closedShot = capture("preview_overlay", screenFile("image-preview-top-level.png"))
        assertFullWindowImageCoversTheChat(closedShot, "tab bar + keyboard closed")
        closePreview()

        // Keyboard OPEN (tab bar carried down by the keyboard), preview still covers the whole window.
        setKeyboard(true)
        val openTop = composerTop()
        assertTrue("the keyboard must really lift the composer (closed $closedTop, open $openTop)", openTop < closedTop - 300f)
        openPreview()
        val openShot = capture("preview_overlay", cacheFile("tabbar-keyboard-open"))
        assertFullWindowImageCoversTheChat(openShot, "tab bar + keyboard open")
        closePreview()
    }

    // ---- 3/4. tab bar absent (chat with messages) + keyboard closed/open ----------------------

    @Test
    fun thePreviewCoversTheChatWithTheTabBarHiddenAndKeyboardClosedAndOpen() {
        setScreen(seedMessage = true)
        assertTrue("a chat with messages must not show the tab bar", !dockExists())
        val closedTop = composerTop()
        assertTrue("the keyboard-closed composer must sit low (top $closedTop)", closedTop > 1400f)

        openPreview()
        val closedShot = capture("preview_overlay", cacheFile("notabbar-keyboard-closed"))
        assertFullWindowImageCoversTheChat(closedShot, "tab bar hidden + keyboard closed")
        closePreview()

        setKeyboard(true)
        val openTop = composerTop()
        assertTrue("the keyboard must really lift the composer (closed $closedTop, open $openTop)", openTop < closedTop - 300f)
        openPreview()
        val openShot = capture("preview_overlay", cacheFile("notabbar-keyboard-open"))
        assertFullWindowImageCoversTheChat(openShot, "tab bar hidden + keyboard open")
        closePreview()
    }

    // ---- 5. visible icon bounds (within 2 px), 5 px strokes, regular 400 name -------------------

    private fun renderOverlay(item: PreviewAttachment) {
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101010))) {
                    AttachmentPreviewOverlay(item = item, onDismiss = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private data class InkBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
        val centreX get() = (left + right + 1) / 2f
        val centreY get() = (top + bottom + 1) / 2f
    }

    private fun visibleInkBox(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): InkBox {
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                if (isInk(bmp.getPixel(x, y))) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }
        assertTrue("expected visible ink in ($x0,$y0)..($x1,$y1)", maxX >= 0)
        return InkBox(minX, minY, maxX, maxY)
    }

    private fun runsOnRow(bmp: Bitmap, y: Int, x0: Int, x1: Int): List<Int> {
        val runs = mutableListOf<Int>()
        var run = 0
        for (x in x0 until x1) {
            if (isInk(bmp.getPixel(x, y))) run++ else if (run > 0) { runs += run; run = 0 }
        }
        if (run > 0) runs += run
        return runs
    }

    private fun near(label: String, expected: Float, actual: Float, tolerance: Float) {
        assertTrue("$label: expected $expected ±$tolerance, was $actual", abs(expected - actual) <= tolerance)
    }

    @Test
    fun theVisibleIconsAre50And46WithFivePxStrokesAndTheNameIsRegular400() {
        val bmp = fixture("wide-3000x1000.png")
        val item = PreviewAttachment(
            id = "icons",
            kind = ComposerAttachmentKind.IMAGE,
            name = "photo.jpg",
            mimeType = "image/png",
            bitmap = bmp.asImageBitmap(),
        )
        renderOverlay(item)
        compose.waitForIdle()

        val header = capture("preview_header", cacheFile("header-icons"))
        assertTrue(
            "header capture must be 1080x260 (was ${header.width}x${header.height})",
            header.width in 1080..1081 && header.height == 260
        )

        // VISIBLE pencil ink, not its box: 50 x 50 at centre (832,165), within 2 px.
        val pencil = visibleInkBox(header, 780, 110, 884, 220)
        near("pencil visible width", 50f, pencil.width.toFloat(), 2f)
        near("pencil visible height", 50f, pencil.height.toFloat(), 2f)
        near("pencil visible centre x", 832f, pencil.centreX, 2f)
        near("pencil visible centre y", 165f, pencil.centreY, 2f)

        // VISIBLE X ink: 46 x 46 at centre (976,165), within 2 px.
        val xBox = visibleInkBox(header, 924, 110, 1028, 220)
        near("X visible width", 46f, xBox.width.toFloat(), 2f)
        near("X visible height", 46f, xBox.height.toFloat(), 2f)
        near("X visible centre x", 976f, xBox.centreX, 2f)
        near("X visible centre y", 165f, xBox.centreY, 2f)

        // STROKE 5 px on screen: a horizontal cut through a 45° stroke is 5/sin(45°) ≈ 7.1 px.
        val pencilRuns = runsOnRow(header, 165, 807, 857)
        assertTrue("pencil centre row must cross two outline strokes, runs=$pencilRuns", pencilRuns.size == 2)
        assertTrue("each pencil stroke must be 5 px on screen (runs=$pencilRuns)", pencilRuns.all { it in 6..9 })
        val xRuns = runsOnRow(header, 155, 953, 999)
        assertTrue("an X row 10 px above centre must cross two strokes, runs=$xRuns", xRuns.size == 2)
        assertTrue("each X stroke must be 5 px on screen (runs=$xRuns)", xRuns.all { it in 6..9 })

        // Thin outline, not filled: pencil centre remains black.
        assertTrue(
            "the pencil centre must stay empty (no fill)",
            red(header.getPixel(832, 165)) == 0 && green(header.getPixel(832, 165)) == 0 && blue(header.getPixel(832, 165)) == 0
        )

        // NAME: pure white, regular 400, same position (x=88, centre 165); round 9 size 16.128 sp.
        val name = bounds("preview_name")
        near("name left edge", 88f, name.left, 1f)
        near("name centre y", 165f, name.center.y, 1f)
        val nameNode = compose.onNodeWithTag("preview_name", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("name weight must be regular 400", 400, nameNode.config[PreviewNameWeightKey])
        assertTrue(
            "name must be pure white (was ${Integer.toHexString(nameNode.config[PreviewNameArgbKey])})",
            nameNode.config[PreviewNameArgbKey] == Color.White.toArgb()
        )
        near("name size must be 17.92 x 0.9 = 16.128 sp", 16.128f, nameNode.config[PreviewNameSizeSpKey], 0.01f)
        // ROUND 22 ITEM B3: the name is drawn with the true wght-400 preview family and pure white.
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithTag("preview_name", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val nameLayout = layouts.single()
        assertEquals(
            "name must use the true weight-400 preview family",
            com.gratis.app.ui.PreviewBodyFont,
            nameLayout.layoutInput.style.fontFamily,
        )
        assertEquals("name style weight 400", 400, nameLayout.layoutInput.style.fontWeight?.weight)
        assertEquals("name style colour pure white", Color.White, nameLayout.layoutInput.style.color)
    }
}
