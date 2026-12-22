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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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

/**
 * Interactive 4-corner + 4-edge perspective crop screen.
 *
 * Uses rememberUpdatedState inside pointerInput so drag gestures NEVER cancel mid-drag,
 * provides generous 64dp touch targets for all 4 corners AND 4 side edge bars,
 * haptic feedback on grab, non-collapsing quad clamping, and a live 2.5x magnifier loupe.
 */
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
    // 0=TL, 1=TR, 2=BR, 3=BL, 4=TopEdge, 5=RightEdge, 6=BottomEdge, 7=LeftEdge
    var activeHandle by remember { mutableIntStateOf(-1) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val latestCorners by rememberUpdatedState(corners)
    val latestOnCornersChange by rememberUpdatedState(onCornersChange)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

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
                        text = "Tarik sudut atau sisi garis ke tepi kertas",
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
                val grabRadiusPx = with(density) { 64.dp.toPx() }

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
                        .pointerInput(containerSize, bitmap) {
                            detectDragGestures(
                                onDragStart = { touch ->
                                    val c = latestCorners
                                    val pts = c.asList().map { toCanvas(it) }
                                    val midpoints = listOf(
                                        Offset((pts[0].x + pts[1].x) / 2f, (pts[0].y + pts[1].y) / 2f), // 4: Top
                                        Offset((pts[1].x + pts[2].x) / 2f, (pts[1].y + pts[2].y) / 2f), // 5: Right
                                        Offset((pts[2].x + pts[3].x) / 2f, (pts[2].y + pts[3].y) / 2f), // 6: Bottom
                                        Offset((pts[3].x + pts[0].x) / 2f, (pts[3].y + pts[0].y) / 2f)  // 7: Left
                                    )

                                    var bestHandle = -1
                                    var bestDist = grabRadiusPx

                                    // Prioritize corners first with generous grab radius
                                    pts.forEachIndexed { idx, pt ->
                                        val d = hypot(touch.x - pt.x, touch.y - pt.y)
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestHandle = idx
                                        }
                                    }

                                    // Check edge midpoints if not directly on a corner
                                    if (bestHandle == -1) {
                                        var edgeDist = grabRadiusPx * 0.9f
                                        midpoints.forEachIndexed { idx, mp ->
                                            val d = hypot(touch.x - mp.x, touch.y - mp.y)
                                            if (d < edgeDist) {
                                                edgeDist = d
                                                bestHandle = 4 + idx
                                            }
                                        }
                                    }

                                    // Fallback: snap to nearest corner if user taps within extended range
                                    if (bestHandle == -1) {
                                        var fallbackDist = grabRadiusPx * 1.45f
                                        pts.forEachIndexed { idx, pt ->
                                            val d = hypot(touch.x - pt.x, touch.y - pt.y)
                                            if (d < fallbackDist) {
                                                fallbackDist = d
                                                bestHandle = idx
                                            }
                                        }
                                    }

                                    activeHandle = bestHandle
                                    if (bestHandle != -1) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                onDragEnd = { activeHandle = -1 },
                                onDragCancel = { activeHandle = -1 },
                                onDrag = { change, dragAmount ->
                                    if (activeHandle !in 0..7) return@detectDragGestures
                                    change.consume()
                                    val c = latestCorners
                                    val dx = dragAmount.x / imgW
                                    val dy = dragAmount.y / imgH
                                    val minGap = 0.08f

                                    val updated = when (activeHandle) {
                                        0 -> { // Top-Left
                                            val nx = (c.topLeft.x + dx).coerceIn(0f, c.topRight.x - minGap)
                                            val ny = (c.topLeft.y + dy).coerceIn(0f, c.bottomLeft.y - minGap)
                                            c.copy(topLeft = NormalizedPoint(nx, ny))
                                        }
                                        1 -> { // Top-Right
                                            val nx = (c.topRight.x + dx).coerceIn(c.topLeft.x + minGap, 1f)
                                            val ny = (c.topRight.y + dy).coerceIn(0f, c.bottomRight.y - minGap)
                                            c.copy(topRight = NormalizedPoint(nx, ny))
                                        }
                                        2 -> { // Bottom-Right
                                            val nx = (c.bottomRight.x + dx).coerceIn(c.bottomLeft.x + minGap, 1f)
                                            val ny = (c.bottomRight.y + dy).coerceIn(c.topRight.y + minGap, 1f)
                                            c.copy(bottomRight = NormalizedPoint(nx, ny))
                                        }
                                        3 -> { // Bottom-Left
                                            val nx = (c.bottomLeft.x + dx).coerceIn(0f, c.bottomRight.x - minGap)
                                            val ny = (c.bottomLeft.y + dy).coerceIn(c.topLeft.y + minGap, 1f)
                                            c.copy(bottomLeft = NormalizedPoint(nx, ny))
                                        }
                                        4 -> { // Top Edge (move TL & TR vertically)
                                            val maxDy = min(c.bottomLeft.y - c.topLeft.y, c.bottomRight.y - c.topRight.y) - minGap
                                            val minDy = -min(c.topLeft.y, c.topRight.y)
                                            val clamped = dy.coerceIn(minDy, maxDy)
                                            c.copy(
                                                topLeft = c.topLeft.copy(y = (c.topLeft.y + clamped).coerceIn(0f, 1f)),
                                                topRight = c.topRight.copy(y = (c.topRight.y + clamped).coerceIn(0f, 1f))
                                            )
                                        }
                                        5 -> { // Right Edge (move TR & BR horizontally)
                                            val minDx = -(min(c.topRight.x - c.topLeft.x, c.bottomRight.x - c.bottomLeft.x) - minGap)
                                            val maxDx = min(1f - c.topRight.x, 1f - c.bottomRight.x)
                                            val clamped = dx.coerceIn(minDx, maxDx)
                                            c.copy(
                                                topRight = c.topRight.copy(x = (c.topRight.x + clamped).coerceIn(0f, 1f)),
                                                bottomRight = c.bottomRight.copy(x = (c.bottomRight.x + clamped).coerceIn(0f, 1f))
                                            )
                                        }
                                        6 -> { // Bottom Edge (move BL & BR vertically)
                                            val minDy = -(min(c.bottomLeft.y - c.topLeft.y, c.bottomRight.y - c.topRight.y) - minGap)
                                            val maxDy = min(1f - c.bottomLeft.y, 1f - c.bottomRight.y)
                                            val clamped = dy.coerceIn(minDy, maxDy)
                                            c.copy(
                                                bottomLeft = c.bottomLeft.copy(y = (c.bottomLeft.y + clamped).coerceIn(0f, 1f)),
                                                bottomRight = c.bottomRight.copy(y = (c.bottomRight.y + clamped).coerceIn(0f, 1f))
                                            )
                                        }
                                        7 -> { // Left Edge (move TL & BL horizontally)
                                            val maxDx = min(c.topRight.x - c.topLeft.x, c.bottomRight.x - c.bottomLeft.x) - minGap
                                            val minDx = -min(c.topLeft.x, c.bottomLeft.x)
                                            val clamped = dx.coerceIn(minDx, maxDx)
                                            c.copy(
                                                topLeft = c.topLeft.copy(x = (c.topLeft.x + clamped).coerceIn(0f, 1f)),
                                                bottomLeft = c.bottomLeft.copy(x = (c.bottomLeft.x + clamped).coerceIn(0f, 1f))
                                            )
                                        }
                                        else -> c
                                    }
                                    latestOnCornersChange(updated)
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

                    // 4 Side Edge Midpoint Drag Bars (easy to grab whole edge!)
                    val edges = listOf(
                        Pair(p0, p1),
                        Pair(p1, p2),
                        Pair(p2, p3),
                        Pair(p3, p0)
                    )
                    edges.forEachIndexed { idx, (a, b) ->
                        val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                        val vx = b.x - a.x
                        val vy = b.y - a.y
                        val len = hypot(vx, vy).coerceAtLeast(1f)
                        val ux = vx / len
                        val uy = vy / len
                        val barHalf = 13.dp.toPx()
                        val isActiveEdge = activeHandle == (4 + idx)
                        drawLine(
                            color = if (isActiveEdge) ArchivalVermilion else PaperWhite,
                            start = Offset(mid.x - ux * barHalf, mid.y - uy * barHalf),
                            end = Offset(mid.x + ux * barHalf, mid.y + uy * barHalf),
                            strokeWidth = if (isActiveEdge) 6.dp.toPx() else 4.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // 4 Draggable Precision Corner Handles (large visible halo + crisp white core)
                    listOf(p0, p1, p2, p3).forEachIndexed { idx, pt ->
                        val isActive = idx == activeHandle
                        val haloR = if (isActive) 24.dp.toPx() else 18.dp.toPx()
                        val outerR = if (isActive) 15.dp.toPx() else 12.dp.toPx()
                        drawCircle(
                            color = (if (isActive) ArchivalVermilion else DarkroomCobalt).copy(alpha = 0.28f),
                            radius = haloR,
                            center = pt
                        )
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

                // Precision 2.5x Magnifier Loupe while dragging any corner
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
