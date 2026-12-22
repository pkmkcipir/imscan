package com.imanmn.imscan.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.imanmn.imscan.data.NormalizedPoint
import com.imanmn.imscan.data.QuadCorners
import com.imanmn.imscan.ui.theme.ArchivalVermilion
import com.imanmn.imscan.ui.theme.CameraBlack
import com.imanmn.imscan.ui.theme.CameraControlSurface
import com.imanmn.imscan.ui.theme.DarkroomCobalt
import com.imanmn.imscan.ui.theme.MonoBadgeStyle
import com.imanmn.imscan.ui.theme.PaperWhite
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CropScreen(
    bitmap: Bitmap?,
    corners: QuadCorners,
    queueProgress: String?,
    onCornersChange: (QuadCorners) -> Unit,
    onAutoDetect: () -> Unit,
    onFullCrop: () -> Unit,
    onRotate90: () -> Unit,
    onBack: () -> Unit,
    onConfirm: () -> Unit
) {
    var activeHandle by remember { mutableIntStateOf(-1) } // 0=TL, 1=TR, 2=BR, 3=BL
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CameraBlack)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali", tint = PaperWhite)
                }
                Column {
                    Text(
                        text = "Sesuaikan Sudut",
                        style = MaterialTheme.typography.titleMedium,
                        color = PaperWhite
                    )
                    Text(
                        text = "Geser 4 titik ke tepi kertas",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9C968B)
                    )
                }
            }

            if (queueProgress != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = CameraControlSurface,
                    border = BorderStroke(1.dp, Color(0xFF33312D))
                ) {
                    Text(
                        text = "HAL $queueProgress",
                        style = MonoBadgeStyle,
                        color = PaperWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Interactive Crop Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .onSizeChanged { containerSize = it },
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null && containerSize.width > 0 && containerSize.height > 0) {
                val cw = containerSize.width.toFloat()
                val ch = containerSize.height.toFloat()
                val scale = min(cw / bitmap.width, ch / bitmap.height)
                val imgW = bitmap.width * scale
                val imgH = bitmap.height * scale
                val offsetX = (cw - imgW) / 2f
                val offsetY = (ch - imgH) / 2f

                fun toCanvas(p: NormalizedPoint): Offset =
                    Offset(offsetX + p.x * imgW, offsetY + p.y * imgH)

                fun fromCanvas(o: Offset): NormalizedPoint =
                    NormalizedPoint(
                        x = ((o.x - offsetX) / imgW).coerceIn(0f, 1f),
                        y = ((o.y - offsetY) / imgH).coerceIn(0f, 1f)
                    )

                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Dokumen untuk dipotong",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(corners, containerSize, bitmap) {
                            detectDragGestures(
                                onDragStart = { touch ->
                                    val pts = corners.asList().map { toCanvas(it) }
                                    var nearest = -1
                                    var minDist = 110f
                                    pts.forEachIndexed { idx, pt ->
                                        val d = hypot(touch.x - pt.x, touch.y - pt.y)
                                        if (d < minDist) {
                                            minDist = d
                                            nearest = idx
                                        }
                                    }
                                    activeHandle = nearest
                                },
                                onDragEnd = { activeHandle = -1 },
                                onDragCancel = { activeHandle = -1 },
                                onDrag = { change, dragAmount ->
                                    if (activeHandle in 0..3) {
                                        change.consume()
                                        val pts = corners.asList().toMutableList()
                                        val current = toCanvas(pts[activeHandle])
                                        val moved = fromCanvas(current + dragAmount)
                                        pts[activeHandle] = moved
                                        onCornersChange(QuadCorners(pts[0], pts[1], pts[2], pts[3]))
                                    }
                                }
                            )
                        }
                ) {
                    val p0 = toCanvas(corners.topLeft)
                    val p1 = toCanvas(corners.topRight)
                    val p2 = toCanvas(corners.bottomRight)
                    val p3 = toCanvas(corners.bottomLeft)

                    // Dimmed mask outside selected quad
                    val maskPath = Path().apply {
                        fillType = PathFillType.EvenOdd
                        moveTo(offsetX, offsetY)
                        lineTo(offsetX + imgW, offsetY)
                        lineTo(offsetX + imgW, offsetY + imgH)
                        lineTo(offsetX, offsetY + imgH)
                        close()

                        moveTo(p0.x, p0.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        close()
                    }
                    drawPath(maskPath, Color(0x88000000))

                    // Crisp quad border
                    val quadPath = Path().apply {
                        moveTo(p0.x, p0.y)
                        lineTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                        lineTo(p3.x, p3.y)
                        close()
                    }
                    drawPath(quadPath, DarkroomCobalt, style = Stroke(width = 2.5.dp.toPx()))

                    // 4 draggable precision handles
                    listOf(p0, p1, p2, p3).forEachIndexed { idx, pt ->
                        val isActive = idx == activeHandle
                        val outerR = if (isActive) 16.dp.toPx() else 12.dp.toPx()
                        drawCircle(
                            color = if (isActive) ArchivalVermilion else DarkroomCobalt,
                            radius = outerR,
                            center = pt
                        )
                        drawCircle(
                            color = PaperWhite,
                            radius = outerR - 3.dp.toPx(),
                            center = pt
                        )
                    }
                }

                // Precision 2.5x Magnifier Loupe while dragging a corner
                if (activeHandle in 0..3) {
                    val activeNorm = corners.asList()[activeHandle]
                    val loupeAlign = if (activeNorm.x < 0.5f) Alignment.TopEnd else Alignment.TopStart
                    CornerMagnifierLoupe(
                        bitmap = bitmap,
                        focusPoint = activeNorm,
                        modifier = Modifier
                            .align(loupeAlign)
                            .padding(12.dp)
                    )
                }
            }
        }

        // Studio Bottom Toolbar
        Surface(
            color = CameraControlSurface,
            border = BorderStroke(1.dp, Color(0xFF2B2925)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CropToolButton(
                        icon = Icons.Outlined.AutoFixHigh,
                        label = "Auto Tepi",
                        onClick = onAutoDetect
                    )
                    CropToolButton(
                        icon = Icons.Outlined.CropFree,
                        label = "Penuh",
                        onClick = onFullCrop
                    )
                    CropToolButton(
                        icon = Icons.Outlined.RotateRight,
                        label = "Putar 90°",
                        onClick = onRotate90
                    )
                }

                Spacer(Modifier.height(14.dp))

                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ArchivalVermilion,
                        contentColor = PaperWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Luruskan & Jernihkan", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CropToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF252320),
        border = BorderStroke(1.dp, Color(0xFF383530))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = PaperWhite, modifier = Modifier.size(17.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = PaperWhite)
        }
    }
}

