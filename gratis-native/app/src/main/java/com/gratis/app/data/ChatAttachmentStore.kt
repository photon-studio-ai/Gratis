// Reference calibration: 1080 px / 392 dp = 2.7551 px per dp.
// This data-only file contains no screen geometry.
// Private image and general attachments for chat. Files are stored under app-private filesDir;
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

    // Saves any chat attachment (photo, video or file) under the same app-private root as save().
    // The extension comes from the MIME type first and the file name second; an unknown type falls back
    // to "bin" rather than trusting an arbitrary suffix from the picker. A repeated chatId/messageId pair
    // gets a "-1", "-2"... suffix so one attachment can never overwrite another.
    fun saveAny(
        chatId: String,
        messageId: String,
        bytes: ByteArray,
        mimeType: String,
        fileName: String? = null,
        maxBytes: Int = MAX_ATTACHMENT_BYTES
    ): String {
        require(bytes.isNotEmpty()) { "The selected attachment is empty." }
        require(bytes.size <= maxBytes) { "Attachments must be $maxBytes bytes or smaller." }
        val extension = extensionFor(mimeType, fileName)
        val base = "$chatId/$messageId"
        var relative = "$base.$extension"
        var file = resolve(relative)
        var suffix = 1
        while (file.exists()) {
            relative = "$base-$suffix.$extension"
            file = resolve(relative)
            suffix += 1
        }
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

    // Reads any saved attachment up to maxBytes (20 MB by default). A missing file, an oversized file or
    // a path that is not inside the private attachment root all return null instead of throwing, because
    // callers read this while drawing a message row where a bad record must not crash the screen.
    fun readAny(relativePath: String?, maxBytes: Int = MAX_ATTACHMENT_BYTES): ByteArray? {
        if (relativePath.isNullOrBlank()) return null
        val file = runCatching { resolve(relativePath) }.getOrNull() ?: return null
        if (!file.isFile || file.length() > maxBytes) return null
        return file.readBytes()
    }

    // ROUND 11 ITEM 3: the private file for a stored attachment, so the chat row can read a sent video's
    // first frame with MediaMetadataRetriever. Null when the path is blank, outside the private root, or
    // no longer a file; nothing here exposes the path outside the app process.
    fun fileFor(relativePath: String?): File? {
        if (relativePath.isNullOrBlank()) return null
        val file = runCatching { resolve(relativePath) }.getOrNull() ?: return null
        return if (file.isFile) file else null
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

    private fun extensionFor(mimeType: String, fileName: String?): String {
        // Some pickers report a parameterised type such as "text/plain; charset=utf-8"; the extension
        // lookup only needs the bare type before the semicolon.
        val mime = mimeType.substringBefore(';').trim().lowercase()
        MIME_EXTENSIONS[mime]?.let { return it }
        val fromName = fileName
            ?.substringAfterLast('.', "")
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (fromName in ALLOWED_EXTENSIONS) return fromName
        return FALLBACK_EXTENSION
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
        // Videos are much larger than images, so the general attachment limit is 20 MB. The legacy
        // image-only save()/read() keep MAX_IMAGE_BYTES; saveAny()/readAny() use this limit.
        const val MAX_ATTACHMENT_BYTES = 20 * 1024 * 1024
        private const val FALLBACK_EXTENSION = "bin"

        // Known content types, mapped to the extension used on disk. The map is a lookup rather than a
        // trust decision: anything not listed must fall back to the file name or to "bin".
        private val MIME_EXTENSIONS = mapOf(
            "image/jpeg" to "jpg",
            "image/jpg" to "jpg",
            "image/png" to "png",
            "image/webp" to "webp",
            "image/gif" to "gif",
            "image/heic" to "heic",
            "image/heif" to "heif",
            "image/bmp" to "bmp",
            "video/mp4" to "mp4",
            "video/quicktime" to "mov",
            "video/3gpp" to "3gp",
            "video/3gpp2" to "3g2",
            "video/x-matroska" to "mkv",
            "video/matroska" to "mkv",
            "video/webm" to "webm",
            "video/x-m4v" to "m4v",
            "video/avi" to "avi",
            "video/x-msvideo" to "avi",
            "text/plain" to "txt",
            "text/markdown" to "md",
            "text/x-markdown" to "md",
            "text/csv" to "csv",
            "text/comma-separated-values" to "csv",
            "application/csv" to "csv",
            "application/json" to "json",
            "application/pdf" to "pdf",
            "application/zip" to "zip",
            "application/x-zip-compressed" to "zip",
            "application/msword" to "doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
            "application/vnd.ms-excel" to "xls",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
            "application/vnd.ms-powerpoint" to "ppt",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
            "application/rtf" to "rtf",
            "text/rtf" to "rtf",
            "application/xml" to "xml",
            "text/xml" to "xml"
        )

        // Extensions accepted from a file name when the MIME type is generic. Only these may reach the
        // path; every other suffix becomes "bin", so a hostile name cannot choose an arbitrary extension.
        private val ALLOWED_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp",
            "mp4", "mov", "3gp", "3g2", "mkv", "webm", "m4v", "avi",
            "txt", "md", "pdf", "json", "csv", "zip", "doc", "docx",
            "xls", "xlsx", "ppt", "pptx", "rtf", "xml", "log",
            "kt", "java", "py", "js", "ts", "html", "css", "yaml", "yml", "toml", "ini", "sh"
        )
    }
}
