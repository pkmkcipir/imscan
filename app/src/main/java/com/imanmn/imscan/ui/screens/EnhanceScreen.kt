package com.imanmn.imscan.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.imanmn.imscan.data.EnhancementParams
import com.imanmn.imscan.data.EnhancementPreset
import com.imanmn.imscan.ui.theme.ArchivalVermilion
import com.imanmn.imscan.ui.theme.CameraBlack
import com.imanmn.imscan.ui.theme.CameraControlSurface
import com.imanmn.imscan.ui.theme.MonoBadgeStyle
import com.imanmn.imscan.ui.theme.MonoMetaStyle
import com.imanmn.imscan.ui.theme.PaperWhite
import kotlin.math.roundToInt

@Composable
fun EnhanceScreen(
    originalWarpedBitmap: Bitmap?,
    enhancedBitmap: Bitmap?,
    params: EnhancementParams,
    queueProgress: String?,
    onSelectPreset: (EnhancementPreset) -> Unit,
    onUpdateParams: (EnhancementParams) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    var showOriginalCompare by remember { mutableStateOf(false) }
    var showFineTune by remember { mutableStateOf(false) }

    val displayBitmap = if (showOriginalCompare) originalWarpedBitmap else (enhancedBitmap ?: originalWarpedBitmap)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CameraBlack)
            .statusBarsPadding()
    ) {
        // Top Studio Bar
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
                        text = "Studio Kejernihan",
                        style = MaterialTheme.typography.titleMedium,
                        color = PaperWhite
                    )
                    Text(
                        text = params.preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF9C968B)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Document Preview Stage
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            if (displayBitmap != null) {
                Image(
                    bitmap = displayBitmap.asImageBitmap(),
                    contentDescription = "Pratinjau hasil scan",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Before / After Comparison Pill
            Surface(
                onClick = { showOriginalCompare = !showOriginalCompare },
                shape = RoundedCornerShape(6.dp),
                color = if (showOriginalCompare) ArchivalVermilion else Color(0xCC181715),
                border = BorderStroke(1.dp, if (showOriginalCompare) ArchivalVermilion else Color(0xFF3E3B36)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Compare, contentDescription = null, tint = PaperWhite, modifier = Modifier.size(15.dp))
                    Text(
                        text = if (showOriginalCompare) "ASLI" else "BANDINGKAN",
                        style = MonoBadgeStyle,
                        color = PaperWhite
                    )
                }
            }
        }

        // Bottom Controls Deck
        Surface(
            color = CameraControlSurface,
            border = BorderStroke(1.dp, Color(0xFF2B2925)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(vertical = 14.dp)
            ) {
                // Collapsible Manual Fine-Tune Sliders
                AnimatedVisibility(visible = showFineTune) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StudioSlider(
                            label = "Putihkan Latar",
                            valueText = "${params.shadowRemoval.roundToInt()}%",
                            value = params.shadowRemoval,
                            valueRange = 0f..100f,
                            onValueChange = { onUpdateParams(params.copy(shadowRemoval = it)) }
                        )
                        StudioSlider(
                            label = "Ketajaman Teks",
                            valueText = "${params.sharpness.roundToInt()}%",
                            value = params.sharpness,
                            valueRange = 0f..100f,
                            onValueChange = { onUpdateParams(params.copy(sharpness = it)) }
                        )
                        StudioSlider(
                            label = "Kontras",
                            valueText = "${params.contrast.roundToInt()}",
                            value = params.contrast,
                            valueRange = -40f..50f,
                            onValueChange = { onUpdateParams(params.copy(contrast = it)) }
                        )
                        StudioSlider(
                            label = "Kecerahan",
                            valueText = "${params.brightness.roundToInt()}",
                            value = params.brightness,
                            valueRange = -40f..40f,
                            onValueChange = { onUpdateParams(params.copy(brightness = it)) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }

                // Preset Selector Row
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(EnhancementPreset.entries) { preset ->
                        val active = params.preset == preset
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            shape = RoundedCornerShape(7.dp),
                            color = if (active) PaperWhite else Color(0xFF252320),
                            border = BorderStroke(
                                1.dp,
                                if (active) PaperWhite else Color(0xFF3A3732)
                            )
                        ) {
                            Text(
                                text = preset.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) CameraBlack else PaperWhite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Action Row: Fine-Tune Toggle + Save Page
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { showFineTune = !showFineTune },
                        shape = RoundedCornerShape(8.dp),
                        color = if (showFineTune) Color(0xFF34312C) else Color(0xFF252320),
                        border = BorderStroke(1.dp, if (showFineTune) PaperWhite else Color(0xFF3A3732)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = PaperWhite, modifier = Modifier.size(18.dp))
                            Text("Atur Manual", style = MaterialTheme.typography.labelMedium, color = PaperWhite)
                        }
                    }

                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ArchivalVermilion,
                            contentColor = PaperWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan Halaman", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFD5D0C6))
            Text(valueText, style = MonoMetaStyle, color = PaperWhite)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = PaperWhite,
                activeTrackColor = ArchivalVermilion,
                inactiveTrackColor = Color(0xFF3A3833)
            ),
            modifier = Modifier.height(28.dp)
        )
    }
}
