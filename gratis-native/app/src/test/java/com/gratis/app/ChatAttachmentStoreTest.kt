// Attachment storage tests prove files stay in the app-private directory and paths are guarded.
// Reference scale for any UI assertion remains 1080 px / 392 dp = 2.7551 px per dp.
package com.gratis.app

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.gratis.app.data.ChatAttachmentStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatAttachmentStoreTest {
    @Test
    fun savesReadsAndDeletesImagesFromPrivateStorage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatAttachmentStore(context)
        val bytes = byteArrayOf(1, 2, 3, 4)
        val path = store.save("chat-1", "message-1", bytes, "image/jpeg")

        assertTrue(path.startsWith("chat-1/"))
        assertArrayEquals(bytes, store.read(path))
        assertArrayEquals(bytes, Base64.decode(store.readBase64(path), Base64.NO_WRAP))
        store.delete(path)
        assertNull(store.read(path))
    }

    @Test
    fun rejectsTraversalAndUnsupportedMimeTypes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ChatAttachmentStore(context)
        val bytes = byteArrayOf(1, 2, 3)
        var traversalRejected = false
        try {
            store.save("..", "message", bytes, "image/jpeg")
        } catch (_: IllegalArgumentException) {
            traversalRejected = true
        }
        assertTrue(traversalRejected)

        var mimeRejected = false
        try {
            store.save("chat", "message", bytes, "image/gif")
        } catch (_: IllegalArgumentException) {
            mimeRejected = true
        }
        assertTrue(mimeRejected)
    }
}
