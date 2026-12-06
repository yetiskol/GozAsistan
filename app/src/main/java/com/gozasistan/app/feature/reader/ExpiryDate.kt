package com.gozasistan.app.feature.reader

import com.gozasistan.app.core.Speaker
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Etikette bulunan son kullanma tarihi. */
data class ExpiryResult(
    val date: LocalDate,
    /** Yalnız ay/yıl yazılıysa (ör. 03/2027) true; tarih o ayın son günü sayılır. */
    val monthOnly: Boolean,
    /** "Tavsiye edilen tüketim tarihi" (TETT) ise true. */
    val recommended: Boolean,
    /** Tarihin önünde SKT, TETT, EXP gibi bir ibare okunduysa true (daha güvenilir). */
    val labeled: Boolean = false,
)

/**
 * Etiketteki onca yazının içinden son kullanma tarihini bulur.
 *
 * Tanıdığı biçimler: 12.03.2027, 12/03/27, 12-03-2027, 2027-03-12, 03/2027, 03 2027, 12 MAR 2027, MART 2027.
 * Önüne "SKT", "TETT", "Son Tük. Tar.", "EXP" gibi ibare gelen tarihi seçer;
 * "Üretim", "ÜT", "PROD" yazanları üretim tarihi sayıp eler.
 * İbare okunamadıysa en ileri tarihi seçer (son kullanma üretimden sonra gelir).
 */
object ExpiryDate {

    private val expiryKeys = listOf(
        "SKT", "S.K.T", "S K T", "TETT", "T.E.T.T", "SON TÜK", "SON TUK", "SON KUL", "S.T.T", "STT",
        "TAVSİYE", "TAVSIYE", "EXP", "BEST BEFORE", "BEST BEF", "USE BY", "TÜK. TAR", "TUK. TAR", "TÜKETİM", "TUKETIM",
    )
    private val recommendedKeys = listOf("TETT", "T.E.T.T", "TAVSİYE", "TAVSIYE", "BEST BEFORE", "BEST BEF")
    private val productionKeys = listOf(
        "ÜRT", "URT", "ÜT:", "ÜT ", "Ü.T", "U.T", "PROD", "MFG", "ÜRETİM", "URETIM", "İMAL", "IMAL", "PKD", "P.T",
    )

    private val monthNames = linkedMapOf(
        "OCA" to 1, "JAN" to 1, "ŞUB" to 2, "SUB" to 2, "FEB" to 2, "MAR" to 3, "NİS" to 4, "NIS" to 4,
        "APR" to 4, "MAY" to 5, "HAZ" to 6, "JUN" to 6, "TEM" to 7, "JUL" to 7, "AĞU" to 8, "AGU" to 8,
        "AUG" to 8, "EYL" to 9, "SEP" to 9, "EKİ" to 10, "EKI" to 10, "OCT" to 10, "KAS" to 11, "NOV" to 11,
        "ARA" to 12, "DEC" to 12,
    )

    private val spokenMonths = listOf(
        "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
        "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık",
    )

    private const val SEP = " ?[./-] ?"
    private val dayMonthYear = Regex("(?<![0-9])([0-9]{1,2})$SEP([0-9]{1,2})$SEP([0-9]{4}|[0-9]{2})(?![0-9])")
    private val yearMonthDay = Regex("(?<![0-9])(20[0-9]{2})$SEP([0-9]{1,2})$SEP([0-9]{1,2})(?![0-9])")
    private val monthYear = Regex("(?<![0-9./-])([0-9]{1,2})$SEP(20[0-9]{2}|[0-9]{2})(?![0-9./-])")
    private val namedMonth = Regex(
        "(?<![0-9])(?:([0-9]{1,2}) ?[./-]? ?)?(" + monthNames.keys.joinToString("|") +
            ")[A-ZÇĞİÖŞÜ]* ?[./-]? ?(20[0-9]{2}|[0-9]{2})(?![0-9])",
    )

    /** Yalnız boşlukla ayrılmış ay ve yıl: "03 2028" (ithal ürünlerin etiketlerinde sık). */
    private val monthYearSpaced = Regex("(?<![0-9./:-])(0[1-9]|1[0-2]) {1,3}(20[0-9]{2})(?![0-9/:-])")

    /** Ayırıcıları bozulmuş tarihler için gevşek kalıp: "05. /11. / 2029", "05 11 2029". Yıl 4 haneli olmalı. */
    private const val LOOSE = "[^0-9A-ZÇĞİÖŞÜ]{1,4}"
    private val looseDayMonthYear = Regex("(?<![0-9])([0-3]?[0-9])$LOOSE([01]?[0-9])$LOOSE(20[0-9]{2})(?![0-9])")
    private val letterOAroundDigits = Regex("(?<=[0-9])O|O(?=[0-9])")
    private val slashReadAsLetter = Regex("(?<=[0-9]) ?[IL] ?(?=[0-9])")

