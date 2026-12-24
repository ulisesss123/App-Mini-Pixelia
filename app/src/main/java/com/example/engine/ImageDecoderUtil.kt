package com.example.engine

import android.content.ContentResolver
import android.content.Context
import com.example.R
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.ExtensionMismatch
import com.example.model.ImageMetadata
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

data class LoadedImage(
    val bitmap: Bitmap,
    val metadata: ImageMetadata
)

/**
 * Decodes a wide variety of image formats (JPEG, PNG, WEBP, GIF, BMP, HEIC/HEIF, AVIF, DNG, TIFF, ICO)
 * using ImageDecoder (API 28+) with BitmapFactory fallback and safe memory downsampling.
 */
object ImageDecoderUtil {

    private const val MAX_WORKING_DIMENSION = 2048

    fun loadFromUri(context: Context, uri: Uri): LoadedImage {
        val resolver = context.contentResolver
        val (displayName, fileSizeBytes) = queryFileInfo(resolver, uri)
        val systemMimeType = resolver.getType(uri) ?: guessMimeFromName(displayName)

        // Inspect binary magic bytes to identify the TRUE container format
        val detected = detectTrueFormat(resolver, uri)
        val mismatch = computeExtensionMismatch(displayName, detected)

        val effectiveMimeType = detected?.mimeType ?: systemMimeType
        val effectiveFormatLabel = detected?.formatLabel ?: formatLabelFromMimeOrName(systemMimeType, displayName)

        val bitmap = decodeWithImageDecoder(resolver, uri)
            ?: decodeWithBitmapFactory(resolver, uri)
            ?: throw IllegalArgumentException(context.getString(R.string.err_unsupported_image_format))

        val mutableArgb = ensureSoftwareArgb8888(bitmap)
        if (mutableArgb !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }

        val metadata = ImageMetadata(
            displayName = displayName,
            mimeType = effectiveMimeType,
            formatLabel = effectiveFormatLabel,
            width = mutableArgb.width,
            height = mutableArgb.height,
            fileSizeBytes = fileSizeBytes,
            sourceUri = uri,
            hasAlpha = mutableArgb.hasAlpha(),
            extensionMismatch = mismatch
        )
        return LoadedImage(mutableArgb, metadata)
    }

    fun loadFromDrawable(context: Context, drawableResId: Int, displayName: String): LoadedImage {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, drawableResId, options)

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(options.outWidth, options.outHeight, MAX_WORKING_DIMENSION)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeResource(context.resources, drawableResId, decodeOpts)
            ?: throw IllegalStateException(context.getString(R.string.err_sample_load))
        val bitmap = ensureSoftwareArgb8888(downscaleIfNeeded(raw, MAX_WORKING_DIMENSION))
        if (bitmap !== raw && !raw.isRecycled) raw.recycle()

