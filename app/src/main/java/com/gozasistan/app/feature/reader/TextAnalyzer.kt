package com.gozasistan.app.feature.reader

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

/** Bir kare için yazı tanıma sonucu. */
data class ReadResult(
    /** Okuma sırasına dizilmiş yazı (yukarıdan aşağı, soldan sağa). */
    val text: String,
    /** Yazının bir kısmı görüntünün kenarına değiyor mu (kesilmiş olabilir). */
    val touchesEdge: Boolean,
    /** Yazı belirgin şekilde bir yanda mı: "solda", "sağda", "yukarıda", "aşağıda" veya null. */
    val positionHint: String?,
    /** Görüntünün ortalama parlaklığı, 0 (karanlık) ile 255 (çok parlak) arası. */
    val brightness: Int = 128,
)

/**
 * Son kullanma tarihi modunda her kare farklı bir biçimde okunur; zor etiketler için:
 *  - NORMAL: kameranın gördüğü gibi
 *  - ROTATE_90 / ROTATE_270: ürün yan tutulmuşsa (yazı dik duruyorsa)
 *  - CONTRAST: beyaz üstüne beyaz gibi soluk baskılar için kontrastı açılmış gri görüntü (ortası)
 *  - CONTRAST_INVERTED: aynısının negatifi
 */
private enum class Variant { NORMAL, CONTRAST, ROTATE_90, CONTRAST_INVERTED, ROTATE_270 }

/**
 * CameraX'ten gelen kareleri cihazda (internetsiz) ML Kit ile okur.
 * Saniyede en fazla 2 kare işler; pil ve ısınmayı azaltır.
 *
 * @param expiryMode son kullanma tarihi modu açıksa true döner; o zaman kareler sırayla farklı biçimlerde okunur.
 */
class TextAnalyzer(
    private val expiryMode: () -> Boolean,
    private val onResult: (ReadResult) -> Unit,
) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @Volatile
    private var closed = false
    private var lastRunAt = 0L
    private var frame = 0

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = image.image
        if (closed || media == null || now - lastRunAt < 500) {
            image.close()
            return
        }
        lastRunAt = now
        val baseRotation = image.imageInfo.rotationDegrees
        val brightness = averageLuma(image)

        val variant = if (expiryMode()) Variant.entries[frame++ % Variant.entries.size] else Variant.NORMAL

        val rotation = when (variant) {
            Variant.ROTATE_90 -> (baseRotation + 90) % 360
            Variant.ROTATE_270 -> (baseRotation + 270) % 360
            else -> baseRotation
        }
        var width = if (rotation % 180 == 0) image.width else image.height
        var height = if (rotation % 180 == 0) image.height else image.width

        val input: InputImage = when (variant) {
            Variant.CONTRAST, Variant.CONTRAST_INVERTED -> {
                val bitmap = contrastBitmap(image, invert = variant == Variant.CONTRAST_INVERTED)
                if (bitmap != null) {
                    width = if (rotation % 180 == 0) bitmap.width else bitmap.height
                    height = if (rotation % 180 == 0) bitmap.height else bitmap.width
                    InputImage.fromBitmap(bitmap, rotation)
                } else {
                    InputImage.fromMediaImage(media, rotation)
                }
            }
            else -> InputImage.fromMediaImage(media, rotation)
        }

        recognizer.process(input)
            .addOnSuccessListener { text ->
                // Başarı dinleyicisi ana iş parçacığında çalışır.
                if (!closed) onResult(toResult(text, width, height).copy(brightness = brightness))
            }
            .addOnCompleteListener { image.close() }
    }

    fun close() {
        closed = true
        recognizer.close()
    }

    /**
     * Görüntünün ortasını (yüzde 60) gri tonlu alır ve kontrastı açar:
     * en koyu yüzde 1 siyaha, en açık yüzde 1 beyaza gerilir. Soluk baskılar belirginleşir.
     */
    private fun contrastBitmap(image: ImageProxy, invert: Boolean): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val x0 = image.width / 5
            val y0 = image.height / 5
            val w = image.width * 3 / 5
            val h = image.height * 3 / 5
            val limit = buffer.limit()

            val hist = IntArray(256)
            var total = 0
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val index = (y0 + y) * rowStride + (x0 + x) * pixelStride
                    if (index < limit) {
                        hist[buffer.get(index).toInt() and 0xFF]++
                        total++
                    }
                    x += 4
                }
                y += 4
            }
            if (total == 0) return null
            var lo = 0
            var acc = 0
            while (lo < 255 && acc + hist[lo] < total / 100) {
                acc += hist[lo]
                lo++
            }
            var hi = 255
            acc = 0
            while (hi > 0 && acc + hist[hi] < total / 100) {
                acc += hist[hi]
                hi--
            }
            if (hi - lo < 8) hi = minOf(255, lo + 8)
            val range = hi - lo
            val lut = IntArray(256) { v ->
                val t = ((v - lo) * 255 / range).coerceIn(0, 255)
                val o = if (invert) 255 - t else t
                (0xFF shl 24) or (o shl 16) or (o shl 8) or o
            }

            val pixels = IntArray(w * h)
            for (row in 0 until h) {
                val base = (y0 + row) * rowStride
                val out = row * w
                for (col in 0 until w) {
                    val index = base + (x0 + col) * pixelStride
                    pixels[out + col] = if (index < limit) lut[buffer.get(index).toInt() and 0xFF] else lut[0]
                }
            }
            Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            null
        }
    }

    /** Parlaklık (Y) düzleminden seyrek örnekle ortalama parlaklık. */
    private fun averageLuma(image: ImageProxy): Int {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            var sum = 0L
            var count = 0
            var y = 0
            while (y < image.height) {
                var x = 0
                while (x < image.width) {
                    val index = y * rowStride + x
                    if (index < buffer.limit()) {
                        sum += (buffer.get(index).toInt() and 0xFF)
                        count++
                    }
                    x += 16
                }
                y += 16
            }
            if (count == 0) 128 else (sum / count).toInt()
        } catch (e: Exception) {
            128
        }
    }

    private fun toResult(text: Text, width: Int, height: Int): ReadResult {
        val blocks = text.textBlocks.filter { it.text.isNotBlank() && it.boundingBox != null }
        if (blocks.isEmpty()) return ReadResult("", touchesEdge = false, positionHint = null)

        // Satırları yukarıdan aşağı sıraya koy; aynı hizadakileri soldan sağa.
        val rowTolerance = height / 40
        val sorted = blocks.sortedWith(
            compareBy<Text.TextBlock> { it.boundingBox!!.top / maxOf(rowTolerance, 1) }
                .thenBy { it.boundingBox!!.left },
        )
        val joined = sorted.joinToString(". ") { block ->
            block.lines.joinToString(" ") { it.text }
        }

        val union = Rect(sorted.first().boundingBox!!)
        sorted.forEach { union.union(it.boundingBox!!) }

        val margin = minOf(width, height) / 50
        val touchesEdge = union.left <= margin || union.top <= margin ||
            union.right >= width - margin || union.bottom >= height - margin

        val cx = union.exactCenterX() / width
        val cy = union.exactCenterY() / height
        val hint = when {
            cx < 0.3f -> "solda"
            cx > 0.7f -> "sağda"
            cy < 0.3f -> "yukarıda"
            cy > 0.7f -> "aşağıda"
            else -> null
        }
        return ReadResult(joined, touchesEdge, hint)
    }
}
