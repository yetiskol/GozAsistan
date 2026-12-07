package com.gozasistan.app.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Favorite(val name: String, val number: String)

/** Kalıcı kullanıcı ayarları. Uygulama açılırken GozAsistanApp içinde başlatılır. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.applicationContext.getSharedPreferences("goz_asistan", Context.MODE_PRIVATE)
    }

    /** 1.0 normal hız. 0.5 ile 2.0 arasında tutulur. */
    var speechRate: Float
        get() = sp.getFloat("speech_rate", 1.0f)
        set(value) = sp.edit().putFloat("speech_rate", value.coerceIn(0.5f, 2.0f)).apply()

    /** Gelen mesaj bildirimlerini sesli duyur. */
    var readMessages: Boolean
        get() = sp.getBoolean("read_messages", true)
        set(value) = sp.edit().putBoolean("read_messages", value).apply()

    /** Okumadan önce "Okumamı ister misiniz?" diye sor. */
    var askBeforeReading: Boolean
        get() = sp.getBoolean("ask_before_reading", true)
        set(value) = sp.edit().putBoolean("ask_before_reading", value).apply()

    /** Telefon çalınca arayanın adını söyle. */
    var announceCalls: Boolean
        get() = sp.getBoolean("announce_calls", true)
        set(value) = sp.edit().putBoolean("announce_calls", value).apply()

    /** Kurulum yardımcısı bir kez gösterildi mi (ilk açılışta kendiliğinden başlar). */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(value) = sp.edit().putBoolean("setup_done", value).apply()

    var favorites: List<Favorite>
        get() {
            val raw = sp.getString("favorites", null) ?: return emptyList()
            return try {
                val arr = JSONArray(raw)
                List(arr.length()) { i ->
                    val o = arr.getJSONObject(i)
                    Favorite(o.getString("name"), o.getString("number"))
                }
            } catch (e: Exception) {
                emptyList()
            }
        }
        set(value) {
            val arr = JSONArray()
            value.forEach { arr.put(JSONObject().put("name", it.name).put("number", it.number)) }
            sp.edit().putString("favorites", arr.toString()).apply()
        }
}
