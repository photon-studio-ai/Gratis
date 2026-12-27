// ROUND 12 ITEM 1 (owner, 2026-12-27): A NORMAL PHOTO MUST NEVER BE REJECTED.
//
// THE BUG: a normal camera photo hit the 5 MB image cap (`ChatAttachmentStore.MAX_IMAGE_BYTES`) and the
// picker threw "That file is too large."; the camera path read the whole file with `readBytes()` and then
// threw "Images must be 5 MB or smaller."
//
// THE FIX lives here: nothing is rejected for size. The photo is decoded so that the LONGEST side is at most
// [MAX_LONG_SIDE_PX] (2048) and written back out as our OWN JPEG at quality [JPEG_QUALITY] with the EXIF
// rotation applied, so the bytes a model receives are small, upright and sharp on a 1080 px screen; the
// sampled decode never allocates more than the decoded 2048 px bitmap, whatever the file size is.
//
// This file is data-only: no screen geometry.
package com.gratis.app.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File

object PhotoDownscaler {
    /** The longest side of the JPEG that goes to a model: the owner's 2048 px cap. */
    const val MAX_LONG_SIDE_PX = 2048

    /** JPEG quality of that copy: high enough that the photo looks untouched, small enough to send. */
    const val JPEG_QUALITY = 90

    /** One downscaled photo: the JPEG bytes and the bitmap decoded from them (the preview). */
    data class Result(val jpeg: ByteArray, val bitmap: Bitmap, val width: Int, val height: Int)

