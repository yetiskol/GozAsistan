package com.gozasistan.app.feature.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker

data class ContactEntry(val name: String, val number: String)

/**
 * Söylenen ismi rehberde bulur. Türkçe ekleri tolere eder:
 * "Ahmet'i", "ahmeti", "Ayşe'yi", "annemi" → Ahmet, Ayşe, Annem.
 * Önce favoriler, sonra telefon rehberi aranır.
 */
object ContactSearch {

    private val APOSTROPHE = "'"[0]

    /** Uzundan kısaya: önce "yı/yi", sonra tek harf denenir. */
    private val suffixes = listOf(
        "'yı", "'yi", "'yu", "'yü", "'nı", "'ni", "'nu", "'nü", "'ı", "'i", "'u", "'ü",
        "yı", "yi", "yu", "yü", "nı", "ni", "nu", "nü", "ı", "i", "u", "ü",
    )

    fun normalize(s: String): String =
        s.lowercase(Speaker.turkish)
            .replace("’", "'")
            .map { if (it.isLetterOrDigit() || it == APOSTROPHE) it else ' ' }
            .joinToString("")
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ")

    private fun noApostrophe(s: String) = s.filter { it != APOSTROPHE }

    /** Söylenen isimden olası yalın hâlleri üretir: "ahmet'i" → ["ahmeti", "ahmet", ...]. */
    fun variants(spoken: String): List<String> {
        val base = normalize(spoken)
        if (base.isEmpty()) return emptyList()
        val words = base.split(' ')
        val last = words.last()
        val out = linkedSetOf(noApostrophe(base))
        for (suf in suffixes) {
            if (last.endsWith(suf) && last.length - suf.length >= 2) {
                val stem = last.removeSuffix(suf)
                out.add(noApostrophe((words.dropLast(1) + stem).joinToString(" ")))
            }
        }
        return out.toList()
    }

    private fun allContacts(context: Context): List<ContactEntry> {
        val list = mutableListOf<ContactEntry>()
        Prefs.favorites.forEach { list.add(ContactEntry(it.name, it.number)) }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            try {
                val projection = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.IS_SUPER_PRIMARY)
                context.contentResolver.query(
                    Phone.CONTENT_URI,
                    projection,
                    null,
                    null,
                    Phone.IS_SUPER_PRIMARY + " DESC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val name = c.getString(0)?.trim()
                        val number = c.getString(1)?.trim()
                        if (!name.isNullOrEmpty() && !number.isNullOrEmpty()) {
                            list.add(ContactEntry(name, number))
                        }
                    }
                }
            } catch (e: Exception) {
                // Rehber okunamazsa yalnız favorilerle devam et.
            }
        }
        // Aynı kişinin birden fazla numarası varsa ilkini (birincil olanı) tut.
        return list.distinctBy { noApostrophe(normalize(it.name)) }
    }

    /** En iyi eşleşmeler, en olası başta (en fazla 3). */
    fun find(context: Context, spokenName: String): List<ContactEntry> {
        val vs = variants(spokenName)
        if (vs.isEmpty()) return emptyList()
        val scored = allContacts(context).mapNotNull { c ->
            val n = noApostrophe(normalize(c.name))
            val first = n.substringBefore(' ')
            val score = vs.maxOf { v ->
                when {
                    n == v -> 100
                    first == v -> 80
                    n.startsWith(v) -> 60
                    v.length >= 3 && n.contains(v) -> 40
                    else -> 0
                }
            }
            if (score > 0) c to score else null
        }
        return scored.sortedByDescending { it.second }.map { it.first }.take(3)
    }
}
