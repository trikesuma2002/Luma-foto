package com.example.imaging

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class CinematicFilter(
    val id: String,
    val label: String,
    val badgeColorHex: Long
) {
    ORIGINAL("original", "Asli", 0xFF64748B),
    TEAL_ORANGE("teal_orange", "Teal & Orange", 0xFF06B6D4),
    KODACHROME("kodachrome", "Kodachrome", 0xFFF59E0B),
    NOIR("noir", "Noir Klasik", 0xFF334155),
    GOLDEN_HOUR("golden_hour", "Golden Hour", 0xFFFB923C),
    CYBER_NEON("cyber_neon", "Cyber Neon", 0xFF8B5CF6),
    PASTEL_STUDIO("pastel_studio", "Pastel Lembut", 0xFFF472B6)
}

data class ColorAdjustments(
    val brightness: Float = 0f,     // -0.5f .. +0.5f
    val contrast: Float = 1f,       // 0.5f .. 1.6f
    val saturation: Float = 1f,     // 0f .. 1.8f
    val warmth: Float = 0f,         // -0.4f .. +0.4f
    val sharpness: Float = 0f,      // 0f .. 1f
    val vignette: Float = 0f        // 0f .. 0.8f
)

enum class PasFotoSize(
    val id: String,
    val label: String,
    val subtitle: String,
    val ratioWidth: Float,
    val ratioHeight: Float,
    val outputWidthPx: Int,
    val outputHeightPx: Int
) {
    SIZE_2X3("2x3", "2 x 3", "2 x 3 cm", 2f, 3f, 600, 900),
    SIZE_3X4("3x4", "3 x 4", "3 x 4 cm", 3f, 4f, 750, 1000),
    SIZE_4X6("4x6", "4 x 6", "4 x 6 cm", 4f, 6f, 800, 1200),
    PASSPORT("passport", "Paspor", "35 x 45 mm", 35f, 45f, 700, 900),
    SQUARE("1x1", "1 x 1", "Profil / Visa", 1f, 1f, 900, 900)
}

sealed interface BackgroundStyle {
    data object Transparent : BackgroundStyle
    data class Solid(val id: String, val label: String, val colorInt: Int) : BackgroundStyle
    data class Gradient(
        val id: String,
        val label: String,
        val startColor: Int,
        val endColor: Int
    ) : BackgroundStyle
    data class DrawablePreset(val id: String, val label: String, val resId: Int) : BackgroundStyle
    data class CustomBitmap(val bitmap: Bitmap) : BackgroundStyle
}

