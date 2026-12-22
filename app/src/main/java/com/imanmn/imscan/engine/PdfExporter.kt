package com.imanmn.imscan.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.imanmn.imscan.data.ExportQuality
import com.imanmn.imscan.data.PaperSize
import com.imanmn.imscan.data.ScannedDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

data class ExportResult(
    val success: Boolean,
    val displayLocation: String,
    val shareUri: Uri? = null,
    val mimeType: String = "application/pdf",
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

object PdfExporter {

    suspend fun exportToPdf(
        context: Context,
        document: ScannedDocument,
        paperSize: PaperSize,
        quality: ExportQuality,
        withMargin: Boolean,
        saveToDeviceStorage: Boolean
    ): ExportResult = withContext(Dispatchers.IO) {
        runCatching {
            val pdf = PdfDocument()
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val safeName = sanitizeFilename(document.title) + ".pdf"

            document.pages.forEachIndexed { index, page ->
                val rawBmp = decodeScaledBitmap(page.processedPath, quality.maxDim) ?: return@forEachIndexed

                val pageWidth: Int
                val pageHeight: Int
                if (paperSize == PaperSize.FIT) {
                    // Preserve aspect ratio normalized to A4 width (595pt)
                    pageWidth = 595
                    pageHeight = (595f * rawBmp.height / rawBmp.width.coerceAtLeast(1)).roundToInt().coerceIn(200, 1400)
                } else {
                    val isLandscape = rawBmp.width > rawBmp.height
                    pageWidth = if (isLandscape) paperSize.heightPt else paperSize.widthPt
                    pageHeight = if (isLandscape) paperSize.widthPt else paperSize.heightPt
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                val pdfPage = pdf.startPage(pageInfo)
                val canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)

                val margin = if (withMargin) 24 else 0
                val availW = (pageWidth - margin * 2).coerceAtLeast(1)
                val availH = (pageHeight - margin * 2).coerceAtLeast(1)

                val scale = min(availW.toFloat() / rawBmp.width, availH.toFloat() / rawBmp.height)
                val drawW = (rawBmp.width * scale).roundToInt()
                val drawH = (rawBmp.height * scale).roundToInt()
                val left = margin + (availW - drawW) / 2
                val top = margin + (availH - drawH) / 2

                canvas.drawBitmap(rawBmp, null, Rect(left, top, left + drawW, top + drawH), paint)
                pdf.finishPage(pdfPage)
                rawBmp.recycle()
            }

            // Always write a shareable copy in cache/exports
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val cacheFile = File(exportDir, safeName)
            FileOutputStream(cacheFile).use { out ->
                pdf.writeTo(out)
            }
            pdf.close()

            val fileSize = cacheFile.length()
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                cacheFile
            )

            var locationLabel = "Siap dibagikan ($safeName)"
            if (saveToDeviceStorage) {
                locationLabel = savePdfToDownloadsOrDocuments(context, cacheFile, safeName)
            }

            ExportResult(
                success = true,
                displayLocation = locationLabel,
                shareUri = shareUri,
                mimeType = "application/pdf",
                fileSizeBytes = fileSize
            )
        }.getOrElse { err ->
            ExportResult(
                success = false,
                displayLocation = "",
                errorMessage = err.localizedMessage ?: "Gagal membuat file PDF"
            )
        }
    }

    private fun savePdfToDownloadsOrDocuments(context: Context, sourceFile: File, fileName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/ImScan")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
                ?: throw IllegalStateException("Tidak dapat mengakses penyimpanan Dokumen")
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Documents/ImScan/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "ImScan")
            dir.mkdirs()
            val dest = File(dir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            return "Documents/ImScan/$fileName"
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

    fun sanitizeFilename(name: String): String {
        val cleaned = name.trim().replace(Regex("[^a-zA-Z0-9\\-_ ]"), "").replace(Regex("\\s+"), "_")
        return cleaned.ifBlank { "ImScan_Dokumen" }.take(60)
    }
}
