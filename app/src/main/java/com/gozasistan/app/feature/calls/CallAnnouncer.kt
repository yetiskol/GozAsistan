package com.gozasistan.app.feature.calls

import android.app.Notification
import android.app.Person
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText

/**
 * Telefon çalarken arayanın adını söyler: "Ahmet arıyor", "Ahmet WhatsApp'tan arıyor".
 *
 * İki kaynaktan beslenir:
 *  1. CallerIdService (Android 10+, "arayan kimliği" izni verildiyse): normal telefon aramaları,
 *     telefon çalmadan önce numara gelir, rehberden isim bulunur. En güvenilir yol.
 *  2. Bildirim dinleyici: telefon uygulamasının ve WhatsApp/Telegram'ın "gelen arama" bildirimi.
 * Aynı arama iki yoldan gelirse bir kez söylenir. Telefon çalmayı bırakınca susar.
 */
object CallAnnouncer {

    private const val REPEAT_MS = 6000L
    private const val MAX_REPEATS = 4

    private val main = Handler(Looper.getMainLooper())
    private var active = false
    private var startedAt = 0L
    private var activeNotificationKey: String? = null
    private var repeatTask: Runnable? = null

    private val internetCallApps = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
    )

    fun isCallNotification(n: Notification): Boolean = n.category == Notification.CATEGORY_CALL

    /** CallerIdService'ten: normal telefon araması. number null ise gizli numara. */
    fun onIncomingCall(context: Context, number: String?) {
        val name = number?.let { ContactLookup.nameForNumber(context, it) }
        val caller = when {
            !name.isNullOrBlank() -> name
            number.isNullOrBlank() -> "Gizli numara"
            else -> spokenNumber(number)
        }
        announce(context, "$caller arıyor.", notificationKey = null)
    }

    /** Bildirim dinleyiciden. */
    fun onPosted(context: Context, sbn: StatusBarNotification) {
        val n = sbn.notification
        if (!isIncoming(context, n)) {
            // Bildirim "devam eden arama"ya döndüyse (arama açıldı) sus.
            if (sbn.key == activeNotificationKey) stop()
            return
        }
        val caller = callerName(n)
        val app = internetCallApps[sbn.packageName]
        val sentence = if (app != null) {
            "$caller ${TurkishText.ablative(app)} arıyor."
        } else {
            "$caller arıyor."
        }
        announce(context, sentence, sbn.key)
    }

    fun onRemoved(sbn: StatusBarNotification) {
        if (active && isCallNotification(sbn.notification)) stop()
    }

    private fun announce(context: Context, sentence: String, notificationKey: String?) {
        if (!Prefs.announceCalls) return
        val now = SystemClock.elapsedRealtime()
        // Aynı arama ikinci yoldan da geldiyse tekrar başlatma.
        if (active && now - startedAt < 40_000) {
            if (notificationKey != null && activeNotificationKey == null) activeNotificationKey = notificationKey
            return
        }
        stopRepeats()
        active = true
        startedAt = now
        activeNotificationKey = notificationKey
        val appContext = context.applicationContext
        var count = 0
        val task = object : Runnable {
            override fun run() {
                if (!active) return
                // İlk söyleyişten sonra: telefon artık çalmıyorsa (açıldı/reddedildi) dur.
                if (count > 0 && !isRinging(appContext)) {
                    finish()
                    return
                }
                Haptics.success()
                Speaker.speak(sentence, stream = AudioManager.STREAM_RING)
                count++
                if (count < MAX_REPEATS) main.postDelayed(this, REPEAT_MS) else finish()
            }
        }
        repeatTask = task
        main.post(task)
    }

    private fun isRinging(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        return am.mode == AudioManager.MODE_RINGTONE
    }

    private fun stopRepeats() {
        repeatTask?.let { main.removeCallbacks(it) }
        repeatTask = null
    }

    private fun finish() {
        stopRepeats()
        active = false
        activeNotificationKey = null
    }

    /** Arama açıldı veya reddedildi: hemen sus. */
    fun stop() {
        if (!active) return
        finish()
        Speaker.stop()
    }

    private fun isIncoming(context: Context, n: Notification): Boolean {
        if (!isCallNotification(n)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val type = n.extras.getInt(Notification.EXTRA_CALL_TYPE, -1)
            if (type != -1) return type == Notification.CallStyle.CALL_TYPE_INCOMING
        }
        // Eski tip: gelen arama bildirimi tam ekran niyet taşır; ya da telefon şu an çalıyordur.
        return n.fullScreenIntent != null || isRinging(context)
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
        val looksLikeNumber = clean.all { it.isDigit() || it == '+' || it == ' ' || it == '-' || it == '(' || it == ')' }
        return if (looksLikeNumber) spokenNumber(clean) else clean
    }

    /** Rehberde kayıtlı olmayan numara: rakamları tek tek okut. */
    private fun spokenNumber(number: String): String {
        val digits = number.filter { it.isDigit() }.toList().joinToString(" ")
        return "Kayıtlı olmayan numara, $digits,"
    }
}
