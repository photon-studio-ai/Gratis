// ROUND 10 ITEM 4 (owner, 2026-12-25): VIDEOS CAN BE ADDED FROM THE PHOTOS PICKER.
//
// Old bug: the Photos tile ran a single-item GetContent with an image-only mime type, so the system picker
// offered no videos. Now the Photos tile uses ActivityResultContracts.PickMultipleVisualMedia launched
// with PickVisualMediaRequest(ImageAndVideo): images AND videos, multiple selection. A picked video shows
// in the composer with its frame, its duration (0:25), the remove button; tapping it opens the video
// preview and play/pause toggle. Record video uses the same ComposerAttachment path and metadata helper.
// Sending a video writes the honest "cannot read video, so the video was not sent" note (no model receives
// video bytes).
package com.gratis.app

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatRepository
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PickedVideoInfo
import com.gratis.app.ui.PreviewPlayingKey
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.theme.GratisTheme
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.After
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
import org.robolectric.shadows.ShadowActivity

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class VideoPickerRound10Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private var createdChatId = ""
    private lateinit var repository: ChatRepository

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
        // ROUND 12 ITEM 1: camera recordings now live in filesDir/chat_recordings (permanent), and a
        // picked photo's original in filesDir/chat_attachment_staging.
        File(context.filesDir, "chat_recordings").deleteRecursively()
        File(context.filesDir, "chat_attachment_staging").deleteRecursively()
        pending.value = emptyList()
    }

    private fun videoFrame(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00CCCC.toInt()) }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        repository = ChatRepository(ApplicationProvider.getApplicationContext())
        compose.setContent {
            GratisTheme(darkTheme = true) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                Box(Modifier.fillMaxSize()) {
                    ChatScreen(
                        initialChatId = null,
                        repository = repository,
                        onChatCreated = { createdChatId = it },
                        onChanged = {},
                        attachmentStateOverride = pending,
                        // Robolectric has no video decoder: the JVM tests state the real metadata a
                        // MediaMetadataRetriever would return (25 s, a cyan first frame).
                        videoInfoOverride = { PickedVideoInfo(25_000L, videoFrame()) },
                    )
                }
            
                }}
        }
        compose.waitForIdle()
    }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun pendingState(): String = pending.value.joinToString("; ") { a ->
        "${a.kind}:${a.name}:loading=${a.videoLoading}:bytes=${a.bytes?.size}:bitmap=${a.bitmap != null}:dur=${a.durationMs}"
    }

    private fun waitUntil(
        label: String,
        timeoutMs: Long = 20000,
        cond: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (cond()) return
            Thread.sleep(30)
        }
        assertTrue("$label (timed out after ${timeoutMs}ms; pending=[${pendingState()}])", cond())
    }

    private fun openPhotosPicker(): ShadowActivity.IntentForResult {
        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show the Photos tile", 3000) { exists("add_menu_photos") }
        compose.onNodeWithTag("add_menu_photos", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val shadow = Shadows.shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult ?: error("the Photos tile did not launch a picker")
        return started
    }

    private fun dispatch(requestCode: Int, data: Intent?) {
        compose.runOnUiThread {
            compose.activity.activityResultRegistry.dispatchResult(requestCode, Activity.RESULT_OK, data)
        }
        compose.waitForIdle()
    }

    private fun cacheFile(name: String, bytes: ByteArray): Uri {
        // A plain file URI for the picked-media fixtures: the app's addPickedUris reads bytes through
        // contentResolver.openInputStream (file scheme supported), takes the name from the fallback
        // (uriDisplayName returns the query result when there is one) and classifies by extension when
        // the resolver has no mime type. This keeps the picked-media tests independent of FileProvider's
        // process-wide PathStrategy cache; Record video (the app's own FileProvider use) is covered in
        // its own test with the cache reset in @Before.
        val file = File(context.cacheDir, name)
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    private fun pngBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFF3399.toInt()) }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    private fun pickedResult(vararg uris: Uri): Intent {
        val clip = ClipData.newRawUri("picked", uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        return Intent().apply { clipData = clip }
    }

    private fun videoAttachment(): ComposerAttachment =
        pending.value.first { it.kind == ComposerAttachmentKind.VIDEO }

    private fun imageAttachment(): ComposerAttachment =
        pending.value.first { it.kind == ComposerAttachmentKind.IMAGE }

    /**
     * Robolectric gives every test method its own temp cache dir, but FileProvider keeps ONE static
     * `sCache` (authority -> PathStrategy with the cache root of whichever method ran first). Left alone,
     * only the first method could build a FileProvider URI and the others would fail with "Failed to find
     * configured root"; Record video would then abort before launching the camera. Clear that cache
     * around each test method (test-only; the app's FileProvider code is untouched).
     */
    private fun resetFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Before
    fun beforeEach() {
        resetFileProviderCache()
    }

    @After
    fun afterEach() {
        resetFileProviderCache()
    }

    @Test
    fun thePhotosButtonLaunchesTheSystemPickerForImagesAndVideosWithMultipleSelection() {
        clearStore()
        setScreen()

        val started = openPhotosPicker()
        val intent = started.intent
        val action = intent.action
        assertTrue(
            "the Photos tile must launch the system photo picker (ACTION_PICK_IMAGES) or its document fallback, was $action",
            action == MediaStore.ACTION_PICK_IMAGES || action == Intent.ACTION_OPEN_DOCUMENT
        )
        // Built by concatenation: the static checker treats a literal wildcard mime as a comment opener.
        val anyMime = "*" + "/" + "*"
        val imageAny = "image/" + "*"
        val videoAny = "video/" + "*"
        val type = intent.type
        val mimeTypes = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList().orEmpty()
        if (action == MediaStore.ACTION_PICK_IMAGES) {
            // On Android 13+ the system photo picker is used. With ImageAndVideo the contract sets NO type
            // filter (PickVisualMedia.getVisualMimeType(ImageAndVideo) == null), and the picker then shows
            // BOTH photos and videos. A filter that names only one kind WOULD exclude the other, so assert
            // that no such single-kind filter is present.
            assertTrue(
                "the system picker must not filter to one media kind (type=$type, mimeTypes=$mimeTypes)",
                type == null || type == anyMime || type == imageAny || type == videoAny
            )
            if (type == imageAny) {
                assertTrue("an image-only type would exclude videos; EXTRA_MIME_TYPES must add video", mimeTypes.any { it == videoAny || it == anyMime })
            }
            if (type == videoAny) {
                assertTrue("a video-only type would exclude images; EXTRA_MIME_TYPES must add image", mimeTypes.any { it == imageAny || it == anyMime })
            }
            val max = intent.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 0)
            assertTrue("the system picker must allow MULTIPLE selection (EXTRA_PICK_IMAGES_MAX was $max)", max > 1)
        } else {
            // Older-device fallback: ACTION_OPEN_DOCUMENT with the any-type wildcard and both kinds
            // allowed, multiple on.
            assertTrue("the fallback picker must allow IMAGES and VIDEOS (type=$type, mimeTypes=$mimeTypes)",
                type == anyMime && mimeTypes.any { it == imageAny } && mimeTypes.any { it == videoAny })
            assertTrue("the fallback picker must allow MULTIPLE selection", intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        }
        assertTrue("choosing Photos must not attach anything before a pick returns", pending.value.isEmpty())
    }

    @Test
    fun aPickedImageAndVideoAttachWithDurationRemoveButtonAndAWorkingVideoPreview() {
        clearStore()
        setScreen()

        val started = openPhotosPicker()
        val imageUri = cacheFile("picked.png", pngBytes())
        val videoUri = cacheFile("picked.mp4", ByteArray(2048) { 7 })
        dispatch(started.requestCode, pickedResult(imageUri, videoUri))

        // ROUND 12 ITEM 1: the VIDEO is attached BY REFERENCE (uri, no bytes); the PHOTO keeps its
        // original in staging and a downscaled JPEG in bytes.
        waitUntil("the picked image and video must both attach and finish loading") {
            pending.value.size == 2 &&
                pending.value.any {
                    it.kind == ComposerAttachmentKind.IMAGE && it.bytes != null && it.bitmap != null &&
                        it.originalFile != null
                } &&
                pending.value.any {
                    it.kind == ComposerAttachmentKind.VIDEO && !it.videoLoading && it.uri != null
                }
        }
        val image = imageAttachment()
        val video = videoAttachment()
        assertEquals("picked image kind", ComposerAttachmentKind.IMAGE, image.kind)
        assertEquals("picked image name", "picked.png", image.name)
        assertEquals("picked image mime", "image/png", image.mimeType)
        assertNotNull("picked image bytes", image.bytes)
        assertNotNull("picked image bitmap", image.bitmap)
        assertEquals("picked video kind", ComposerAttachmentKind.VIDEO, video.kind)
        assertEquals("picked video name", "picked.mp4", video.name)
        assertEquals("picked video mime", "video/mp4", video.mimeType)
        assertEquals("picked video duration", 25_000L, video.durationMs)
        assertEquals("picked video duration label", "0:25", video.durationLabel)
        // ROUND 12 ITEM 1: a video is never read into bytes; it keeps its URI.
        assertNull("a picked video must not be read into a byte array", video.bytes)
        assertNotNull("a picked video must keep its content URI", video.uri)
        assertNotNull("picked video first frame", video.bitmap)
        assertTrue("picked video is no longer loading", !video.videoLoading)

        // Composer: the video tile with its 0:25 chip and its remove button; the image tile too.
        waitUntil("the video tile and its duration chip must show") {
            exists("attachment_tile_${video.id}") && exists("attachment_duration_${video.id}")
        }
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
        assertTrue("the video's remove button must be there", exists("attachment_remove_touch_${video.id}"))
        assertTrue("the image tile must be there", exists("attachment_tile_${image.id}"))

        // Tapping the video tile opens the existing video preview; play/pause toggles.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("attachment_tile_${video.id}", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(64)
        compose.waitForIdle()
        assertTrue("tapping the picked video must open the video preview page", exists("preview_video_page"))
        assertTrue("the video play/pause control must be there", exists("preview_play"))
        assertTrue("the picked video's name must show in the preview", compose.onAllNodesWithText("picked.mp4", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        val before = compose.onNodeWithTag("preview_play", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPlayingKey]
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val afterPlay = compose.onNodeWithTag("preview_play", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPlayingKey]
        assertTrue("play must toggle the control (before $before, after $afterPlay)", before != afterPlay)
        compose.onNodeWithTag("preview_play", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(32)
        compose.waitForIdle()
        val afterPause = compose.onNodeWithTag("preview_play", useUnmergedTree = true)
            .fetchSemanticsNode().config[PreviewPlayingKey]
        assertTrue("pause must toggle the control back (after play $afterPlay, after pause $afterPause)", afterPause != afterPlay)

        // Close the preview; the tile is still in the composer.
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertTrue("the video preview must close", !exists("preview_video_page"))
        assertTrue("the video tile must still be in the composer", exists("attachment_tile_${video.id}"))

        // Remove the video with its remove button: the video goes, the image stays.
        compose.onNodeWithTag("attachment_remove_touch_${video.id}", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertTrue("removing the video must drop it from the composer", pending.value.none { it.id == video.id })
        assertTrue("the image must stay in the composer", pending.value.any { it.id == image.id })
        assertTrue("the video tile must be gone", !exists("attachment_tile_${video.id}"))
        assertTrue("the image tile must remain", exists("attachment_tile_${image.id}"))
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun recordVideoAttachesTheRecordedClipTheSameWay() {
        clearStore()
        setScreen()

        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show Record video", 3000) { exists("add_menu_record_video") }
        compose.onNodeWithTag("add_menu_record_video", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val started = Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("Record video did not launch the capture activity")
        // The app hands the camera a FileProvider URI for its own cache file (the file does not exist
        // until the camera writes it). The URI's last path segment is that cache file's name under the
        // app's cache dir; write a fake clip there before returning RESULT_OK, as the camera would.
        assertEquals("Record video must launch the video capture", MediaStore.ACTION_VIDEO_CAPTURE, started.intent.action)
        val outputUri = started.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT) as? Uri
            ?: error("Record video must pass an output URI for the recorded clip")
        assertEquals(
            "the recorded clip's output URI must come from the app's FileProvider",
            context.packageName + ".fileprovider",
            outputUri.authority
        )
        val clipName = outputUri.lastPathSegment ?: error("the output URI has no file name: $outputUri")
        // ROUND 21 ITEM 6: the clip's REAL file name is yyyyMMdd_HHmmss.mp4 (e.g. 20261230_114031.mp4).
        assertTrue(
            "the recorded clip must be named yyyyMMdd_HHmmss.mp4 (was $clipName)",
            Regex("""\d{8}_\d{6}(-\d{1,4})?\.mp4""").matches(clipName)
        )
        // ROUND 12 ITEM 1: the clip lives in filesDir/chat_recordings (PERMANENT), never in the cache.
        val clip = File(File(context.filesDir, "chat_recordings"), clipName)
        assertTrue(
            "the recorded clip must be written to permanent private storage, not the cache (was ${clip.absolutePath})",
            clip.absolutePath.startsWith(File(context.filesDir, "chat_recordings").absolutePath)
        )
        assertTrue("the recording folder must be created", clip.parentFile?.isDirectory == true)
        clip.writeBytes(ByteArray(4096) { 5 })
        dispatch(started.requestCode, Intent())

        waitUntil("the recorded clip must attach and finish loading") {
            pending.value.size == 1 && pending.value[0].kind == ComposerAttachmentKind.VIDEO && !pending.value[0].videoLoading
        }
        val video = pending.value[0]
        assertEquals("recorded video kind", ComposerAttachmentKind.VIDEO, video.kind)
        // ROUND 21 ITEM 6: the attachment/preview shows the clip's real file name, never "Video".
        assertEquals("recorded video name must be the real file name", clipName, video.name)
        assertEquals("recorded video mime", "video/mp4", video.mimeType)
        assertEquals("recorded video duration", 25_000L, video.durationMs)
        assertEquals("recorded video duration label", "0:25", video.durationLabel)
        // ROUND 12 ITEM 1: the recorded clip is attached by reference and never read into bytes.
        assertNull("a recorded video must not be read into a byte array", video.bytes)
        assertNotNull("a recorded video must keep its content URI", video.uri)
        assertNotNull("recorded video first frame", video.bitmap)
        waitUntil("the recorded video tile and duration chip must show") {
            exists("attachment_tile_${video.id}") && exists("attachment_duration_${video.id}")
        }
        assertTrue("the recorded video's remove button must be there", exists("attachment_remove_touch_${video.id}"))
        compose.onNodeWithText("0:25", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun sendingAPickedVideoWritesTheHonestCannotReadVideoNote() {
        clearStore()
        setScreen()

        val started = openPhotosPicker()
        val videoUri = cacheFile("sent.mp4", ByteArray(1024) { 3 })
        dispatch(started.requestCode, pickedResult(videoUri))
        waitUntil("the picked video must attach and load") {
            pending.value.size == 1 && pending.value[0].kind == ComposerAttachmentKind.VIDEO &&
                !pending.value[0].videoLoading && pending.value[0].uri != null
        }
        val video = videoAttachment()
        assertNotNull("the video must keep its URI before sending", video.uri)

        // Send with no typed text: the message is the attachment only (no invented prompt).
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        waitUntil("the chat must be created and carry the video + the honest note") {
            createdChatId.isNotBlank() && repository.get(createdChatId)?.messages?.any { it.role == "system" } == true
        }
        val chat = repository.get(createdChatId)!!
        val user = chat.messages.first { it.role == "user" }
        assertEquals("no invented prompt: the typed text is empty", "", user.text)
        assertEquals("the user message carries the video", 1, user.attachments.size)
        assertEquals("the carried attachment is a video", com.gratis.app.data.ChatMessageAttachment.KIND_VIDEO, user.attachments[0].kind)
        assertEquals("the attachment keeps its duration", 25_000L, user.attachments[0].durationMs)
        // ROUND 12 ITEM 1: the sent message keeps the SAME URI and no path - nothing was copied.
        assertEquals("the sent message keeps the video's URI", video.uri.toString(), user.attachments[0].uri)
        assertEquals("a referenced video has no copied file path", "", user.attachments[0].path)
        val note = chat.messages.first { it.role == "system" }
        assertEquals(
            "the chat must say honestly that no model receives the video bytes",
            "Note from Gratis: Gratis 1 cannot read video, so the video was not sent.",
            note.text
        )
        // No model receives video bytes: the delivery table is covered by ChatAttachmentHonestyTest; here
        // the app's own chat note names the missing delivery exactly as it does for images.
        assertEquals("the chat title is still the default (no invented title)", "New chat", chat.title)
        // Stop the demo reply so the test finishes cleanly.
        if (exists("stop_stream")) {
            compose.onNodeWithTag("stop_stream", useUnmergedTree = true).performClick()
            compose.waitForIdle()
        }
    }
}
