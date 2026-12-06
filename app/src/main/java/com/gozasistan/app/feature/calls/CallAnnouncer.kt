package com.gozasistan.app.feature.calls

import android.app.Notification
import android.app.Person
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText

/**
 * Telefon çalarken arayanın adını söyler: "Ahmet arıyor", "Ahmet WhatsApp'tan arıyor".
 *
 * Arayanın adı, telefon uygulamasının gösterdiği "gelen arama" bildiriminden alınır.
 * Böylece ek olarak arama kaydı izni gerekmez; WhatsApp ve Telegram aramaları da yakalanır.
 * Arama açılınca veya reddedilince (bildirim kalkınca) susar.
 */
object CallAnnouncer {

    private const val REPEAT_MS = 6000L
    private const val MAX_REPEATS = 4

    private val main = Handler(Looper.getMainLooper())
    private var activeKey: String? = null
    private var repeatTask: Runnable? = null

    private val internetCallApps = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
    )

    fun isCallNotification(n: Notification): Boolean = n.category == Notification.CATEGORY_CALL

    fun onPosted(sbn: StatusBarNotification) {
        val n = sbn.notification
        if (!isIncoming(n)) {
            // Aynı bildirim "devam eden arama"ya döndüyse (arama açıldı) sus.
            if (sbn.key == activeKey) stop()
            return
        }
        if (!Prefs.announceCalls) return
        if (sbn.key == activeKey) return // aynı çağrının güncellemesi

        val caller = callerName(n)
        val app = internetCallApps[sbn.packageName]
        val sentence = if (app != null) {
            "$caller ${TurkishText.ablative(app)} arıyor."
        } else {
            "$caller arıyor."
        }
        start(sbn.key, sentence)
    }

    fun onRemoved(sbn: StatusBarNotification) {
        if (sbn.key == activeKey) stop()
    }

    private fun start(key: String, sentence: String) {
        stopRepeats()
        activeKey = key
        var count = 0
        val task = object : Runnable {
            override fun run() {
                if (activeKey != key) return
                Haptics.success()
                Speaker.speak(sentence)
                count++
                if (count < MAX_REPEATS) main.postDelayed(this, REPEAT_MS)
            }
        }
        repeatTask = task
        main.post(task)
    }

    private fun stopRepeats() {
        repeatTask?.let { main.removeCallbacks(it) }
        repeatTask = null
    }

    fun stop() {
        if (activeKey == null) return
        stopRepeats()
        activeKey = null
        Speaker.stop()
    }

    private fun isIncoming(n: Notification): Boolean {
        if (!isCallNotification(n)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val type = n.extras.getInt(Notification.EXTRA_CALL_TYPE, -1)
            if (type != -1) return type == Notification.CallStyle.CALL_TYPE_INCOMING
        }
        // Eski tip: gelen arama bildirimi ekranı açan tam ekran bir niyet taşır.
        return n.fullScreenIntent != null
    }

    private fun callerName(n: Notification): String {
        var name: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val person = n.extras.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)
            name = person?.name?.toString()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            @Suppress("DEPRECATION")
            val person = n.extras.getParcelable<Person>(Notification.EXTRA_CALL_PERSON)
            name = person?.name?.toString()
        }
        if (name.isNullOrBlank()) {
            name = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        }
        val clean = name?.trim().orEmpty()
        if (clean.isEmpty()) return "Bilinmeyen bir numara"
        // Rehberde kayıtlı değilse başlıkta numara olur: rakamları tek tek okut.
        val looksLikeNumber = clean.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }
        if (looksLikeNumber) {
            val digits = clean.filter { it.isDigit() }.toList().joinToString(" ")
            return "Kayıtlı olmayan numara, $digits,"
        }
        return clean
    }
}
