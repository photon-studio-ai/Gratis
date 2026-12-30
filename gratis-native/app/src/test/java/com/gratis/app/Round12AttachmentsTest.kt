// ROUND 12 (owner, 2026-12-27): PHOTOS AND VIDEOS ARE NEVER REJECTED OR DROPPED.
//
//   ITEM 1  - a normal camera photo used to die at the 5 MB image cap ("That file is too large") and a
//             15 s video used to be REMOVED by ChatScreen.kt:809 when its 20 MB read failed. Now:
//             PHOTO: any size is downscaled to a 2048 px JPEG with its EXIF rotation applied; the ORIGINAL
//                    is kept in private storage for the preview; nothing is read as one big byte array on
//                    the picker path. Tested with a >12 MB photo on BOTH the Photos picker and the camera.
//             VIDEO: kept BY REFERENCE (owner's rule B): the content URI is kept, takePersistableUriPermission
//                    is requested, duration + first frame are read from the URI, the bytes are never read,
//                    nothing is copied at send time. Tested with a >100 MB video, then attach -> send ->
//                    reopen -> play, then deleting the original and reopening ("Video no longer available").
//   ITEM 2  - a file error is its own line, never shows "Add or check a provider key in Settings.", and
//             clears on the next pick or when the user types; a real key/provider error still shows the
//             key line.
//   ITEM 3  - covered in Round12ThumbnailRowTest and ComposerAttachmentAddMotionTest.
package com.gratis.app

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatAttachmentStore
import com.gratis.app.data.ChatMessageAttachment
import com.gratis.app.data.ChatRepository
import com.gratis.app.data.NativePreferences
import com.gratis.app.data.PhotoDownscaler
import com.gratis.app.ui.ChatScreen
import com.gratis.app.ui.ComposerAttachment
import com.gratis.app.ui.ComposerAttachmentKind
import com.gratis.app.ui.PickedVideoInfo
import com.gratis.app.ui.LocalPreviewVideoPrepared
import com.gratis.app.ui.theme.GratisTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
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
class Round12AttachmentsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val pending = mutableStateOf<List<ComposerAttachment>>(emptyList())
    private var contentSet = false
    private var createdChatId = ""
    private var chatIdForOpen by mutableStateOf<String?>(null)
    private var generation by mutableStateOf(0)
    private var open by mutableStateOf(true)
    private lateinit var repository: ChatRepository

    private val context: Context get() = ApplicationProvider.getApplicationContext()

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
        compose.mainClock.autoAdvance = true
    }

    private fun clearStore() {
        listOf(
            "gratis_native_private_keys", "gratis_native_chats", "gratis_native_preferences",
            "gratis_native_projects",
        ).forEach { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "chat_attachments").deleteRecursively()
        File(context.filesDir, "chat_attachment_staging").deleteRecursively()
        File(context.filesDir, "chat_recordings").deleteRecursively()
        context.cacheDir.listFiles { f -> f.name.startsWith("gratis_camera_") || f.name.startsWith("gratis_video_") }
            ?.forEach { it.delete() }
        pending.value = emptyList()
        createdChatId = ""
        chatIdForOpen = null
        open = true
        generation = 0
    }

    private fun setScreen() {
        if (contentSet) return
        contentSet = true
        repository = ChatRepository(context)
        compose.setContent {
            GratisTheme(darkTheme = true) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPreviewVideoPrepared provides true) {
                Box(Modifier.fillMaxSize()) {
                    // ROUND 12 ITEM 1: a "force stop + reopen" is a KEYED fresh subtree. Without the key,
                    // MessageAttachmentsRow's remembers (keyed by the same uri/path) would survive the
                    // toggle and the row would never re-check whether the original still exists.
                    androidx.compose.runtime.key(generation) {
                    if (open) {
                        // A NEW ChatRepository for every reopen is the JVM equivalent of a force stop:
                        // nothing of the screen survives, only what was saved to private storage.
                        val repo = remember(generation) { ChatRepository(context) }
                        ChatScreen(
                            initialChatId = chatIdForOpen,
                            repository = repo,
                            onChatCreated = { createdChatId = it },
                            onChanged = {},
                            attachmentStateOverride = pending,
                            // Robolectric has no video decoder: state what MediaMetadataRetriever returns.
                            videoInfoOverride = { PickedVideoInfo(25_000L, videoFrame()) },
                        )
                    }
                    }
                }
            
                }}
        }
        compose.waitForIdle()
    }

    private fun videoFrame(): Bitmap =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF00CCCC.toInt()) }

    private fun exists(tag: String): Boolean =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitUntil(label: String, timeoutMs: Long = 25000, cond: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (cond()) return
            compose.mainClock.advanceTimeBy(50)
            Thread.sleep(20)
        }
        assertTrue(
            "$label (timed out after ${timeoutMs}ms; pending=[${pending.value.joinToString { "${it.kind}:${it.name}:loading=${it.videoLoading}:uri=${it.uri != null}:bytes=${it.bytes?.size}" }}])",
            cond(),
        )
    }

    private fun openPhotosPicker(): ShadowActivity.IntentForResult {
        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show the Photos tile", 4000) { exists("add_menu_photos") }
        compose.onNodeWithTag("add_menu_photos", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        return Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("the Photos tile did not launch a picker")
    }

    private fun dispatch(requestCode: Int, data: Intent?) {
        compose.runOnUiThread {
            compose.activity.activityResultRegistry.dispatchResult(requestCode, Activity.RESULT_OK, data)
        }
        compose.waitForIdle()
    }

    private fun pickedResult(vararg uris: Uri): Intent {
        val clip = ClipData.newRawUri("picked", uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        return Intent().apply { clipData = clip }
    }

    private fun cacheFile(name: String, bytes: ByteArray): Uri {
        val file = File(context.cacheDir, name)
        file.writeBytes(bytes)
        return Uri.fromFile(file)
    }

    private fun jpegBytes(bmp: Bitmap, quality: Int = 92): ByteArray =
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    /** A normal-looking photo whose FILE is bigger than 12 MB: a real JPEG plus trailing padding (a JPEG
     *  decoder stops at EOI; the file size is what used to trip the 5 MB cap). */
    private fun over12MbPhoto(): ByteArray {
        val bmp = Bitmap.createBitmap(2400, 1600, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFFFF3399.toInt())
        val base = jpegBytes(bmp, 95)
        val padding = 13 * 1024 * 1024
        val out = ByteArray(base.size + padding)
        base.copyInto(out)
        return out
    }

    private fun withOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val tiff = byteArrayOf(
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00,
            0x08, 0x00, 0x00, 0x00,
            0x01, 0x00,
            0x12, 0x01,
            0x03, 0x00,
            0x01, 0x00, 0x00, 0x00,
            orientation.toByte(), 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
        )
        val payload = "Exif".toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        val app1 = byteArrayOf(
            0xFF.toByte(), 0xE1.toByte(),
            ((length shr 8) and 0xFF).toByte(), (length and 0xFF).toByte(),
        ) + payload
        return jpeg.copyOfRange(0, 2) + app1 + jpeg.copyOfRange(2, jpeg.size)
    }

    private fun imageAttachment(): ComposerAttachment =
        pending.value.first { it.kind == ComposerAttachmentKind.IMAGE }

    private fun videoAttachment(): ComposerAttachment =
        pending.value.first { it.kind == ComposerAttachmentKind.VIDEO }

    // ---------------------------------------------------------------------------------------------
    // ITEM 1a: a 12 MB+ PHOTO from the Photos picker is downscaled, never rejected.
    // ---------------------------------------------------------------------------------------------
    @Test
    fun aPhotoOver12MbIsDownscaledNotRejectedAndItsOriginalIsKeptForPreview() {
        clearStore()
        val photoBytes = over12MbPhoto()
        assertTrue("the fixture must be over 12 MB (was ${photoBytes.size})", photoBytes.size > 12 * 1024 * 1024)
        setScreen()
        val started = openPhotosPicker()
        val uri = cacheFile("camera-photo.jpg", photoBytes)
        dispatch(started.requestCode, pickedResult(uri))

        waitUntil("the >12 MB photo must attach, be downscaled and keep its original") {
            pending.value.size == 1 &&
                pending.value[0].kind == ComposerAttachmentKind.IMAGE &&
                pending.value[0].bytes != null &&
                pending.value[0].bitmap != null &&
                pending.value[0].originalFile != null
        }
        val photo = imageAttachment()
        // Never rejected: no "too large" line anywhere, no file error tile.
        assertTrue(
            "a normal photo must never be rejected as too large",
            compose.onAllNodesWithText("That file is too large.", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertFalse("no file error may appear for a normal photo", exists("file_error"))
        // The ORIGINAL is kept for the preview (the whole >12 MB file, stream-copied, not in memory).
        val original = photo.originalFile ?: error("the photo's original must be kept in private staging")
        assertTrue(
            "the kept original must be the whole >12 MB photo (was ${original.length()})",
            original.length() > 12 * 1024 * 1024,
        )
        assertTrue(
            "the kept original must be in app-private staging",
            original.absolutePath.startsWith(File(context.filesDir, "chat_attachment_staging").absolutePath),
        )
        // The bytes are the DOWNSCALED JPEG for the model: long side 2048, JPEG, small.
        val jpeg = photo.bytes ?: error("the photo must have a downscaled copy")
        assertTrue("the model copy must be far below the old 5 MB limit (was ${jpeg.size})", jpeg.size < 5 * 1024 * 1024)
        assertEquals("the model copy must be a JPEG", 0xFF, jpeg[0].toInt() and 0xFF)
        assertEquals("the model copy must be a JPEG", 0xD8, jpeg[1].toInt() and 0xFF)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        assertEquals("the downscaled JPEG's long side must be 2048", 2048, maxOf(bounds.outWidth, bounds.outHeight))
        assertEquals("the aspect ratio must be kept", 1365, minOf(bounds.outWidth, bounds.outHeight))
        // The preview bitmap is the upright sampled decode of the ORIGINAL (never the tiny copy).
        assertTrue(
            "the preview must come from the original, not the 2048 px model copy (was ${photo.bitmap!!.width} x ${photo.bitmap!!.height})",
            maxOf(photo.bitmap!!.width, photo.bitmap!!.height) >= PhotoDownscaler.MAX_LONG_SIDE_PX,
        )

        // Send it: the ORIGINAL is saved for the preview, the 2048 px JPEG is the copy the model receives.
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        waitUntil("sending must create the chat") { createdChatId.isNotBlank() }
        val user = ChatRepository(context).get(createdChatId)!!.messages.first { it.role == "user" }
        val att = user.attachments.single()
        assertTrue("the sent image keeps a stored original path", att.path.isNotBlank())
        val store = ChatAttachmentStore(context)
        assertTrue(
            "the sent message must still hold the >12 MB original (was ${store.fileFor(att.path)?.length()})",
            (store.fileFor(att.path)?.length() ?: 0L) > 12 * 1024 * 1024,
        )
        assertNotNull("the sent image must carry a downscaled model copy", att.modelPath)
        val modelFile = store.fileFor(att.modelPath!!) ?: error("the downscaled model copy must be in private storage")
        assertTrue("the model copy must be the 2048 px JPEG (was ${modelFile.length()})", modelFile.length() < 5 * 1024 * 1024)
        val modelBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(modelFile.absolutePath, modelBounds)
        assertEquals("the model copy sent to a model is 2048 px on its long side", 2048, maxOf(modelBounds.outWidth, modelBounds.outHeight))
        assertEquals("the legacy first-image field mirrors the ORIGINAL", att.path, user.attachmentPath)
        // The chat really shows the sent image (decoded sampled from the original, not hidden by a 5 MB cap).
        waitUntil("the sent image tile must show its frame") { exists("message_attachment_frame_0") }
        if (exists("stop_stream")) {
            compose.onNodeWithTag("stop_stream", useUnmergedTree = true).performClick()
            compose.waitForIdle()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // ITEM 1b: the CAMERA path also downscales a >12 MB photo instead of throwing "Images must be 5 MB
    // or smaller."
    // ---------------------------------------------------------------------------------------------
    @Test
    fun theCameraPathAlsoDownscalesAPhotoOver5Mb() {
        clearStore()
        val photoBytes = over12MbPhoto()
        assertTrue("the fixture must be over 12 MB", photoBytes.size > 12 * 1024 * 1024)
        setScreen()
        compose.onNodeWithTag("attach_file", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        waitUntil("the Add to chat sheet must show Take photo", 4000) { exists("add_menu_camera") }
        compose.onNodeWithTag("add_menu_camera", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val started = Shadows.shadowOf(compose.activity).nextStartedActivityForResult
            ?: error("Take photo did not launch the camera")
        assertEquals("Take photo must launch the image capture", MediaStore.ACTION_IMAGE_CAPTURE, started.intent.action)
        val outputUri = started.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT) as? Uri
            ?: error("Take photo must pass an output URI")
        assertEquals(
            "the camera output must come from the app's FileProvider",
            context.packageName + ".fileprovider",
            outputUri.authority,
        )
        // The camera would write the photo to that URI; the app's cache file with the URI's name is where.
        val photoFile = File(context.cacheDir, outputUri.lastPathSegment ?: error("no output name"))
        photoFile.writeBytes(photoBytes)
        dispatch(started.requestCode, Intent())

        waitUntil("the >12 MB camera photo must attach and be downscaled") {
            pending.value.size == 1 &&
                pending.value[0].kind == ComposerAttachmentKind.IMAGE &&
                pending.value[0].bytes != null &&
                pending.value[0].originalFile != null
        }
        val photo = imageAttachment()
        assertFalse("a camera photo must never show a file error", exists("file_error"))
        val jpeg = photo.bytes ?: error("the camera photo must have a downscaled copy")
        assertTrue("the camera photo's model copy must be < 5 MB (was ${jpeg.size})", jpeg.size < 5 * 1024 * 1024)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        assertEquals("the camera photo's long side must be 2048", 2048, maxOf(bounds.outWidth, bounds.outHeight))
        assertTrue(
            "the camera's original must be kept in private storage",
            (photo.originalFile?.length() ?: 0L) > 12 * 1024 * 1024,
        )
        assertNotNull("the camera photo must have a preview bitmap", photo.bitmap)
    }

    // ---------------------------------------------------------------------------------------------
    // ITEM 1c: the EXIF rotation reaches the downscaled copy (a portrait photo stays upright).
    // ---------------------------------------------------------------------------------------------
    @Test
    fun aPickedPhotoWithExifRotationIsStoredUpright() {
        clearStore()
        // The fixture: RED on the left, BLUE on the right, EXIF orientation 6 (rotate 90 clockwise) ->
        // the upright photo has RED on TOP and BLUE on the BOTTOM, and is 200 x 400.
        val bmp = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(400 * 200)
        for (y in 0 until 200) for (x in 0 until 400) pixels[y * 400 + x] = if (x < 200) Color.RED else Color.BLUE
        bmp.setPixels(pixels, 0, 400, 0, 0, 400, 200)
        val rotated = withOrientation(jpegBytes(bmp), 6)
        setScreen()
        val started = openPhotosPicker()
        val uri = cacheFile("portrait.jpg", rotated)
        dispatch(started.requestCode, pickedResult(uri))
        waitUntil("the rotated photo must attach") {
            pending.value.size == 1 && pending.value[0].bytes != null && pending.value[0].bitmap != null
        }
        val photo = imageAttachment()
        val copy = BitmapFactory.decodeByteArray(photo.bytes!!, 0, photo.bytes!!.size) ?: error("the copy must decode")
        assertEquals("rotated to portrait width", 200, copy.width)
        assertEquals("rotated to portrait height", 400, copy.height)
        val top = copy.getPixel(100, 40)
        val bottom = copy.getPixel(100, 360)
        assertTrue("red must be on TOP after the rotation, got ${Integer.toHexString(top)}", Color.red(top) > 180 && Color.blue(top) < 90)
        assertTrue("blue must be on the BOTTOM after the rotation, got ${Integer.toHexString(bottom)}", Color.blue(bottom) > 180 && Color.red(bottom) < 90)
        // The preview bitmap is upright too.
        val preview = photo.bitmap!!
        assertEquals("the preview must stand upright", 200, preview.width)
        assertEquals("the preview must stand upright", 400, preview.height)
        assertTrue("the preview's top must be red", Color.red(preview.asAndroidBitmap().getPixel(100, 40)) > 180)
    }

    // ---------------------------------------------------------------------------------------------
    // ITEM 1d: a 100 MB+ video. Attach -> send -> force stop -> reopen -> play; then delete the original
    // and reopen -> "Video no longer available". Nothing is copied and no byte is read.
    // ---------------------------------------------------------------------------------------------
    @Test
    fun aVideoOver100MbStaysAttachedByReferenceSurvivesReopenAndShowsUnavailableWhenDeleted() {
        clearStore()
        // A 101 MB video FILE, created sparse so the test itself never allocates 101 MB. It must never be
        // read: the app keeps the URI only.
        val sizeBytes = 101L * 1024L * 1024L
        val source = File(context.cacheDir, "big-clip.mp4")
        RandomAccessFile(source, "rw").use { it.setLength(sizeBytes) }
        assertEquals(sizeBytes, source.length())
        setScreen()
        val started = openPhotosPicker()
        val uri = Uri.fromFile(source)
        // The video tile shows an infinite loading spinner, so the clock is held from here on.
        compose.mainClock.autoAdvance = false
        dispatch(started.requestCode, pickedResult(uri))

        waitUntil("the 101 MB video must attach and finish reading its metadata") {
            pending.value.size == 1 &&
                pending.value[0].kind == ComposerAttachmentKind.VIDEO &&
                !pending.value[0].videoLoading &&
                pending.value[0].uri != null
        }
        val video = videoAttachment()
        assertNull("a video must never be read into a byte array", video.bytes)
        assertEquals("the attachment keeps the picked URI", uri, video.uri)
        assertEquals("the duration comes from the seam (no bytes read)", 25_000L, video.durationMs)
        assertTrue("no copy of the video may be made at pick time", video.originalFile == null)
        // Nothing was copied into private storage at pick time.
        val store = ChatAttachmentStore(context)
        val beforeSend = File(context.filesDir, "chat_attachments").walkTopDown().filter { it.isFile }.count()
        assertEquals("picking a video must not copy it into private storage", 0, beforeSend)
        // The composer shows its tile (by reference) and the picker never rejected it.
        waitUntil("the video tile must be in the composer") { exists("attachment_tile_${video.id}") }
        assertFalse("a 101 MB video must not produce a file error", exists("file_error"))

        // Send.
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        waitUntil("sending the 101 MB video must create the chat") { createdChatId.isNotBlank() }
        if (exists("stop_stream")) {
            compose.onNodeWithTag("stop_stream", useUnmergedTree = true).performClick()
            compose.mainClock.advanceTimeBy(64)
            compose.waitForIdle()
        }
        val freshRepo = ChatRepository(context)
        val user = freshRepo.get(createdChatId)!!.messages.first { it.role == "user" }
        val att = user.attachments.single()
        assertEquals("the sent video keeps the SAME URI", uri.toString(), att.uri)
        assertEquals("no file copy is stored for the video", "", att.path)
        assertEquals("the reported size comes from the URI without reading it", sizeBytes, att.sizeBytes)
        assertEquals("the duration is kept", 25_000L, att.durationMs)
        assertEquals(
            "sending a video must not copy it into chat_attachments",
            0,
            File(context.filesDir, "chat_attachments").walkTopDown().filter { it.isFile && it.name.endsWith(".mp4") }.count(),
        )
        assertTrue("the original 101 MB file must be untouched", source.length() == sizeBytes)
        val note = freshRepo.get(createdChatId)!!.messages.first { it.role == "system" }
        assertTrue(
            "the chat must still say honestly that the model did not get the video (was ${note.text})",
            note.text.contains("cannot read video"),
        )

        // ---- force stop + reopen: only what was saved to private storage survives ----
        // (the clock stays held: the video row's loading spinner is an infinite animation)
        chatIdForOpen = createdChatId
        open = false
        compose.waitForIdle()
        generation += 1
        open = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        waitUntil("after reopening, the sent video must still be there and show its frame") {
            exists("message_attachments_row") && exists("message_attachment_frame_0")
        }
        val reopened = ChatRepository(context).get(createdChatId)!!
        assertEquals("the message must survive the reopen", 1, reopened.messages.count { it.role == "user" })
        assertEquals("the video reference must survive the reopen", uri.toString(), reopened.messages.first { it.role == "user" }.attachments.single().uri)
        // Play: tapping the tile opens the video preview (paused; Robolectric has no decoder, but the
        // sheet and its play control must be there).
        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertTrue("tapping the reopened video must open the preview", exists("preview_video_page"))
        assertTrue("the video preview must have its play control", exists("preview_play"))
        val playing = compose.onNodeWithTag("preview_play", useUnmergedTree = true)
            .fetchSemanticsNode().config[com.gratis.app.ui.PreviewPlayingKey]
        assertFalse("the preview must open paused", playing)
        compose.onNodeWithTag("preview_close", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue("the preview must close", !exists("preview_video_page"))

        // ---- delete the original, reopen again: the MESSAGE STAYS and the tile says why ----
        assertTrue("the fixture original must exist before deleting", source.delete())
        open = false
        compose.waitForIdle()
        generation += 1
        open = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(200)
        compose.waitForIdle()
        waitUntil("after deleting the original, the tile must say 'Video no longer available'") {
            exists("message_attachment_unavailable_0")
        }
        assertTrue(
            "the unavailable text must be exactly 'Video no longer available'",
            compose.onAllNodesWithText("Video no longer available", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        val afterDelete = ChatRepository(context).get(createdChatId)!!
        assertEquals("the message must NOT be silently removed", 1, afterDelete.messages.count { it.role == "user" })
        assertTrue("the attachments row must still exist", exists("message_attachments_row"))
        assertTrue("no frame may be drawn for a deleted video", !exists("message_attachment_frame_0"))
        // Tapping the unavailable tile does not crash and opens nothing.
        compose.onNodeWithTag("message_attachment_0", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue("an unavailable video must not open the preview", !exists("preview_video_page"))
        assertTrue("the message row must still be there after the tap", exists("message_attachments_row"))
    }

    // ---------------------------------------------------------------------------------------------
    // ITEM 2a: a FILE error names the file problem, never shows the provider-key line, and clears when
    // the user types and on the next pick.
    // ---------------------------------------------------------------------------------------------
    @Test
    fun aFileErrorNeverShowsTheProviderKeyLineAndClearsOnTypingAndOnTheNextPick() {
        clearStore()
        setScreen()
        // Pick a photo whose file does not exist: a real file problem, not a size problem.
        val started = openPhotosPicker()
        val missing = Uri.fromFile(File(context.cacheDir, "missing-photo.png"))
        dispatch(started.requestCode, pickedResult(missing))
        waitUntil("the file error must show") { exists("file_error") }
        assertTrue(
            "the file error must name the file problem",
            compose.onAllNodesWithText("Could not read that photo.", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "a file error must NOT show 'Add or check a provider key in Settings.'",
            compose.onAllNodesWithText("Add or check a provider key in Settings.", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
        assertFalse("the provider-key hint must not be drawn under a file error", exists("provider_key_hint"))
        assertFalse("a file error is not a failed send: no Try again button", exists("retry_failed_send"))

        // Typing clears it.
        compose.onNodeWithTag("chat_composer").performTextInput("a")
        compose.waitForIdle()
        assertFalse("typing must clear the file error", exists("file_error"))

        // A new pick clears it too: first trigger it again, then pick a valid photo.
        val started2 = openPhotosPicker()
        dispatch(started2.requestCode, pickedResult(missing))
        waitUntil("the file error must show again") { exists("file_error") }
        val started3 = openPhotosPicker()
        val good = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF33AA55.toInt()) }
        dispatch(started3.requestCode, pickedResult(cacheFile("good.jpg", jpegBytes(good))))
        waitUntil("the next pick must attach the photo") {
            pending.value.any { it.kind == ComposerAttachmentKind.IMAGE && it.bitmap != null }
        }
        assertFalse("the next pick must clear the old file error", exists("file_error"))
        assertTrue(
            "the valid photo must be attached and there must be no stale 'too large' line",
            compose.onAllNodesWithText("That file is too large.", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty(),
        )
    }

    // ---------------------------------------------------------------------------------------------
    // ITEM 2b: a REAL key/provider error still shows the provider-key line.
    // ---------------------------------------------------------------------------------------------
    @Test
    fun aRealProviderKeyErrorStillShowsTheProviderKeyLine() {
        clearStore()
        // Choose a provider that has no saved key. The send path then fails with "No key is saved for ...".
        NativePreferences(context).setModel("gemini", "gemini-2.0-flash")
        setScreen()
        compose.onNodeWithTag("chat_composer").performTextInput("hello")
        compose.waitForIdle()
        compose.onNodeWithTag("send_message", useUnmergedTree = true).performClick()
        waitUntil("a send with no key must show the provider error") { exists("provider_key_hint") }
        assertTrue(
            "a real key error must show 'Add or check a provider key in Settings.'",
            compose.onAllNodesWithText("Add or check a provider key in Settings.", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "the error must say the key is missing",
            compose.onAllNodesWithText("No key is saved", substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertFalse("a provider error is not a file error", exists("file_error"))
        assertTrue("the failed send keeps its Try again button", exists("retry_failed_send"))
        // Typing a new message clears the old provider error line too.
        compose.onNodeWithTag("chat_composer").performTextInput("again")
        compose.waitForIdle()
        assertFalse("typing clears the stale provider-key line", exists("provider_key_hint"))
    }
}
