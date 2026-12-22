package com.imanmn.imscan.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class DocumentRepository(private val context: Context) {

    private val docsRoot: File
        get() = File(context.filesDir, "documents").apply { mkdirs() }

    private val indexFile: File
        get() = File(docsRoot, "index.json")

    fun getDocumentDir(docId: String): File =
        File(docsRoot, docId).apply { mkdirs() }

    fun getCaptureCacheDir(): File =
        File(context.cacheDir, "captures").apply { mkdirs() }

    fun getExportCacheDir(): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun loadAllDocuments(): List<ScannedDocument> = withContext(Dispatchers.IO) {
        if (!indexFile.exists()) return@withContext emptyList()
        runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pagesArr = obj.optJSONArray("pages") ?: JSONArray()
                    val pages = buildList {
                        for (j in 0 until pagesArr.length()) {
                            val p = pagesArr.getJSONObject(j)
                            val c = p.optJSONObject("corners")
                            val corners = if (c != null) {
                                QuadCorners(
                                    topLeft = NormalizedPoint(c.optDouble("tlx", 0.06).toFloat(), c.optDouble("tly", 0.06).toFloat()),
                                    topRight = NormalizedPoint(c.optDouble("trx", 0.94).toFloat(), c.optDouble("try", 0.06).toFloat()),
                                    bottomRight = NormalizedPoint(c.optDouble("brx", 0.94).toFloat(), c.optDouble("bry", 0.94).toFloat()),
                                    bottomLeft = NormalizedPoint(c.optDouble("blx", 0.06).toFloat(), c.optDouble("bly", 0.94).toFloat())
                                )
                            } else QuadCorners()

                            val ep = p.optJSONObject("params")
                            val params = if (ep != null) {
                                EnhancementParams(
                                    preset = EnhancementPreset.fromId(ep.optString("preset", "auto_clear")),
                                    brightness = ep.optDouble("brightness", 0.0).toFloat(),
                                    contrast = ep.optDouble("contrast", 12.0).toFloat(),
                                    sharpness = ep.optDouble("sharpness", 65.0).toFloat(),
                                    shadowRemoval = ep.optDouble("shadowRemoval", 75.0).toFloat()
                                )
                            } else EnhancementParams()

                            val processedPath = p.getString("processedPath")
                            if (File(processedPath).exists()) {
                                add(
                                    ScannedPage(
                                        id = p.getString("id"),
                                        originalPath = p.getString("originalPath"),
                                        processedPath = processedPath,
                                        corners = corners,
                                        rotationDegrees = p.optInt("rotationDegrees", 0),
                                        params = params,
                                        widthPx = p.optInt("widthPx", 0),
                                        heightPx = p.optInt("heightPx", 0),
                                        createdAt = p.optLong("createdAt", System.currentTimeMillis())
                                    )
                                )
                            }
                        }
                    }
                    if (pages.isNotEmpty()) {
                        add(
                            ScannedDocument(
                                id = obj.getString("id"),
                                title = obj.getString("title"),
                                tag = DocumentTag.fromId(obj.optString("tag", "archive")),
                                pages = pages,
                                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                            )
                        )
                    }
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    suspend fun saveAllDocuments(docs: List<ScannedDocument>) = withContext(Dispatchers.IO) {
        val arr = JSONArray()
        docs.forEach { doc ->
            val obj = JSONObject().apply {
                put("id", doc.id)
                put("title", doc.title)
                put("tag", doc.tag.id)
                put("createdAt", doc.createdAt)
                put("updatedAt", doc.updatedAt)
                val pagesArr = JSONArray()
                doc.pages.forEach { page ->
                    pagesArr.put(
                        JSONObject().apply {
                            put("id", page.id)
                            put("originalPath", page.originalPath)
                            put("processedPath", page.processedPath)
                            put("rotationDegrees", page.rotationDegrees)
                            put("widthPx", page.widthPx)
                            put("heightPx", page.heightPx)
                            put("createdAt", page.createdAt)
                            put("corners", JSONObject().apply {
                                put("tlx", page.corners.topLeft.x.toDouble())
                                put("tly", page.corners.topLeft.y.toDouble())
                                put("trx", page.corners.topRight.x.toDouble())
                                put("try", page.corners.topRight.y.toDouble())
                                put("brx", page.corners.bottomRight.x.toDouble())
                                put("bry", page.corners.bottomRight.y.toDouble())
                                put("blx", page.corners.bottomLeft.x.toDouble())
                                put("bly", page.corners.bottomLeft.y.toDouble())
                            })
                            put("params", JSONObject().apply {
                                put("preset", page.params.preset.id)
                                put("brightness", page.params.brightness.toDouble())
                                put("contrast", page.params.contrast.toDouble())
                                put("sharpness", page.params.sharpness.toDouble())
                                put("shadowRemoval", page.params.shadowRemoval.toDouble())
                            })
                        }
                    )
                }
                put("pages", pagesArr)
            }
            arr.put(obj)
        }
        val tmp = File(docsRoot, "index.json.tmp")
        tmp.writeText(arr.toString(2), Charsets.UTF_8)
        tmp.renameTo(indexFile)
    }

    suspend fun deleteDocumentFiles(docId: String) = withContext(Dispatchers.IO) {
        File(docsRoot, docId).deleteRecursively()
    }

    suspend fun saveBitmapToFile(bitmap: Bitmap, destFile: File, quality: Int = 94): File =
        withContext(Dispatchers.IO) {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            destFile
        }

    /**
     * Decodes a Bitmap from a Uri or File while honoring EXIF orientation and safely downsampling
     * very large camera images (e.g., 48MP/50MP) to a crisp, memory-safe working resolution (<= 2480px).
     */
    suspend fun loadOrientedBitmapFromUri(uri: Uri, maxDimension: Int = 2480): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val rotation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    readExifRotation(ExifInterface(stream))
                } ?: 0

                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@runCatching null

                applyRotationAndScale(raw, rotation, maxDimension)
            }.getOrNull()
        }

    suspend fun loadOrientedBitmapFromFile(file: File, maxDimension: Int = 2480): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) return@runCatching null
                val rotation = runCatching { readExifRotation(ExifInterface(file.absolutePath)) }.getOrDefault(0)
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
                val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
                applyRotationAndScale(raw, rotation, maxDimension)
            }.getOrNull()
        }

    private fun readExifRotation(exif: ExifInterface): Int =
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val maxSide = maxOf(width, height)
        while (maxSide / (inSampleSize * 2) >= maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyRotationAndScale(bitmap: Bitmap, rotation: Int, maxDimension: Int): Bitmap {
        val currentMax = maxOf(bitmap.width, bitmap.height)
        val scale = if (currentMax > maxDimension) maxDimension.toFloat() / currentMax else 1f
        if (rotation == 0 && scale >= 0.99f) return bitmap

        val matrix = Matrix().apply {
            if (rotation != 0) postRotate(rotation.toFloat())
            if (scale < 0.99f) postScale(scale, scale)
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed != bitmap) bitmap.recycle()
        return transformed
    }
}
