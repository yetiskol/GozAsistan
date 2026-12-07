package com.gozasistan.app.feature.reader

import android.os.SystemClock
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker
import java.time.LocalDate

/**
 * Ne zaman ne söyleneceğine karar verir.
 *
 * Yazı modu:
 *  - Aynı yazı art arda iki karede görülünce okur (titreyen, yarım sonuçları atlar).
 *  - Az önce okunan yazıyı tekrar tekrar okumaz.
 *  - Yazı kenardaysa veya bir yandaysa yön tarif eder.
 *  - Uzun süre yazı yoksa bunu söyler.
 *
 * Son kullanma tarihi modu:
 *  - Etiketteki diğer yazıları okumaz, yalnız tarihi arar.
 *  - Aynı tarih iki karede görülünce söyler, bugünle karşılaştırır.
 */
class ReaderController(expiryMode: Boolean = false) {

    var expiryMode = expiryMode
        private set

    var paused = false
        private set

    private var lastSpokenNorm = ""
    private var lastSpokenRaw = ""
    private var candidate = ""
    private var candidateCount = 0
    private var lastHintAt = 0L
    private var lastSpeechAt = SystemClock.elapsedRealtime()
    private var hintedCandidate = ""

    /** Fener açık mı (karanlık uyarısını gereksiz yere yapmamak için ekran bildirir). */
    var torchOn = false

    /** Kameranın en son gördüğü yazı: tarih bulunamazsa "Tekrar oku" bunu okur. */
    private var lastSeenText = ""
    private var lastLightHintAt = 0L

    private var expiryCandidate: LocalDate? = null
    private var expiryFirstSeenAt = 0L
    private var noDateTip = 0
    private var expiryCount = 0
    private var lastExpiry: LocalDate? = null

    fun onResult(result: ReadResult) {
        if (paused) return
        val now = SystemClock.elapsedRealtime()
        if (result.text.isNotBlank()) lastSeenText = result.text
        if (lightHint(result, now)) return
        if (expiryMode) {
            onExpiryResult(result, now)
            return
        }
        val norm = normalize(result.text)

        if (norm.length < 2) {
            candidate = ""
            candidateCount = 0
            if (!Speaker.isSpeaking() && now - lastSpeechAt > 8000) {
                say("Yazı görmüyorum. Telefonu biraz uzaklaştırın veya yavaşça çevirin.", now)
            }
            return
        }

        if (Speaker.isSpeaking()) return

        if (similar(norm, candidate)) candidateCount++ else {
            candidate = norm
            candidateCount = 1
        }
        if (candidateCount < 2) return
        if (similar(norm, lastSpokenNorm)) return

        // Yazı kesilmiş görünüyorsa bir kez yön tarif et, sonraki karede daha iyisini bekle.
        if ((result.touchesEdge || result.positionHint != null) &&
            hintedCandidate != candidate && now - lastHintAt > 4000
        ) {
            hintedCandidate = candidate
            lastHintAt = now
            val msg = when (result.positionHint) {
                "solda" -> "Yazı solda, telefonu biraz sola çevirin."
                "sağda" -> "Yazı sağda, telefonu biraz sağa çevirin."
                "yukarıda" -> "Yazı yukarıda, telefonu biraz yukarı kaldırın."
                "aşağıda" -> "Yazı aşağıda, telefonu biraz aşağı indirin."
                else -> "Yazının bir kısmı kenarda kalıyor, telefonu biraz uzaklaştırın."
            }
            say(msg, now)
            return
        }

        lastSpokenNorm = norm
        lastSpokenRaw = result.text
        Haptics.success()
        say(result.text, now)
    }

    /**
     * Işık uyarısı: çok karanlık veya çok parlaksa (parlama), yazı okunamıyorsa söyler.
     * En fazla 15 saniyede bir. Uyarı yaptıysa true döner.
     */
    private fun lightHint(result: ReadResult, now: Long): Boolean {
        if (Speaker.isSpeaking() || now - lastLightHintAt < 15000) return false
        val noText = normalize(result.text).length < 2 || (expiryMode && ExpiryDate.find(result.text) == null)
        if (!noText) return false
        val msg = when {
            result.brightness < 45 && !torchOn -> "Ortam karanlık. Feneri aç düğmesine dokunabilirsiniz."
            result.brightness > 215 -> "Görüntü çok parlak, parlama olabilir. Ürünü biraz eğin veya ışıktan uzaklaştırın."
            else -> return false
        }
        lastLightHintAt = now
        say(msg, now)
        return true
    }

