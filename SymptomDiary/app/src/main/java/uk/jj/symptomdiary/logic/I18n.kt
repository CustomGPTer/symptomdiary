// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * The app's words. Every phrase is written in English in the code and looked up in assets/lang/<code>.tsv
 * (English, tab, translation). A phrase with no translation is shown in English.
 */
object I18n {
    private var table by mutableStateOf<Map<String, String>>(emptyMap())
    var locale: Locale by mutableStateOf(Locale.UK)
        private set

    private var loaded: String? = null

    /** Reads the words for a language. Turning the phone or changing its colours asks again, so the ones already in use are kept. */
    fun load(context: Context, tag: String) {
        if (tag == loaded) return
        loaded = tag
        locale = if (tag.startsWith("en")) Locale.UK else Locale.forLanguageTag(tag)
        table = if (tag.startsWith("en")) emptyMap() else runCatching {
            context.assets.open("lang/$tag.tsv").bufferedReader().useLines { l ->
                l.mapNotNull { row -> row.split('\t').takeIf { it.size == 2 && it[1].isNotBlank() }?.let { it[0] to it[1] } }.toMap()
            }
        }.getOrDefault(emptyMap())
    }

    /** Languages with a word list. English is always there. */
    val available = listOf("en", "zh-CN", "ru", "fr", "de", "hi", "pt-BR", "es", "id", "tr", "it")

    /** The first of the phone's languages that the app has. */
    fun best(wanted: android.os.LocaleList): String {
        for (i in 0 until wanted.size()) { val l = wanted[i].language.let { if (it == "in") "id" else it }; available.firstOrNull { it.substringBefore('-') == l }?.let { return it } }
        return "en"
    }

    /** Phrases that had no translation, kept only while the tests look for gaps. */
    internal var missed: MutableSet<String>? = null

    /** A word with two meanings carries a note after ‖ saying which is meant: "Light‖theme". The note is never shown. */
    fun find(s: String): String = table[s] ?: s.substringBefore('‖').let { plain -> (if (plain != s) table[plain] else null) ?: plain }.also { missed?.add(s) }
}

/** Translates a phrase, filling in %s and %d. */
fun t(s: String, vararg a: Any?): String {
    val f = I18n.find(s)
    return if (a.isEmpty()) f else runCatching { String.format(I18n.locale, f, *a) }.getOrElse { String.format(Locale.UK, s, *a) }
}

/** One or many: tn(3, "%d entry", "%d entries"). */
fun tn(n: Int, one: String, many: String): String = t(if (n == 1) one else many, n)

/** Small letters for the middle of a sentence. German keeps its capitals, because its nouns need them. */
fun String.small(): String = if (I18n.locale.language == "de") this else lowercase(I18n.locale)

const val HOUR_MS = 3_600_000L

object Dates {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    fun time(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm", I18n.locale))
    private val patterns = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** A date in the order each language writes it: 31 December, 31. Dezember, 12月31日. English keeps the design's own order. */
    fun written(d: java.time.temporal.TemporalAccessor, english: String): String {
        val l = I18n.locale
        val p = if (l.language == "en") english else patterns.getOrPut("$l $english") { android.icu.text.DateTimePatternGenerator.getInstance(l).getBestPattern(english.replace(" ", "").replace("yyyy", "y").replace('L', 'M')) }
        return DateTimeFormatter.ofPattern(p, l).format(d)
    }
    fun day(d: LocalDate): String = written(d, if (d.year == LocalDate.now().year) "EEEE d MMMM" else "EEE d MMM yyyy").replaceFirstChar { it.titlecase(I18n.locale) }
    fun short(d: LocalDate): String = written(d, "d MMM")
    fun full(d: LocalDate): String = d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(I18n.locale))
    fun letter(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEEE", I18n.locale))
    /** Today, Yesterday, or the day in full. */
    fun relative(d: LocalDate, today: LocalDate): String = when (d) { today -> t("Today"); today.minusDays(1) -> t("Yesterday"); else -> day(d) }
    /** For something still going. */
    fun going(ms: Long): String = if (ms < 60_000) t("Just started") else t("Going for %s", span(ms))

    fun span(ms: Long): String {
        val m = (ms / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> t("just now")
            m < 60 -> t("%d min", m)
            m < 24 * 60 -> if (m % 60 == 0L) t("%d h", m / 60) else t("%d h %d min", m / 60, m % 60)
            else -> { val d = m / (24 * 60); val h = (m % (24 * 60)) / 60; if (h == 0L) tn(d.toInt(), "%d day", "%d days") else tn(d.toInt(), "%d day", "%d days") + " " + t("%d h", h) }
        }
    }
}