        val estimatedSize = ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            it.size().toLong()
        }

        return LoadedImage(
            bitmap = bitmap,
            metadata = ImageMetadata(
                displayName = displayName,
                mimeType = "image/jpeg",
                formatLabel = "JPG",
                width = bitmap.width,
                height = bitmap.height,
                fileSizeBytes = estimatedSize,
                sourceUri = null,
                hasAlpha = false
            )
        )
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        return queryFileInfo(context.contentResolver, uri).first
    }

    fun loadThumbnailFromUri(context: Context, uri: Uri, maxDim: Int = 360): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val currentMax = max(info.size.width, info.size.height)
                if (currentMax > maxDim) {
                    val scale = maxDim.toFloat() / currentMax
                    decoder.setTargetSize(
                        max(1, (info.size.width * scale).roundToInt()),
                        max(1, (info.size.height * scale).roundToInt())
                    )
                }
            }
        } catch (_: Throwable) {
            try {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                openStream(resolver, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                }
                openStream(resolver, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun decodeWithImageDecoder(resolver: ContentResolver, uri: Uri): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val maxDim = max(info.size.width, info.size.height)
                if (maxDim > MAX_WORKING_DIMENSION) {
                    val scale = MAX_WORKING_DIMENSION.toFloat() / maxDim
                    val tw = max(1, (info.size.width * scale).roundToInt())
                    val th = max(1, (info.size.height * scale).roundToInt())
                    decoder.setTargetSize(tw, th)
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeWithBitmapFactory(resolver: ContentResolver, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(resolver, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_WORKING_DIMENSION)
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            val decoded = openStream(resolver, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return null
            downscaleIfNeeded(decoded, MAX_WORKING_DIMENSION)
        } catch (_: Throwable) {
            null
        }
    }

    private fun openStream(resolver: ContentResolver, uri: Uri): InputStream? {
        return resolver.openInputStream(uri)
    }

    private fun ensureSoftwareArgb8888(src: Bitmap): Bitmap {
        return if (src.config == Bitmap.Config.ARGB_8888 && src.isMutable) {
            src
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    private fun downscaleIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val currentMax = max(src.width, src.height)
        if (currentMax <= maxDim) return src
        val scale = maxDim.toFloat() / currentMax
        val tw = max(1, (src.width * scale).roundToInt())
        val th = max(1, (src.height * scale).roundToInt())
        val matrix = Matrix().apply { postScale(tw.toFloat() / src.width, th.toFloat() / src.height) }
        val resized = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        if (resized !== src && !src.isRecycled) src.recycle()
        return resized
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var halfW = width
        var halfH = height
        while (max(halfW, halfH) > maxDim * 2) {
            halfW /= 2
            halfH /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun queryFileInfo(resolver: ContentResolver, uri: Uri): Pair<String, Long> {
        var name = "imagen"
        var size = 0L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.let { if (it.isNotBlank()) name = it }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            size = cursor.getLong(sizeIdx)
                        }
                    }
                }
        } catch (_: Throwable) {
            // Best effort metadata query
        }
        if (size <= 0L) {
            try {
                resolver.openAssetFileDescriptor(uri, "r")?.use {
                    if (it.length > 0) size = it.length
                }
            } catch (_: Throwable) {
            }
        }
        return name to size
    }

    private fun guessMimeFromName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "heic", "heif" -> "image/heic"
            "avif" -> "image/avif"
            "tif", "tiff" -> "image/tiff"
            "ico" -> "image/x-icon"
            "dng" -> "image/x-adobe-dng"
            else -> "image/*"
        }
    }

    private fun formatLabelFromMimeOrName(mime: String, name: String): String {
        val ext = name.substringAfterLast('.', "").uppercase(Locale.ROOT)
        if (ext in setOf("JPG", "JPEG", "PNG", "WEBP", "GIF", "BMP", "HEIC", "HEIF", "AVIF", "TIFF", "TIF", "ICO", "DNG")) {
            return if (ext == "JPEG") "JPG" else if (ext == "TIF") "TIFF" else ext
        }
        return when {
            mime.contains("jpeg") -> "JPG"
            mime.contains("png") -> "PNG"
            mime.contains("webp") -> "WEBP"
            mime.contains("gif") -> "GIF"
            mime.contains("bmp") -> "BMP"
            mime.contains("heic") || mime.contains("heif") -> "HEIC"
            mime.contains("avif") -> "AVIF"
            mime.contains("tiff") -> "TIFF"
            mime.contains("dng") -> "DNG"
            mime.contains("icon") -> "ICO"
            else -> "IMG"
        }
    }

    private data class DetectedFormat(
        val formatLabel: String,
        val extension: String,
        val mimeType: String
    )

    private fun detectTrueFormat(resolver: ContentResolver, uri: Uri): DetectedFormat? {
        return try {
            val header = ByteArray(64)
            val read = openStream(resolver, uri)?.use { stream ->
                var total = 0
                while (total < header.size) {
                    val n = stream.read(header, total, header.size - total)
                    if (n <= 0) break
                    total += n
                }
                total
            } ?: return null

            fun u(i: Int): Int = header[i].toInt() and 0xFF
            fun ascii(start: Int, length: Int): String =
                if (start + length <= read) String(header, start, length, Charsets.US_ASCII) else ""

            when {
                // JPEG: FF D8 FF
                read >= 3 && u(0) == 0xFF && u(1) == 0xD8 && u(2) == 0xFF ->
                    DetectedFormat("JPG", "jpg", "image/jpeg")

                // PNG: 89 50 4E 47 0D 0A 1A 0A
                read >= 8 && u(0) == 0x89 && u(1) == 0x50 && u(2) == 0x4E && u(3) == 0x47 &&
                    u(4) == 0x0D && u(5) == 0x0A && u(6) == 0x1A && u(7) == 0x0A ->
                    DetectedFormat("PNG", "png", "image/png")

                // WEBP: RIFF....WEBP
                read >= 12 && ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" ->
                    DetectedFormat("WEBP", "webp", "image/webp")

                // GIF: GIF87a / GIF89a
                read >= 6 && (ascii(0, 6) == "GIF87a" || ascii(0, 6) == "GIF89a") ->
                    DetectedFormat("GIF", "gif", "image/gif")

                // BMP: BM
                read >= 2 && u(0) == 0x42 && u(1) == 0x4D ->
                    DetectedFormat("BMP", "bmp", "image/bmp")

                // TIFF / DNG (RAW): II*\0 (little-endian) or MM\0* (big-endian)
                read >= 4 && ((u(0) == 0x49 && u(1) == 0x49 && u(2) == 0x2A && u(3) == 0x00) ||
                    (u(0) == 0x4D && u(1) == 0x4D && u(2) == 0x00 && u(3) == 0x2A)) -> {
                    val littleEndian = u(0) == 0x49
                    if (isDngTiff(resolver, uri, littleEndian)) {
                        DetectedFormat("DNG", "dng", "image/x-adobe-dng")
                    } else {
                        DetectedFormat("TIFF", "tiff", "image/tiff")
                    }
                }

                // ICO: 00 00 01 00
                read >= 4 && u(0) == 0x00 && u(1) == 0x00 && u(2) == 0x01 && u(3) == 0x00 ->
                    DetectedFormat("ICO", "ico", "image/x-icon")

                // ISOBMFF (AVIF / HEIC / HEIF): ....ftyp<brand>
                read >= 12 && ascii(4, 4) == "ftyp" -> {
                    val major = ascii(8, 4).lowercase(Locale.ROOT)
                    val brandsRegion = if (read >= 16) ascii(8, (read - 8).coerceAtMost(32)).lowercase(Locale.ROOT) else major
                    when {
                        major in setOf("avif", "avis") || brandsRegion.contains("avif") || brandsRegion.contains("avis") ->
                            DetectedFormat("AVIF", "avif", "image/avif")
                        major in setOf("heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs", "mif1", "msf1") ->
                            DetectedFormat("HEIC", "heic", "image/heic")
                        else -> null
                    }
                }

                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeExtensionMismatch(displayName: String, detected: DetectedFormat?): ExtensionMismatch? {
        if (detected == null) return null
        if (!displayName.contains('.')) return null
        val rawExt = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val declaredFormat = normalizeExtensionToFormat(rawExt) ?: return null
        return if (declaredFormat != detected.formatLabel) {
            ExtensionMismatch(
                declaredExtension = rawExt,
                declaredFormat = declaredFormat,
                actualFormat = detected.formatLabel,
                actualExtension = detected.extension,
                actualMimeType = detected.mimeType
            )
        } else {
            null
        }
    }

    /**
     * Checks IFD0 of a TIFF-based container for the required DNGVersion tag (0xC612 / 50706).
     */
    private fun isDngTiff(resolver: ContentResolver, uri: Uri, littleEndian: Boolean): Boolean {
        return try {
            openStream(resolver, uri)?.use { stream ->
                val header = ByteArray(8)
                if (!readExact(stream, header, 8)) return false

                fun u16(buf: ByteArray, offset: Int): Int {
                    val b0 = buf[offset].toInt() and 0xFF
                    val b1 = buf[offset + 1].toInt() and 0xFF
                    return if (littleEndian) b0 or (b1 shl 8) else (b0 shl 8) or b1
                }

                fun u32(buf: ByteArray, offset: Int): Long {
                    val b0 = buf[offset].toLong() and 0xFFL
                    val b1 = buf[offset + 1].toLong() and 0xFFL
                    val b2 = buf[offset + 2].toLong() and 0xFFL
                    val b3 = buf[offset + 3].toLong() and 0xFFL
                    return if (littleEndian) {
                        b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                    } else {
                        (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
                    }
                }

                val ifdOffset = u32(header, 4)
                if (ifdOffset < 8L || ifdOffset > 2L * 1024L * 1024L) return false
                if (!skipExact(stream, ifdOffset - 8L)) return false

                val countBuf = ByteArray(2)
                if (!readExact(stream, countBuf, 2)) return false
                val entryCount = u16(countBuf, 0).coerceAtMost(512)

                val entry = ByteArray(12)
                for (i in 0 until entryCount) {
                    if (!readExact(stream, entry, 12)) break
                    val tag = u16(entry, 0)
                    if (tag == 0xC612) return true
                }
                false
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    private fun readExact(stream: InputStream, buffer: ByteArray, count: Int): Boolean {
        var total = 0
        while (total < count) {
            val n = stream.read(buffer, total, count - total)
            if (n <= 0) return false
            total += n
        }
        return true
    }

    private fun skipExact(stream: InputStream, bytesToSkip: Long): Boolean {
        var remaining = bytesToSkip
        val discard = ByteArray(1024)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val toRead = remaining.coerceAtMost(discard.size.toLong()).toInt()
                val n = stream.read(discard, 0, toRead)
                if (n <= 0) return false
                remaining -= n
            }
        }
        return true
    }

    private fun normalizeExtensionToFormat(ext: String): String? = when (ext) {
        "jpg", "jpeg", "jpe", "jfif" -> "JPG"
        "png" -> "PNG"
        "webp" -> "WEBP"
        "gif" -> "GIF"
        "bmp", "dib" -> "BMP"
        "tif", "tiff" -> "TIFF"
        "dng" -> "DNG"
        "heic", "heif" -> "HEIC"
        "avif" -> "AVIF"
        "ico" -> "ICO"
        else -> null
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0) return "—"
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024f * 1024f))
        }
    }
}
