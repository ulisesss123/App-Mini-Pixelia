package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import com.example.model.OutputFormat
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Encodes a [Bitmap] into any supported [OutputFormat], including pure-Kotlin
 * BMP, baseline TIFF, and PNG-embedded Windows ICO encoders.
 */
object CustomImageEncoders {

    fun encode(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int,
        flattenColorArgb: Int,
        outputStream: OutputStream
    ) {
        val prepared = if (!format.supportsTransparency && bitmap.hasAlpha()) {
            flattenAlpha(bitmap, flattenColorArgb)
        } else {
            bitmap
        }

        try {
            when (format) {
                OutputFormat.JPEG -> {
                    prepared.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), outputStream)
                }
                OutputFormat.PNG -> {
                    prepared.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
                }
                OutputFormat.WEBP_LOSSY -> {
                    val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    prepared.compress(webpFormat, quality.coerceIn(10, 100), outputStream)
                }
                OutputFormat.WEBP_LOSSLESS -> {
                    val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSLESS
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    prepared.compress(webpFormat, 100, outputStream)
                }
                OutputFormat.BMP -> encodeBmp(prepared, outputStream)
                OutputFormat.TIFF -> encodeTiff(prepared, outputStream)
                OutputFormat.ICO -> encodeIco(prepared, outputStream)
            }
        } finally {
            if (prepared !== bitmap && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    fun flattenAlpha(source: Bitmap, bgColor: Int): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(bgColor or 0xFF000000.toInt())
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    /** Uncompressed 32-bit BGRA BMP (supports alpha cleanly) or 24-bit BGR BMP. */
    private fun encodeBmp(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val useAlpha = bitmap.hasAlpha()
        val bytesPerPixel = if (useAlpha) 4 else 3
        val rowStride = if (useAlpha) w * 4 else ((w * 3 + 3) / 4) * 4
        val pixelDataSize = rowStride * h
        val fileHeaderSize = 14
        val dibHeaderSize = 40
        val fileSize = fileHeaderSize + dibHeaderSize + pixelDataSize

        val header = ByteBuffer.allocate(fileHeaderSize + dibHeaderSize).order(ByteOrder.LITTLE_ENDIAN)
        // BMP File Header
        header.put('B'.code.toByte())
        header.put('M'.code.toByte())
        header.putInt(fileSize)
        header.putShort(0)
        header.putShort(0)
        header.putInt(fileHeaderSize + dibHeaderSize)

        // BITMAPINFOHEADER (40 bytes)
        header.putInt(dibHeaderSize)
        header.putInt(w)
        header.putInt(h) // positive height = bottom-up
        header.putShort(1) // planes
        header.putShort((bytesPerPixel * 8).toShort())
        header.putInt(0) // BI_RGB uncompressed
        header.putInt(pixelDataSize)
        header.putInt(2835) // 72 DPI
        header.putInt(2835)
        header.putInt(0)
        header.putInt(0)
        out.write(header.array())

        val pixels = IntArray(w)
        val rowBytes = ByteArray(rowStride)
        for (y in h - 1 downTo 0) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            var idx = 0
            for (x in 0 until w) {
                val c = pixels[x]
                rowBytes[idx++] = (c and 0xFF).toByte()          // B
                rowBytes[idx++] = ((c ushr 8) and 0xFF).toByte() // G
                rowBytes[idx++] = ((c ushr 16) and 0xFF).toByte()// R
                if (useAlpha) {
                    rowBytes[idx++] = ((c ushr 24) and 0xFF).toByte() // A
                }
            }
            while (idx < rowStride) {
                rowBytes[idx++] = 0
            }
            out.write(rowBytes)
        }
    }

    /** Baseline uncompressed RGB/RGBA Little-Endian TIFF encoder. */
    private fun encodeTiff(bitmap: Bitmap, out: OutputStream) {
        val w = bitmap.width
        val h = bitmap.height
        val hasAlpha = bitmap.hasAlpha()
        val samplesPerPixel = if (hasAlpha) 4 else 3
        val stripByteCount = w * h * samplesPerPixel

        val headerSize = 8
        val entryCount = if (hasAlpha) 12 else 11
        val ifdOffset = headerSize
        val ifdSize = 2 + entryCount * 12 + 4
        val bitsPerSampleOffset = ifdOffset + ifdSize
        val bitsPerSampleSize = samplesPerPixel * 2
        val xResOffset = bitsPerSampleOffset + bitsPerSampleSize
        val yResOffset = xResOffset + 8
        val pixelDataOffset = yResOffset + 8

        val meta = ByteBuffer.allocate(pixelDataOffset).order(ByteOrder.LITTLE_ENDIAN)
        // TIFF header: 'II' (little-endian), 42, IFD offset
        meta.put('I'.code.toByte())
        meta.put('I'.code.toByte())
        meta.putShort(42)
        meta.putInt(ifdOffset)

        // Number of directory entries
        meta.putShort(entryCount.toShort())

        fun writeIfdEntry(tag: Int, type: Int, count: Int, valueOrOffset: Int) {
            meta.putShort(tag.toShort())
            meta.putShort(type.toShort())
            meta.putInt(count)
            meta.putInt(valueOrOffset)
        }

        // Tags MUST be sorted in strictly ascending order
        val sortedEntries = mutableListOf(
            intArrayOf(256, 4, 1, w),                                   // ImageWidth
            intArrayOf(257, 4, 1, h),                                   // ImageLength
            intArrayOf(258, 3, samplesPerPixel, bitsPerSampleOffset),   // BitsPerSample
            intArrayOf(259, 3, 1, 1),                                   // Compression = None
            intArrayOf(262, 3, 1, 2),                                   // Photometric = RGB
            intArrayOf(273, 4, 1, pixelDataOffset),                     // StripOffsets
            intArrayOf(277, 3, 1, samplesPerPixel),                     // SamplesPerPixel
            intArrayOf(278, 4, 1, h),                                   // RowsPerStrip
            intArrayOf(279, 4, 1, stripByteCount),                      // StripByteCounts
            intArrayOf(282, 5, 1, xResOffset),                          // XResolution
            intArrayOf(283, 5, 1, yResOffset)                           // YResolution
        )
        if (hasAlpha) {
            sortedEntries.add(intArrayOf(338, 3, 1, 2))                 // ExtraSamples = Unassociated Alpha
        }
        for (e in sortedEntries) {
            writeIfdEntry(e[0], e[1], e[2], e[3])
        }
        meta.putInt(0) // Next IFD = 0

        // BitsPerSample values (8-bit per channel)
        repeat(samplesPerPixel) { meta.putShort(8) }
        // XResolution & YResolution (72/1)
        meta.putInt(72); meta.putInt(1)
        meta.putInt(72); meta.putInt(1)

        out.write(meta.array())

        val pixels = IntArray(w)
        val row = ByteArray(w * samplesPerPixel)
        for (y in 0 until h) {
            bitmap.getPixels(pixels, 0, w, 0, y, w, 1)
            var idx = 0
            for (x in 0 until w) {
                val c = pixels[x]
                row[idx++] = ((c ushr 16) and 0xFF).toByte() // R
                row[idx++] = ((c ushr 8) and 0xFF).toByte()  // G
                row[idx++] = (c and 0xFF).toByte()           // B
                if (hasAlpha) {
                    row[idx++] = ((c ushr 24) and 0xFF).toByte() // A
                }
            }
            out.write(row)
        }
    }

    /** PNG-embedded Windows ICO encoder (modern standard, supports alpha, max 256×256). */
    private fun encodeIco(bitmap: Bitmap, out: OutputStream) {
        val maxSide = 256
        val iconBmp = if (bitmap.width > maxSide || bitmap.height > maxSide) {
            val scale = maxSide.toFloat() / max(bitmap.width, bitmap.height)
            val nw = max(1, (bitmap.width * scale).roundToInt())
            val nh = max(1, (bitmap.height * scale).roundToInt())
            Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        } else {
            bitmap
        }

        val pngBytes = ByteArrayOutputStream().use { bos ->
            iconBmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
            bos.toByteArray()
        }

        val wByte = if (iconBmp.width >= 256) 0 else min(255, iconBmp.width)
        val hByte = if (iconBmp.height >= 256) 0 else min(255, iconBmp.height)

        val header = ByteBuffer.allocate(6 + 16).order(ByteOrder.LITTLE_ENDIAN)
        // ICONDIR
        header.putShort(0) // reserved
        header.putShort(1) // type 1 = ICO
        header.putShort(1) // image count = 1

        // ICONDIRENTRY
        header.put(wByte.toByte())
        header.put(hByte.toByte())
        header.put(0) // color palette count
        header.put(0) // reserved
        header.putShort(1) // color planes
        header.putShort(32) // bits per pixel
        header.putInt(pngBytes.size)
        header.putInt(22) // offset = 6 + 16

        out.write(header.array())
        out.write(pngBytes)

        if (iconBmp !== bitmap && !iconBmp.isRecycled) {
            iconBmp.recycle()
        }
    }

    fun calculateTargetSize(
        origWidth: Int,
        origHeight: Int,
        maxDimension: Int?,
        scaleFactor: Float?
    ): Pair<Int, Int> {
        return when {
            maxDimension != null -> {
                val maxSide = max(origWidth, origHeight)
                if (maxSide <= maxDimension) origWidth to origHeight
                else {
                    val s = maxDimension.toFloat() / maxSide
                    max(1, (origWidth * s).roundToInt()) to max(1, (origHeight * s).roundToInt())
                }
            }
            scaleFactor != null && scaleFactor < 0.999f -> {
                max(1, (origWidth * scaleFactor).roundToInt()) to
                    max(1, (origHeight * scaleFactor).roundToInt())
            }
            else -> origWidth to origHeight
        }
    }
}
