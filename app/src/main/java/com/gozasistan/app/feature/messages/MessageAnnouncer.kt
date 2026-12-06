package com.gozasistan.app.feature.messages

import android.content.Context
import com.gozasistan.app.core.AppState
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText
import com.gozasistan.app.core.VoiceAnswer

/**
 * Gelen mesajı duyurur.
 *
 *  - "Okumadan önce sor" kapalıysa: duyurur ve hemen okur.
 *  - Uygulama ekrandaysa: "Ahmet'ten WhatsApp mesajı geldi. Okumamı ister misiniz?" diye sorar,
 *    "evet" / "hayır" cevabını mikrofondan dinler.
 *  - Uygulama arka plandaysa: soruyu söyler ve "okumak için dokunun" bildirimi gösterir.
 *    (Android, arka plandaki uygulamaların mikrofonu dinlemesine izin vermez.)
 */
object MessageAnnouncer {

    fun intro(m: IncomingMessage): String {
        val from = TurkishText.ablative(m.sender)
        return if (m.group != null) {
            "${m.group} grubunda $from ${m.appName} mesajı geldi."
        } else {
            "$from ${m.appName} mesajı geldi."
        }
    }

    fun announce(context: Context, m: IncomingMessage) {
        Haptics.success()
        if (!Prefs.askBeforeReading) {
            readNow(m, withIntro = true, flush = false)
            return
        }
        if (AppState.inForeground && VoiceAnswer.canListen(context)) {
            Speaker.speak(intro(m) + " Okumamı ister misiniz? Evet ya da hayır deyin.", flush = false) {
                VoiceAnswer.listenYesNo(context) { answer ->
                    when (answer) {
                        true -> readNow(m, withIntro = false)
                        false -> Speaker.speak("Tamam, okumuyorum. Mesajlar bölümünden sonra dinleyebilirsiniz.")
                        null -> Speaker.speak("Cevabı anlayamadım. Mesajı Mesajlar bölümünden dinleyebilirsiniz.")
                    }
                }
            }
        } else {
            Speaker.speak(intro(m) + " Okumamı isterseniz bildirime dokunun.", flush = false)
            Notifications.showReadPrompt(context, m, intro(m))
        }
    }

    fun readNow(m: IncomingMessage, withIntro: Boolean, flush: Boolean = true) {
        val body = "Mesaj: ${m.text}"
        Speaker.speak(if (withIntro) intro(m) + " " + body else body, flush = flush)
    }
}
