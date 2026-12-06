package com.gozasistan.app.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.text.SimpleDateFormat
import java.util.Date

/** Türkçe cümle kurma yardımcıları. */
object TurkishText {

    private const val BACK_VOWELS = "aıouAIOU"
    private const val FRONT_VOWELS = "eiöüEİÖÜ"
    private const val HARD_CONSONANTS = "fstkçşhpFSTKÇŞHP"

    /**
     * Ayrılma hâli eki: Ahmet → Ahmet'ten, Ayşe → Ayşe'den, Burak → Burak'tan, Ali → Ali'den.
     * Ünlü uyumu son ünlüye, d/t seçimi son harfe göre yapılır.
     */
    fun ablative(name: String): String {
        val clean = name.trim()
        if (clean.isEmpty()) return "Bilinmeyen kişiden"
        val last = clean.last()
        if (!last.isLetter()) return "$clean adlı kişiden"
        val lastVowel = clean.lastOrNull { it in BACK_VOWELS || it in FRONT_VOWELS }
        val vowel = if (lastVowel != null && lastVowel in BACK_VOWELS) 'a' else 'e'
        val consonant = if (last in HARD_CONSONANTS) 't' else 'd'
        return "$clean'$consonant${vowel}n"
    }

    fun timeAndDate(): String {
        val now = Date()
        val time = SimpleDateFormat("HH:mm", Speaker.turkish).format(now)
        val date = SimpleDateFormat("d MMMM yyyy, EEEE", Speaker.turkish).format(now)
        return "Saat $time. Bugün $date."
    }

    fun battery(context: Context): String {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        if (level < 0) return "Pil durumu okunamadı."
        return "Pil yüzde $level." + if (charging) " Şarj oluyor." else ""
    }
}