    private fun onExpiryResult(result: ReadResult, now: Long) {
        if (Speaker.isSpeaking()) return
        val found = ExpiryDate.find(result.text)
        if (found == null) {
            // Kamera her karede farklı bir görüntü biçimi denediği için (döndürülmüş, kontrastlı)
            // tarihi görmeyen kareler adayı hemen silmez; 10 saniye bekler.
            if (expiryCandidate != null && now - expiryFirstSeenAt > 10000) {
                expiryCandidate = null
                expiryCount = 0
            }
            if (now - lastSpeechAt > 9000) {
                val tips = listOf(
                    "Tarih bulamadım. Ürünü yavaşça çevirin. Tarih genelde kapakta, dipte ya da kenarda olur.",
                    "Tarih beyaz üstüne beyaz veya kabartma basılmış olabilir. Feneri açın ve ürünü hafifçe yana eğin.",
                    "Ürünü biraz yaklaştırıp uzaklaştırarak deneyin. Tarih ekranın ortasında olsun.",
                )
                val msg = if (normalize(result.text).length >= 2) {
                    tips[noDateTip++ % tips.size]
                } else {
                    "Tarihi arıyorum. Ürünü kameraya yaklaştırıp yavaşça çevirin."
                }
                say(msg, now)
            }
            return
        }
        if (found.date == expiryCandidate) expiryCount++ else {
            expiryCandidate = found.date
            expiryFirstSeenAt = now
            expiryCount = 1
        }
        // Önünde SKT/TETT gibi ibare olan tarih tek görüşte söylenir; ibaresizse ikinci kez görülmeli.
        if (expiryCount < 2 && !found.labeled) return
        // Aynı tarihi kısa sürede tekrar söyleme.
        if (found.date == lastExpiry && now - lastSpeechAt < 15000) return
        lastExpiry = found.date
        val text = ExpiryDate.spoken(found)
        if (found.date.isBefore(LocalDate.now())) Haptics.error() else Haptics.success()
        lastSpokenRaw = text
        say(text, now)
    }

    /** Yazı modu ile son kullanma tarihi modu arasında geçiş. */
    fun setExpiryMode(enabled: Boolean) {
        expiryMode = enabled
        resetState()
        Speaker.speak(
            if (enabled) {
                "Son kullanma tarihi modu. Ürünü kameraya bir karış uzakta tutun ve yavaşça çevirin. Tarihi bulunca söylerim."
            } else {
                "Yazı okuma modu. Telefonu yazıya doğru tutun."
            },
        )
        lastSpeechAt = SystemClock.elapsedRealtime()
    }

    fun repeatLast() {
        if (expiryMode && lastSpokenRaw.isEmpty()) {
            // Tarih bulunamadıysa kameranın ne gördüğünü oku: sorunun nerede olduğu anlaşılsın.
            Speaker.speak(
                if (lastSeenText.isBlank()) "Henüz hiç yazı göremedim."
                else "Tarih bulamadım. Gördüğüm yazı şu: $lastSeenText",
            )
        } else if (lastSpokenRaw.isEmpty()) {
            // Yazı henüz sabitlenip okunmadıysa, kameranın o an gördüğünü oku.
            Speaker.speak(if (lastSeenText.isBlank()) "Henüz hiç yazı göremedim." else lastSeenText)
        } else {
            Speaker.speak(lastSpokenRaw)
        }
        lastSpeechAt = SystemClock.elapsedRealtime()
    }

    /** Dur / devam. Durunca konuşma susar ve yeni yazı okunmaz. */
    fun togglePause(): Boolean {
        paused = !paused
        Speaker.stop()
        if (paused) {
            Speaker.speak("Durduruldu. Devam etmek için Devam düğmesine dokunun.")
        } else {
            // Devam edince aynı yazıyı yeniden okuyabilsin.
            resetState()
            Speaker.speak("Devam ediyorum.")
        }
        lastSpeechAt = SystemClock.elapsedRealtime()
        return paused
    }

    private fun resetState() {
        lastSpokenNorm = ""
        candidate = ""
        candidateCount = 0
        expiryCandidate = null
        expiryCount = 0
        lastExpiry = null
    }

    private fun say(text: String, now: Long) {
        lastSpeechAt = now
        Speaker.speak(text)
    }

    private fun normalize(s: String): String =
        s.lowercase(Speaker.turkish).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Kelime kümelerinin örtüşmesi %70 ve üzeriyse aynı yazı sayılır. */
    private fun similar(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val wa = a.split(' ').toSet()
        val wb = b.split(' ').toSet()
        val inter = wa.intersect(wb).size.toFloat()
        val union = wa.union(wb).size.toFloat()
        return union > 0 && inter / union >= 0.7f
    }
}
