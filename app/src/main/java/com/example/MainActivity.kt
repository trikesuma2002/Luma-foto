package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.ui.AiTaskStatus
import com.example.ui.AppScreen
import com.example.ui.StudioViewModel
import com.example.ui.components.GeminiSettingsSheet
import com.example.ui.screens.HomeWelcomeScreen
import com.example.ui.screens.StudioEditorScreen
import com.example.ui.theme.LensaStudioTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            LensaStudioTheme(darkTheme = true) {
                val viewModel: StudioViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

                var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

                val photoPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.loadPhotoFromUri(uri)
                    }
                }

                val customBgPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.loadCustomBackgroundUri(uri)
                    }
                }

                val cameraLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.TakePicture()
                ) { success ->
                    val captured = pendingCameraUri
                    if (success && captured != null) {
                        viewModel.loadPhotoFromUri(captured)
                    }
                }

                LaunchedEffect(uiState.snackbarMessage) {
                    val msg = uiState.snackbarMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearSnackbar()
                    }
                }

                LaunchedEffect(uiState.aiStatus) {
                    val status = uiState.aiStatus
                    if (status is AiTaskStatus.Success) {
                        snackbarHostState.showSnackbar(status.message)
                        viewModel.dismissAiStatus()
                    }
                }

                LaunchedEffect(uiState.shareUriPending) {
                    val shareUri = uiState.shareUriPending
                    if (shareUri != null) {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/*"
                            putExtra(Intent.EXTRA_STREAM, shareUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(shareIntent, "Bagikan Foto Hasil Edit"))
                        viewModel.consumeShareUri()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (uiState.currentScreen) {
                        AppScreen.HOME -> {
                            HomeWelcomeScreen(
                                geminiSettings = uiState.geminiSettings,
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                },
                                onTakePhoto = {
                                    val captureDir = File(cacheDir, "captures").apply { mkdirs() }
                                    val photoFile = File(
                                        captureDir,
                                        "capture_${System.currentTimeMillis()}.jpg"
                                    )
                                    val uri = FileProvider.getUriForFile(
                                        this@MainActivity,
                                        "${packageName}.fileprovider",
                                        photoFile
                                    )
                                    pendingCameraUri = uri
                                    cameraLauncher.launch(uri)
                                },
                                onTrySample = viewModel::openSamplePortrait,
                                onOpenSettings = viewModel::openSettingsSheet
                            )
                        }

                        AppScreen.EDITOR -> {
                            StudioEditorScreen(
                                state = uiState,
                                onNavigateBack = viewModel::navigateHome,
                                onSelectTab = viewModel::selectTab,
                                onUndo = viewModel::undo,
                                onResetAll = viewModel::resetToOriginal,
                                onSetCompareOriginal = viewModel::setComparingOriginal,
                                onSaveToGallery = viewModel::saveToGallery,
                                onSharePhoto = viewModel::prepareSharePhoto,
                                onOpenSettings = viewModel::openSettingsSheet,
                                onDismissAiStatus = viewModel::dismissAiStatus,
                                onRemoveBackground = viewModel::removeBackgroundWithAi,
                                onSelectBackground = viewModel::selectBackgroundPreset,
                                onPickCustomBackground = {
                                    customBgPickerLauncher.launch(
                                        PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                },
                                onAiHarmonizeScene = viewModel::harmonizeBackgroundWithAi,
                                onSelectPasFotoSize = viewModel::selectPasFotoSize,
                                onSelectPasFotoBg = viewModel::selectPasFotoBg,
                                onSelectPasFotoAttire = viewModel::selectPasFotoAttire,
                                onUpdatePasFotoTransform = viewModel::updatePasFotoTransform,
                                onResetPasFotoFraming = viewModel::resetPasFotoFraming,
                                onAutoPasFotoBg = viewModel::autoCreatePasFotoBackground,
                                onPolishPasFotoAttire = viewModel::polishPasFotoAttireWithAi,
                                onApplyPasFotoCrop = viewModel::applyPasFotoCrop,
                                onSharpenWithAi = viewModel::sharpenWithAi,
                                onSelectFilter = viewModel::selectCinematicFilter,
                                onAutoColorGemini = viewModel::autoColorWithGeminiAi,
                                onAutoColorLocal = viewModel::quickLocalAutoColor,
                                onUpdateAdjustments = viewModel::updateAdjustments,
                                onResetEffects = viewModel::resetEffects
                            )
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    )

                    if (uiState.isSettingsSheetOpen) {
                        GeminiSettingsSheet(
                            settings = uiState.geminiSettings,
                            verifyStatus = uiState.tokenVerifyStatus,
                            onDismiss = viewModel::closeSettingsSheet,
                            onSelectFirebaseDefault = viewModel::switchToFirebaseDefault,
                            onVerifyAndSaveToken = viewModel::verifyAndSavePersonalToken,
                            onClearToken = viewModel::clearPersonalToken
                        )
                    }
                }
            }
        }
    }
}
