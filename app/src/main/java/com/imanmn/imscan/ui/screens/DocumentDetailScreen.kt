package com.imanmn.imscan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CropRotate
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.imanmn.imscan.data.DocumentTag
import com.imanmn.imscan.data.ExportQuality
import com.imanmn.imscan.data.ImageExportFormat
import com.imanmn.imscan.data.PaperSize
import com.imanmn.imscan.data.ScannedDocument
import com.imanmn.imscan.data.ScannedPage
import com.imanmn.imscan.ui.components.ArchivalBadge
import com.imanmn.imscan.ui.components.FileImageThumbnail
import com.imanmn.imscan.ui.theme.MonoBadgeStyle
import com.imanmn.imscan.ui.theme.MonoMetaStyle

@Composable
fun DocumentDetailScreen(
    document: ScannedDocument,
    onBack: () -> Unit,
    onAddFromCamera: () -> Unit,
    onAddFromGallery: () -> Unit,
    onReEditPage: (ScannedPage) -> Unit,
    onDeletePage: (String) -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRenameDocument: (String, DocumentTag) -> Unit,
    onDeleteDocument: () -> Unit,
    onExportPdf: (PaperSize, ExportQuality, Boolean, Boolean, Boolean) -> Unit,
    onExportImages: (Int?, ImageExportFormat, ExportQuality, Boolean, Boolean) -> Unit
) {
    var selectedPageIdx by remember(document.pages.size) {
        mutableIntStateOf(0.coerceAtMost((document.pages.size - 1).coerceAtLeast(0)))
    }
    val currentPage = document.pages.getOrNull(selectedPageIdx)

    var showRenameDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showDeleteDocDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        // Top Archival Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Kembali",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { showRenameDialog = true }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Ubah nama",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "${document.pages.size} HALAMAN  ·  ${document.tag.label.uppercase()}",
                    style = MonoMetaStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showDeleteDocDialog = true }) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Hapus dokumen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)

        // Main Page Preview Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (currentPage != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        FileImageThumbnail(
                            filePath = currentPage.processedPath,
                            contentDescription = "Halaman ${selectedPageIdx + 1}",
                            maxDimension = 1800,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp)
                        )

                        // Metadata tag overlay bottom-left
                        ArchivalBadge(
                            text = "HAL ${selectedPageIdx + 1}/${document.pages.size} · ${currentPage.params.preset.shortLabel}",
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                        )
                    }
                }
            }
        }

        // Per-page Quick Tools Bar
        if (currentPage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onReEditPage(currentPage) },
                    shape = RoundedCornerShape(7.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.CropRotate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit & Filter", style = MaterialTheme.typography.labelMedium)
                }

                if (document.pages.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (selectedPageIdx > 0) {
                                        onMovePage(selectedPageIdx, selectedPageIdx - 1)
                                        selectedPageIdx -= 1
                                    }
                                },
                                enabled = selectedPageIdx > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Geser kiri", modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "URUT",
                                style = MonoBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    if (selectedPageIdx < document.pages.lastIndex) {
                                        onMovePage(selectedPageIdx, selectedPageIdx + 1)
                                        selectedPageIdx += 1
                                    }
                                },
                                enabled = selectedPageIdx < document.pages.lastIndex,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Geser kanan", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = {
                        onDeletePage(currentPage.id)
                        selectedPageIdx = (selectedPageIdx - 1).coerceAtLeast(0)
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Hapus halaman",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Page Filmstrip + Add Page Buttons
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(document.pages, key = { _, p -> p.id }) { idx, page ->
                val isSelected = idx == selectedPageIdx
                Box(
                    modifier = Modifier
                        .size(width = 52.dp, height = 68.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { selectedPageIdx = idx }
                ) {
                    FileImageThumbnail(
                        filePath = page.processedPath,
                        contentDescription = "Halaman ${idx + 1}",
                        maxDimension = 240,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MonoBadgeStyle,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            item {
                AddPageTile(
                    icon = Icons.Outlined.CameraAlt,
                    label = "+ Foto",
                    onClick = onAddFromCamera
                )
            }
            item {
                AddPageTile(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "+ Galeri",
                    onClick = onAddFromGallery
                )
            }
        }

        // Primary Export Dock
        HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showExportSheet = true },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ekspor sebagai PDF atau Gambar", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (showExportSheet) {
        ExportSheet(
            document = document,
            currentPageIndex = selectedPageIdx,
            onDismiss = { showExportSheet = false },
            onExportPdf = { paper, quality, margin, saveDevice, share ->
                showExportSheet = false
                onExportPdf(paper, quality, margin, saveDevice, share)
            },
            onExportImages = { pageIdx, format, quality, saveGallery, share ->
                showExportSheet = false
                onExportImages(pageIdx, format, quality, saveGallery, share)
            }
        )
    }

    if (showRenameDialog) {
        var draftTitle by remember(document.title) { mutableStateOf(document.title) }
        var draftTag by remember(document.tag) { mutableStateOf(document.tag) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Ubah Informasi Dokumen", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Nama Dokumen") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Kategori", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(DocumentTag.entries.filter { it != DocumentTag.ALL }) { _, t ->
                            val selected = draftTag == t
                            Surface(
                                onClick = { draftTag = t },
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = t.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameDocument(draftTitle, draftTag)
                        showRenameDialog = false
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showDeleteDocDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDocDialog = false },
            title = { Text("Hapus Dokumen?", style = MaterialTheme.typography.titleMedium) },
            text = { Text("Seluruh halaman dalam \"${document.title}\" akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDocDialog = false
                    onDeleteDocument()
                }) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDocDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun AddPageTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.size(width = 58.dp, height = 68.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MonoBadgeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
