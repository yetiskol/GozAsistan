package com.gozasistan.app.core

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Uygulamanın tek sesi. Android'in TextToSpeech motorunu Türkçe olarak kullanır.
 * Motor hazır olmadan gelen cümleler sıraya alınır, hazır olunca okunur.
 * Bir cümle bittikten sonra iş yapmak için onDone verilebilir (ör. soru sorup dinlemeye başlamak).
 */
object Speaker : TextToSpeech.OnInitListener {

    private class Pending(val text: String, val flush: Boolean, val onDone: (() -> Unit)?, val stream: Int?)

    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = mutableListOf<Pending>()
    private val callbacks = ConcurrentHashMap<String, () -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private val counter = AtomicInteger()

    /** Türkçe ses paketi yoksa false olur; Ayarlar ekranı kullanıcıyı yüklemeye yönlendirir. */
    var turkishAvailable = true
        private set

    val turkish: Locale = Locale("tr", "TR")

    fun init(context: Context) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            turkishAvailable = false
            return
        }
        val result = engine.setLanguage(turkish)
        turkishAvailable = result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finish(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finish(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finish(utteranceId)

            // Konuşma yarıda kesildiyse (yeni cümle geldiyse) devamındaki işi yapma.
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId != null) callbacks.remove(utteranceId)
            }
        })
        ready = true
        applyRate()
        val waiting = pending.toList()
        pending.clear()
        waiting.forEach { speakNow(it.text, it.flush, it.onDone, it.stream) }
    }

    /**
     * @param flush true ise o an okunan cümleyi keser; false ise sıraya ekler.
     * @param stream ses kanalı (ör. AudioManager.STREAM_RING: zil sesi seviyesinde, arama duyurusu için).
     *               null ise varsayılan medya kanalı.
     * @param onDone cümle sonuna kadar okununca ana iş parçacığında çağrılır.
     */
    fun speak(text: String, flush: Boolean = true, stream: Int? = null, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onDone?.let { main.post(it) }
            return
        }
        main.post {
            if (!ready) {
                if (flush) pending.clear()
                pending.add(Pending(text, flush, onDone, stream))
            } else {
                speakNow(text, flush, onDone, stream)
            }
        }
    }

    private fun speakNow(text: String, flush: Boolean, onDone: (() -> Unit)?, stream: Int?) {
        val engine = tts ?: return
        val id = "u" + counter.incrementAndGet()
        if (onDone != null) callbacks[id] = onDone
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val params = if (stream != null) {
            Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, stream) }
        } else {
            null
        }
        if (engine.speak(text, mode, params, id) == TextToSpeech.ERROR) finish(id)
    }

    private fun finish(utteranceId: String?) {
        if (utteranceId == null) return
        callbacks.remove(utteranceId)?.let { main.post(it) }
    }

    fun stop() {
        callbacks.clear()
        tts?.stop()
    }

    fun isSpeaking(): Boolean = tts?.isSpeaking == true

    fun applyRate() {
        tts?.setSpeechRate(Prefs.speechRate)
    }
}
