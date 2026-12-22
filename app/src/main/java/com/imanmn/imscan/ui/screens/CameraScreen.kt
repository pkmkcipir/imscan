package com.imanmn.imscan.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOff
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.imanmn.imscan.ui.theme.ArchivalVermilion
import com.imanmn.imscan.ui.theme.CameraBlack
import com.imanmn.imscan.ui.theme.CameraControlSurface
import com.imanmn.imscan.ui.theme.MonoBadgeStyle
import com.imanmn.imscan.ui.theme.PaperWhite
import java.io.File

@Composable
fun CameraScreen(
    captureDir: File,
    batchCount: Int,
    onClose: () -> Unit,
    onPhotoCaptured: (File, Boolean) -> Unit,
    onFinishBatch: () -> Unit,
    onOpenGallery: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var showGrid by remember { mutableStateOf(true) }
    var isBatchMode by remember { mutableStateOf(false) }
    var isCapturing by remember { mutableStateOf(false) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CameraBlack)
            .statusBarsPadding()
    ) {
        // Top Precision HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Outlined.Close, contentDescription = "Tutup kamera", tint = PaperWhite)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Single vs Batch Mode toggle
                Surface(
                    onClick = { isBatchMode = !isBatchMode },
                    shape = RoundedCornerShape(6.dp),
                    color = if (isBatchMode) ArchivalVermilion else CameraControlSurface,
                    border = BorderStroke(1.dp, if (isBatchMode) ArchivalVermilion else Color(0xFF3A3834))
                ) {
                    Text(
                        text = if (isBatchMode) "MODE BATCH" else "1 HALAMAN",
                        style = MonoBadgeStyle,
                        color = PaperWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                // Grid toggle
                IconButton(onClick = { showGrid = !showGrid }) {
                    Icon(
                        imageVector = if (showGrid) Icons.Outlined.GridOn else Icons.Outlined.GridOff,
                        contentDescription = "Grid",
                        tint = if (showGrid) PaperWhite else Color(0xFF8C867C)
                    )
                }

                // Flash toggle
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                            else -> ImageCapture.FLASH_MODE_AUTO
                        }
                    }
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            ImageCapture.FLASH_MODE_ON -> Icons.Outlined.FlashOn
                            ImageCapture.FLASH_MODE_OFF -> Icons.Outlined.FlashOff
                            else -> Icons.Outlined.FlashAuto
                        },
                        contentDescription = "Flash",
                        tint = PaperWhite
                    )
                }
            }
        }

        // Camera Viewfinder Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
        ) {
            if (hasPermission) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FIT_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val provider = cameraProviderFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.setSurfaceProvider(previewView.surfaceProvider)
                            }
                            runCatching {
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Hairline framing guides & subtle A4 corner brackets
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (showGrid) {
                        val gridColor = Color(0x45FFFFFF)
                        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1f)
                        drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), strokeWidth = 1f)
                        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1f)
                        drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), strokeWidth = 1f)
                    }

                    // Corner L-brackets for document framing
                    val padX = w * 0.08f
                    val padY = h * 0.09f
                    val arm = 26.dp.toPx()
                    val stroke = 2.dp.toPx()
                    val bracketColor = Color(0xDDFFFFFF)

                    // TL
                    drawLine(bracketColor, Offset(padX, padY), Offset(padX + arm, padY), stroke)
                    drawLine(bracketColor, Offset(padX, padY), Offset(padX, padY + arm), stroke)
                    // TR
                    drawLine(bracketColor, Offset(w - padX, padY), Offset(w - padX - arm, padY), stroke)
                    drawLine(bracketColor, Offset(w - padX, padY), Offset(w - padX, padY + arm), stroke)
                    // BL
                    drawLine(bracketColor, Offset(padX, h - padY), Offset(padX + arm, h - padY), stroke)
                    drawLine(bracketColor, Offset(padX, h - padY), Offset(padX, h - padY - arm), stroke)
                    // BR
                    drawLine(bracketColor, Offset(w - padX, h - padY), Offset(w - padX - arm, h - padY), stroke)
                    drawLine(bracketColor, Offset(w - padX, h - padY), Offset(w - padX, h - padY - arm), stroke)
                }

                // Subtle instruction pill at top of viewfinder
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x99111110),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = if (isBatchMode) "Potret beberapa halaman, lalu ketuk Lanjut"
                        else "Posisikan dokumen di dalam bingkai",
                        style = MaterialTheme.typography.bodySmall,
                        color = PaperWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                // Clean permission rationale
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Izin Kamera Diperlukan",
                        style = MaterialTheme.typography.titleMedium,
                        color = PaperWhite
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Aktifkan akses kamera untuk memindai dokumen secara langsung, atau impor gambar dari galeri.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB5B0A6)
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchivalVermilion)
                    ) {
                        Text("Izinkan Kamera")
                    }
                }
            }
        }

        // Bottom Mechanical Shutter Deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CameraBlack)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Gallery shortcut
            Surface(
                onClick = onOpenGallery,
                shape = RoundedCornerShape(8.dp),
                color = CameraControlSurface,
                border = BorderStroke(1.dp, Color(0xFF33312D)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Impor Galeri",
                        tint = PaperWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Center: Leica-style double-ring tactile shutter button
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .clip(CircleShape)
                    .border(3.dp, PaperWhite, CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(if (isCapturing) Color(0xFF9C968B) else PaperWhite)
                    .clickable(enabled = hasPermission && !isCapturing) {
                        isCapturing = true
                        val photoFile = File(captureDir, "cam_${System.currentTimeMillis()}.jpg")
                        val outputOpts = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        imageCapture.takePicture(
                            outputOpts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    isCapturing = false
                                    onPhotoCaptured(photoFile, !isBatchMode)
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isCapturing = false
                                }
                            }
                        )
                    }
            )

            // Right: Batch proceed button or spacer
            Box(
                modifier = Modifier.width(86.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (batchCount > 0) {
                    Button(
                        onClick = onFinishBatch,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchivalVermilion)
                    ) {
                        Text("Lanjut ($batchCount)", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
