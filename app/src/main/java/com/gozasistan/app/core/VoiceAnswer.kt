package com.gozasistan.app.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Kısa sesli cevap dinler: "evet" / "hayır".
 * Sonuç: true = evet, false = hayır, null = anlaşılamadı veya dinlenemedi.
 */
object VoiceAnswer {
    private var recognizer: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    private val yesWords = setOf("evet", "oku", "okur", "okuyun", "tamam", "olur", "isterim", "aynen")
    private val noWords = setOf("hayır", "hayir", "okuma", "istemiyorum", "istemem", "sonra", "geç", "gec", "yok")

    fun canListen(context: Context): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    /** Ana iş parçacığından çağrılmalıdır. */
    fun listenYesNo(context: Context, onResult: (Boolean?) -> Unit) {
        listen(context) { list -> onResult(list?.let { interpret(it) }) }
    }

    /**
     * Bir cümle dinler. Sonuç: tanıyıcının tahminleri (en olası başta) veya
     * hiçbir şey anlaşılamadıysa null. Ana iş parçacığından çağrılmalıdır.
     */
    fun listen(context: Context, onResult: (List<String>?) -> Unit) {
        cancel()
        if (!canListen(context)) {
            onResult(null)
            return
        }
        val r = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer = r
        var delivered = false
        fun deliver(value: List<String>?) {
            if (delivered) return
            delivered = true
            main.post {
                cancel()
                onResult(value)
            }
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Haptics.tick()
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onError(error: Int) = deliver(null)
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onResults(results: Bundle?) {
                val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                deliver(list.ifEmpty { null })
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        r.startListening(intent)
    }

    fun interpret(candidates: List<String>): Boolean? {
        for (c in candidates) {
            val words = c.lowercase(Speaker.turkish).split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.any { it in noWords }) return false
            if (words.any { it in yesWords }) return true
        }
        return null
    }

    fun cancel() {
        recognizer?.let {
            it.cancel()
            it.destroy()
        }
        recognizer = null
    }
}