@Composable
private fun CornerMagnifierLoupe(
    bitmap: Bitmap,
    focusPoint: NormalizedPoint,
    modifier: Modifier = Modifier
) {
    val loupeSize = 104.dp
    Box(
        modifier = modifier
            .size(loupeSize)
            .clip(CircleShape)
            .background(Color.Black)
            .border(2.5.dp, PaperWhite, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cropRadius = (min(bitmap.width, bitmap.height) * 0.085f).roundToInt().coerceAtLeast(24)
            val cx = (focusPoint.x * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
            val cy = (focusPoint.y * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)

            val srcLeft = (cx - cropRadius).coerceIn(0, bitmap.width - 1)
            val srcTop = (cy - cropRadius).coerceIn(0, bitmap.height - 1)
            val srcRight = (cx + cropRadius).coerceIn(srcLeft + 1, bitmap.width)
            val srcBottom = (cy + cropRadius).coerceIn(srcTop + 1, bitmap.height)

            drawImage(
                image = bitmap.asImageBitmap(),
                srcOffset = IntOffset(srcLeft, srcTop),
                srcSize = IntSize(srcRight - srcLeft, srcBottom - srcTop),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
            )

            // Precision crosshair
            val midX = size.width / 2f
            val midY = size.height / 2f
            drawLine(ArchivalVermilion, Offset(midX - 16f, midY), Offset(midX + 16f, midY), strokeWidth = 2.5f)
            drawLine(ArchivalVermilion, Offset(midX, midY - 16f), Offset(midX, midY + 16f), strokeWidth = 2.5f)
        }
    }
}
