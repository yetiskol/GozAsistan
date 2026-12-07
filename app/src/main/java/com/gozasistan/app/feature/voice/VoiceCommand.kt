package com.gozasistan.app.feature.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.gozasistan.app.Screen
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText
import com.gozasistan.app.core.VoiceAnswer
import com.gozasistan.app.feature.calls.Calling
import com.gozasistan.app.feature.messages.MessageAnnouncer
import com.gozasistan.app.feature.messages.MessageStore

/**
 * Sesli komutlar:
 *  - "Ahmet'i ara", "annemi ara", "Ayşe Yılmaz'ı arar mısın" → kişiyi bulur, onay sorar, arar
 *  - "Saat kaç", "bugün günlerden ne" → saat ve tarih
 *  - "Pil", "şarj ne durumda" → pil
 *  - "Mesajları oku" → son mesajı okur
 *  - "Yazı oku" → yazı okuma ekranını açar
 *  - "Son kullanma tarihi", "SKT" → son kullanma tarihi modunu açar
 */
object VoiceCommand {

    private val callWords = setOf("ara", "arar", "arayın", "arayin", "arasana", "aramak", "araman", "arat")
    private val fillerWords = setOf(
        "lütfen", "beni", "bana", "bir", "hemen", "ile", "bağla", "telefon", "telefonla", "et",
        "mısın", "misin", "musun", "müsün", "mi", "mı", "şimdi",
    )

    fun neededPermissions(context: Context): Array<String> =
        listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
            .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            .toTypedArray()

    /**
     * @param callOnly true ise "Kimi arayayım?" diye sorar ve söyleneni kişi adı sayar.
     */
    fun begin(context: Context, callOnly: Boolean, onOpen: (Screen) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Haptics.error()
            Speaker.speak("Bu telefonda konuşma tanıma bulunamadı. Google uygulamasının yüklü olduğundan emin olun.")
            return
        }
        val prompt = if (callOnly) "Kimi arayayım?" else "Sizi dinliyorum."
        Speaker.speak(prompt) {
            VoiceAnswer.listen(context) { results ->
                if (results.isNullOrEmpty()) {
                    Haptics.error()
                    Speaker.speak("Sizi duyamadım. Tekrar denemek için düğmeye dokunun.")
                } else {
                    handle(context, results, callOnly, onOpen)
                }
            }
        }
    }

    private fun words(s: String): List<String> = ContactSearch.normalize(s).split(' ').filter { it.isNotBlank() }

    private fun nameWords(s: String): List<String> =
        words(s).filter { it !in callWords && it !in fillerWords }

    private fun handle(context: Context, results: List<String>, callOnly: Boolean, onOpen: (Screen) -> Unit) {
        val isCall = callOnly || results.any { r -> words(r).any { it in callWords } }

        if (isCall) {
            // Tanıyıcının her tahminini sırayla dene; ilk bulunan kişiyle devam et.
            for (r in results) {
                val name = nameWords(r)
                if (name.isEmpty()) continue
                val matches = ContactSearch.find(context, name.joinToString(" "))
                if (matches.isNotEmpty()) {
                    confirmCall(context, matches, 0)
                    return
                }
            }
            val heard = nameWords(results.first()).joinToString(" ")
            Haptics.error()
            if (heard.isEmpty()) {
                Speaker.speak("Kimi arayacağımı anlayamadım. Örneğin, Ahmet'i ara deyin.")
            } else {
                Speaker.speak("Rehberde $heard adında bir kişi bulamadım.")
            }
            return
        }

        val w = words(results.first())
        fun has(vararg stems: String) = w.any { word -> stems.any { word.startsWith(it) } }
        when {
            has("kullanma", "skt", "miad", "tett") -> onOpen(Screen.Expiry)
            has("saat", "tarih", "gün") -> Speaker.speak(TurkishText.timeAndDate())
            has("pil", "şarj", "batarya") -> Speaker.speak(TurkishText.battery(context))
            has("mesaj") -> {
                val last = MessageStore.messages.value.firstOrNull()
                if (last == null) {
                    Speaker.speak("Henüz mesaj yok.")
                } else {
                    MessageAnnouncer.readNow(last, withIntro = true)
                }
            }
            has("yazı", "oku") -> onOpen(Screen.Reader)
            has("kurulum", "izin") -> onOpen(Screen.Setup)
            has("ayar") -> onOpen(Screen.Settings)
            else -> {
                Haptics.error()
                Speaker.speak(
                    "Bunu anlayamadım. Örneğin, Ahmet'i ara, saat kaç, pil, mesajları oku, yazı oku ya da son kullanma tarihi diyebilirsiniz.",
                )
            }
        }
    }

    /** "Ahmet Yılmaz aransın mı?" diye sorar; hayır denirse sıradaki eşleşmeyi önerir. */
    private fun confirmCall(context: Context, matches: List<ContactEntry>, index: Int) {
        val c = matches[index]
        val question = if (index == 0) "${c.name} aransın mı?" else "Peki, ${c.name} aransın mı?"
        Speaker.speak("$question Evet ya da hayır deyin.") {
            VoiceAnswer.listenYesNo(context) { answer ->
                when (answer) {
                    true -> Calling.place(context, c.name, c.number)
                    false -> if (index + 1 < matches.size) {
                        confirmCall(context, matches, index + 1)
                    } else {
                        Speaker.speak("Tamam, arama yapmıyorum.")
                    }
                    null -> Speaker.speak("Cevabı anlayamadım, arama yapmadım.")
                }
            }
        }
    }
}

/**
 * Ekranlarda kullanmak için: gerekli izinleri ister, sonra sesli komutu başlatır.
 * Dönen fonksiyon: start(callOnly).
 */
@Composable
fun rememberVoiceCommand(onOpen: (Screen) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val currentOnOpen = rememberUpdatedState(onOpen)
    val pendingMode = remember { arrayOfNulls<Boolean>(1) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        val mode = pendingMode[0] ?: false
        pendingMode[0] = null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            VoiceCommand.begin(context, mode) { currentOnOpen.value(it) }
        } else {
            Haptics.error()
            Speaker.speak("Mikrofon izni olmadan sesli komut çalışamaz.")
        }
    }
    return remember {
        { callOnly: Boolean ->
            val missing = VoiceCommand.neededPermissions(context)
            if (missing.isEmpty()) {
                VoiceCommand.begin(context, callOnly) { currentOnOpen.value(it) }
            } else {
                pendingMode[0] = callOnly
                Speaker.speak("Sesli komut için mikrofon, rehber ve arama izni istiyorum. Açılan pencerelerde İzin ver seçeneğine dokunun.")
                launcher.launch(missing)
            }
        }
    }
}