object ImageProcessingEngine {

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) return@withContext null

            var sampleSize = 1
            while (boundsOptions.outWidth / sampleSize > maxDim * 2 ||
                boundsOptions.outHeight / sampleSize > maxDim * 2
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val rawBitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            } ?: return@withContext null

            val rotation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { exifStream ->
                    val exif = ExifInterface(exifStream)
                    when (exif.getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            val rotated = if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    .also { if (it !== rawBitmap) rawBitmap.recycle() }
            } else {
                rawBitmap
            }

            downscaleIfNeeded(rotated, maxDim)
        }

    fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = max(w, h)
        if (largest <= maxDim) {
            return if (bitmap.config != Bitmap.Config.ARGB_8888) {
                bitmap.copy(Bitmap.Config.ARGB_8888, true)
            } else {
                bitmap
            }
        }
        val scale = maxDim.toFloat() / largest.toFloat()
        val targetW = (w * scale).roundToInt().coerceAtLeast(1)
        val targetH = (h * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    /**
     * Converts a Gemini chroma-key output (#00FF00 pure green backdrop) into a genuine
     * transparent ARGB_8888 cutout with smooth alpha feathering and green spill suppression.
     */
    suspend fun extractChromaKeyCutout(chromaBitmap: Bitmap): Bitmap =
        withContext(Dispatchers.Default) {
            val w = chromaBitmap.width
            val h = chromaBitmap.height
            val pixels = IntArray(w * h)
            chromaBitmap.getPixels(pixels, 0, w, 0, 0, w, h)

            // Sample corner pixels to adapt to slight compression variations in the green screen
            val cornerSamples = listOf(
                pixels[0],
                pixels[w - 1],
                pixels[(h - 1) * w],
                pixels[h * w - 1]
            )
            var refR = 0f
            var refG = 255f
            var refB = 0f
            var validCorners = 0
            var sumR = 0f
            var sumG = 0f
            var sumB = 0f
            for (c in cornerSamples) {
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (g > r + 40 && g > b + 40) {
                    sumR += r
                    sumG += g
                    sumB += b
                    validCorners++
                }
            }
            if (validCorners > 0) {
                refR = sumR / validCorners
                refG = sumG / validCorners
                refB = sumB / validCorners
            }

            val outPixels = IntArray(w * h)
            val hsv = FloatArray(3)

            for (i in pixels.indices) {
                val px = pixels[i]
                var r = Color.red(px)
                var g = Color.green(px)
                var b = Color.blue(px)

                Color.RGBToHSV(r, g, b, hsv)
                val hue = hsv[0]         // 0..360 (green is around 120)
                val sat = hsv[1]
                val value = hsv[2]

                val greenExcess = g - max(r, b)
                val distToKey = sqrt(
                    (r - refR) * (r - refR) +
                        (g - refG) * (g - refG) +
                        (b - refB) * (b - refB)
                )

                val isGreenHue = hue in 80f..162f && sat > 0.25f && value > 0.2f

                val alpha: Int = when {
                    distToKey < 62f && greenExcess > 35 -> 0
                    isGreenHue && greenExcess > 48 -> 0
                    isGreenHue && greenExcess > 16 -> {
                        val t = ((greenExcess - 16f) / 32f).coerceIn(0f, 1f)
                        ((1f - t) * 255f).roundToInt()
                    }
                    distToKey < 105f && greenExcess > 12 -> {
                        val t = ((105f - distToKey) / 43f).coerceIn(0f, 1f)
                        ((1f - t) * 255f).roundToInt()
                    }
                    else -> 255
                }

                // Despill green fringe on semi-transparent edge pixels
                if (alpha in 1..254 && g > max(r, b)) {
                    g = ((r + b) / 2).coerceAtMost(g)
                }

                outPixels[i] = Color.argb(alpha, r, g, b)
            }

            Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
        }

    suspend fun compositeWithBackground(
        context: Context,
        foreground: Bitmap,
        backgroundStyle: BackgroundStyle
    ): Bitmap = withContext(Dispatchers.Default) {
        if (backgroundStyle is BackgroundStyle.Transparent) {
            return@withContext foreground.copy(Bitmap.Config.ARGB_8888, true)
        }

        val w = foreground.width
        val h = foreground.height
        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (backgroundStyle) {
            is BackgroundStyle.Solid -> {
                canvas.drawColor(backgroundStyle.colorInt)
            }
            is BackgroundStyle.Gradient -> {
                paint.shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    backgroundStyle.startColor,
                    backgroundStyle.endColor,
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                paint.shader = null
            }
            is BackgroundStyle.DrawablePreset -> {
                val bg = BitmapFactory.decodeResource(context.resources, backgroundStyle.resId)
                if (bg != null) {
                    drawCenterCropBitmap(canvas, bg, w, h, paint)
                    bg.recycle()
                }
            }
            is BackgroundStyle.CustomBitmap -> {
                drawCenterCropBitmap(canvas, backgroundStyle.bitmap, w, h, paint)
            }
            BackgroundStyle.Transparent -> Unit
        }

        canvas.drawBitmap(foreground, 0f, 0f, paint)
        result
    }

    private fun drawCenterCropBitmap(
        canvas: Canvas,
        source: Bitmap,
        targetW: Int,
        targetH: Int,
        paint: Paint
    ) {
        val scale = max(
            targetW.toFloat() / source.width.toFloat(),
            targetH.toFloat() / source.height.toFloat()
        )
        val scaledW = source.width * scale
        val scaledH = source.height * scale
        val left = (targetW - scaledW) / 2f
        val top = (targetH - scaledH) / 2f
        val dest = RectF(left, top, left + scaledW, top + scaledH)
        canvas.drawBitmap(source, null, dest, paint)
    }

    suspend fun applyVisualEffects(
        source: Bitmap,
        filter: CinematicFilter,
        adjustments: ColorAdjustments
    ): Bitmap = withContext(Dispatchers.Default) {
        val isIdentity = filter == CinematicFilter.ORIGINAL &&
            abs(adjustments.brightness) < 0.005f &&
            abs(adjustments.contrast - 1f) < 0.005f &&
            abs(adjustments.saturation - 1f) < 0.005f &&
            abs(adjustments.warmth) < 0.005f &&
            adjustments.sharpness < 0.01f &&
            adjustments.vignette < 0.01f

        if (isIdentity) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val w = source.width
        val h = source.height
        val colorGraded = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(colorGraded)

        val matrix = ColorMatrix()

        // 1. Apply Cinematic Filter matrix first
        matrix.postConcat(buildFilterColorMatrix(filter))

        // 2. Saturation
        if (abs(adjustments.saturation - 1f) >= 0.005f) {
            val satMatrix = ColorMatrix().apply { setSaturation(adjustments.saturation) }
            matrix.postConcat(satMatrix)
        }

        // 3. Contrast & Brightness
        val c = adjustments.contrast
        val b = adjustments.brightness * 255f
        val translate = 128f * (1f - c) + b
        val cbMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(cbMatrix)

        // 4. Warmth (Red/Blue balance)
        if (abs(adjustments.warmth) >= 0.005f) {
            val wShift = adjustments.warmth * 60f
            val warmMatrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, wShift,
                    0f, 1f, 0f, 0f, wShift * 0.25f,
                    0f, 0f, 1f, 0f, -wShift,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            matrix.postConcat(warmMatrix)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)

        // 5. Optional local unsharp mask sharpening
        val sharpened = if (adjustments.sharpness >= 0.02f) {
            applyUnsharpMask(colorGraded, adjustments.sharpness).also {
                colorGraded.recycle()
            }
        } else {
            colorGraded
        }

        // 6. Optional vignette
        if (adjustments.vignette >= 0.02f) {
            val vCanvas = Canvas(sharpened)
            val radius = max(w, h) * 0.72f
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w / 2f,
                    h / 2f,
                    radius,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((adjustments.vignette * 45).roundToInt(), 0, 0, 0),
                        Color.argb((adjustments.vignette * 210).roundToInt(), 0, 0, 0)
                    ),
                    floatArrayOf(0.42f, 0.75f, 1.0f),
                    Shader.TileMode.CLAMP
                )
            }
            vCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vPaint)
        }

        sharpened
    }

    private fun buildFilterColorMatrix(filter: CinematicFilter): ColorMatrix {
        return when (filter) {
            CinematicFilter.ORIGINAL -> ColorMatrix()
            CinematicFilter.TEAL_ORANGE -> ColorMatrix(
                floatArrayOf(
                    1.14f, 0.04f, -0.06f, 0f, 12f,
                    -0.02f, 1.03f, 0.08f, 0f, 2f,
                    -0.08f, 0.12f, 1.16f, 0f, 10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            CinematicFilter.KODACHROME -> ColorMatrix(
                floatArrayOf(
                    1.18f, 0.08f, -0.05f, 0f, 8f,
                    0.02f, 1.06f, 0.0f, 0f, 4f,
                    -0.06f, -0.02f, 0.90f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            CinematicFilter.NOIR -> {
                val cm = ColorMatrix()
                cm.setSaturation(0f)
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.28f, 0f, 0f, 0f, -32f,
                        0f, 1.28f, 0f, 0f, -32f,
                        0f, 0f, 1.28f, 0f, -32f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(contrast)
                cm
            }
            CinematicFilter.GOLDEN_HOUR -> ColorMatrix(
                floatArrayOf(
                    1.20f, 0.06f, 0.0f, 0f, 18f,
                    0.04f, 1.08f, 0.0f, 0f, 8f,
                    -0.04f, 0.0f, 0.85f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            CinematicFilter.CYBER_NEON -> ColorMatrix(
                floatArrayOf(
                    1.08f, -0.05f, 0.14f, 0f, 4f,
                    -0.04f, 1.04f, 0.12f, 0f, 6f,
                    0.12f, 0.06f, 1.25f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            CinematicFilter.PASTEL_STUDIO -> ColorMatrix(
                floatArrayOf(
                    0.96f, 0.05f, 0.04f, 0f, 18f,
                    0.03f, 0.97f, 0.04f, 0f, 16f,
                    0.02f, 0.04f, 1.02f, 0f, 20f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
    }

    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val strength = amount.coerceIn(0f, 1f) * 1.4f
        System.arraycopy(src, 0, dst, 0, src.size)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val a = Color.alpha(c)
                if (a == 0) continue

                val up = src[idx - w]
                val down = src[idx + w]
                val left = src[idx - 1]
                val right = src[idx + 1]

                val cR = Color.red(c)
                val cG = Color.green(c)
                val cB = Color.blue(c)

                val avgR = (Color.red(up) + Color.red(down) + Color.red(left) + Color.red(right)) shr 2
                val avgG = (Color.green(up) + Color.green(down) + Color.green(left) + Color.green(right)) shr 2
                val avgB = (Color.blue(up) + Color.blue(down) + Color.blue(left) + Color.blue(right)) shr 2

                val nR = (cR + ((cR - avgR) * strength)).roundToInt().coerceIn(0, 255)
                val nG = (cG + ((cG - avgG) * strength)).roundToInt().coerceIn(0, 255)
                val nB = (cB + ((cB - avgB) * strength)).roundToInt().coerceIn(0, 255)

                dst[idx] = Color.argb(a, nR, nG, nB)
            }
        }

        return Bitmap.createBitmap(dst, w, h, Bitmap.Config.ARGB_8888)
    }

    suspend fun computeQuickAutoColor(bitmap: Bitmap): ColorAdjustments =
        withContext(Dispatchers.Default) {
            val sample = Bitmap.createScaledBitmap(bitmap, 120, 120, true)
            val pixels = IntArray(sample.width * sample.height)
            sample.getPixels(pixels, 0, sample.width, 0, 0, sample.width, sample.height)
            sample.recycle()

            var sumLuma = 0f
            var sumR = 0f
            var sumB = 0f
            var count = 0
            var minLuma = 255f
            var maxLuma = 0f

            for (px in pixels) {
                if (Color.alpha(px) < 128) continue
                val r = Color.red(px).toFloat()
                val g = Color.green(px).toFloat()
                val b = Color.blue(px).toFloat()
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                sumLuma += luma
                sumR += r
                sumB += b
                minLuma = min(minLuma, luma)
                maxLuma = max(maxLuma, luma)
                count++
            }

            if (count == 0) return@withContext ColorAdjustments()

            val avgLuma = sumLuma / count
            val targetBrightness = ((128f - avgLuma) / 255f * 0.45f).coerceIn(-0.18f, 0.22f)
            val dynamicRange = (maxLuma - minLuma).coerceAtLeast(40f)
            val targetContrast = (220f / dynamicRange).coerceIn(1.04f, 1.24f)
            val avgR = sumR / count
            val avgB = sumB / count
            val targetWarmth = ((avgB - avgR) / 255f * 0.3f).coerceIn(-0.12f, 0.14f)

            ColorAdjustments(
                brightness = targetBrightness,
                contrast = targetContrast,
                saturation = 1.12f,
                warmth = targetWarmth,
                sharpness = 0.22f,
                vignette = 0.08f
            )
        }

    suspend fun renderPasFoto(
        source: Bitmap,
        size: PasFotoSize,
        zoom: Float,
        panXFraction: Float,
        panYFraction: Float
    ): Bitmap = withContext(Dispatchers.Default) {
        val outW = size.outputWidthPx
        val outH = size.outputHeightPx
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)

        val baseScale = max(
            outW.toFloat() / source.width.toFloat(),
            outH.toFloat() / source.height.toFloat()
        )
        val finalScale = baseScale * zoom.coerceIn(0.8f, 3.0f)
        val drawW = source.width * finalScale
        val drawH = source.height * finalScale

        val left = (outW - drawW) / 2f + panXFraction * outW
        val top = (outH - drawH) / 2f + panYFraction * outH

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
        output
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        asPng: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = System.currentTimeMillis()
            val extension = if (asPng) "png" else "jpg"
            val mimeType = if (asPng) "image/png" else "image/jpeg"
            val fileName = "LensaStudio_$timestamp.$extension"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/LensaStudio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Gagal membuat berkas galeri")
                resolver.openOutputStream(uri)?.use { out ->
                    val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    bitmap.compress(format, 95, out)
                } ?: error("Gagal membuka aliran output galeri")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "Pictures/LensaStudio/$fileName"
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "LensaStudio"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    bitmap.compress(format, 95, out)
                }
                file.absolutePath
            }
        }
    }

    suspend fun createShareUri(
        context: Context,
        bitmap: Bitmap,
        asPng: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "images")
            if (!dir.exists()) dir.mkdirs()
            val ext = if (asPng) "png" else "jpg"
            val file = File(dir, "LensaStudio_share_${System.currentTimeMillis()}.$ext")
            FileOutputStream(file).use { out ->
                val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                bitmap.compress(format, 95, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }
}
