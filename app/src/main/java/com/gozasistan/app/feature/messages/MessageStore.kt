package com.gozasistan.app.feature.messages

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

data class IncomingMessage(
    val id: Long,
    /** Sesli söylenecek uygulama adı: "WhatsApp", "SMS", "Telegram"... */
    val appName: String,
    val sender: String,
    /** Grup mesajıysa grubun adı. */
    val group: String?,
    val text: String,
    val time: Long,
)

/**
 * Son gelen mesajlar (en yenisi başta, en fazla 50).
 * Gizlilik: yalnız bellekte tutulur, diske veya sunucuya yazılmaz; uygulama kapanınca silinir.
 */
object MessageStore {
    private val nextId = AtomicLong(1)
    private val _messages = MutableStateFlow<List<IncomingMessage>>(emptyList())
    val messages: StateFlow<List<IncomingMessage>> = _messages.asStateFlow()

    /** Aynı mesaj tekrar geldiyse (uygulamalar bildirimi güncelleyince olur) null döner. */
    fun add(appName: String, sender: String, group: String?, text: String): IncomingMessage? {
        val recent = _messages.value.take(20)
        if (recent.any { it.sender == sender && it.text == text && it.appName == appName }) return null
        val message = IncomingMessage(
            id = nextId.getAndIncrement(),
            appName = appName,
            sender = sender,
            group = group,
            text = text,
            time = System.currentTimeMillis(),
        )
        _messages.update { (listOf(message) + it).take(50) }
        return message
    }

    fun find(id: Long): IncomingMessage? = _messages.value.firstOrNull { it.id == id }

    fun clear() {
        _messages.value = emptyList()
    }
}
