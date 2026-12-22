package com.imanmn.imscan.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imanmn.imscan.data.DocumentRepository
import com.imanmn.imscan.data.DocumentTag
import com.imanmn.imscan.data.EnhancementParams
import com.imanmn.imscan.data.EnhancementPreset
import com.imanmn.imscan.data.ExportQuality
import com.imanmn.imscan.data.ImageExportFormat
import com.imanmn.imscan.data.PaperSize
import com.imanmn.imscan.data.QuadCorners
import com.imanmn.imscan.data.ScannedDocument
import com.imanmn.imscan.data.ScannedPage
import com.imanmn.imscan.engine.DocumentEnhancer
import com.imanmn.imscan.engine.EdgeDetector
import com.imanmn.imscan.engine.ExportResult
import com.imanmn.imscan.engine.ImageExporter
import com.imanmn.imscan.engine.PdfExporter
import com.imanmn.imscan.engine.PerspectiveTransformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface AppScreen {
    data object Home : AppScreen
    data object Camera : AppScreen
    data object Crop : AppScreen
    data object Enhance : AppScreen
    data class DocumentDetail(val documentId: String) : AppScreen
}

data class PendingScanItem(
    val sourceFilePath: String,
    val corners: QuadCorners = QuadCorners(),
    val rotationDegrees: Int = 0,
    val params: EnhancementParams = EnhancementParams()
)

