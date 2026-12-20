package de.medieneditor.app.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImageFilter(val label: String) {
    NONE("Original"),
    VIVID("Lebhaft"),
    WARM("Warm"),
    COOL("Kalt"),
    VINTAGE("Vintage"),
    SEPIA("Sepia"),
    GRAYSCALE("S/W"),
    NOIR("Noir"),
    INVERT("Negativ"),
}

/** Alle Regler laufen von -1 bis 1, 0 = unverändert. */
data class ImageAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val filter: ImageFilter = ImageFilter.NONE,
)

object ImageProcessor {

    /** Lädt ein Bild (EXIF-Drehung wird von ImageDecoder automatisch berücksichtigt). */
    suspend fun loadBitmap(context: Context, uri: Uri, maxDimension: Int = 3000): Bitmap =
        withContext(Dispatchers.IO) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val largest = max(info.size.width, info.size.height)
                var sample = 1
                while (largest / sample > maxDimension) sample *= 2
                decoder.setTargetSampleSize(sample)
            }
        }

    /** Dreht (im Uhrzeigersinn) und spiegelt ein Bild. */
    fun transform(src: Bitmap, rotation: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        if (rotation % 360 == 0 && !flipH && !flipV) return src
        val m = Matrix().apply {
            postRotate(rotation.toFloat())
            postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    fun crop(src: Bitmap, rect: CropRect): Bitmap {
        if (rect == CropRect.FULL) return src
        val l = (rect.left * src.width).roundToInt().coerceIn(0, src.width - 1)
        val t = (rect.top * src.height).roundToInt().coerceIn(0, src.height - 1)
        val r = (rect.right * src.width).roundToInt().coerceIn(l + 1, src.width)
        val b = (rect.bottom * src.height).roundToInt().coerceIn(t + 1, src.height)
        return Bitmap.createBitmap(src, l, t, r - l, b - t)
    }

    fun thumbnail(src: Bitmap, size: Int): Bitmap {
        val scale = size.toFloat() / max(src.width, src.height)
        if (scale >= 1f) return src
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(1),
            (src.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
    }

    /** Endgültiges Bild: zuschneiden + Farbmatrix anwenden. */
    fun render(transformed: Bitmap, crop: CropRect, colorMatrix: FloatArray): Bitmap {
        val cropped = crop(transformed, crop)
        val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        Canvas(out).drawBitmap(cropped, 0f, 0f, paint)
        return out
    }

    /**
     * 4x5-Farbmatrix (Android-Format, Verschiebungen 0..255).
     * Wird sowohl für die Live-Vorschau (Compose) als auch für den Export verwendet.
     */
    fun colorMatrix(adj: ImageAdjustments): FloatArray {
        val cm = ColorMatrix()

        // 1. Filter
        cm.postConcat(filterMatrix(adj.filter))

        // 2. Sättigung (0 … 2)
        if (adj.saturation != 0f) {
            cm.postConcat(ColorMatrix().apply { setSaturation(1f + adj.saturation) })
        }

        // 3. Wärme: Rot rauf / Blau runter
        if (adj.warmth != 0f) {
            val w = adj.warmth * 0.18f
            cm.postConcat(scale(1f + w, 1f + w * 0.2f, 1f - w))
        }

        // 4. Kontrast um Mittelwert 128 + Helligkeit
        val c = 1f + adj.contrast * 0.8f
        val t = (1f - c) * 128f + adj.brightness * 110f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        )
        return cm.array
    }

    private fun scale(r: Float, g: Float, b: Float) = ColorMatrix().apply { setScale(r, g, b, 1f) }

    private fun filterMatrix(filter: ImageFilter): ColorMatrix = when (filter) {
        ImageFilter.NONE -> ColorMatrix()
        ImageFilter.VIVID -> ColorMatrix().apply { setSaturation(1.6f) }
        ImageFilter.WARM -> ColorMatrix(
            floatArrayOf(
                1.10f, 0f, 0f, 0f, 12f,
                0f, 1.02f, 0f, 0f, 4f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ImageFilter.COOL -> ColorMatrix(
            floatArrayOf(
                0.88f, 0f, 0f, 0f, 0f,
                0f, 1.0f, 0f, 0f, 4f,
                0f, 0f, 1.15f, 0f, 14f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ImageFilter.VINTAGE -> ColorMatrix(
            floatArrayOf(
                0.75f, 0.30f, 0.10f, 0f, 10f,
                0.20f, 0.70f, 0.10f, 0f, 8f,
                0.15f, 0.20f, 0.55f, 0f, 12f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ImageFilter.SEPIA -> ColorMatrix(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        ImageFilter.GRAYSCALE -> ColorMatrix().apply { setSaturation(0f) }
        ImageFilter.NOIR -> ColorMatrix().apply {
            setSaturation(0f)
            val c = 1.5f
            val t = (1f - c) * 128f
            postConcat(
                ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }
        ImageFilter.INVERT -> ColorMatrix(
            floatArrayOf(
                -1f, 0f, 0f, 0f, 255f,
                0f, -1f, 0f, 0f, 255f,
                0f, 0f, -1f, 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }
}