    /**
     * Rotation in degrees stated by the photo's EXIF header, as one of 0 / 90 / 180 / 270. Anything odd,
     * missing or unreadable (as in the JVM tests, which have no real camera file) is 0.
     */
    fun exifRotationDegrees(exif: ExifInterface?): Int {
        val orientation = runCatching {
            exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }

    /** The sampling factor that decodes a bitmap whose long side is at most [targetLongSide]. */
    fun sampleSizeFor(sourceWidth: Int, sourceHeight: Int, targetLongSide: Int = MAX_LONG_SIDE_PX): Int {
        val longSide = maxOf(sourceWidth, sourceHeight).coerceAtLeast(1)
        var sample = 1
        // Power of two, as BitmapFactory requires: the decode stays under the target on the long side and
        // is never a tiny image, because the result is scaled up/down precisely after the rotation below.
        while (longSide / (sample * 2) >= targetLongSide) sample *= 2
        return sample
    }

    /** The size the bitmap is scaled to so its long side is exactly [targetLongSide] (never upscaled). */
    fun scaledSize(width: Int, height: Int, targetLongSide: Int = MAX_LONG_SIDE_PX): Pair<Int, Int> {
        val longSide = maxOf(width, height).coerceAtLeast(1)
        if (longSide <= targetLongSide) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
        val scale = targetLongSide.toFloat() / longSide.toFloat()
        return (width * scale).toInt().coerceAtLeast(1) to (height * scale).toInt().coerceAtLeast(1)
    }

    /**
     * Downscale + rotate a decoded bitmap and re-encode it as JPEG. The result is the ONLY copy the app
     * keeps: it is what the preview draws and what a model receives. [rotationDegrees] is 0/90/180/270.
     */
    fun toJpeg(source: Bitmap, rotationDegrees: Int = 0, targetLongSide: Int = MAX_LONG_SIDE_PX): Result {
        val (targetW, targetH) = scaledSize(source.width, source.height, targetLongSide)
        var work = source
        if (work.width != targetW || work.height != targetH) {
            work = Bitmap.createScaledBitmap(work, targetW, targetH, true)
        }
        if (rotationDegrees % 360 != 0) {
            val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
            work = Bitmap.createBitmap(work, 0, 0, work.width, work.height, matrix, true)
        }
        val out = ByteArrayOutputStream()
        work.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        return Result(out.toByteArray(), work, work.width, work.height)
    }

    /**
     * The EXIF rotation (0/90/180/270) of a photo FILE, read from its header only. The APP1 segment is
     * parsed with our own small reader (deterministic on every device and in the JVM tests); the platform
     * ExifInterface is only a fallback when no JPEG header was found.
     */
    fun exifRotationOf(file: File): Int {
        val orientation = runCatching { orientationFromJpegHeader(file) }.getOrNull()
            ?: runCatching {
                ExifInterface(file.absolutePath)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrNull()
            ?: ExifInterface.ORIENTATION_NORMAL
        return rotationFromOrientation(orientation)
    }

    /** Maps an EXIF orientation tag to the clockwise rotation (0/90/180/270) it asks for. */
    fun rotationFromOrientation(orientation: Int): Int = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90
        ExifInterface.ORIENTATION_ROTATE_180 -> 180
        ExifInterface.ORIENTATION_ROTATE_270 -> 270
        else -> 0
    }

    /**
     * Reads the EXIF orientation (TIFF tag 0x0112) out of a JPEG's APP1 "Exif" segment. Returns null when
     * the file is not a JPEG or carries no orientation. Only the first 128 KB are read, never the whole
     * photo. This is our own reader, so the JVM tests can state an orientation by writing the bytes.
     */
    fun orientationFromJpegHeader(file: File): Int? {
        if (!file.isFile) return null
        val bytes = ByteArray(128 * 1024)
        val read = file.inputStream().use { input ->
            var total = 0
            while (total < bytes.size) {
                val n = input.read(bytes, total, bytes.size - total)
                if (n < 0) break
                total += n
            }
            total
        }
        if (read < 4 || (bytes[0].toInt() and 0xFF) != 0xFF || (bytes[1].toInt() and 0xFF) != 0xD8) return null
        var pos = 2
        fun u8(i: Int): Int = bytes[i].toInt() and 0xFF
        fun u16be(i: Int): Int = (u8(i) shl 8) or u8(i + 1)
        while (pos + 4 <= read) {
            if (u8(pos) != 0xFF) { pos += 1; continue }
            var markerPos = pos + 1
            while (markerPos < read && u8(markerPos) == 0xFF) markerPos += 1
            if (markerPos >= read) return null
            val marker = u8(markerPos)
            pos = markerPos + 1
            if (marker == 0xD9 || marker == 0xDA) return null // end of image / start of scan
            if (marker == 0x01 || marker in 0xD0..0xD7) continue // standalone markers
            if (pos + 2 > read) return null
            val length = u16be(pos)
            if (length < 2 || pos + length > read) return null
            val payload = pos + 2
            val payloadLen = length - 2
            if (marker == 0xE1 && payloadLen >= 14 &&
                bytes[payload] == 'E'.code.toByte() && bytes[payload + 1] == 'x'.code.toByte() &&
                bytes[payload + 2] == 'i'.code.toByte() && bytes[payload + 3] == 'f'.code.toByte()
            ) {
                val tiff = payload + 6 // "Exif\0\0"
                if (tiff + 8 <= read) {
                    val little = bytes[tiff] == 'I'.code.toByte() && bytes[tiff + 1] == 'I'.code.toByte()
                    val big = bytes[tiff] == 'M'.code.toByte() && bytes[tiff + 1] == 'M'.code.toByte()
                    if (little || big) {
                        fun u16(i: Int): Int = if (little) u8(i) or (u8(i + 1) shl 8) else u16be(i)
                        fun u32(i: Int): Int = if (little) {
                            u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16) or (u8(i + 3) shl 24)
                        } else {
                            (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)
                        }
                        val magic = u16(tiff + 2)
                        if (magic != 42) return null
                        val ifdOffset = u32(tiff + 4)
                        var p = tiff + ifdOffset
                        if (p < 0 || p + 2 > read) return null
                        val count = u16(p)
                        p += 2
                        for (i in 0 until count) {
                            if (p + 12 > read) return null
                            val tag = u16(p)
                            if (tag == 0x0112) {
                                val type = u16(p + 2)
                                val valueCount = u32(p + 4)
                                if (type == 3 && valueCount >= 1) return u16(p + 8)
                                return null
                            }
                            p += 12
                        }
                    }
                }
                return null
            }
            pos += length
        }
        return null
    }

    /**
     * Downscale + rotate a photo FILE and re-encode it as the JPEG a model receives. The file is decoded
     * sampled (never as one huge byte array), so a 12 MB+ camera photo costs only its 2048 px bitmap.
     */
    fun downscaleFile(file: File, targetLongSide: Int = MAX_LONG_SIDE_PX): Result? {
        if (!file.isFile || file.length() == 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }.getOrNull()
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetLongSide)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
            ?: return null
        return toJpeg(decoded, exifRotationOf(file), targetLongSide)
    }

    /**
     * Downscale + rotate raw image bytes. Returns null when the bytes cannot be decoded at all (a corrupt
     * file), which is the only photo failure this app still reports, and it names that exact problem.
     */
    fun downscale(
        raw: ByteArray,
        rotationDegrees: Int = 0,
        targetLongSide: Int = MAX_LONG_SIDE_PX,
    ): Result? {
        if (raw.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        val sample = sampleSizeFor(bounds.outWidth, bounds.outHeight, targetLongSide)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = runCatching { BitmapFactory.decodeByteArray(raw, 0, raw.size, options) }.getOrNull()
            ?: return null
        return toJpeg(decoded, rotationDegrees, targetLongSide)
    }
}
