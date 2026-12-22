package com.imanmn.imscan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.imanmn.imscan.data.ExportQuality
import com.imanmn.imscan.data.ImageExportFormat
import com.imanmn.imscan.data.PaperSize
import com.imanmn.imscan.data.ScannedDocument
import com.imanmn.imscan.ui.theme.MonoBadgeStyle
import com.imanmn.imscan.ui.theme.MonoMetaStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    document: ScannedDocument,
    currentPageIndex: Int,
    onDismiss: () -> Unit,
    onExportPdf: (PaperSize, ExportQuality, Boolean, Boolean, Boolean) -> Unit,
    onExportImages: (Int?, ImageExportFormat, ExportQuality, Boolean, Boolean) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = PDF, 1 = Gambar
    var paperSize by remember { mutableStateOf(PaperSize.A4) }
    var quality by remember { mutableStateOf(ExportQuality.HIGH) }
    var withMargin by remember { mutableStateOf(true) }

    var imageFormat by remember { mutableStateOf(ImageExportFormat.JPG) }
    var exportAllPages by remember { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            Text(
                text = "Ekspor Hasil Pindaian",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${document.title}  ·  ${document.pages.size} Halaman",
                style = MonoMetaStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))

            // Segmented Format Switch: PDF Document vs Image
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FormatTabCard(
                    title = "Dokumen PDF",
                    subtitle = "Siap cetak & kirim",
                    icon = Icons.Outlined.Description,
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                FormatTabCard(
                    title = "Gambar JPG/PNG",
                    subtitle = "Simpan ke Galeri",
                    icon = Icons.Outlined.Image,
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(18.dp))

            if (selectedTab == 0) {
                // PDF Paper Size
                Text("Ukuran Kertas", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OptionChip(
                            label = PaperSize.A4.label,
                            selected = paperSize == PaperSize.A4,
                            onClick = { paperSize = PaperSize.A4 },
                            modifier = Modifier.weight(1f)
                        )
                        OptionChip(
                            label = PaperSize.F4.label,
                            selected = paperSize == PaperSize.F4,
                            onClick = { paperSize = PaperSize.F4 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OptionChip(
                            label = PaperSize.LETTER.label,
                            selected = paperSize == PaperSize.LETTER,
                            onClick = { paperSize = PaperSize.LETTER },
                            modifier = Modifier.weight(1f)
                        )
                        OptionChip(
                            label = PaperSize.FIT.label,
                            selected = paperSize == PaperSize.FIT,
                            onClick = { paperSize = PaperSize.FIT },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Margin Halaman Rapi", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Beri ruang tepi putih tipis agar rapi saat dicetak",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = withMargin, onCheckedChange = { withMargin = it })
                }
            } else {
                // Image Format
                Text("Format Gambar", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ImageExportFormat.entries.forEach { fmt ->
                        OptionChip(
                            label = fmt.label,
                            selected = imageFormat == fmt,
                            onClick = { imageFormat = fmt },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (document.pages.size > 1) {
                    Spacer(Modifier.height(14.dp))
                    Text("Cakupan Halaman", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OptionChip(
                            label = "Semua (${document.pages.size} Hal)",
                            selected = exportAllPages,
                            onClick = { exportAllPages = true },
                            modifier = Modifier.weight(1f)
                        )
                        OptionChip(
                            label = "Halaman ${currentPageIndex + 1} Saja",
                            selected = !exportAllPages,
                            onClick = { exportAllPages = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Resolution / Quality Presets
            Text("Resolusi & Kejernihan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ExportQuality.entries.forEach { q ->
                    Surface(
                        onClick = { quality = q },
                        shape = RoundedCornerShape(7.dp),
                        color = if (quality == q) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (quality == q) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = q.dpiLabel,
                                style = MonoBadgeStyle,
                                color = if (quality == q) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = q.label.substringBefore(" "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (quality == q) MaterialTheme.colorScheme.background.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(14.dp))

            // Primary Export Actions: Save to Device vs Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (selectedTab == 0) {
                            onExportPdf(paperSize, quality, withMargin, false, true)
                        } else {
                            val pageOnly = if (exportAllPages) null else currentPageIndex
                            onExportImages(pageOnly, imageFormat, quality, false, true)
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Bagikan", style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = {
                        if (selectedTab == 0) {
                            onExportPdf(paperSize, quality, withMargin, true, false)
                        } else {
                            val pageOnly = if (exportAllPages) null else currentPageIndex
                            onExportImages(pageOnly, imageFormat, quality, true, false)
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1.25f)
                ) {
                    Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (selectedTab == 0) "Simpan PDF" else "Simpan Gambar",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatTabCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
        )
    }
}