    private class Candidate(val result: ExpiryResult, val score: Int)

    /**
     * Kamera yazı tanımasının sık yaptığı hataları düzeltir:
     * "2O29" → "2029" (O harfi sıfır), "05l11l2029" → "05/11/2029" (eğik çizgi l/I okunmuş), "|" → "/".
     */
    private fun normalizeOcr(raw: String): String {
        var t = raw.uppercase(Speaker.turkish).replace(",", ".").replace("|", "/")
        t = letterOAroundDigits.replace(t, "0")
        t = slashReadAsLetter.replace(t, "/")
        return t
    }

    fun find(rawText: String): ExpiryResult? {
        val text = normalizeOcr(rawText)
        val candidates = mutableListOf<Candidate>()
        val used = mutableListOf<IntRange>()

        val thisYear = LocalDate.now().year

        fun add(start: Int, end: Int, year: Int, month: Int, day: Int?) {
            if (used.any { start <= it.last && end - 1 >= it.first }) return
            val y = if (year < 100) 2000 + year else year
            // Mantıklı aralık: 5 yıl öncesi ile 10 yıl sonrası (fiyat, gramaj gibi sayıları eler).
            if (y !in (thisYear - 5)..(thisYear + 10) || month !in 1..12) return
            val date = try {
                if (day == null) YearMonth.of(y, month).atEndOfMonth() else LocalDate.of(y, month, day)
            } catch (e: Exception) {
                return
            }
            used.add(start until end)
            val before = text.substring(maxOf(0, start - 40), start)
            val hasExpiryKey = expiryKeys.any { before.contains(it) }
            val hasProductionKey = productionKeys.any { before.contains(it) }
            val score = when {
                hasExpiryKey -> 10
                hasProductionKey -> -10
                else -> 0
            }
            // "12/27" gibi kısa ay/yıl yazısı, önünde SKT gibi bir ibare yoksa güvenilmez.
            if (day == null && year < 100 && score <= 0) return
            val recommended = hasExpiryKey && recommendedKeys.any { before.contains(it) }
            candidates.add(Candidate(ExpiryResult(date, day == null, recommended, labeled = hasExpiryKey), score))
        }

        // Önce en ayrıntılı biçimler; daha kısa biçimler aynı yeri tekrar saymasın.
        yearMonthDay.findAll(text).forEach { m ->
            val (y, mo, d) = m.destructured
            add(m.range.first, m.range.last + 1, y.toInt(), mo.toInt(), d.toInt())
        }
        dayMonthYear.findAll(text).forEach { m ->
            val (d, mo, y) = m.destructured
            add(m.range.first, m.range.last + 1, y.toInt(), mo.toInt(), d.toInt())
        }
        namedMonth.findAll(text).forEach { m ->
            val d = m.groupValues[1]
            val mo = monthNames[m.groupValues[2]] ?: return@forEach
            val y = m.groupValues[3]
            add(m.range.first, m.range.last + 1, y.toInt(), mo, d.toIntOrNull())
        }
        looseDayMonthYear.findAll(text).forEach { m ->
            val (d, mo, y) = m.destructured
            add(m.range.first, m.range.last + 1, y.toInt(), mo.toInt(), d.toInt())
        }
        monthYear.findAll(text).forEach { m ->
            val (mo, y) = m.destructured
            add(m.range.first, m.range.last + 1, y.toInt(), mo.toInt(), null)
        }
        monthYearSpaced.findAll(text).forEach { m ->
            val (mo, y) = m.destructured
            add(m.range.first, m.range.last + 1, y.toInt(), mo.toInt(), null)
        }

        if (candidates.isEmpty()) return null
        val best = candidates.sortedWith(
            compareByDescending<Candidate> { it.score }.thenByDescending { it.result.date },
        ).first()
        // Yalnız "üretim" diye işaretli tarih bulunduysa son kullanma tarihi diyemeyiz.
        if (best.score < 0) return null
        return best.result
    }

    fun spoken(r: ExpiryResult, today: LocalDate = LocalDate.now()): String {
        val label = if (r.recommended) "Tavsiye edilen tüketim tarihi" else "Son kullanma tarihi"
        val month = spokenMonths[r.date.monthValue - 1]
        val dateText = if (r.monthOnly) {
            "$month ${r.date.year} sonu"
        } else {
            "${r.date.dayOfMonth} $month ${r.date.year}"
        }
        val days = ChronoUnit.DAYS.between(today, r.date)
        return when {
            days < 0 -> "Dikkat! $label geçmiş. $dateText. ${-days} gün önce geçmiş."
            days == 0L -> "Dikkat! $label bugün, $dateText."
            days <= 7 -> "$label $dateText. Yalnızca $days gün kaldı."
            days < 62 -> "$label $dateText. $days gün var."
            else -> "$label $dateText. Yaklaşık ${ChronoUnit.MONTHS.between(today, r.date)} ay var."
        }
    }
}
