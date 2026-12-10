package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.imaging.CinematicFilter
import com.example.imaging.ColorAdjustments
import com.example.imaging.PasFotoSize
import com.example.ui.BgPresetOption
import com.example.ui.StudioPresets
import com.example.ui.StudioUiState
import kotlin.math.roundToInt

@Composable
fun BackgroundToolPanel(
    state: StudioUiState,
    isBusy: Boolean,
    onRemoveBackground: () -> Unit,
    onSelectBackground: (BgPresetOption) -> Unit,
    onPickCustomBackground: () -> Unit,
    onAiHarmonizeScene: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(
            onClick = onRemoveBackground,
            enabled = !isBusy,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ai_remove_bg_button")
        ) {
            Icon(Icons.Default.LayersClear, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                if (state.cutoutBitmap == null) {
                    "Hapus Background Otomatis (AI Gemini)"
                } else {
                    "Potong Ulang Background (AI Gemini)"
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ganti Latar Belakang",
                style = MaterialTheme.typography.titleSmall
            )
            if (state.cutoutBitmap != null) {
                Text(
                    text = "Cutout aktif • Tap warna/foto",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(StudioPresets.backgroundOptions, key = { it.id }) { option ->
                val selected = state.selectedBgId == option.id
                BgPresetTile(
                    option = option,
                    selected = selected,
                    onClick = { onSelectBackground(option) }
                )
            }

            item(key = "custom_bg_picker") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(68.dp)
                        .testTag("pick_custom_bg_button")
                        .clickable(onClick = onPickCustomBackground)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Pilih latar dari galeri",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Text(
                        text = "Galeri",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val activePreset = StudioPresets.backgroundOptions.firstOrNull { it.id == state.selectedBgId }
        if (activePreset?.aiScenePrompt != null) {
            OutlinedButton(
                onClick = { onAiHarmonizeScene(activePreset.aiScenePrompt) },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("ai_blend_bg_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Blend Pencahayaan '${activePreset.label}'")
            }
        }
    }
}

@Composable
private fun BgPresetTile(
    option: BgPresetOption,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .width(68.dp)
            .clickable(onClick = onClick)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                }
            ),
            modifier = Modifier.size(56.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    option.id == "transparent" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF273043)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("PNG", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                    option.previewDrawableRes != null -> {
                        Image(
                            painter = painterResource(option.previewDrawableRes),
                            contentDescription = option.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    option.previewColorHex != null && option.previewGradientEndHex != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(option.previewColorHex),
                                            Color(option.previewGradientEndHex)
                                        )
                                    )
                                )
                        )
                    }
                    option.previewColorHex != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(option.previewColorHex))
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
        Text(
            text = option.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun PasFotoToolPanel(
    state: StudioUiState,
    isBusy: Boolean,
    onSelectSize: (PasFotoSize) -> Unit,
    onSelectBg: (BgPresetOption) -> Unit,
    onSelectAttire: (Int) -> Unit,
    onAutoPasFotoBg: () -> Unit,
    onPolishAttireAi: () -> Unit,
    onApplyCrop: () -> Unit,
    onResetFraming: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ukuran Pas Foto", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = onResetFraming, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset Posisi", style = MaterialTheme.typography.labelSmall)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PasFotoSize.entries) { size ->
                FilterChip(
                    selected = state.pasFotoSize == size,
                    onClick = { onSelectSize(size) },
                    label = { Text("${size.label} (${size.subtitle})") }
                )
            }
        }

        Text("Warna Latar Resmi", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(StudioPresets.pasFotoColors, key = { it.id }) { option ->
                val selected = state.pasFotoBgId == option.id
                BgPresetTile(
                    option = option,
                    selected = selected,
                    onClick = { onSelectBg(option) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAutoPasFotoBg,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("pas_foto_auto_bg_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pasang Latar AI", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onApplyCrop,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("pas_foto_crop_button")
            ) {
                Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Terapkan Crop", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Text("Busana Formal AI (Opsional)", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(StudioPresets.attireOptions.indices.toList()) { idx ->
                val (label, _) = StudioPresets.attireOptions[idx]
                FilterChip(
                    selected = state.pasFotoAttireIndex == idx,
                    onClick = { onSelectAttire(idx) },
                    label = { Text(label) }
                )
            }
        }

        OutlinedButton(
            onClick = onPolishAttireAi,
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("pas_foto_attire_ai_button")
        ) {
            Icon(Icons.Default.Checkroom, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Buat Pas Foto Formal AI (${StudioPresets.attireOptions[state.pasFotoAttireIndex].first})")
        }
    }
}

@Composable
fun SharpenToolPanel(
    adjustments: ColorAdjustments,
    isBusy: Boolean,
    onSharpenWithAi: (String) -> Unit,
    onChangeLocalSharpness: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Tingkatkan Ketajaman & Detail",
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = "Gunakan Gemini AI untuk memulihkan wajah buram, tekstur rambut, dan resolusi foto secara cerdas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onSharpenWithAi("Natural HD") },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("ai_sharpen_natural_button")
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pertajam HD", maxLines = 1)
            }

            OutlinedButton(
                onClick = { onSharpenWithAi("Ultra Crisp Detail Restoration") },
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("ai_sharpen_ultra_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ultra Tajam", maxLines = 1)
            }
        }

        StudioSliderRow(
            label = "Ketajaman Instan (Lokal)",
            value = adjustments.sharpness,
            valueRange = 0f..1f,
            displayValue = "${(adjustments.sharpness * 100).roundToInt()}%",
            onValueChange = onChangeLocalSharpness
        )
    }
}

