package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.example.model.OutputFormat
import com.example.model.PdfPageSize
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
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
        outputStream: OutputStream,
        pdfPageSize: PdfPageSize = PdfPageSize.FIT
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
                    prepared.compress(Bitmap.CompressFormat.WEBP_LOSSY, quality.coerceIn(10, 100), outputStream)
                }
                OutputFormat.WEBP_LOSSLESS -> {
                    prepared.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, outputStream)
                }
                OutputFormat.BMP -> encodeBmp(prepared, outputStream)
                OutputFormat.TIFF -> encodeTiff(prepared, outputStream)
                OutputFormat.ICO -> encodeIco(prepared, outputStream)
                OutputFormat.PDF -> encodePdf(prepared, quality, pdfPageSize, outputStream)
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

    /**
     * Pure-Kotlin PDF 1.4 single-page encoder embedding the JPEG stream directly (/DCTDecode)
     * so file compression matches the Calidad slider exactly with zero double-encoding.
     */
    private fun encodePdf(
        bitmap: Bitmap,
        quality: Int,
        pageSize: PdfPageSize,
        out: OutputStream
    ) {
        encodeMultiPagePdf(
            pageCount = 1,
            quality = quality,
            pageSize = pageSize,
            flattenColorArgb = 0xFFFFFFFF.toInt(),
            pageProvider = { bitmap },
            recycleAfterWrite = false,
            out = out
        )
    }

    /**
     * Pure-Kotlin PDF 1.4 multi-page encoder.
     * Calls [pageProvider] one page at a time and optionally recycles each returned [Bitmap]
     * right after JPEG encoding so exporting dozens of photos stays memory-safe.
     */
    fun encodeMultiPagePdf(
        pageCount: Int,
        quality: Int,
        pageSize: PdfPageSize,
        flattenColorArgb: Int,
        pageProvider: (index: Int) -> Bitmap,
        recycleAfterWrite: Boolean = true,
        out: OutputStream
    ) {
        require(pageCount > 0) { "Selecciona al menos una imagen para crear el PDF" }

        fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)

        // Object layout:
        // 1: Catalog
        // 2: Pages
        // For each page i in 0 until pageCount:
        //   pageObj = 3 + i * 3
        //   imgObj  = 4 + i * 3
        //   cntObj  = 5 + i * 3
        val totalObjects = 2 + pageCount * 3
        val offsets = LongArray(totalObjects + 1)
        val counting = CountingByteWriter(out)

        fun writeAscii(s: String) {
            counting.write(s.toByteArray(Charsets.US_ASCII))
        }

        writeAscii("%PDF-1.4\n%")
        counting.write(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        // 1: Catalog
        offsets[1] = counting.bytesWritten
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // 2: Pages root
        val kids = buildString {
            for (i in 0 until pageCount) {
                if (i > 0) append(' ')
                append(3 + i * 3)
                append(" 0 R")
            }
        }
        offsets[2] = counting.bytesWritten
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kids] /Count $pageCount >>\nendobj\n")

        val jpegQuality = quality.coerceIn(10, 100)
        for (i in 0 until pageCount) {
            val rawBitmap = pageProvider(i)
            val prepared = if (rawBitmap.hasAlpha()) {
                flattenAlpha(rawBitmap, flattenColorArgb)
            } else {
                rawBitmap
            }
            val imgW = prepared.width
            val imgH = prepared.height
            val jpegBytes = try {
                ByteArrayOutputStream().use { bos ->
                    prepared.compress(Bitmap.CompressFormat.JPEG, jpegQuality, bos)
                    bos.toByteArray()
                }
            } finally {
                if (prepared !== rawBitmap && !prepared.isRecycled) prepared.recycle()
                if (recycleAfterWrite && !rawBitmap.isRecycled) rawBitmap.recycle()
            }

            val isLandscape = imgW > imgH
            val placement = when (pageSize) {
                PdfPageSize.FIT -> {
                    val maxPt = 842f
                    val scale = min(1f, maxPt / max(imgW, imgH).coerceAtLeast(1))
                    val pw = max(72f, imgW * scale)
                    val ph = max(72f, imgH * scale)
                    PdfPlacement(pw, ph, pw, ph, 0f, 0f)
                }
                PdfPageSize.A4, PdfPageSize.LETTER -> {
                    val baseShort = if (pageSize == PdfPageSize.A4) 595.28f else 612f
                    val baseLong = if (pageSize == PdfPageSize.A4) 841.89f else 792f
                    val pw = if (isLandscape) baseLong else baseShort
                    val ph = if (isLandscape) baseShort else baseLong
                    val margin = 28f
                    val availW = pw - margin * 2f
                    val availH = ph - margin * 2f
                    val scale = min(availW / imgW.coerceAtLeast(1), availH / imgH.coerceAtLeast(1))
                    val dw = imgW * scale
                    val dh = imgH * scale
                    PdfPlacement(pw, ph, dw, dh, (pw - dw) * 0.5f, (ph - dh) * 0.5f)
                }
            }

            val pageObj = 3 + i * 3
            val imgObj = 4 + i * 3
            val cntObj = 5 + i * 3
            val contentStream = (
                "q\n${fmt(placement.drawW)} 0 0 ${fmt(placement.drawH)} " +
                    "${fmt(placement.offsetX)} ${fmt(placement.offsetY)} cm\n/Im0 Do\nQ\n"
                ).toByteArray(Charsets.US_ASCII)

            offsets[pageObj] = counting.bytesWritten
            writeAscii(
                "$pageObj 0 obj\n<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [0 0 ${fmt(placement.pageW)} ${fmt(placement.pageH)}] " +
                    "/Resources << /XObject << /Im0 $imgObj 0 R >> >> " +
                    "/Contents $cntObj 0 R >>\nendobj\n"
            )

            offsets[imgObj] = counting.bytesWritten
            writeAscii(
                "$imgObj 0 obj\n<< /Type /XObject /Subtype /Image " +
                    "/Width $imgW /Height $imgH " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 " +
                    "/Filter /DCTDecode /Length ${jpegBytes.size} >>\nstream\n"
            )
            counting.write(jpegBytes)
            writeAscii("\nendstream\nendobj\n")

            offsets[cntObj] = counting.bytesWritten
            writeAscii("$cntObj 0 obj\n<< /Length ${contentStream.size} >>\nstream\n")
            counting.write(contentStream)
            writeAscii("endstream\nendobj\n")
        }

        val xrefOffset = counting.bytesWritten
        writeAscii("xref\n0 ${totalObjects + 1}\n")
        writeAscii("0000000000 65535 f \n")
        for (i in 1..totalObjects) {
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[i]))
        }
        writeAscii("trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
        out.flush()
    }

    private class CountingByteWriter(private val target: OutputStream) {
        var bytesWritten: Long = 0L
            private set

        fun write(data: ByteArray) {
            target.write(data)
            bytesWritten += data.size.toLong()
        }
    }

    private data class PdfPlacement(
        val pageW: Float,
        val pageH: Float,
        val drawW: Float,
        val drawH: Float,
        val offsetX: Float,
        val offsetY: Float
    )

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
