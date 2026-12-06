package com.gozasistan.app.feature.reader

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
 * CameraX'ten gelen kareleri cihazda (internetsiz) ML Kit ile okur.
 * Saniyede en fazla 2 kare işler; pil ve ısınmayı azaltır.
 */
class TextAnalyzer(private val onResult: (ReadResult) -> Unit) : ImageAnalysis.Analyzer {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    @Volatile
    private var closed = false
    private var lastRunAt = 0L

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        val media = image.image
        if (closed || media == null || now - lastRunAt < 500) {
            image.close()
            return
        }
        lastRunAt = now
        val rotation = image.imageInfo.rotationDegrees
        val width = if (rotation % 180 == 0) image.width else image.height
        val height = if (rotation % 180 == 0) image.height else image.width
        val brightness = averageLuma(image)
        val input = InputImage.fromMediaImage(media, rotation)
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