@Composable
fun EffectsColorToolPanel(
    state: StudioUiState,
    isBusy: Boolean,
    onSelectFilter: (CinematicFilter) -> Unit,
    onAutoColorGemini: () -> Unit,
    onAutoColorLocal: () -> Unit,
    onUpdateAdjustments: ((ColorAdjustments) -> ColorAdjustments) -> Unit,
    onResetEffects: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAutoColorGemini,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(1.2f)
                    .height(46.dp)
                    .testTag("ai_auto_color_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Warna Otomatis AI", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = onAutoColorLocal,
                enabled = !isBusy,
                modifier = Modifier
                    .weight(0.9f)
                    .height(46.dp)
                    .testTag("local_auto_color_button")
            ) {
                Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Auto Cepat", maxLines = 1)
            }
        }

        state.aiColorSummary?.let { summary ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            ) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Filter Sinematik", style = MaterialTheme.typography.titleSmall)
            TextButton(
                onClick = onResetEffects,
                contentPadding = PaddingValues(horizontal = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text("Reset Efek", style = MaterialTheme.typography.labelSmall)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(CinematicFilter.entries) { filter ->
                val selected = state.selectedFilter == filter
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    ),
                    modifier = Modifier
                        .testTag("filter_${filter.id}")
                        .clickable { onSelectFilter(filter) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(filter.badgeColorHex))
                        )
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        StudioSliderRow(
            label = "Kecerahan",
            value = state.adjustments.brightness,
            valueRange = -0.4f..0.4f,
            displayValue = "${(state.adjustments.brightness * 100).roundToInt()}",
            onValueChange = { v -> onUpdateAdjustments { it.copy(brightness = v) } }
        )
        StudioSliderRow(
            label = "Kontras",
            value = state.adjustments.contrast,
            valueRange = 0.6f..1.5f,
            displayValue = "${((state.adjustments.contrast - 1f) * 100).roundToInt()}",
            onValueChange = { v -> onUpdateAdjustments { it.copy(contrast = v) } }
        )
        StudioSliderRow(
            label = "Saturasi Warna",
            value = state.adjustments.saturation,
            valueRange = 0f..1.8f,
            displayValue = "${((state.adjustments.saturation - 1f) * 100).roundToInt()}",
            onValueChange = { v -> onUpdateAdjustments { it.copy(saturation = v) } }
        )
        StudioSliderRow(
            label = "Suhu Hangat / Dingin",
            value = state.adjustments.warmth,
            valueRange = -0.35f..0.35f,
            displayValue = "${(state.adjustments.warmth * 100).roundToInt()}",
            onValueChange = { v -> onUpdateAdjustments { it.copy(warmth = v) } }
        )
        StudioSliderRow(
            label = "Vignette Sinematik",
            value = state.adjustments.vignette,
            valueRange = 0f..0.8f,
            displayValue = "${(state.adjustments.vignette * 100).roundToInt()}%",
            onValueChange = { v -> onUpdateAdjustments { it.copy(vignette = v) } }
        )
    }
}

@Composable
private fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
