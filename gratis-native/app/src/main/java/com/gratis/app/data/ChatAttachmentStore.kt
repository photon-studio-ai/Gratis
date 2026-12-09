// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// This data-only file contains no screen geometry.
// Private image attachments for chat. Files are stored under app-private filesDir;
// no storage permission or shared/external path is used. No UI geometry applies.
package com.gratis.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File

class ChatAttachmentStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "chat_attachments").canonicalFile

    fun save(chatId: String, messageId: String, bytes: ByteArray, mimeType: String): String {
        require(bytes.isNotEmpty()) { "The selected image is empty." }
        require(bytes.size <= MAX_IMAGE_BYTES) { "Images must be 5 MB or smaller." }
        require(mimeType == "image/jpeg" || mimeType == "image/png" || mimeType == "image/webp") {
            "Choose a JPEG, PNG, or WebP image."
        }
        val extension = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val relative = "$chatId/$messageId.$extension"
        val file = resolve(relative)
        check(file.parentFile?.mkdirs() != false || file.parentFile?.isDirectory == true) {
            "Could not create the private attachment folder."
        }
        file.writeBytes(bytes)
        return relative
    }

    fun read(relativePath: String?): ByteArray? {
        if (relativePath.isNullOrBlank()) return null
        val file = resolve(relativePath)
        if (!file.isFile || file.length() > MAX_IMAGE_BYTES) return null
        return file.readBytes()
    }

    fun readBase64(relativePath: String?): String? =
        read(relativePath)?.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    fun readBitmap(relativePath: String?): Bitmap? {
        if (relativePath.isNullOrBlank()) return null
        val file = resolve(relativePath)
        if (!file.isFile || file.length() > MAX_IMAGE_BYTES) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    fun delete(relativePath: String?) {
        if (relativePath.isNullOrBlank()) return
        val file = resolve(relativePath)
        file.delete()
        var parent = file.parentFile
        while (parent != null && parent != root && parent.list()?.isEmpty() == true) {
            parent.delete()
            parent = parent.parentFile
        }
    }

    private fun resolve(relativePath: String): File {
        require(!relativePath.startsWith("/") && !relativePath.contains('\\')) {
            "Invalid attachment path."
        }
        require(relativePath.split('/').none { it.isBlank() || it == "." || it == ".." }) {
            "Invalid attachment path."
        }
        val file = File(root, relativePath).canonicalFile
        require(file.path.startsWith(root.path + File.separator)) { "Attachment path is outside private storage." }
        return file
    }

    companion object {
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
    }
}
