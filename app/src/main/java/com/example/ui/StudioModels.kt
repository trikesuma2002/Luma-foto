package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.R
import com.example.data.GeminiSettings
import com.example.imaging.BackgroundStyle
import com.example.imaging.CinematicFilter
import com.example.imaging.ColorAdjustments
import com.example.imaging.PasFotoSize

enum class AppScreen {
    HOME,
    EDITOR
}

enum class StudioTab(val label: String) {
    BACKGROUND("Latar Belakang"),
    PAS_FOTO("Pas Foto"),
    SHARPEN("Pertajam"),
    EFFECTS("Efek & Warna")
}

sealed interface AiTaskStatus {
    data object Idle : AiTaskStatus
    data class Processing(val title: String, val subtitle: String) : AiTaskStatus
    data class Success(val message: String) : AiTaskStatus
    data class Error(val message: String) : AiTaskStatus
}

sealed interface TokenVerifyStatus {
    data object Idle : TokenVerifyStatus
    data object Testing : TokenVerifyStatus
    data class Valid(val message: String) : TokenVerifyStatus
    data class Invalid(val message: String) : TokenVerifyStatus
}

data class BgPresetOption(
    val id: String,
    val label: String,
    val style: BackgroundStyle,
    val previewColorHex: Long? = null,
    val previewGradientEndHex: Long? = null,
    val previewDrawableRes: Int? = null,
    val aiScenePrompt: String? = null
)

object StudioPresets {
    val backgroundOptions: List<BgPresetOption> = listOf(
        BgPresetOption(
            id = "transparent",
            label = "Transparan",
            style = BackgroundStyle.Transparent
        ),
        BgPresetOption(
            id = "white",
            label = "Putih Bersih",
            style = BackgroundStyle.Solid("white", "Putih Bersih", 0xFFFFFFFF.toInt()),
            previewColorHex = 0xFFFFFFFF,
            aiScenePrompt = "a clean bright pure white studio photography cyclorama backdrop with soft natural lighting"
        ),
        BgPresetOption(
            id = "red_id",
            label = "Merah Resmi",
            style = BackgroundStyle.Solid("red_id", "Merah Resmi", 0xFFD32F2F.toInt()),
            previewColorHex = 0xFFD32F2F,
            aiScenePrompt = "a flat official Indonesian red studio ID backdrop (#D32F2F) with balanced studio lighting"
        ),
        BgPresetOption(
            id = "blue_id",
            label = "Biru Resmi",
            style = BackgroundStyle.Solid("blue_id", "Biru Resmi", 0xFF1565C0.toInt()),
            previewColorHex = 0xFF1565C0,
            aiScenePrompt = "a flat official Indonesian royal blue studio ID backdrop (#1565C0) with balanced studio lighting"
        ),
        BgPresetOption(
            id = "grad_studio",
            label = "Gradasi Indigo",
            style = BackgroundStyle.Gradient(
                "grad_studio",
                "Gradasi Indigo",
                0xFF1E1B4B.toInt(),
                0xFF0E7490.toInt()
            ),
            previewColorHex = 0xFF1E1B4B,
            previewGradientEndHex = 0xFF0E7490,
            aiScenePrompt = "a moody modern studio gradient backdrop transitioning from deep indigo to cool teal with soft rim light"
        ),
        BgPresetOption(
            id = "grad_warm",
            label = "Gradasi Hangat",
            style = BackgroundStyle.Gradient(
                "grad_warm",
                "Gradasi Hangat",
                0xFF7C2D12.toInt(),
                0xFFF59E0B.toInt()
            ),
            previewColorHex = 0xFF7C2D12,
            previewGradientEndHex = 0xFFF59E0B,
            aiScenePrompt = "a warm editorial studio backdrop with rich amber and sunset tones"
        ),
        BgPresetOption(
            id = "office",
            label = "Kantor Modern",
            style = BackgroundStyle.DrawablePreset("office", "Kantor Modern", R.drawable.img_bg_office),
            previewDrawableRes = R.drawable.img_bg_office,
            aiScenePrompt = "a modern sunlit architectural studio office interior with soft natural bokeh and green indoor plant"
        ),
        BgPresetOption(
            id = "bokeh",
            label = "Kota Senja",
            style = BackgroundStyle.DrawablePreset("bokeh", "Kota Senja", R.drawable.img_bg_bokeh),
            previewDrawableRes = R.drawable.img_bg_bokeh,
            aiScenePrompt = "a dreamy golden hour city skyline sunset bokeh with warm amber and teal out-of-focus city lights"
        )
    )

    val pasFotoColors: List<BgPresetOption> = listOf(
        BgPresetOption(
            id = "pas_red",
            label = "Merah (#D32F2F)",
            style = BackgroundStyle.Solid("pas_red", "Merah", 0xFFD32F2F.toInt()),
            previewColorHex = 0xFFD32F2F
        ),
        BgPresetOption(
            id = "pas_blue",
            label = "Biru (#1565C0)",
            style = BackgroundStyle.Solid("pas_blue", "Biru", 0xFF1565C0.toInt()),
            previewColorHex = 0xFF1565C0
        ),
        BgPresetOption(
            id = "pas_white",
            label = "Putih (#FFFFFF)",
            style = BackgroundStyle.Solid("pas_white", "Putih", 0xFFFFFFFF.toInt()),
            previewColorHex = 0xFFFFFFFF
        ),
        BgPresetOption(
            id = "pas_gray",
            label = "Abu Studio",
            style = BackgroundStyle.Solid("pas_gray", "Abu Studio", 0xFFE2E8F0.toInt()),
            previewColorHex = 0xFFE2E8F0
        )
    )

    val attireOptions: List<Pair<String, String>> = listOf(
        "Jas & Dasi Gelap" to "a neat dark charcoal business suit jacket, crisp white collared shirt, and conservative dark tie",
        "Blazer Formal" to "a tailored navy formal blazer over a clean white collared blouse or shirt",
        "Kemeja Putih Rapi" to "a crisp, neatly pressed formal white collared button-up shirt"
    )
}

data class StudioUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val selectedTab: StudioTab = StudioTab.BACKGROUND,
    val originalBitmap: Bitmap? = null,
    val baseBitmap: Bitmap? = null,
    val cutoutBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val undoCount: Int = 0,
    val isComparingOriginal: Boolean = false,
    val selectedBgId: String = "transparent",
    val customBgBitmap: Bitmap? = null,
    val selectedFilter: CinematicFilter = CinematicFilter.ORIGINAL,
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val aiColorSummary: String? = null,
    val pasFotoSize: PasFotoSize = PasFotoSize.SIZE_3X4,
    val pasFotoBgId: String = "pas_red",
    val pasFotoAttireIndex: Int = 0,
    val pasFotoZoom: Float = 1.0f,
    val pasFotoPanX: Float = 0f,
    val pasFotoPanY: Float = 0f,
    val aiStatus: AiTaskStatus = AiTaskStatus.Idle,
    val geminiSettings: GeminiSettings = GeminiSettings(),
    val isSettingsSheetOpen: Boolean = false,
    val tokenVerifyStatus: TokenVerifyStatus = TokenVerifyStatus.Idle,
    val snackbarMessage: String? = null,
    val shareUriPending: Uri? = null
)
