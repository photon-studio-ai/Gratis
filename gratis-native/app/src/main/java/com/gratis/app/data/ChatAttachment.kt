// Persisted attachment metadata for chat messages. Data-only: no screen geometry.
//
// The bytes live in app-private storage through ChatAttachmentStore; this file describes what was
// saved so a message can carry several attachments (photos, videos, files) across an app restart.
// The JSON shape is plain org.json, which the project already uses for chat history.
package com.gratis.app.data

import org.json.JSONArray
import org.json.JSONObject

// One attachment saved with a chat message.
//   path       - the relative path ChatAttachmentStore returned (chatId/messageId.ext)
//   mimeType   - the content type reported by the picker or the caller
//   kind       - one of the KIND_* constants below: "image", "video" or "file"
//   name       - the display file name, for example "photo.jpg", "clip.mp4", "notes.txt"
//   sizeBytes  - the stored byte count, kept for the attachment row and old-callers' default 0
//   durationMs - video length from MediaMetadataRetriever; null for images and files
//   uri        - ROUND 12 ITEM 1: a PICKED or RECORDED video is NOT copied. Its message keeps the content
//                URI (the owner's rule B); no bytes are read or stored. Null for images, files and old
//                records, which keep their private `path`.
//   modelPath  - ROUND 12 ITEM 1: the downscaled JPEG (long side <= 2048, rotation applied) made for a
//                model that accepts images. `path` stays the untouched ORIGINAL, for the preview.
data class ChatMessageAttachment(
    val path: String,
    val mimeType: String,
    val kind: String,
    val name: String,
    val sizeBytes: Long = 0L,
    val durationMs: Long? = null,
    val uri: String? = null,
    val modelPath: String? = null
) {
    fun toJson(): JSONObject = JSONObject()
        .put("path", path)
        .put("mimeType", mimeType)
        .put("kind", kind)
        .put("name", name)
        .put("sizeBytes", sizeBytes)
        .put("durationMs", durationMs ?: JSONObject.NULL)
        .put("uri", uri ?: JSONObject.NULL)
        .put("modelPath", modelPath ?: JSONObject.NULL)

    companion object {
        const val KIND_IMAGE = "image"
        const val KIND_VIDEO = "video"
        const val KIND_FILE = "file"

        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "3gp", "3g2", "mkv", "webm", "m4v", "avi")

        // Classifies an attachment for the UI row and for the "first image" legacy field. The MIME type
        // decides first; the file name is only a fallback when the picker reported a generic type.
        fun kindForMimeType(mimeType: String, fileName: String? = null): String {
            val mime = mimeType.trim().lowercase()
            if (mime.startsWith("image/")) return KIND_IMAGE
            if (mime.startsWith("video/")) return KIND_VIDEO
            val extension = fileName?.substringAfterLast('.', "")?.trim()?.lowercase().orEmpty()
            if (extension in IMAGE_EXTENSIONS) return KIND_IMAGE
            if (extension in VIDEO_EXTENSIONS) return KIND_VIDEO
            return KIND_FILE
        }

        // Reads one attachment object. Unknown keys are ignored so a newer writer cannot break an older
        // reader; a missing "kind" falls back to "file" rather than failing the whole message.
        fun fromJson(json: JSONObject): ChatMessageAttachment = ChatMessageAttachment(
            path = json.optString("path"),
            mimeType = json.optString("mimeType"),
            kind = json.optString("kind").ifBlank { KIND_FILE },
            name = json.optString("name").ifBlank { json.optString("path").substringAfterLast('/') },
            sizeBytes = json.optLong("sizeBytes", 0L),
            durationMs = if (json.isNull("durationMs")) null else json.optLong("durationMs"),
            uri = if (json.isNull("uri")) null else json.optString("uri").takeIf { it.isNotBlank() },
            modelPath = if (json.isNull("modelPath")) null else json.optString("modelPath").takeIf { it.isNotBlank() },
        )

        fun listToJson(attachments: List<ChatMessageAttachment>): JSONArray =
            JSONArray().apply { attachments.forEach { put(it.toJson()) } }

        // Old records have no "attachments" key (or a null one), so they load as an empty list. Entries
        // with neither a path nor a URI are skipped: a row that cannot be opened or cleaned up is worse
        // than none. ROUND 12 ITEM 1: a referenced video has a URI and NO path, and it must survive.
        fun listFromJson(array: JSONArray?): List<ChatMessageAttachment> {
            if (array == null) return emptyList()
            return buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val attachment = fromJson(item)
                    if (attachment.path.isNotBlank() || !attachment.uri.isNullOrBlank()) add(attachment)
                }
            }
        }
    }
}
