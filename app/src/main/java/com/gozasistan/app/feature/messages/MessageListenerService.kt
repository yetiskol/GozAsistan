package com.gozasistan.app.feature.messages

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.feature.calls.CallAnnouncer

/**
 * Telefona gelen bildirimleri dinler; mesajlaşma uygulamalarından gelenleri ayıklar
 * ve MessageAnnouncer'a verir. Kullanıcının Ayarlar > Bildirim erişimi'nden
 * Göz Asistan'a izin vermesi gerekir.
 */
class MessageListenerService : NotificationListenerService() {

    private val knownApps = mapOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "org.telegram.messenger" to "Telegram",
        "com.google.android.apps.messaging" to "SMS",
        "com.samsung.android.messaging" to "SMS",
        "com.android.mms" to "SMS",
        "com.android.messaging" to "SMS",
    )

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Gelen arama bildirimleri: arayanın adını söyle.
        if (CallAnnouncer.isCallNotification(sbn.notification)) {
            CallAnnouncer.onPosted(this, sbn)
            return
        }
        if (!Prefs.readMessages) return
        val pkg = sbn.packageName
        if (pkg == packageName) return
        val appName = spokenAppName(pkg) ?: return

        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return

        val parsed = parse(n) ?: return
        val message = MessageStore.add(appName, parsed.sender, parsed.group, parsed.text) ?: return
        MessageAnnouncer.announce(this, message)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // Arama açıldı veya reddedildi: arayanı söylemeyi bırak.
        CallAnnouncer.onRemoved(sbn)
    }

    private fun spokenAppName(pkg: String): String? {
        knownApps[pkg]?.let { return it }
        // Varsayılan SMS uygulaması listede yoksa da tanı.
        val defaultSms = try {
            Telephony.Sms.getDefaultSmsPackage(this)
        } catch (e: Exception) {
            null
        }
        if (pkg == defaultSms) return "SMS"
        return null
    }

    private class Parsed(val sender: String, val group: String?, val text: String)

    private fun parse(n: Notification): Parsed? {
        // Modern mesaj uygulamaları MessagingStyle kullanır: gönderen ve metin ayrı gelir.
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style != null && style.messages.isNotEmpty()) {
            val last = style.messages.last()
            val text = last.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return null
            val title = style.conversationTitle?.toString()?.trim()
            val person = last.person?.name?.toString()?.trim()
            val sender = when {
                !person.isNullOrEmpty() -> person
                !title.isNullOrEmpty() -> title
                else -> return null
            }
            val group = if (style.isGroupConversation && !title.isNullOrEmpty() && title != sender) title else null
            return Parsed(sender, group, text)
        }
        // Eski tip bildirim: başlık = gönderen, metin = mesaj.
        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        if (title.isNullOrEmpty() || text.isNullOrEmpty()) return null
        return Parsed(title, null, text)
    }
}
