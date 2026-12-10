package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore by preferencesDataStore(name = "lensa_studio_prefs")

enum class AiProviderMode {
    FIREBASE_DEFAULT,
    PERSONAL_TOKEN
}

data class GeminiSettings(
    val providerMode: AiProviderMode = AiProviderMode.FIREBASE_DEFAULT,
    val personalApiKey: String = "",
    val personalImageModel: String = DEFAULT_PERSONAL_IMAGE_MODEL,
    val personalTextModel: String = DEFAULT_PERSONAL_TEXT_MODEL,
    val isPersonalTokenVerified: Boolean = false
) {
    val isUsingPersonalToken: Boolean
        get() = providerMode == AiProviderMode.PERSONAL_TOKEN && personalApiKey.isNotBlank()

    companion object {
        const val DEFAULT_PERSONAL_IMAGE_MODEL = "gemini-2.5-flash-image"
        const val DEFAULT_PERSONAL_TEXT_MODEL = "gemini-2.5-flash"

        val SUPPORTED_PERSONAL_IMAGE_MODELS = listOf(
            "gemini-2.5-flash-image" to "Gemini 2.5 Flash Image (Cepat)",
            "gemini-3.1-flash-image-preview" to "Gemini 3.1 Flash Image (Detail)",
            "gemini-3-pro-image-preview" to "Gemini 3 Pro Image (Studio Pro)"
        )
    }
}

class GeminiSettingsRepository(private val context: Context) {
    private object Keys {
        val PROVIDER_MODE = stringPreferencesKey("provider_mode")
        val PERSONAL_API_KEY = stringPreferencesKey("personal_api_key")
        val PERSONAL_IMAGE_MODEL = stringPreferencesKey("personal_image_model")
        val PERSONAL_TEXT_MODEL = stringPreferencesKey("personal_text_model")
        val TOKEN_VERIFIED = booleanPreferencesKey("token_verified")
    }

    val settingsFlow: Flow<GeminiSettings> = context.studioDataStore.data.map { prefs ->
        val modeName = prefs[Keys.PROVIDER_MODE] ?: AiProviderMode.FIREBASE_DEFAULT.name
        val mode = runCatching { AiProviderMode.valueOf(modeName) }
            .getOrDefault(AiProviderMode.FIREBASE_DEFAULT)

        GeminiSettings(
            providerMode = mode,
            personalApiKey = prefs[Keys.PERSONAL_API_KEY] ?: "",
            personalImageModel = prefs[Keys.PERSONAL_IMAGE_MODEL]
                ?: GeminiSettings.DEFAULT_PERSONAL_IMAGE_MODEL,
            personalTextModel = prefs[Keys.PERSONAL_TEXT_MODEL]
                ?: GeminiSettings.DEFAULT_PERSONAL_TEXT_MODEL,
            isPersonalTokenVerified = prefs[Keys.TOKEN_VERIFIED] ?: false
        )
    }

    suspend fun saveSettings(
        providerMode: AiProviderMode,
        personalApiKey: String,
        personalImageModel: String,
        isVerified: Boolean
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_MODE] = providerMode.name
            prefs[Keys.PERSONAL_API_KEY] = personalApiKey.trim()
            prefs[Keys.PERSONAL_IMAGE_MODEL] = personalImageModel.trim()
                .ifBlank { GeminiSettings.DEFAULT_PERSONAL_IMAGE_MODEL }
            prefs[Keys.TOKEN_VERIFIED] = isVerified
        }
    }

    suspend fun clearPersonalToken() {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PROVIDER_MODE] = AiProviderMode.FIREBASE_DEFAULT.name
            prefs[Keys.PERSONAL_API_KEY] = ""
            prefs[Keys.TOKEN_VERIFIED] = false
        }
    }
}
