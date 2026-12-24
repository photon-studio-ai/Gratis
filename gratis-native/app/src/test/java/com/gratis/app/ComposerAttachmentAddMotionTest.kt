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
    fun theAddMotionFliesTheThumbnailsUpRightWhileTheBoxAndGreetingGrow() {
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

        val frames = listOf(0, 33, 66, 99, 132, 165, 198, 231)
        val boxTops = mutableListOf<Float>()
        val logoTops = mutableListOf<Float>()
        val magentaSizes = mutableListOf<Float>()
        val cyanSizes = mutableListOf<Float>()
        var magentaAtZero: Rect? = null
        var magentaLanded: Rect? = null
        var xSeenAtLanding = false
        var xSeenAfterFade = false

        for ((i, ms) in frames.withIndex()) {
            if (i > 0) advance(1)
            val bmp = capture()
            val box = boxTopPx()
            val logo = logoInkTopPx(bmp)
            val magenta = magentaBox(bmp)
            val cyan = cyanBox(bmp)
            boxTops += box
            logoTops += logo
            magentaSizes += (magenta?.width ?: 0f)
            cyanSizes += (cyan?.width ?: 0f)
            println(
                "ATTACH-ADD t=%3d boxTop=%6.1f logoTop=%6.1f magenta=%s cyan=%s".format(
                    ms, box, logo, magenta, cyan
                )
            )
            if (ms == 0) magentaAtZero = magenta
            if (ms == 132) magentaLanded = magenta
            if (ms == 99) xSeenAtLanding = isLightGrey(bmp, 238, 1807)
            if (ms == 231) xSeenAfterFade = isLightGrey(bmp, 238, 1807)
        }

        // Box grows upward 0 -> 270 px at [0, 70, 92, 99, 100] % of 150 ms: tops [2013, 1824, 1764.6, 1745.7, 1743].
        val expectedBox = listOf(2013f, 2013f - 0.70f * 270f, 2013f - 0.92f * 270f, 2013f - 0.99f * 270f, 1743f, 1743f, 1743f, 1743f)
        for (i in frames.indices) {
            assertNear("box top at ${frames[i]} ms", expectedBox[i], boxTops[i], 3f)
        }
        // Greeting moves with the box in the same frame: lift = (2013 - boxTop), greeting = 980 - 390 * lift / 778.
        for (i in frames.indices) {
            val expectedLogo = 980f - 390f * (2013f - boxTops[i]) / 778f
            assertNear("greeting top at ${frames[i]} ms (must follow the box)", expectedLogo, logoTops[i], 3f)
        }

        // Sizes: 65 / 90 / 99 / 100 % of 214 px at 33 ms steps; the second starts one frame later.
        val first = listOf(65f, 90f, 99f, 100f, 100f, 100f, 100f, 100f)
        val second = listOf(65f, 65f, 90f, 99f, 100f, 100f, 100f, 100f)
        for (i in frames.indices) {
            assertNear("first tile size at ${frames[i]} ms", 214f * first[i] / 100f, magentaSizes[i], 6f)
            assertNear("second tile size at ${frames[i]} ms", 214f * second[i] / 100f, cyanSizes[i], 6f)
        }

        // It starts near the + (77 px in from the box's left, 77.5 px above the card's bottom) and lands in
        // its slot: 20 px from the box's left, 24 px from the box's top.
        assertNotNull("the first tile must be visible at 0 ms", magentaAtZero)
        val plusX = 44f + 77f
        val plusY = 2168f - 77.5f
        assertNear("first tile centre x at 0 ms (near +)", plusX, magentaAtZero!!.center.x, 6f)
        assertNear("first tile centre y at 0 ms (near +)", plusY, magentaAtZero!!.center.y, 6f)
        assertNotNull("the first tile must have landed by 132 ms", magentaLanded)
        assertNear("landed tile left", 64f, magentaLanded!!.left, 3f)
        assertNear("landed tile top", 1767f, magentaLanded!!.top, 3f)

        // The X is faint at landing (it starts fading after 100 ms) and fully visible later (100 -> 180 ms).
        assertTrue("the remove X must not be fully visible at 99 ms (it fades in after landing)", !xSeenAtLanding)
        assertTrue("the remove X must be visible at 231 ms", xSeenAfterFade)
    }

}
