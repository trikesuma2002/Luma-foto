package com.example.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.data.GeminiSettings
import com.example.imaging.ColorAdjustments
import com.example.imaging.ImageProcessingEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiPhotoService"
private const val IMAGE_EDIT_TIMEOUT_MS = 60_000L
private const val PRIMARY_TEXT_TIMEOUT_MS = 25_000L
private const val FALLBACK_TEXT_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class AutoColorSuggestion(
    val adjustments: ColorAdjustments,
    val summary: String
)

class GeminiPhotoService {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    // Lazily initialized Firebase AI Logic image editing model
    private val firebaseImageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val autoColorSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "brightness" to Schema.double(description = "Exposure shift between -0.25 and 0.25"),
                "contrast" to Schema.double(description = "Contrast multiplier between 0.85 and 1.35"),
                "saturation" to Schema.double(description = "Color saturation multiplier between 0.85 and 1.35"),
                "warmth" to Schema.double(description = "Temperature shift between -0.20 and 0.20"),
                "sharpness" to Schema.double(description = "Sharpness boost between 0.0 and 0.50"),
                "vignette" to Schema.double(description = "Subtle vignette between 0.0 and 0.25"),
                "summary" to Schema.string(description = "Short natural Indonesian explanation of color adjustments")
            )
        )
    }

    private fun autoColorConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = autoColorSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryColorModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = autoColorConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackColorModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = autoColorConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun removeBackgroundCutout(
        source: Bitmap,
        settings: GeminiSettings
    ): Bitmap {
        val scaled = ImageProcessingEngine.downscaleIfNeeded(source, 1280)
        val prompt = """
            Isolate the main foreground subject(s) in this photo cleanly and place them on a completely uniform, flat, solid neon chroma-key green background (#00FF00).
            Rules:
            - Keep the foreground subject(s) 100% intact with identical pose, facial features, hair strands, clothing, and lighting.
            - Fill the entire background strictly with solid pure #00FF00 green with NO gradients, NO floor shadows, NO textures, and NO green tint on the subject.
            - Make edges around hair, shoulders, and objects crisp and accurate.
        """.trimIndent()

        val chromaResult = editImage(scaled, prompt, settings)
        return ImageProcessingEngine.extractChromaKeyCutout(chromaResult)
    }

    suspend fun harmonizeBackgroundBlend(
        source: Bitmap,
        sceneDescription: String,
        settings: GeminiSettings
    ): Bitmap {
        val scaled = ImageProcessingEngine.downscaleIfNeeded(source, 1280)
        val prompt = """
            Replace the background behind the main subject with: $sceneDescription.
            Keep the person/subject's face, expression, identity, and proportions completely faithful and sharp.
            Naturally match ambient lighting, soft rim light, and depth-of-field bokeh so the composite looks like a real professional photograph.
        """.trimIndent()
        return editImage(scaled, prompt, settings)
    }

    suspend fun sharpenAndEnhance(
        source: Bitmap,
        intensityLabel: String,
        settings: GeminiSettings
    ): Bitmap {
        val scaled = ImageProcessingEngine.downscaleIfNeeded(source, 1400)
        val prompt = """
            Enhance and sharpen this photograph ($intensityLabel restoration).
            Improve fine detail clarity, crispness of eyes/hair/edges, reduce motion blur, grain, and JPEG compression artifacts.
            CRITICAL: Preserve the exact person's facial identity, skin tone, clothing, background composition, and framing without altering features or adding objects.
        """.trimIndent()
        return editImage(scaled, prompt, settings)
    }

    suspend fun polishPasFotoFormal(
        source: Bitmap,
        bgColorName: String,
        bgHex: String,
        attireStyle: String,
        settings: GeminiSettings
    ): Bitmap {
        val scaled = ImageProcessingEngine.downscaleIfNeeded(source, 1200)
        val prompt = """
            Create an official studio ID / passport photograph (Pas Foto) based on this person.
            - Keep the person's exact face, facial structure, eyes, nose, mouth, skin tone, and hair 100% identical and recognizable.
            - Dress the person neatly in $attireStyle, facing straight forward with balanced studio lighting.
            - Place them in front of a completely solid, flat, uniform $bgColorName studio backdrop ($bgHex) with no shadows or gradients.
            - Clean, sharp, high-resolution portrait quality.
        """.trimIndent()
        return editImage(scaled, prompt, settings)
    }

    suspend fun analyzeAutoColor(
        source: Bitmap,
        settings: GeminiSettings
    ): AutoColorSuggestion {
        val scaled = ImageProcessingEngine.downscaleIfNeeded(source, 720)
        val instruction = """
            Analyze the exposure, white balance, contrast, and saturation of this photo as a professional colorist.
            Provide optimal balanced correction values so the photo looks vivid, natural, and well-lit.
            Write the "summary" field in concise natural Indonesian (max 15 words), explaining what you improved.
        """.trimIndent()

        val jsonStr = if (settings.isUsingPersonalToken) {
            analyzeAutoColorViaPersonalKey(scaled, instruction, settings)
        } else {
            analyzeAutoColorViaFirebase(scaled, instruction)
        }

        val json = JSONObject(jsonStr)
        val adj = ColorAdjustments(
            brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.30f, 0.30f),
            contrast = json.optDouble("contrast", 1.08).toFloat().coerceIn(0.75f, 1.45f),
            saturation = json.optDouble("saturation", 1.1).toFloat().coerceIn(0.6f, 1.5f),
            warmth = json.optDouble("warmth", 0.0).toFloat().coerceIn(-0.25f, 0.25f),
            sharpness = json.optDouble("sharpness", 0.18).toFloat().coerceIn(0f, 0.65f),
            vignette = json.optDouble("vignette", 0.08).toFloat().coerceIn(0f, 0.35f)
        )
        val summary = json.optString("summary", "Keseimbangan warna, kontras, dan pencahayaan disesuaikan oleh AI.")
        return AutoColorSuggestion(adj, summary)
    }

    suspend fun verifyPersonalToken(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = apiKey.trim()
            require(cleaned.isNotBlank()) { "Token API tidak boleh kosong." }
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=20")
                .addHeader("x-goog-api-key", cleaned)
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = extractGoogleErrorMessage(bodyText)
                        ?: "Token ditolak (HTTP ${response.code})"
                    throw IllegalStateException(msg)
                }
                val json = JSONObject(bodyText)
                val models = json.optJSONArray("models")
                val count = models?.length() ?: 0
                "Token valid! Terhubung ke akun Gemini ($count model tersedia)."
            }
        }
    }

    private suspend fun editImage(
        bitmap: Bitmap,
        instruction: String,
        settings: GeminiSettings
    ): Bitmap {
        return if (settings.isUsingPersonalToken) {
            editImageViaPersonalKey(bitmap, instruction, settings)
        } else {
            editImageViaFirebase(bitmap, instruction)
        }
    }

    private suspend fun editImageViaFirebase(bitmap: Bitmap, instruction: String): Bitmap {
        return withTimeout(IMAGE_EDIT_TIMEOUT_MS) {
            val response = firebaseImageModel.generateContent(
                content {
                    image(bitmap)
                    text(instruction)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image
                ?: throw IllegalStateException("Gemini tidak mengembalikan hasil gambar. Coba lagi dengan foto yang lebih jelas.")
        }
    }

    private suspend fun editImageViaPersonalKey(
        bitmap: Bitmap,
        instruction: String,
        settings: GeminiSettings
    ): Bitmap = withContext(Dispatchers.IO) {
        val base64 = bitmapToBase64Jpeg(bitmap)
        val model = settings.personalImageModel.ifBlank { GeminiSettings.DEFAULT_PERSONAL_IMAGE_MODEL }
        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", base64)
                            })
                        })
                        put(JSONObject().apply {
                            put("text", instruction)
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply {
                    put("IMAGE")
                })
            })
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .addHeader("x-goog-api-key", settings.personalApiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        withTimeout(IMAGE_EDIT_TIMEOUT_MS) {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = extractGoogleErrorMessage(body)
                        ?: "Gagal memanggil Gemini API (HTTP ${response.code})"
                    throw IllegalStateException(err)
                }
                val root = JSONObject(body)
                val parts = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?: throw IllegalStateException("Respons Gemini kosong.")

                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inlineData = part.optJSONObject("inlineData")
                        ?: part.optJSONObject("inline_data")
                    val b64 = inlineData?.optString("data")
                    if (!b64.isNullOrBlank()) {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (decoded != null) return@withTimeout decoded
                    }
                }
                throw IllegalStateException("Model pribadi ($model) tidak mengembalikan gambar. Pastikan model mendukung output gambar.")
            }
        }
    }

    private suspend fun analyzeAutoColorViaFirebase(bitmap: Bitmap, instruction: String): String {
        val prompt = content {
            image(bitmap)
            text(instruction)
        }
        return runTextWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
    }

    private suspend fun analyzeAutoColorViaPersonalKey(
        bitmap: Bitmap,
        instruction: String,
        settings: GeminiSettings
    ): String = withContext(Dispatchers.IO) {
        val base64 = bitmapToBase64Jpeg(bitmap)
        val model = settings.personalTextModel.ifBlank { GeminiSettings.DEFAULT_PERSONAL_TEXT_MODEL }
        val schemaJson = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("brightness", JSONObject().put("type", "NUMBER"))
                put("contrast", JSONObject().put("type", "NUMBER"))
                put("saturation", JSONObject().put("type", "NUMBER"))
                put("warmth", JSONObject().put("type", "NUMBER"))
                put("sharpness", JSONObject().put("type", "NUMBER"))
                put("vignette", JSONObject().put("type", "NUMBER"))
                put("summary", JSONObject().put("type", "STRING"))
            })
            put("required", JSONArray(listOf("brightness", "contrast", "saturation", "warmth", "sharpness", "vignette", "summary")))
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("inlineData", JSONObject().apply {
                                put("mimeType", "image/jpeg")
                                put("data", base64)
                            })
                        })
                        put(JSONObject().apply { put("text", instruction) })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schemaJson)
            })
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .addHeader("x-goog-api-key", settings.personalApiKey.trim())
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        withTimeout(PRIMARY_TEXT_TIMEOUT_MS) {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = extractGoogleErrorMessage(body) ?: "HTTP ${response.code}"
                    throw IllegalStateException(err)
                }
                val root = JSONObject(body)
                root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("Respons analisis warna kosong.")
            }
        }
    }

    private suspend fun <T> runTextWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TEXT_TIMEOUT_MS) { block(primaryColorModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary color model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary color model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TEXT_TIMEOUT_MS) { block(fallbackColorModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractGoogleErrorMessage(body: String): String? {
        return runCatching {
            JSONObject(body).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
