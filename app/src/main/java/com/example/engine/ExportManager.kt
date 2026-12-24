package com.example.engine

import android.content.ContentValues
import android.content.Context
import com.example.R
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ExportConfig
import com.example.model.ExportedItem
import com.example.model.OutputFormat
import com.example.model.PdfPageSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportManager {

    suspend fun estimateEncodedSize(
        bitmap: Bitmap,
        format: OutputFormat,
        quality: Int,
        flattenColorArgb: Int,
        pdfPageSize: PdfPageSize = PdfPageSize.FIT
    ): Long = withContext(Dispatchers.Default) {
        val countingStream = CountingOutputStream()
        CustomImageEncoders.encode(bitmap, format, quality, flattenColorArgb, countingStream, pdfPageSize)
        countingStream.count
    }

    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        config: ExportConfig
    ): ExportedItem = withContext(Dispatchers.IO) {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = config.fileNamePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pixelia" }
        val fileName = "${baseName}_$timeStamp.${config.format.extension}"

        // PDF documents must go into Downloads (MediaStore.Images rejects application/pdf)
        if (config.format == OutputFormat.PDF) {
            val counting = CountingOutputStream()
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, config.format.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MiniPixelia")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException(context.getString(R.string.err_pdf_create_downloads))
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    val tee = TeeOutputStream(out, counting)
                    CustomImageEncoders.encode(
                        bitmap = bitmap,
                        format = config.format,
                        quality = config.quality,
                        flattenColorArgb = config.flattenColorArgb.toInt(),
                        outputStream = tee,
                        pdfPageSize = config.pdfPageSize
                    )
                } ?: throw IllegalStateException(context.getString(R.string.err_pdf_write))
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                throw t
            }
            return@withContext ExportedItem(
                uri = uri,
                displayName = fileName,
                formatLabel = config.format.displayName,
                width = bitmap.width,
                height = bitmap.height,
                fileSizeBytes = counting.count
            )
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, config.format.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pixelia")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException(context.getString(R.string.err_gallery_create))

        var bytesWritten = 0L
        try {
            val counting = CountingOutputStream()
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException(context.getString(R.string.err_stream_open))
            out.use { fileOut ->
                val tee = TeeOutputStream(fileOut, counting)
                CustomImageEncoders.encode(
                    bitmap = bitmap,
                    format = config.format,
                    quality = config.quality,
                    flattenColorArgb = config.flattenColorArgb.toInt(),
                    outputStream = tee,
                    pdfPageSize = config.pdfPageSize
                )
            }
            bytesWritten = counting.count

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
            throw t
        }

        ExportedItem(
            uri = uri,
            displayName = fileName,
            formatLabel = config.format.displayName,
            width = bitmap.width,
            height = bitmap.height,
            fileSizeBytes = bytesWritten
        )
    }

    suspend fun saveToDocumentUri(
        context: Context,
        bitmap: Bitmap,
        config: ExportConfig,
        targetUri: Uri,
        displayName: String
    ): ExportedItem = withContext(Dispatchers.IO) {
        val counting = CountingOutputStream()
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            val tee = TeeOutputStream(out, counting)
            CustomImageEncoders.encode(
                bitmap = bitmap,
                format = config.format,
                quality = config.quality,
                flattenColorArgb = config.flattenColorArgb.toInt(),
                outputStream = tee,
                pdfPageSize = config.pdfPageSize
            )
        } ?: throw IllegalStateException(context.getString(R.string.err_location_write))

        ExportedItem(
            uri = targetUri,
            displayName = displayName,
            formatLabel = config.format.displayName,
            width = bitmap.width,
            height = bitmap.height,
            fileSizeBytes = counting.count
        )
    }

    suspend fun prepareShareIntent(
        context: Context,
        bitmap: Bitmap,
        config: ExportConfig
    ): Intent = withContext(Dispatchers.IO) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // Clean old temp exports
        exportsDir.listFiles()?.forEach { file ->
            if (System.currentTimeMillis() - file.lastModified() > 30 * 60 * 1000L) {
                file.delete()
            }
        }
        val fileName = "pixelia_${System.currentTimeMillis()}.${config.format.extension}"
        val file = File(exportsDir, fileName)
        FileOutputStream(file).use { out ->
            CustomImageEncoders.encode(
                bitmap = bitmap,
                format = config.format,
                quality = config.quality,
                flattenColorArgb = config.flattenColorArgb.toInt(),
                outputStream = out,
                pdfPageSize = config.pdfPageSize
            )
        }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        Intent(Intent.ACTION_SEND).apply {
            type = config.format.mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun saveSvgToDownloads(
        context: Context,
        svgContent: String,
        prefix: String,
        width: Int,
        height: Int
    ): ExportedItem = withContext(Dispatchers.IO) {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pixelia" }
        val fileName = "${baseName}_vector_$timeStamp.svg"
        val bytes = svgContent.toByteArray(Charsets.UTF_8)

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "image/svg+xml")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MiniPixelia")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException(context.getString(R.string.err_svg_create_downloads))
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException(context.getString(R.string.err_svg_write))
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
            throw t
        }

        ExportedItem(
            uri = uri,
            displayName = fileName,
            formatLabel = "SVG",
            width = width,
            height = height,
            fileSizeBytes = bytes.size.toLong()
        )
    }

    suspend fun saveSvgToUri(
        context: Context,
        svgContent: String,
        targetUri: Uri,
        displayName: String,
        width: Int,
        height: Int
    ): ExportedItem = withContext(Dispatchers.IO) {
        val bytes = svgContent.toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(targetUri)?.use { it.write(bytes) }
            ?: throw IllegalStateException(context.getString(R.string.err_svg_save))
        ExportedItem(
            uri = targetUri,
            displayName = displayName,
            formatLabel = "SVG",
            width = width,
            height = height,
            fileSizeBytes = bytes.size.toLong()
        )
    }

    suspend fun prepareSvgShareIntent(
        context: Context,
        svgContent: String,
        prefix: String
    ): Intent = withContext(Dispatchers.IO) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseName = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pixelia" }
        val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.svg")
        FileOutputStream(file).use { it.write(svgContent.toByteArray(Charsets.UTF_8)) }

        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "image/svg+xml"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun saveMultiPdfToDownloads(
        context: Context,
        uris: List<Uri>,
        prefix: String,
        quality: Int,
        pageSize: PdfPageSize,
        flattenColorArgb: Int
    ): ExportedItem = withContext(Dispatchers.IO) {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val baseName = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pixelia" }
        val fileName = "${baseName}_${uris.size}p_$timeStamp.pdf"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MiniPixelia")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException(context.getString(R.string.err_pdf_create_downloads))
        val counting = CountingOutputStream()
        try {
            resolver.openOutputStream(uri)?.use { out ->
                val tee = TeeOutputStream(out, counting)
                CustomImageEncoders.encodeMultiPagePdf(
                    pageCount = uris.size,
                    quality = quality,
                    pageSize = pageSize,
                    flattenColorArgb = flattenColorArgb,
                    pageProvider = { idx ->
                        ImageDecoderUtil.loadFromUri(context, uris[idx]).bitmap
                    },
                    recycleAfterWrite = true,
                    out = tee
                )
            } ?: throw IllegalStateException(context.getString(R.string.err_pdf_write))
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (t: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
            throw t
        }
        ExportedItem(
            uri = uri,
            displayName = fileName,
            formatLabel = "PDF",
            width = 0,
            height = 0,
            fileSizeBytes = counting.count
        )
    }

    suspend fun saveMultiPdfToUri(
        context: Context,
        uris: List<Uri>,
        targetUri: Uri,
        displayName: String,
        quality: Int,
        pageSize: PdfPageSize,
        flattenColorArgb: Int
    ): ExportedItem = withContext(Dispatchers.IO) {
        val counting = CountingOutputStream()
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            val tee = TeeOutputStream(out, counting)
            CustomImageEncoders.encodeMultiPagePdf(
                pageCount = uris.size,
                quality = quality,
                pageSize = pageSize,
                flattenColorArgb = flattenColorArgb,
                pageProvider = { idx ->
                    ImageDecoderUtil.loadFromUri(context, uris[idx]).bitmap
                },
                recycleAfterWrite = true,
                out = tee
            )
        } ?: throw IllegalStateException(context.getString(R.string.err_pdf_write))
        ExportedItem(
            uri = targetUri,
            displayName = displayName,
            formatLabel = "PDF",
            width = 0,
            height = 0,
            fileSizeBytes = counting.count
        )
    }

    suspend fun prepareMultiPdfShareIntent(
        context: Context,
        uris: List<Uri>,
        prefix: String,
        quality: Int,
        pageSize: PdfPageSize,
        flattenColorArgb: Int
    ): Intent = withContext(Dispatchers.IO) {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseName = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "pixelia" }
        val file = File(exportsDir, "${baseName}_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { out ->
            CustomImageEncoders.encodeMultiPagePdf(
                pageCount = uris.size,
                quality = quality,
                pageSize = pageSize,
                flattenColorArgb = flattenColorArgb,
                pageProvider = { idx ->
                    ImageDecoderUtil.loadFromUri(context, uris[idx]).bitmap
                },
                recycleAfterWrite = true,
                out = out
            )
        }
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun suggestFileName(originalName: String, format: OutputFormat): String {
        val stem = originalName.substringBeforeLast('.').ifBlank { "pixelia" }
        return "${stem}_pixelia.${format.extension}"
    }

    private class CountingOutputStream : OutputStream() {
        var count: Long = 0L
            private set

        override fun write(b: Int) {
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            count += len
        }
    }

    private class TeeOutputStream(
        private val first: OutputStream,
        private val second: OutputStream
    ) : OutputStream() {
        override fun write(b: Int) {
            first.write(b)
            second.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            first.write(b, off, len)
            second.write(b, off, len)
        }

        override fun flush() {
            first.flush()
            second.flush()
        }
    }
}
