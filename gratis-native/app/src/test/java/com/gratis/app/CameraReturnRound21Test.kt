// ROUND 21 ITEM 2 (owner, 2026-12-30): AFTER RECORD VIDEO / CAMERA.
//
// THE BUG: addPickedAttachment incremented focusRequestToken for EVERY returned pick, so the camera and
// recorded-video returns focused the field and raised the keyboard by themselves; the box sat under the
// rising keyboard for ~0.2 s and then jumped up.
//
// FIX: camera and recorded-video picks pass focusComposer = false (no focus request, no keyboard show),
// and the camera/video launcher drops focus before leaving so Android cannot restore it on return. The
// composer reads the SAME live per-frame IME inset as the page, so whenever the keyboard does move the
// box follows it on every frame.
package com.gratis.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.ComposerKeyboardShowCountKey
import com.gratis.app.ui.PickedVideoInfo
import com.gratis.app.ui.theme.GratisTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class CameraReturnRound21Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private val ime = mutableStateOf(0)
    private val imeTarget = mutableStateOf(0)
    private var contentSet = false

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /**
     * Robolectric gives every test method its own temp cache dir, but FileProvider keeps ONE static
     * `sCache` (authority -> PathStrategy with the cache root of whichever method ran first). Left alone,
     * only the first method could build a FileProvider URI and the others would fail with "Failed to find
     * configured root". Clear that cache around each test method (test-only; the app is untouched).
     */
    private fun resetFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Before
    fun beforeEach() { resetFileProviderCache() }

    @After
    fun afterEach() { resetFileProviderCache() }

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
        File(context.filesDir, "chat_recordings").deleteRecursively()
        File(context.filesDir, "chat_attachment_staging").deleteRecursively()
        pending.value = emptyList()
    }

    private fun frame(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00CCCC.toInt()) }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        clearStore()
        val repo = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repo,
                        onChatCreated = {},
                        onChanged = {},
                        imeOverridePx = ime.value,
                        imeTargetOverridePx = imeTarget.value,
                        attachmentStateOverride = pending,
                        videoInfoOverride = { PickedVideoInfo(25_000L, frame()) },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun showCount(): Int =
        compose.onNodeWithTag("composer_surface", useUnmergedTree = true)
            .fetchSemanticsNode().config[ComposerKeyboardShowCountKey]

    private fun focused(): Boolean =
        compose.onNodeWithTag("chat_composer", useUnmergedTree = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true

    private fun waitUntil(label: String, timeoutMs: Long = 15000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (cond()) return
            Thread.sleep(30)
        }
        assertTrue(label, cond())
    }

    private fun dispatch(requestCode: Int, data: Intent?) {
        compose.runOnUiThread {
            compose.activity.activityResultRegistry.dispatchResult(requestCode, Activity.RESULT_OK, data)
        }
        compose.waitForIdle()
    }

    @Test
    fun cameraReturnDoesNotFocusTheFieldOrAskForTheKeyboard() {
        setScreen()
        val before = showCount()
        assertFalse("the field starts unfocused", focused())

        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show Take photo") { exists("add_menu_camera") }
        compose.onNodeWithTag("add_menu_camera", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val started = Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("Take photo did not launch the camera")
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, started.intent.action)
        val outputUri = started.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT) as? Uri
            ?: error("Take photo must pass an output URI")
        val outputName = outputUri.lastPathSegment ?: error("no output name")
        // Robolectric's FileProvider maps the cache root; write the photo where the app will read it.
        val photoFile = File(context.cacheDir, outputName)
        photoFile.parentFile?.mkdirs()
        val out = java.io.ByteArrayOutputStream()
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF336699.toInt()) }
            .compress(Bitmap.CompressFormat.JPEG, 90, out)
        photoFile.writeBytes(out.toByteArray())
        dispatch(started.requestCode, Intent())

        waitUntil("the camera photo must attach") {
            pending.value.size == 1 && pending.value[0].kind == ComposerAttachmentKind.IMAGE
        }
        compose.waitForIdle()
        assertEquals("camera return must NOT ask for the keyboard", before, showCount())
        assertFalse("camera return must NOT focus the field", focused())
    }

    @Test
    fun recordedVideoReturnDoesNotFocusTheFieldOrAskForTheKeyboard() {
        setScreen()
        val before = showCount()
        assertFalse("the field starts unfocused", focused())

        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show Record video") { exists("add_menu_record_video") }
        compose.onNodeWithTag("add_menu_record_video", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        val started = Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("Record video did not launch the capture activity")
        assertEquals(MediaStore.ACTION_VIDEO_CAPTURE, started.intent.action)
        val outputUri = started.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT) as? Uri
            ?: error("Record video must pass an output URI")
        val clipName = outputUri.lastPathSegment ?: error("no clip name")
        val dir = File(context.filesDir, "chat_recordings").apply { mkdirs() }
        File(dir, clipName).writeBytes(ByteArray(4096) { 5 })
        dispatch(started.requestCode, Intent())

        waitUntil("the recorded clip must attach") {
            pending.value.size == 1 && pending.value[0].kind == ComposerAttachmentKind.VIDEO &&
                !pending.value[0].videoLoading
        }
        compose.waitForIdle()
        assertEquals("recorded-video return must NOT ask for the keyboard", before, showCount())
        assertFalse("recorded-video return must NOT focus the field", focused())
    }

    @Test
    fun theBoxFollowsEveryKeyboardStepImmediately() {
        setScreen()
        compose.mainClock.autoAdvance = false
        compose.waitForIdle()
        fun bounds(): androidx.compose.ui.geometry.Rect = compose
            .onNodeWithTag("composer_pill", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        fun advance(ms: Int) {
            var left = ms
            while (left > 0) {
                val d = minOf(16, left)
                compose.mainClock.advanceTimeBy(d.toLong())
                compose.waitForIdle()
                left -= d
            }
        }
        advance(200)
        assertEquals("rest box bottom is 2168", 2168f, bounds().bottom, 2f)

        // The keyboard rises and falls through the page's live inset in steps. On EVERY step the box's
        // bottom edge is already at the place the live IME gives it: bottom = 2400 - gap(46) - ime =
        // 2354 - ime for every ime >= 186 — no frame waits behind the keyboard, and the box never
        // slides then jumps.
        val upward = listOf(208, 416, 624, 832)
        var prevTop = bounds().top
        for (v in upward) {
            compose.runOnUiThread {
                ime.value = v
                imeTarget.value = v
            }
            compose.waitForIdle()
            advance(16)
            val b = bounds()
            assertEquals(
                "the box bottom must follow the keyboard on the same frame at ime=$v",
                2354f - v, b.bottom, 2.5f,
            )
            assertTrue("the box top must already be moving up at ime=$v (was $prevTop, now ${b.top})", b.top < prevTop)
            prevTop = b.top
        }
        val downward = listOf(624, 416, 208)
        for (v in downward) {
            compose.runOnUiThread {
                ime.value = v
                imeTarget.value = v
            }
            compose.waitForIdle()
            advance(16)
            val b = bounds()
            assertEquals(
                "the box bottom must follow the keyboard down on the same frame at ime=$v",
                2354f - v, b.bottom, 2.5f,
            )
            assertTrue("the box top must already be moving down at ime=$v (was $prevTop, now ${b.top})", b.top > prevTop)
            prevTop = b.top
        }
        compose.runOnUiThread {
            ime.value = 0
            imeTarget.value = 0
        }
        compose.waitForIdle()
        advance(300)
        assertEquals("back at the rest bottom", 2168f, bounds().bottom, 2f)
        compose.mainClock.autoAdvance = true
    }
}