data class ScannerUiState(
    val screen: AppScreen = AppScreen.Home,
    val documents: List<ScannedDocument> = emptyList(),
    val searchQuery: String = "",
    val selectedTag: DocumentTag = DocumentTag.ALL,
    val isGridMode: Boolean = true,

    // Active editing / scanning session
    val targetDocumentId: String? = null, // null = creating new doc; non-null = appending to existing doc
    val editingPageId: String? = null,    // non-null when re-editing an existing page
    val pendingQueue: List<PendingScanItem> = emptyList(),
    val currentPendingIndex: Int = 0,

    // Bitmaps for Crop & Enhance screens
    val cropSourceBitmap: Bitmap? = null,
    val cropCorners: QuadCorners = QuadCorners(),
    val cropRotation: Int = 0,

    val warpedBaseBitmap: Bitmap? = null,
    val enhancedPreviewBitmap: Bitmap? = null,
    val enhancementParams: EnhancementParams = EnhancementParams(),

    val isProcessing: Boolean = false,
    val processingMessage: String = "",
    val snackbarMessage: String? = null,
    val lastExportResult: ExportResult? = null
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DocumentRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private var previewJob: Job? = null

    init {
        viewModelScope.launch {
            val loaded = repository.loadAllDocuments()
            _uiState.update { it.copy(documents = loaded) }
        }
    }

    fun getCaptureCacheDir(): File = repository.getCaptureCacheDir()

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSelectedTag(tag: DocumentTag) {
        _uiState.update { it.copy(selectedTag = tag) }
    }

    fun toggleGridMode() {
        _uiState.update { it.copy(isGridMode = !it.isGridMode) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearExportResult() {
        _uiState.update { it.copy(lastExportResult = null) }
    }

    fun navigateHome() {
        _uiState.update {
            it.copy(
                screen = AppScreen.Home,
                targetDocumentId = null,
                editingPageId = null,
                pendingQueue = emptyList(),
                currentPendingIndex = 0,
                cropSourceBitmap = null,
                warpedBaseBitmap = null,
                enhancedPreviewBitmap = null
            )
        }
    }

    fun openDocument(docId: String) {
        _uiState.update {
            it.copy(
                screen = AppScreen.DocumentDetail(docId),
                targetDocumentId = null,
                editingPageId = null
            )
        }
    }

    fun openCamera(appendToDocumentId: String? = null) {
        _uiState.update {
            it.copy(
                screen = AppScreen.Camera,
                targetDocumentId = appendToDocumentId,
                editingPageId = null,
                pendingQueue = emptyList(),
                currentPendingIndex = 0
            )
        }
    }

    /**
     * Called when the user imports 1 or multiple images from the Gallery / Photo Picker.
     */
    fun importImagesFromUris(uris: List<Uri>, appendToDocumentId: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Menyiapkan ${uris.size} gambar...",
                    targetDocumentId = appendToDocumentId,
                    editingPageId = null
                )
            }
            val items = mutableListOf<PendingScanItem>()
            val cacheDir = repository.getCaptureCacheDir()
            uris.forEachIndexed { idx, uri ->
                val bmp = repository.loadOrientedBitmapFromUri(uri, maxDimension = 2200)
                if (bmp != null) {
                    val file = File(cacheDir, "import_${System.currentTimeMillis()}_$idx.jpg")
                    repository.saveBitmapToFile(bmp, file, 94)
                    val detected = withContext(Dispatchers.Default) {
                        EdgeDetector.detectDocumentCorners(bmp)
                    }
                    bmp.recycle()
                    items.add(PendingScanItem(sourceFilePath = file.absolutePath, corners = detected))
                }
            }
            if (items.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        snackbarMessage = "Gambar tidak dapat dibaca"
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    pendingQueue = items,
                    currentPendingIndex = 0,
                    isProcessing = false
                )
            }
            loadPendingItemIntoCrop(0)
        }
    }

    /**
     * Called when the camera captures one photo in Single or Batch mode.
     */
    fun onCameraCaptured(file: File, autoProceedToCrop: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingMessage = "Mendeteksi tepi dokumen...") }
            val bmp = repository.loadOrientedBitmapFromFile(file, maxDimension = 2200)
            if (bmp == null) {
                _uiState.update { it.copy(isProcessing = false, snackbarMessage = "Gagal membaca hasil foto") }
                return@launch
            }
            // Rewrite oriented copy so EXIF rotation is baked in cleanly
            repository.saveBitmapToFile(bmp, file, 94)
            val detected = withContext(Dispatchers.Default) {
                EdgeDetector.detectDocumentCorners(bmp)
            }
            bmp.recycle()

            val updatedQueue = _uiState.value.pendingQueue + PendingScanItem(
                sourceFilePath = file.absolutePath,
                corners = detected
            )
            _uiState.update {
                it.copy(
                    pendingQueue = updatedQueue,
                    isProcessing = false
                )
            }
            if (autoProceedToCrop) {
                loadPendingItemIntoCrop(0)
            }
        }
    }

    fun proceedBatchToCrop() {
        if (_uiState.value.pendingQueue.isNotEmpty()) {
            loadPendingItemIntoCrop(0)
        }
    }

    fun reEditExistingPage(docId: String, page: ScannedPage) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    targetDocumentId = docId,
                    editingPageId = page.id,
                    pendingQueue = listOf(
                        PendingScanItem(
                            sourceFilePath = page.originalPath,
                            corners = page.corners,
                            rotationDegrees = page.rotationDegrees,
                            params = page.params
                        )
                    ),
                    currentPendingIndex = 0
                )
            }
            loadPendingItemIntoCrop(0)
        }
    }

    private fun loadPendingItemIntoCrop(index: Int) {
        val queue = _uiState.value.pendingQueue
        if (index !in queue.indices) return
        val item = queue[index]
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingMessage = "Memuat pratinjau...") }
            val bmp = repository.loadOrientedBitmapFromFile(File(item.sourceFilePath), maxDimension = 1800)
            if (bmp == null) {
                _uiState.update { it.copy(isProcessing = false, snackbarMessage = "File sumber tidak ditemukan") }
                return@launch
            }
            val rotated = withContext(Dispatchers.Default) {
                PerspectiveTransformer.rotateBitmap(bmp, item.rotationDegrees)
            }
            if (rotated != bmp) bmp.recycle()

            _uiState.update {
                it.copy(
                    screen = AppScreen.Crop,
                    currentPendingIndex = index,
                    cropSourceBitmap = rotated,
                    cropCorners = item.corners,
                    cropRotation = item.rotationDegrees,
                    enhancementParams = item.params,
                    isProcessing = false
                )
            }
        }
    }

    fun updateCropCorners(corners: QuadCorners) {
        _uiState.update { it.copy(cropCorners = corners) }
    }

    fun autoDetectCropCorners() {
        val src = _uiState.value.cropSourceBitmap ?: return
        viewModelScope.launch {
            val detected = withContext(Dispatchers.Default) {
                EdgeDetector.detectDocumentCorners(src)
            }
            _uiState.update { it.copy(cropCorners = detected) }
        }
    }

    fun setFullCropCorners() {
        _uiState.update { it.copy(cropCorners = QuadCorners.FULL) }
    }

    fun rotateCropImage90() {
        val src = _uiState.value.cropSourceBitmap ?: return
        viewModelScope.launch {
            val rotated = withContext(Dispatchers.Default) {
                PerspectiveTransformer.rotateBitmap(src, 90)
            }
            val detected = withContext(Dispatchers.Default) {
                EdgeDetector.detectDocumentCorners(rotated)
            }
            _uiState.update {
                it.copy(
                    cropSourceBitmap = rotated,
                    cropRotation = (it.cropRotation + 90) % 360,
                    cropCorners = detected
                )
            }
        }
    }

    /**
     * Warps the cropped quadrilateral into a straight rectangular sheet and opens Enhance studio.
     */
    fun confirmCropAndOpenEnhance() {
        val src = _uiState.value.cropSourceBitmap ?: return
        val corners = _uiState.value.cropCorners
        val params = _uiState.value.enhancementParams
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    processingMessage = "Meluruskan perspektif & menjernihkan..."
                )
            }
            val warped = withContext(Dispatchers.Default) {
                PerspectiveTransformer.warpPerspective(src, corners, maxOutputDimension = 1800)
            }
            val enhanced = withContext(Dispatchers.Default) {
                DocumentEnhancer.enhance(warped, params)
            }
            _uiState.update {
                it.copy(
                    screen = AppScreen.Enhance,
                    warpedBaseBitmap = warped,
                    enhancedPreviewBitmap = enhanced,
                    isProcessing = false
                )
            }
        }
    }

    fun backToCropFromEnhance() {
        _uiState.update { it.copy(screen = AppScreen.Crop) }
    }

    fun selectEnhancementPreset(preset: EnhancementPreset) {
        val defaults = when (preset) {
            EnhancementPreset.AUTO_CLEAR -> EnhancementParams(preset, 0f, 12f, 65f, 75f)
            EnhancementPreset.CRISP_BW -> EnhancementParams(preset, 4f, 20f, 40f, 85f)
            EnhancementPreset.GRAYSCALE_PRINT -> EnhancementParams(preset, 0f, 14f, 60f, 70f)
            EnhancementPreset.VIVID_COLOR -> EnhancementParams(preset, 2f, 10f, 50f, 55f)
            EnhancementPreset.ORIGINAL -> EnhancementParams(preset, 0f, 0f, 15f, 0f)
        }
        updateEnhancementParams(defaults, debounceMs = 0L)
    }

    fun updateEnhancementParams(params: EnhancementParams, debounceMs: Long = 110L) {
        _uiState.update { it.copy(enhancementParams = params) }
        val base = _uiState.value.warpedBaseBitmap ?: return
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val result = withContext(Dispatchers.Default) {
                DocumentEnhancer.enhance(base, params)
            }
            _uiState.update { it.copy(enhancedPreviewBitmap = result) }
        }
    }

    /**
     * Saves the currently enhanced page at full resolution and advances to the next pending item
     * (if batch/multi-import) or opens the Document Detail screen.
     */
    fun saveCurrentEnhancedPage() {
        val state = _uiState.value
        val item = state.pendingQueue.getOrNull(state.currentPendingIndex) ?: return
        val enhancedBmp = state.enhancedPreviewBitmap ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingMessage = "Menyimpan halaman jernih...") }

            val existingDocId = state.targetDocumentId
            val docId = existingDocId ?: UUID.randomUUID().toString()
            val docDir = repository.getDocumentDir(docId)
            val pageId = state.editingPageId ?: UUID.randomUUID().toString()

            // Persist original copy inside document directory if not already there
            val origDest = File(docDir, "${pageId}_orig.jpg")
            val srcFile = File(item.sourceFilePath)
            if (srcFile.absolutePath != origDest.absolutePath && srcFile.exists()) {
                withContext(Dispatchers.IO) { srcFile.copyTo(origDest, overwrite = true) }
            }

            // Save processed crisp image
            val procDest = File(docDir, "${pageId}_scan.jpg")
            repository.saveBitmapToFile(enhancedBmp, procDest, quality = 94)

            val newPage = ScannedPage(
                id = pageId,
                originalPath = origDest.absolutePath,
                processedPath = procDest.absolutePath,
                corners = state.cropCorners,
                rotationDegrees = state.cropRotation,
                params = state.enhancementParams,
                widthPx = enhancedBmp.width,
                heightPx = enhancedBmp.height,
                createdAt = System.currentTimeMillis()
            )

            val updatedDocs = state.documents.toMutableList()
            val existingIdx = updatedDocs.indexOfFirst { it.id == docId }
            val now = System.currentTimeMillis()

            if (existingIdx >= 0) {
                val doc = updatedDocs[existingIdx]
                val updatedPages = if (state.editingPageId != null) {
                    doc.pages.map { if (it.id == pageId) newPage else it }
                } else {
                    doc.pages + newPage
                }
                updatedDocs[existingIdx] = doc.copy(pages = updatedPages, updatedAt = now)
            } else {
                val dateTitle = SimpleDateFormat("dd MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(now))
                updatedDocs.add(
                    0,
                    ScannedDocument(
                        id = docId,
                        title = "Pindaian $dateTitle",
                        tag = DocumentTag.ARCHIVE,
                        pages = listOf(newPage),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            repository.saveAllDocuments(updatedDocs)

            val nextIndex = state.currentPendingIndex + 1
            if (nextIndex < state.pendingQueue.size) {
                _uiState.update {
                    it.copy(
                        documents = updatedDocs,
                        targetDocumentId = docId,
                        editingPageId = null,
                        isProcessing = false
                    )
                }
                loadPendingItemIntoCrop(nextIndex)
            } else {
                _uiState.update {
                    it.copy(
                        documents = updatedDocs,
                        screen = AppScreen.DocumentDetail(docId),
                        targetDocumentId = null,
                        editingPageId = null,
                        pendingQueue = emptyList(),
                        currentPendingIndex = 0,
                        cropSourceBitmap = null,
                        warpedBaseBitmap = null,
                        enhancedPreviewBitmap = null,
                        isProcessing = false,
                        snackbarMessage = "Halaman berhasil dijernihkan & disimpan"
                    )
                }
            }
        }
    }

    fun renameDocument(docId: String, newTitle: String, newTag: DocumentTag) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val updated = _uiState.value.documents.map {
                if (it.id == docId) it.copy(title = trimmed, tag = newTag, updatedAt = System.currentTimeMillis())
                else it
            }
            repository.saveAllDocuments(updated)
            _uiState.update { it.copy(documents = updated, snackbarMessage = "Informasi dokumen diperbarui") }
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            repository.deleteDocumentFiles(docId)
            val updated = _uiState.value.documents.filterNot { it.id == docId }
            repository.saveAllDocuments(updated)
            _uiState.update {
                it.copy(
                    documents = updated,
                    screen = AppScreen.Home,
                    snackbarMessage = "Dokumen dihapus"
                )
            }
        }
    }

    fun deletePage(docId: String, pageId: String) {
        viewModelScope.launch {
            val doc = _uiState.value.documents.firstOrNull { it.id == docId } ?: return@launch
            val remaining = doc.pages.filterNot { it.id == pageId }
            if (remaining.isEmpty()) {
                deleteDocument(docId)
                return@launch
            }
            val updated = _uiState.value.documents.map {
                if (it.id == docId) it.copy(pages = remaining, updatedAt = System.currentTimeMillis()) else it
            }
            repository.saveAllDocuments(updated)
            _uiState.update { it.copy(documents = updated, snackbarMessage = "Halaman dihapus") }
        }
    }

    fun movePage(docId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val doc = _uiState.value.documents.firstOrNull { it.id == docId } ?: return@launch
            if (fromIndex !in doc.pages.indices || toIndex !in doc.pages.indices) return@launch
            val list = doc.pages.toMutableList()
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            val updated = _uiState.value.documents.map {
                if (it.id == docId) it.copy(pages = list, updatedAt = System.currentTimeMillis()) else it
            }
            repository.saveAllDocuments(updated)
            _uiState.update { it.copy(documents = updated) }
        }
    }

    fun exportAsPdf(
        docId: String,
        paperSize: PaperSize,
        quality: ExportQuality,
        withMargin: Boolean,
        saveToDevice: Boolean,
        triggerShare: Boolean
    ) {
        val doc = _uiState.value.documents.firstOrNull { it.id == docId } ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingMessage = "Menyusun dokumen PDF...") }
            val result = PdfExporter.exportToPdf(
                context = getApplication(),
                document = doc,
                paperSize = paperSize,
                quality = quality,
                withMargin = withMargin,
                saveToDeviceStorage = saveToDevice
            )
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    lastExportResult = result,
                    snackbarMessage = if (result.success) "PDF tersimpan: ${result.displayLocation}" else result.errorMessage
                )
            }
            if (result.success && triggerShare && result.shareUri != null) {
                launchShareIntent(result.shareUri, result.mimeType, doc.title)
            }
        }
    }

    fun exportAsImages(
        docId: String,
        pageIndexOnly: Int?, // null = all pages
        format: ImageExportFormat,
        quality: ExportQuality,
        saveToGallery: Boolean,
        triggerShare: Boolean
    ) {
        val doc = _uiState.value.documents.firstOrNull { it.id == docId } ?: return
        val pages = if (pageIndexOnly != null && pageIndexOnly in doc.pages.indices) {
            listOf(doc.pages[pageIndexOnly])
        } else {
            doc.pages
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, processingMessage = "Mengekspor ${pages.size} gambar ${format.ext.uppercase()}...") }
            val result = ImageExporter.exportPagesAsImages(
                context = getApplication(),
                document = doc,
                pagesToExport = pages,
                format = format,
                quality = quality,
                saveToGallery = saveToGallery
            )
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    lastExportResult = result,
                    snackbarMessage = if (result.success) result.displayLocation else result.errorMessage
                )
            }
            if (result.success && triggerShare && result.shareUri != null) {
                launchShareIntent(result.shareUri, result.mimeType, doc.title)
            }
        }
    }

    private fun launchShareIntent(uri: Uri, mimeType: String, title: String) {
        val context = getApplication<Application>().applicationContext
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan $title").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
