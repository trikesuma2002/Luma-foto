package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.GeminiPhotoService
import com.example.data.AiProviderMode
import com.example.data.GeminiSettings
import com.example.data.GeminiSettingsRepository
import com.example.imaging.BackgroundStyle
import com.example.imaging.CinematicFilter
import com.example.imaging.ColorAdjustments
import com.example.imaging.ImageProcessingEngine
import com.example.imaging.PasFotoSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "StudioViewModel"

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = GeminiSettingsRepository(application.applicationContext)
    private val aiService = GeminiPhotoService()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val undoStack = mutableListOf<Bitmap>()
    private var renderJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { settings ->
                _uiState.update { it.copy(geminiSettings = settings) }
            }
        }
    }

    fun openSamplePortrait() {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                BitmapFactory.decodeResource(
                    getApplication<Application>().resources,
                    R.drawable.img_sample_portrait
                )
            }
            if (bmp != null) {
                startEditingBitmap(bmp)
            } else {
                showSnackbar("Gagal memuat foto contoh.")
            }
        }
    }

    fun loadPhotoFromUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = ImageProcessingEngine.loadBitmapFromUri(
                getApplication<Application>().applicationContext,
                uri
            )
            if (bmp != null) {
                startEditingBitmap(bmp)
            } else {
                showSnackbar("Gagal membaca foto yang dipilih.")
            }
        }
    }

    fun loadCustomBackgroundUri(uri: Uri) {
        viewModelScope.launch {
            val bgBmp = ImageProcessingEngine.loadBitmapFromUri(
                getApplication<Application>().applicationContext,
                uri,
                maxDim = 1400
            )
            if (bgBmp == null) {
                showSnackbar("Gagal memuat gambar latar belakang.")
                return@launch
            }
            val currentCutout = _uiState.value.cutoutBitmap
            if (currentCutout != null) {
                pushUndoSnapshot()
                val composited = ImageProcessingEngine.compositeWithBackground(
                    getApplication<Application>().applicationContext,
                    currentCutout,
                    BackgroundStyle.CustomBitmap(bgBmp)
                )
                _uiState.update {
                    it.copy(
                        customBgBitmap = bgBmp,
                        selectedBgId = "custom",
                        baseBitmap = composited,
                        undoCount = undoStack.size
                    )
                }
                schedulePreviewRender()
            } else {
                _uiState.update {
                    it.copy(
                        customBgBitmap = bgBmp,
                        selectedBgId = "custom"
                    )
                }
                showSnackbar("Latar kustom siap! Klik 'Hapus Background (AI)' untuk menempelkan subjek.")
            }
        }
    }

    private fun startEditingBitmap(bitmap: Bitmap) {
        undoStack.clear()
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        _uiState.value = StudioUiState(
            currentScreen = AppScreen.EDITOR,
            selectedTab = StudioTab.BACKGROUND,
            originalBitmap = copy,
            baseBitmap = copy,
            previewBitmap = copy,
            geminiSettings = _uiState.value.geminiSettings
        )
    }

    fun navigateHome() {
        _uiState.update { it.copy(currentScreen = AppScreen.HOME, aiStatus = AiTaskStatus.Idle) }
    }

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _uiState.update {
            it.copy(
                baseBitmap = prev,
                undoCount = undoStack.size,
                aiStatus = AiTaskStatus.Idle
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun resetToOriginal() {
        val original = _uiState.value.originalBitmap ?: return
        pushUndoSnapshot()
        _uiState.update {
            it.copy(
                baseBitmap = original.copy(Bitmap.Config.ARGB_8888, true),
                cutoutBitmap = null,
                selectedBgId = "transparent",
                selectedFilter = CinematicFilter.ORIGINAL,
                adjustments = ColorAdjustments(),
                aiColorSummary = null,
                pasFotoZoom = 1f,
                pasFotoPanX = 0f,
                pasFotoPanY = 0f,
                undoCount = undoStack.size,
                aiStatus = AiTaskStatus.Idle
            )
        }
        schedulePreviewRender(immediate = true)
    }

    private fun pushUndoSnapshot() {
        val current = _uiState.value.baseBitmap ?: return
        if (undoStack.size >= 8) {
            undoStack.removeAt(0)
        }
        undoStack.add(current.copy(Bitmap.Config.ARGB_8888, true))
    }

    // --- Background Removal & Replacement ---

    fun removeBackgroundWithAi() {
        val current = _uiState.value.baseBitmap ?: return
        runAiImageTask(
            title = "Menghapus Latar Belakang...",
            subtitle = "Gemini AI sedang memisahkan subjek dengan presisi"
        ) { settings ->
            val cutout = aiService.removeBackgroundCutout(current, settings)
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    cutoutBitmap = cutout,
                    baseBitmap = cutout,
                    selectedBgId = "transparent",
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            "Latar belakang berhasil dihapus!"
        }
    }

    fun selectBackgroundPreset(option: BgPresetOption) {
        viewModelScope.launch {
            val cutout = _uiState.value.cutoutBitmap
            if (cutout == null) {
                _uiState.update { it.copy(selectedBgId = option.id) }
                if (option.id != "transparent") {
                    showSnackbar("Klik 'Hapus Background (AI)' dulu, atau gunakan 'AI Blend Latar' di bawah.")
                }
                return@launch
            }
            pushUndoSnapshot()
            val composited = ImageProcessingEngine.compositeWithBackground(
                getApplication<Application>().applicationContext,
                cutout,
                option.style
            )
            _uiState.update {
                it.copy(
                    selectedBgId = option.id,
                    baseBitmap = composited,
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
        }
    }

    fun harmonizeBackgroundWithAi(scenePrompt: String) {
        val current = _uiState.value.baseBitmap ?: return
        runAiImageTask(
            title = "Mengganti & Menyelaraskan Latar...",
            subtitle = "Gemini AI menyesuaikan pencahayaan dan suasana latar baru"
        ) { settings ->
            val blended = aiService.harmonizeBackgroundBlend(current, scenePrompt, settings)
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    baseBitmap = blended,
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            "Latar belakang berhasil diganti dengan pencahayaan natural!"
        }
    }

    // --- Pas Foto Studio ---

    fun selectPasFotoSize(size: PasFotoSize) {
        _uiState.update { it.copy(pasFotoSize = size) }
    }

    fun selectPasFotoBg(option: BgPresetOption) {
        viewModelScope.launch {
            val cutout = _uiState.value.cutoutBitmap
            if (cutout != null) {
                pushUndoSnapshot()
                val composited = ImageProcessingEngine.compositeWithBackground(
                    getApplication<Application>().applicationContext,
                    cutout,
                    option.style
                )
                _uiState.update {
                    it.copy(
                        pasFotoBgId = option.id,
                        baseBitmap = composited,
                        undoCount = undoStack.size
                    )
                }
                schedulePreviewRender(immediate = true)
            } else {
                _uiState.update { it.copy(pasFotoBgId = option.id) }
            }
        }
    }

    fun selectPasFotoAttire(index: Int) {
        _uiState.update { it.copy(pasFotoAttireIndex = index) }
    }

    fun updatePasFotoTransform(zoomDelta: Float, panXDelta: Float, panYDelta: Float) {
        _uiState.update { state ->
            state.copy(
                pasFotoZoom = (state.pasFotoZoom * zoomDelta).coerceIn(0.8f, 3.0f),
                pasFotoPanX = (state.pasFotoPanX + panXDelta).coerceIn(-0.45f, 0.45f),
                pasFotoPanY = (state.pasFotoPanY + panYDelta).coerceIn(-0.45f, 0.45f)
            )
        }
    }

    fun resetPasFotoFraming() {
        _uiState.update {
            it.copy(pasFotoZoom = 1f, pasFotoPanX = 0f, pasFotoPanY = 0f)
        }
    }

    fun autoCreatePasFotoBackground() {
        val current = _uiState.value.baseBitmap ?: return
        val bgOption = StudioPresets.pasFotoColors.firstOrNull {
            it.id == _uiState.value.pasFotoBgId
        } ?: StudioPresets.pasFotoColors.first()

        runAiImageTask(
            title = "Membuat Latar Pas Foto...",
            subtitle = "Menghapus latar lama & memasang latar ${bgOption.label}"
        ) { settings ->
            val cutout = aiService.removeBackgroundCutout(current, settings)
            val composited = ImageProcessingEngine.compositeWithBackground(
                getApplication<Application>().applicationContext,
                cutout,
                bgOption.style
            )
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    cutoutBitmap = cutout,
                    baseBitmap = composited,
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            "Latar Pas Foto ${bgOption.label} siap! Sesuaikan posisi wajah lalu klik Terapkan Crop."
        }
    }

    fun polishPasFotoAttireWithAi() {
        val current = _uiState.value.baseBitmap ?: return
        val bgOption = StudioPresets.pasFotoColors.firstOrNull {
            it.id == _uiState.value.pasFotoBgId
        } ?: StudioPresets.pasFotoColors.first()
        val hex = String.format("#%06X", 0xFFFFFF and ((bgOption.previewColorHex ?: 0xFFD32F2F).toInt()))
        val attire = StudioPresets.attireOptions.getOrElse(_uiState.value.pasFotoAttireIndex) {
            StudioPresets.attireOptions.first()
        }

        runAiImageTask(
            title = "Merapikan Pas Foto Formal...",
            subtitle = "Gemini AI menyesuaikan ${attire.first} & pencahayaan studio"
        ) { settings ->
            val polished = aiService.polishPasFotoFormal(
                source = current,
                bgColorName = bgOption.label,
                bgHex = hex,
                attireStyle = attire.second,
                settings = settings
            )
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    baseBitmap = polished,
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            "Pas Foto formal berhasil dibuat!"
        }
    }

    fun applyPasFotoCrop() {
        val currentRendered = _uiState.value.previewBitmap ?: _uiState.value.baseBitmap ?: return
        viewModelScope.launch {
            val state = _uiState.value
            pushUndoSnapshot()
            val cropped = ImageProcessingEngine.renderPasFoto(
                source = currentRendered,
                size = state.pasFotoSize,
                zoom = state.pasFotoZoom,
                panXFraction = state.pasFotoPanX,
                panYFraction = state.pasFotoPanY
            )
            _uiState.update {
                it.copy(
                    baseBitmap = cropped,
                    cutoutBitmap = null,
                    selectedFilter = CinematicFilter.ORIGINAL,
                    adjustments = ColorAdjustments(),
                    pasFotoZoom = 1f,
                    pasFotoPanX = 0f,
                    pasFotoPanY = 0f,
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            showSnackbar("Crop Pas Foto ${state.pasFotoSize.label} (${state.pasFotoSize.outputWidthPx}x${state.pasFotoSize.outputHeightPx}px) diterapkan!")
        }
    }

    // --- Sharpen & Enhance ---

    fun sharpenWithAi(intensityLabel: String) {
        val current = _uiState.value.previewBitmap ?: _uiState.value.baseBitmap ?: return
        runAiImageTask(
            title = "Mempertajam & Restorasi HD...",
            subtitle = "Gemini AI memperjelas detail wajah, tepi, dan tekstur"
        ) { settings ->
            val enhanced = aiService.sharpenAndEnhance(current, intensityLabel, settings)
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    baseBitmap = enhanced,
                    selectedFilter = CinematicFilter.ORIGINAL,
                    adjustments = ColorAdjustments(),
                    undoCount = undoStack.size
                )
            }
            schedulePreviewRender(immediate = true)
            "Kualitas & ketajaman foto berhasil ditingkatkan!"
        }
    }

    // --- Visual Effects & Auto Color ---

    fun selectCinematicFilter(filter: CinematicFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
        schedulePreviewRender()
    }

    fun updateAdjustments(transform: (ColorAdjustments) -> ColorAdjustments) {
        _uiState.update { it.copy(adjustments = transform(it.adjustments)) }
        schedulePreviewRender()
    }

    fun resetEffects() {
        _uiState.update {
            it.copy(
                selectedFilter = CinematicFilter.ORIGINAL,
                adjustments = ColorAdjustments(),
                aiColorSummary = null
            )
        }
        schedulePreviewRender(immediate = true)
    }

    fun autoColorWithGeminiAi() {
        val current = _uiState.value.baseBitmap ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    aiStatus = AiTaskStatus.Processing(
                        title = "Menganalisis Warna Otomatis...",
                        subtitle = "Gemini AI mengevaluasi pencahayaan, kontras, dan suhu warna"
                    )
                )
            }
            try {
                val suggestion = aiService.analyzeAutoColor(current, _uiState.value.geminiSettings)
                _uiState.update {
                    it.copy(
                        adjustments = suggestion.adjustments,
                        aiColorSummary = suggestion.summary,
                        aiStatus = AiTaskStatus.Success(suggestion.summary)
                    )
                }
                schedulePreviewRender(immediate = true)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Auto color timed out", e)
                _uiState.update {
                    it.copy(aiStatus = AiTaskStatus.Error("Analisis warna kehabisan waktu. Silakan coba lagi."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto color failed", e)
                _uiState.update {
                    it.copy(aiStatus = AiTaskStatus.Error(e.localizedMessage ?: "Gagal menganalisis warna."))
                }
            }
        }
    }

    fun quickLocalAutoColor() {
        val current = _uiState.value.baseBitmap ?: return
        viewModelScope.launch {
            val adj = ImageProcessingEngine.computeQuickAutoColor(current)
            _uiState.update {
                it.copy(
                    adjustments = adj,
                    aiColorSummary = "Penyesuaian warna cepat lokal diterapkan (kecerahan, kontras, dan saturasi)."
                )
            }
            schedulePreviewRender(immediate = true)
        }
    }

    private fun schedulePreviewRender(immediate: Boolean = false) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            if (!immediate) delay(45L)
            val state = _uiState.value
            val base = state.baseBitmap ?: return@launch
            val rendered = ImageProcessingEngine.applyVisualEffects(
                source = base,
                filter = state.selectedFilter,
                adjustments = state.adjustments
            )
            _uiState.update { it.copy(previewBitmap = rendered) }
        }
    }

    // --- Export & Share ---

    fun saveToGallery() {
        val bmp = _uiState.value.previewBitmap ?: _uiState.value.baseBitmap ?: return
        val asPng = _uiState.value.selectedBgId == "transparent" && _uiState.value.cutoutBitmap != null
        viewModelScope.launch {
            val result = ImageProcessingEngine.saveBitmapToGallery(
                getApplication<Application>().applicationContext,
                bmp,
                asPng = asPng
            )
            result.onSuccess { path ->
                val formatLabel = if (asPng) "PNG Transparan" else "JPEG HD"
                showSnackbar("Foto ($formatLabel) tersimpan di $path")
            }.onFailure { err ->
                showSnackbar("Gagal menyimpan: ${err.localizedMessage}")
            }
        }
    }

    fun prepareSharePhoto() {
        val bmp = _uiState.value.previewBitmap ?: _uiState.value.baseBitmap ?: return
        val asPng = _uiState.value.selectedBgId == "transparent" && _uiState.value.cutoutBitmap != null
        viewModelScope.launch {
            val result = ImageProcessingEngine.createShareUri(
                getApplication<Application>().applicationContext,
                bmp,
                asPng = asPng
            )
            result.onSuccess { uri ->
                _uiState.update { it.copy(shareUriPending = uri) }
            }.onFailure { err ->
                showSnackbar("Gagal menyiapkan file bagikan: ${err.localizedMessage}")
            }
        }
    }

    fun consumeShareUri() {
        _uiState.update { it.copy(shareUriPending = null) }
    }

    // --- Personal Gemini Account Token Settings ---

    fun openSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = true, tokenVerifyStatus = TokenVerifyStatus.Idle) }
    }

    fun closeSettingsSheet() {
        _uiState.update { it.copy(isSettingsSheetOpen = false) }
    }

    fun verifyAndSavePersonalToken(apiKey: String, imageModel: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(tokenVerifyStatus = TokenVerifyStatus.Testing) }
            val result = aiService.verifyPersonalToken(apiKey)
            result.onSuccess { message ->
                settingsRepo.saveSettings(
                    providerMode = AiProviderMode.PERSONAL_TOKEN,
                    personalApiKey = apiKey,
                    personalImageModel = imageModel,
                    isVerified = true
                )
                _uiState.update {
                    it.copy(tokenVerifyStatus = TokenVerifyStatus.Valid(message))
                }
                showSnackbar("Token Gemini pribadi aktif!")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        tokenVerifyStatus = TokenVerifyStatus.Invalid(
                            err.localizedMessage ?: "Token tidak valid atau jaringan bermasalah."
                        )
                    )
                }
            }
        }
    }

    fun switchToFirebaseDefault() {
        viewModelScope.launch {
            val current = _uiState.value.geminiSettings
            settingsRepo.saveSettings(
                providerMode = AiProviderMode.FIREBASE_DEFAULT,
                personalApiKey = current.personalApiKey,
                personalImageModel = current.personalImageModel,
                isVerified = current.isPersonalTokenVerified
            )
            _uiState.update { it.copy(tokenVerifyStatus = TokenVerifyStatus.Idle) }
            showSnackbar("Menggunakan koneksi Gemini Studio bawaan (Firebase AI).")
        }
    }

    fun clearPersonalToken() {
        viewModelScope.launch {
            settingsRepo.clearPersonalToken()
            _uiState.update { it.copy(tokenVerifyStatus = TokenVerifyStatus.Idle) }
            showSnackbar("Token pribadi dihapus.")
        }
    }

    fun dismissAiStatus() {
        _uiState.update { it.copy(aiStatus = AiTaskStatus.Idle) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun runAiImageTask(
        title: String,
        subtitle: String,
        block: suspend (GeminiSettings) -> String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(aiStatus = AiTaskStatus.Processing(title, subtitle)) }
            try {
                val successMsg = block(_uiState.value.geminiSettings)
                _uiState.update { it.copy(aiStatus = AiTaskStatus.Success(successMsg)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI image task timed out", e)
                _uiState.update {
                    it.copy(
                        aiStatus = AiTaskStatus.Error(
                            "Proses Gemini melebihi batas waktu (60 detik). Pastikan koneksi internet stabil lalu coba lagi."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image task failed", e)
                _uiState.update {
                    it.copy(
                        aiStatus = AiTaskStatus.Error(
                            e.localizedMessage ?: "Terjadi kesalahan saat memproses gambar dengan Gemini."
                        )
                    )
                }
            }
        }
    }
}
