package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.imaging.CinematicFilter
import com.example.imaging.ColorAdjustments
import com.example.imaging.PasFotoSize
import com.example.ui.AiTaskStatus
import com.example.ui.BgPresetOption
import com.example.ui.StudioTab
import com.example.ui.StudioUiState
import com.example.ui.components.BackgroundToolPanel
import com.example.ui.components.EffectsColorToolPanel
import com.example.ui.components.PasFotoToolPanel
import com.example.ui.components.SharpenToolPanel
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioEditorScreen(
    state: StudioUiState,
    onNavigateBack: () -> Unit,
    onSelectTab: (StudioTab) -> Unit,
    onUndo: () -> Unit,
    onResetAll: () -> Unit,
    onSetCompareOriginal: (Boolean) -> Unit,
    onSaveToGallery: () -> Unit,
    onSharePhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissAiStatus: () -> Unit,
    onRemoveBackground: () -> Unit,
    onSelectBackground: (BgPresetOption) -> Unit,
    onPickCustomBackground: () -> Unit,
    onAiHarmonizeScene: (String) -> Unit,
    onSelectPasFotoSize: (PasFotoSize) -> Unit,
    onSelectPasFotoBg: (BgPresetOption) -> Unit,
    onSelectPasFotoAttire: (Int) -> Unit,
    onUpdatePasFotoTransform: (Float, Float, Float) -> Unit,
    onResetPasFotoFraming: () -> Unit,
    onAutoPasFotoBg: () -> Unit,
    onPolishPasFotoAttire: () -> Unit,
    onApplyPasFotoCrop: () -> Unit,
    onSharpenWithAi: (String) -> Unit,
    onSelectFilter: (CinematicFilter) -> Unit,
    onAutoColorGemini: () -> Unit,
    onAutoColorLocal: () -> Unit,
    onUpdateAdjustments: ((ColorAdjustments) -> ColorAdjustments) -> Unit,
    onResetEffects: () -> Unit
) {
    BackHandler(onBack = onNavigateBack)

    val isBusy = state.aiStatus is AiTaskStatus.Processing

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onUndo,
                            enabled = state.undoCount > 0 && !isBusy,
                            modifier = Modifier.testTag("editor_undo_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = stringResource(R.string.action_undo)
                            )
                        }
                        IconButton(
                            onClick = onResetAll,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("editor_reset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = stringResource(R.string.action_reset)
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("editor_token_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = stringResource(R.string.cd_gemini_settings),
                                tint = if (state.geminiSettings.isUsingPersonalToken) {
                                    EmeraldSuccess
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                }
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSharePhoto,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("editor_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = stringResource(R.string.action_share)
                        )
                    }
                    Button(
                        onClick = onSaveToGallery,
                        enabled = !isBusy,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("editor_save_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_save))
                    }
                }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isExpanded = maxWidth >= 720.dp

            if (isExpanded) {
                // Tablet / Landscape Studio layout: NavRail + Canvas + Side Inspector Panel
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        StudioTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = state.selectedTab == tab,
                                onClick = { onSelectTab(tab) },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight()
                            .padding(16.dp)
                    ) {
                        PhotoCanvasStage(
                            state = state,
                            onSetCompareOriginal = onSetCompareOriginal,
                            onUpdatePasFotoTransform = onUpdatePasFotoTransform,
                            onDismissAiStatus = onDismissAiStatus,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                    ) {
                        ActiveToolPanelContent(
                            state = state,
                            isBusy = isBusy,
                            onRemoveBackground = onRemoveBackground,
                            onSelectBackground = onSelectBackground,
                            onPickCustomBackground = onPickCustomBackground,
                            onAiHarmonizeScene = onAiHarmonizeScene,
                            onSelectPasFotoSize = onSelectPasFotoSize,
                            onSelectPasFotoBg = onSelectPasFotoBg,
                            onSelectPasFotoAttire = onSelectPasFotoAttire,
                            onResetPasFotoFraming = onResetPasFotoFraming,
                            onAutoPasFotoBg = onAutoPasFotoBg,
                            onPolishPasFotoAttire = onPolishPasFotoAttire,
                            onApplyPasFotoCrop = onApplyPasFotoCrop,
                            onSharpenWithAi = onSharpenWithAi,
                            onSelectFilter = onSelectFilter,
                            onAutoColorGemini = onAutoColorGemini,
                            onAutoColorLocal = onAutoColorLocal,
                            onUpdateAdjustments = onUpdateAdjustments,
                            onResetEffects = onResetEffects
                        )
                    }
                }
            } else {
                // Handheld Portrait Studio layout: Canvas + Docked Panel + Bottom Nav
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        PhotoCanvasStage(
                            state = state,
                            onSetCompareOriginal = onSetCompareOriginal,
                            onUpdatePasFotoTransform = onUpdatePasFotoTransform,
                            onDismissAiStatus = onDismissAiStatus,
                            onOpenSettings = onOpenSettings
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                    ) {
                        ActiveToolPanelContent(
                            state = state,
                            isBusy = isBusy,
                            onRemoveBackground = onRemoveBackground,
                            onSelectBackground = onSelectBackground,
                            onPickCustomBackground = onPickCustomBackground,
                            onAiHarmonizeScene = onAiHarmonizeScene,
                            onSelectPasFotoSize = onSelectPasFotoSize,
                            onSelectPasFotoBg = onSelectPasFotoBg,
                            onSelectPasFotoAttire = onSelectPasFotoAttire,
                            onResetPasFotoFraming = onResetPasFotoFraming,
                            onAutoPasFotoBg = onAutoPasFotoBg,
                            onPolishPasFotoAttire = onPolishPasFotoAttire,
                            onApplyPasFotoCrop = onApplyPasFotoCrop,
                            onSharpenWithAi = onSharpenWithAi,
                            onSelectFilter = onSelectFilter,
                            onAutoColorGemini = onAutoColorGemini,
                            onAutoColorLocal = onAutoColorLocal,
                            onUpdateAdjustments = onUpdateAdjustments,
                            onResetEffects = onResetEffects
                        )
                    }

                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        StudioTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = state.selectedTab == tab,
                                onClick = { onSelectTab(tab) },
                                icon = { Icon(tabIcon(tab), contentDescription = tab.label) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveToolPanelContent(
    state: StudioUiState,
    isBusy: Boolean,
    onRemoveBackground: () -> Unit,
    onSelectBackground: (BgPresetOption) -> Unit,
    onPickCustomBackground: () -> Unit,
    onAiHarmonizeScene: (String) -> Unit,
    onSelectPasFotoSize: (PasFotoSize) -> Unit,
    onSelectPasFotoBg: (BgPresetOption) -> Unit,
    onSelectPasFotoAttire: (Int) -> Unit,
    onResetPasFotoFraming: () -> Unit,
    onAutoPasFotoBg: () -> Unit,
    onPolishPasFotoAttire: () -> Unit,
    onApplyPasFotoCrop: () -> Unit,
    onSharpenWithAi: (String) -> Unit,
    onSelectFilter: (CinematicFilter) -> Unit,
    onAutoColorGemini: () -> Unit,
    onAutoColorLocal: () -> Unit,
    onUpdateAdjustments: ((ColorAdjustments) -> ColorAdjustments) -> Unit,
    onResetEffects: () -> Unit
) {
    when (state.selectedTab) {
        StudioTab.BACKGROUND -> BackgroundToolPanel(
            state = state,
            isBusy = isBusy,
            onRemoveBackground = onRemoveBackground,
            onSelectBackground = onSelectBackground,
            onPickCustomBackground = onPickCustomBackground,
            onAiHarmonizeScene = onAiHarmonizeScene
        )
        StudioTab.PAS_FOTO -> PasFotoToolPanel(
            state = state,
            isBusy = isBusy,
            onSelectSize = onSelectPasFotoSize,
            onSelectBg = onSelectPasFotoBg,
            onSelectAttire = onSelectPasFotoAttire,
            onAutoPasFotoBg = onAutoPasFotoBg,
            onPolishAttireAi = onPolishPasFotoAttire,
            onApplyCrop = onApplyPasFotoCrop,
            onResetFraming = onResetPasFotoFraming
        )
        StudioTab.SHARPEN -> SharpenToolPanel(
            adjustments = state.adjustments,
            isBusy = isBusy,
            onSharpenWithAi = onSharpenWithAi,
            onChangeLocalSharpness = { value ->
                onUpdateAdjustments { it.copy(sharpness = value) }
            }
        )
        StudioTab.EFFECTS -> EffectsColorToolPanel(
            state = state,
            isBusy = isBusy,
            onSelectFilter = onSelectFilter,
            onAutoColorGemini = onAutoColorGemini,
            onAutoColorLocal = onAutoColorLocal,
            onUpdateAdjustments = onUpdateAdjustments,
            onResetEffects = onResetEffects
        )
    }
}

@Composable
private fun PhotoCanvasStage(
    state: StudioUiState,
    onSetCompareOriginal: (Boolean) -> Unit,
    onUpdatePasFotoTransform: (Float, Float, Float) -> Unit,
    onDismissAiStatus: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeBitmap: Bitmap? = if (state.isComparingOriginal) {
        state.originalBitmap
    } else {
        state.previewBitmap ?: state.baseBitmap
    }

    val imageBitmap = remember(activeBitmap) {
        activeBitmap?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.large)
            .background(Color(0xFF0E131F)),
        contentAlignment = Alignment.Center
    ) {
        // Checkerboard background for transparent cutout visibility
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellSize = 14.dp.toPx()
            val cols = (size.width / cellSize).toInt() + 1
            val rows = (size.height / cellSize).toInt() + 1
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val isLight = (r + c) % 2 == 0
                    drawRect(
                        color = if (isLight) Color(0xFF1F2737) else Color(0xFF151B28),
                        topLeft = Offset(c * cellSize, r * cellSize),
                        size = Size(cellSize, cellSize)
                    )
                }
            }
        }

        if (imageBitmap != null) {
            if (state.selectedTab == StudioTab.PAS_FOTO && !state.isComparingOriginal) {
                val ratio = state.pasFotoSize.ratioWidth / state.pasFotoSize.ratioHeight
                Box(
                    modifier = Modifier
                        .fillMaxHeight(0.92f)
                        .aspectRatio(ratio)
                        .clip(MaterialTheme.shapes.small)
                        .clipToBounds()
                        .background(Color.White)
                        .pointerInput(state.pasFotoSize) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val panX = pan.x / size.width.coerceAtLeast(1)
                                val panY = pan.y / size.height.coerceAtLeast(1)
                                onUpdatePasFotoTransform(zoom, panX, panY)
                            }
                        }
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.cd_edited_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = state.pasFotoZoom,
                                scaleY = state.pasFotoZoom,
                                translationX = state.pasFotoPanX * 380f,
                                translationY = state.pasFotoPanY * 480f
                            )
                    )

                    // Pas Foto head & shoulder guide overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                        val guideColor = Color(0xAA22D3EE)
                        drawOval(
                            color = guideColor,
                            topLeft = Offset(size.width * 0.27f, size.height * 0.14f),
                            size = Size(size.width * 0.46f, size.height * 0.45f),
                            style = Stroke(width = 2.dp.toPx(), pathEffect = dash)
                        )
                        drawLine(
                            color = guideColor.copy(alpha = 0.6f),
                            start = Offset(size.width * 0.1f, size.height * 0.66f),
                            end = Offset(size.width * 0.9f, size.height * 0.66f),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dash
                        )
                    }

                    Surface(
                        color = Color(0xAA0B0E17),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "Geser / Cubit • ${state.pasFotoSize.subtitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            } else {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = stringResource(R.string.cd_edited_photo),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Compare Before/After pill (press & hold or tap)
        Surface(
            shape = CircleShape,
            color = if (state.isComparingOriginal) {
                MaterialTheme.colorScheme.primary
            } else {
                Color(0xBB0B0E17)
            },
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .testTag("compare_before_after_button")
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onSetCompareOriginal(true)
                            tryAwaitRelease()
                            onSetCompareOriginal(false)
                        }
                    )
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Compare,
                    contentDescription = stringResource(R.string.cd_compare_before_after),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (state.isComparingOriginal) "Asli" else "Tahan: Asli",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        // Active AI Provider Pill
        Surface(
            shape = CircleShape,
            color = Color(0xBB0B0E17),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.geminiSettings.isUsingPersonalToken) {
                                EmeraldSuccess
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                )
                Text(
                    text = if (state.geminiSettings.isUsingPersonalToken) {
                        "Gemini Pribadi"
                    } else {
                        "Gemini Cloud"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        // AI Processing Overlay
        AnimatedVisibility(
            visible = state.aiStatus is AiTaskStatus.Processing,
            modifier = Modifier.fillMaxSize()
        ) {
            val proc = state.aiStatus as? AiTaskStatus.Processing
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC0B0E17)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = proc?.title ?: "Memproses dengan Gemini...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = proc?.subtitle ?: "Mohon tunggu sebentar (estimasi 15-45 detik)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Error Banner Overlay
        AnimatedVisibility(
            visible = state.aiStatus is AiTaskStatus.Error,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            val err = state.aiStatus as? AiTaskStatus.Error
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.94f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = err?.message ?: "Terjadi kesalahan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onOpenSettings) {
                            Text("Cek Token Gemini", color = Color.White)
                        }
                        TextButton(onClick = onDismissAiStatus) {
                            Text("Tutup", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: StudioTab) = when (tab) {
    StudioTab.BACKGROUND -> Icons.Default.LayersClear
    StudioTab.PAS_FOTO -> Icons.Default.Badge
    StudioTab.SHARPEN -> Icons.Default.AutoFixHigh
    StudioTab.EFFECTS -> Icons.Default.ColorLens
}
