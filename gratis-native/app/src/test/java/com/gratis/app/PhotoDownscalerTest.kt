// ROUND 12 ITEM 1 (owner, 2026-12-27): THE PHOTO COPY THAT GOES TO A MODEL.
//
// These are the rules from the owner's order, measured, not assumed:
//   - the long side of the copy is at most 2048 px (JPEG);
//   - the EXIF rotation is applied (a portrait photo stays upright);
//   - a photo of any size is downscaled, never rejected;
//   - the orientation is read from the JPEG header by our own small reader, so it works the same on
//     every device and can be stated by writing the bytes in a test.
package com.gratis.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.gratis.app.data.PhotoDownscaler
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PhotoDownscalerTest {
    private fun quadrantBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(200 * 100)
        for (y in 0 until 100) for (x in 0 until 200) {
            pixels[y * 200 + x] = if (x < 100) Color.RED else Color.BLUE
        }
        bmp.setPixels(pixels, 0, 200, 0, 0, 200, 100)
        return bmp
    }

    private fun jpeg(bmp: Bitmap, quality: Int = 95): ByteArray =
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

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

    private fun decode(bytes: ByteArray, inSampleSize: Int = 1): Bitmap =
        BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size,
            BitmapFactory.Options().apply { this.inSampleSize = inSampleSize },
        ) ?: error("the JPEG must decode")

    private fun isRed(p: Int): Boolean = Color.red(p) > 180 && Color.green(p) < 90 && Color.blue(p) < 90
    private fun isBlue(p: Int): Boolean = Color.blue(p) > 180 && Color.red(p) < 90 && Color.green(p) < 90

    @Test
    fun theLongSideIsAtMost2048AndNeverUpscaled() {
        val (w, h) = PhotoDownscaler.scaledSize(4000, 3000)
        assertEquals(2048, w)
        assertEquals(1536, h)
        val (w2, h2) = PhotoDownscaler.scaledSize(3000, 4000)
        assertEquals(2048, h2)
        assertEquals(1536, w2)
        // A small photo is NOT upscaled.
        assertEquals(800 to 600, PhotoDownscaler.scaledSize(800, 600))
        assertEquals(2048, PhotoDownscaler.MAX_LONG_SIDE_PX)
        val (w3, h3) = PhotoDownscaler.scaledSize(6000, 4000)
        assertEquals(2048, w3)
        assertEquals(1365, h3)
    }

    @Test
    fun aPhotoOver2048IsDownscaledToAJPEGWhoseLongSideIs2048() {
        val source = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(10, 200, 30))
        val result = PhotoDownscaler.toJpeg(source)
        assertEquals(2048, maxOf(result.width, result.height))
        assertEquals(2048, result.width)
        assertEquals(1024, result.height)
        // Really a JPEG (SOI marker).
        assertEquals(0xFF, result.jpeg[0].toInt() and 0xFF)
        assertEquals(0xD8, result.jpeg[1].toInt() and 0xFF)
        val decoded = decode(result.jpeg)
        assertEquals(2048, decoded.width)
        assertEquals(1024, decoded.height)
        assertTrue("the copy must be much smaller than an original camera file", result.jpeg.size < 3 * 1024 * 1024)
    }

    @Test
    fun theRotationIsAppliedToTheCopy() {
        // The fixture: RED on the left, BLUE on the right. A 90-degree clockwise rotation puts RED on TOP.
        val result = PhotoDownscaler.toJpeg(quadrantBitmap(), rotationDegrees = 90)
        assertEquals(100, result.width)
        assertEquals(200, result.height)
        val decoded = decode(result.jpeg)
        val top = decoded.getPixel(50, 30)
        val bottom = decoded.getPixel(50, 170)
        assertTrue("after a 90-degree rotation the left (red) half must be on TOP, got ${Integer.toHexString(top)}", isRed(top))
        assertTrue("after a 90-degree rotation the right (blue) half must be on the BOTTOM, got ${Integer.toHexString(bottom)}", isBlue(bottom))
        // 180 degrees keeps the size and puts BLUE on the left.
        val flipped = PhotoDownscaler.toJpeg(quadrantBitmap(), rotationDegrees = 180)
        assertEquals(200, flipped.width)
        assertEquals(100, flipped.height)
        val decodedFlipped = decode(flipped.jpeg)
        assertTrue("after a 180-degree rotation the LEFT half must be blue", isBlue(decodedFlipped.getPixel(30, 50)))
        assertTrue("after a 180-degree rotation the RIGHT half must be red", isRed(decodedFlipped.getPixel(170, 50)))
    }

    @Test
    fun ourOwnHeaderReaderFindsTheExifOrientation() {
        val base = jpeg(quadrantBitmap())
        val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "photoDownscaler-${System.nanoTime()}")
        dir.mkdirs()
        try {
            for ((orientation, expectedDegrees) in listOf(1 to 0, 6 to 90, 3 to 180, 8 to 270)) {
                val file = File(dir, "o$orientation.jpg")
                file.writeBytes(withOrientation(base, orientation))
                assertEquals(
                    "orientation $orientation must be read from the APP1 header",
                    orientation,
                    PhotoDownscaler.orientationFromJpegHeader(file),
                )
                assertEquals(
                    "orientation $orientation must mean $expectedDegrees degrees",
                    expectedDegrees,
                    PhotoDownscaler.exifRotationOf(file),
                )
            }
            // No EXIF at all: 0 degrees, never a crash.
            val plain = File(dir, "plain.jpg")
            plain.writeBytes(base)
            assertNull(PhotoDownscaler.orientationFromJpegHeader(plain))
            assertEquals(0, PhotoDownscaler.exifRotationOf(plain))
            // Not an image: still 0, never a crash.
            val junk = File(dir, "junk.bin")
            junk.writeBytes(ByteArray(64) { 7 })
            assertNull(PhotoDownscaler.orientationFromJpegHeader(junk))
            assertEquals(0, PhotoDownscaler.exifRotationOf(junk))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun downscaleFileAppliesTheExifRotationStatedInTheFile() {
        val dir = File(System.getProperty("java.io.tmpdir") ?: "/tmp", "photoDownscalerFile-${System.nanoTime()}")
        dir.mkdirs()
        try {
            val file = File(dir, "portrait.jpg")
            file.writeBytes(withOrientation(jpeg(quadrantBitmap()), 6))
            val result = PhotoDownscaler.downscaleFile(file) ?: error("a valid JPEG must downscale")
            assertEquals(100, result.width)
            assertEquals(200, result.height)
            val decoded = decode(result.jpeg)
            assertTrue("EXIF 6 (rotate 90) must put red on TOP", isRed(decoded.getPixel(50, 30)))
            assertTrue("EXIF 6 (rotate 90) must put blue on the BOTTOM", isBlue(decoded.getPixel(50, 170)))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun unreadableBytesReturnNullInsteadOfThrowing() {
        assertNull(PhotoDownscaler.downscale(ByteArray(0)))
        assertNull(PhotoDownscaler.downscale(ByteArray(128) { 9 }))
    }
}
