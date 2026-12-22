package com.imanmn.imscan.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.imanmn.imscan.ui.components.ProcessingOverlay
import com.imanmn.imscan.ui.screens.CameraScreen
import com.imanmn.imscan.ui.screens.CropScreen
import com.imanmn.imscan.ui.screens.DocumentDetailScreen
import com.imanmn.imscan.ui.screens.EnhanceScreen
import com.imanmn.imscan.ui.screens.HomeScreen
import com.imanmn.imscan.ui.theme.ImScanTheme
import com.imanmn.imscan.ui.theme.InkCarbon
import com.imanmn.imscan.ui.theme.PaperWhite
import com.imanmn.imscan.viewmodel.AppScreen
import com.imanmn.imscan.viewmodel.ScannerViewModel

@Composable
fun ImScanApp(viewModel: ScannerViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var importTargetDocId by remember { mutableStateOf<String?>(null) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importImagesFromUris(uris, appendToDocumentId = importTargetDocId)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val isDarkChromeScreen = state.screen is AppScreen.Camera ||
            state.screen is AppScreen.Crop ||
            state.screen is AppScreen.Enhance

    ImScanTheme(forceDarkStatusBar = isDarkChromeScreen) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = InkCarbon,
                            contentColor = PaperWhite
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            bottom = if (isDarkChromeScreen) innerPadding.calculateBottomPadding() else innerPadding.calculateBottomPadding() * 0f
                        )
                ) {
                    when (val screen = state.screen) {
                        AppScreen.Home -> {
                            HomeScreen(
                                state = state,
                                onSearchChange = viewModel::setSearchQuery,
                                onTagSelect = viewModel::setSelectedTag,
                                onToggleGrid = viewModel::toggleGridMode,
                                onOpenDocument = viewModel::openDocument,
                                onStartCamera = { viewModel.openCamera(null) },
                                onImportGallery = {
                                    importTargetDocId = null
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onDeleteDocument = viewModel::deleteDocument
                            )
                        }

                        AppScreen.Camera -> {
                            CameraScreen(
                                captureDir = viewModel.getCaptureCacheDir(),
                                batchCount = state.pendingQueue.size,
                                onClose = {
                                    val target = state.targetDocumentId
                                    if (target != null) viewModel.openDocument(target)
                                    else viewModel.navigateHome()
                                },
                                onPhotoCaptured = { file, autoProceed ->
                                    viewModel.onCameraCaptured(file, autoProceedToCrop = autoProceed)
                                },
                                onFinishBatch = viewModel::proceedBatchToCrop,
                                onOpenGallery = {
                                    importTargetDocId = state.targetDocumentId
                                    galleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )
                        }

                        AppScreen.Crop -> {
                            CropScreen(
                                bitmap = state.cropSourceBitmap,
                                corners = state.cropCorners,
                                queueProgress = if (state.pendingQueue.size > 1) {
                                    "${state.currentPendingIndex + 1} / ${state.pendingQueue.size}"
                                } else null,
                                onCornersChange = viewModel::updateCropCorners,
                                onAutoDetect = viewModel::autoDetectCropCorners,
                                onFullCrop = viewModel::setFullCropCorners,
                                onRotate90 = viewModel::rotateCropImage90,
                                onBack = {
                                    val target = state.targetDocumentId
                                    if (target != null) viewModel.openDocument(target)
                                    else viewModel.navigateHome()
                                },
                                onConfirm = viewModel::confirmCropAndOpenEnhance
                            )
                        }

                        AppScreen.Enhance -> {
                            EnhanceScreen(
                                originalWarpedBitmap = state.warpedBaseBitmap,
                                enhancedBitmap = state.enhancedPreviewBitmap,
                                params = state.enhancementParams,
                                queueProgress = if (state.pendingQueue.size > 1) {
                                    "${state.currentPendingIndex + 1} / ${state.pendingQueue.size}"
                                } else null,
                                onSelectPreset = viewModel::selectEnhancementPreset,
                                onUpdateParams = { viewModel.updateEnhancementParams(it) },
                                onBack = viewModel::backToCropFromEnhance,
                                onSave = viewModel::saveCurrentEnhancedPage
                            )
                        }

                        is AppScreen.DocumentDetail -> {
                            val doc = state.documents.firstOrNull { it.id == screen.documentId }
                            if (doc != null) {
                                DocumentDetailScreen(
                                    document = doc,
                                    onBack = viewModel::navigateHome,
                                    onAddFromCamera = { viewModel.openCamera(doc.id) },
                                    onAddFromGallery = {
                                        importTargetDocId = doc.id
                                        galleryPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onReEditPage = { page -> viewModel.reEditExistingPage(doc.id, page) },
                                    onDeletePage = { pageId -> viewModel.deletePage(doc.id, pageId) },
                                    onMovePage = { from, to -> viewModel.movePage(doc.id, from, to) },
                                    onRenameDocument = { title, tag -> viewModel.renameDocument(doc.id, title, tag) },
                                    onDeleteDocument = { viewModel.deleteDocument(doc.id) },
                                    onExportPdf = { paperSize, quality, margin, saveDevice, share ->
                                        viewModel.exportAsPdf(doc.id, paperSize, quality, margin, saveDevice, share)
                                    },
                                    onExportImages = { pageIdx, format, quality, saveGallery, share ->
                                        viewModel.exportAsImages(doc.id, pageIdx, format, quality, saveGallery, share)
                                    }
                                )
                            } else {
                                LaunchedEffect(Unit) { viewModel.navigateHome() }
                            }
                        }
                    }
                }
            }

            if (state.isProcessing) {
                ProcessingOverlay(message = state.processingMessage)
            }
        }
    }
}
