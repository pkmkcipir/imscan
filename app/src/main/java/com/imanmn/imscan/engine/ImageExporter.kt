package com.imanmn.imscan.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.imanmn.imscan.data.ExportQuality
import com.imanmn.imscan.data.ImageExportFormat
import com.imanmn.imscan.data.ScannedDocument
import com.imanmn.imscan.data.ScannedPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ImageExporter {

    suspend fun exportPagesAsImages(
        context: Context,
        document: ScannedDocument,
        pagesToExport: List<ScannedPage>,
        format: ImageExportFormat,
        quality: ExportQuality,
        saveToGallery: Boolean
    ): ExportResult = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = PdfExporter.sanitizeFilename(document.title)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            var totalBytes = 0L
            var firstShareUri: Uri? = null

            val compressFormat = when (format) {
                ImageExportFormat.JPG -> Bitmap.CompressFormat.JPEG
                ImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
            }

            pagesToExport.forEachIndexed { idx, page ->
                val bmp = decodeScaledBitmap(page.processedPath, quality.maxDim) ?: return@forEachIndexed
                val suffix = if (pagesToExport.size > 1) "_hal${idx + 1}" else ""
                val fileName = "$baseName$suffix.${format.ext}"
                val cacheFile = File(exportDir, fileName)

                FileOutputStream(cacheFile).use { out ->
                    bmp.compress(compressFormat, quality.jpegQuality, out)
                }
                bmp.recycle()

                totalBytes += cacheFile.length()
                if (firstShareUri == null) {
                    firstShareUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        cacheFile
                    )
                }

                if (saveToGallery) {
                    saveImageToPictures(context, cacheFile, fileName, format.mimeType)
                }
            }

            val label = if (saveToGallery) {
                if (pagesToExport.size == 1) "Pictures/ImScan/$baseName.${format.ext}"
                else "${pagesToExport.size} gambar disimpan ke Pictures/ImScan/"
            } else {
                "Siap dibagikan (${pagesToExport.size} gambar ${format.ext.uppercase()})"
            }

            ExportResult(
                success = true,
                displayLocation = label,
                shareUri = firstShareUri,
                mimeType = format.mimeType,
                fileSizeBytes = totalBytes
            )
        }.getOrElse { err ->
            ExportResult(
                success = false,
                displayLocation = "",
                errorMessage = err.localizedMessage ?: "Gagal mengekspor gambar"
            )
        }
    }

    private fun saveImageToPictures(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ImScan")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Tidak dapat mengakses Galeri")
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ImScan")
            dir.mkdirs()
            sourceFile.copyTo(File(dir, fileName), overwrite = true)
        }
    }

    private fun decodeScaledBitmap(path: String, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide / (sample * 2) >= maxDim) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }
}
