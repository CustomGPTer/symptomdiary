// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.symptomdiary.logic.*
import java.time.LocalDate

/** The ten word lists: complete, safe to fill in, and written the way each language is written. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35])
class WordsTest {
    private val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
    private val others = I18n.available - "en"
    private fun rows(tag: String) = app.assets.open("lang/$tag.tsv").bufferedReader().readLines()
    @After fun back() = I18n.load(app, "en")

    @Test fun everyListIsWholeAndLinesUp() {
        val gap = Regex("%(?:\\d\\$)?[sd%]"); val first = rows(others[0]).map { it.substringBefore('\t') }
        assertTrue(first.size > 2700); assertEquals(first.size, first.toSet().size)
        for (l in others) rows(l).forEachIndexed { i, r -> val p = r.split('\t'); assertEquals("$l $i", 2, p.size); assertEquals("$l", first[i], p[0]); assertTrue("$l ${p[0]}", p[1].isNotBlank()); assertEquals("$l ${p[0]}", gap.findAll(p[0]).map { it.value }.toList(), gap.findAll(p[1]).map { it.value }.toList()) }
    }
    /** Nothing a person can log, look up, answer or be warned about is left in English. */
    @Test fun nothingImportantIsLeftOut() {
        Library.load(app); Conditions.load(app); val need = Library.all.map { it.english } + Library.categories + Conditions.all.flatMap { listOf(it.english, it.what) } + Body.views.flatMap { it.areas }.map { it.english } + UrgentCards.all.flatMap { it.now + it.title + it.otherwise } + Choices.triggers.flatMap { listOf(it.first) + it.second } + Choices.tried
        for (l in others) { val have = rows(l).map { it.substringBefore('\t') }.toSet(); assertEquals(l, emptyList<String>(), need.filter { it.isNotBlank() && it !in have }) }
    }
    /** Two symptoms with one name would look like the same thing twice. */
    @Test fun symptomsKeepDifferentNames() { Library.load(app); for (l in others) { I18n.load(app, l); val twice = Library.all.groupBy { it.name.lowercase() }.filter { it.value.size > 1 }; assertTrue("$l $twice", twice.isEmpty()) } }

    @Test fun datesFollowTheLanguage() {
        val d = LocalDate.of(2026, 10, 3); fun say(l: String) = I18n.load(app, l).let { Dates.written(d, "d MMMM yyyy") }
        assertEquals("3 October 2026", say("en")); assertEquals("2026年10月3日", say("zh-CN")); assertEquals("3. Oktober 2026", say("de")); assertEquals("3 octobre 2026", say("fr")); assertEquals("3 de octubre de 2026", say("es")); assertEquals("3 de outubro de 2026", say("pt-BR")); assertTrue(say("ru"), say("ru").startsWith("3 октября 2026"))
        for (l in I18n.available) { I18n.load(app, l); listOf(Dates.day(d), Dates.short(d), Dates.full(d), Dates.written(java.time.YearMonth.of(2026, 10), "LLLL yyyy")).forEach { assertTrue("$l $it", it.isNotBlank()) } }
    }
    @Test fun searchWorksInEveryLanguage() {
        Library.load(app); fun top(l: String, q: String): List<String> { I18n.load(app, l); return Library.search(q, emptyList()).take(6).map { it.id } }
        assertTrue("migraine" in top("zh-CN", "头痛")); assertTrue("migraine" in top("zh-CN", "头疼")); assertTrue("diarrhoea" in top("ru", "понос")); assertTrue("back_spasm" in top("fr", "spasme du dos")); assertTrue("fever" in top("hi", "बुखार")); assertTrue("earache" in top("tr", "KULAK AGRISI")); assertTrue("dizziness" in top("de", "schwindel")); assertTrue("diarrhoea" in top("es", "diarrea")); assertTrue("English still works", "diarrhoea" in top("it", "the runs"))
    }
    /** Said in any of the languages, whatever the app is set to, and not set off by everyday complaints. */
    @Test fun crisisWordsInEveryLanguage() {
        for (x in listOf("Я больше не хочу жить", "хочу покончить с собой", "je ne veux plus vivre", "J'ai envie de mourir", "ich will nicht mehr leben", "Ich möchte sterben", "मैं जीना नहीं चाहता", "आत्महत्या", "não quero mais viver", "Quero morrer", "no quiero vivir", "quiero quitarme la vida", "saya ingin mati", "ingin bunuh diri", "İntihar etmek istiyorum", "ölmek istiyorum", "voglio farla finita", "non voglio più vivere", "我不想活了", "想自杀", "我想伤害自己")) assertTrue(x, CrisisPhrases.matches(x))
        for (x in listOf("Голова болит весь день", "хочу спать", "ce mal de tête va me tuer", "je ne veux plus manger", "der Kopfschmerz wird mich umbringen", "Ich habe mich am Knie verletzt", "सिर में बहुत दर्द है", "essa dor vai me matar", "fui me cortar o cabelo", "este dolor va a matarme", "voy a cortarme el pelo", "kepala sakit sekali", "kendimi kesinlikle iyi hissediyorum", "çok yorgunum", "devo tagliarmi i capelli", "ho paura di farmi male cadendo", "头疼得厉害", "想死你了")) assertFalse(x, CrisisPhrases.matches(x))
    }
    /** The launcher names and the widget are in every language too. */
    @Test fun launcherNames() {
        for (l in others) { val c = app.resources.configuration.let { android.content.res.Configuration(it).apply { setLocale(java.util.Locale.forLanguageTag(l)) } }; val r = app.createConfigurationContext(c); I18n.load(app, l); assertEquals(l, t("Diary"), r.getString(R.string.label_diary)); assertEquals(l, t("Notes"), r.getString(R.string.label_notes)); assertEquals("Symptom Diary", r.getString(R.string.app_name)); assertNotEquals(l, app.getString(R.string.widget_about), r.getString(R.string.widget_about)) }
    }
}
