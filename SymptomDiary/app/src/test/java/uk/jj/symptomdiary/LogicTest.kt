// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import java.io.File
import java.nio.file.Files

/** Shifts every byte, so a test can tell a sealed file from a plain one without the phone's key store. */
class TestSealer(var broken: Boolean = false) : Sealer {
    override fun seal(plain: ByteArray) = if (broken) error("no key") else ByteArray(plain.size) { (plain[it] + 7).toByte() }
    override fun open(sealed: ByteArray) = if (broken) error("no key") else ByteArray(sealed.size) { (sealed[it] - 7).toByte() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogicTest {
    private val now = 1_798_700_000_000L
    private fun file() = File(Files.createTempDirectory("sd").toFile(), "symptomdiary.dat")

    @Before fun load() { val c = ApplicationProvider.getApplicationContext<android.content.Context>(); I18n.load(c, "en"); Library.load(c); Conditions.load(c) }

    @Test fun libraryIsWhole() {
        assertTrue(Library.all.size >= 1000); assertEquals(Library.all.size, Library.all.map { it.id }.toSet().size); assertEquals(Library.all.size, Library.all.map { it.english.lowercase() }.toSet().size)
        assertEquals(26, Library.categories.size)
        val parts = Body.views.flatMap { it.areas }.flatMap { it.parts }.toSet() + "whole"
        Library.all.forEach { s -> assertTrue(s.id, s.category in Library.categories.indices); assertTrue("${s.id} ${s.kind}", s.kind in Questions.kinds); s.parts.forEach { assertTrue("${s.id} is felt in $it, which can't be pointed at", it in parts) } }
    }

    @Test fun packsAndCardsPointAtRealSymptoms() {
        Packs.all.forEach { p -> p.symptoms.forEach { assertTrue("${p.id}: $it", Library.has(it)) }; assertTrue(p.symptoms.size in 6..8) }
        UrgentCards.linked.forEach { assertTrue(it, Library.has(it)) }; UrgentCards.support.forEach { assertTrue(it, Library.has(it)) }
        assertEquals("chest", UrgentCards.forSymptom("chest_pain")!!.id); assertNull(UrgentCards.forSymptom("dandruff"))
        val mix = Packs.symptomsFor(listOf("migraine", "ibs")); assertEquals(12, mix.size); assertTrue("migraine" in mix && "stomach_cramps" in mix)
    }

    @Test fun everydayWordsFindSymptoms() {
        fun top(q: String) = Library.search(q, emptyList()).take(5).map { it.id }
        assertEquals("headache", top("headache").first())
        assertTrue("tingling" in Library.search("pins and needles", emptyList()).joinToString { it.words + it.english.lowercase() }); assertEquals("pins_and_needles", top("pins and needles").first())
        assertTrue("diarrhoea" in top("the runs")); assertTrue("palpitations" in top("heart fluttering")); assertTrue("brain_fog" in top("foggy")); assertTrue("ringing_in_the_ears" in top("tinnitus"))
        assertTrue("fatigue" in top("exhausted")); assertTrue("vomiting" in top("being sick")); assertTrue("knee_pain" in top("sore knee")); assertTrue("meniere_s_attack" in top("meniere") || "menieres_attack" in top("Ménière"))
        assertTrue(Library.search("   ", emptyList()).isEmpty()); assertTrue(Library.search("zzqx", emptyList()).isEmpty())
        assertEquals("own_1", Library.search("jelly legs", listOf(Custom("own_1", "Jelly legs"))).first().id)
    }

    @Test fun bodyAreasCanAllBeTouched() {
        val ids = Body.views.flatMap { it.areas }.map { it.id }
        ids.forEach { assertNotNull(it, Body.area(it)); assertFalse(it, Body.name(it) == it) }
        assertEquals("knee_l", Body.hit(Body.front, 116f, 318f)!!.id); assertEquals("knee_r", Body.hit(Body.front, 84f, 318f)!!.id)
        // From behind, a person's left is on our left.
        assertEquals("calf_l", Body.hit(Body.back, 84f, 360f)!!.id); assertNull(Body.hit(Body.front, 5f, 5f))
        assertEquals("hand_l", Body.area("hand_thumb_l")!!.up); Body.views.flatMap { it.areas }.filter { it.up.isNotEmpty() }.forEach { a -> assertNotNull("${a.id} -> ${a.up}", Body.area(a.up)) }
        val h = Body.heat(listOf("knee_l", "knee_l", "hand_thumb_l")); assertEquals(1f, h["knee_l"]); assertEquals(0.5f, h["hand_l"])
    }

    @Test fun entriesSurviveSavingAndOpening() {
        val f = file(); val s = Store(f, TestSealer())
        val l = Log(1, "migraine", "Migraine", now, 7, end = now + HOUR_MS, updates = listOf(Rating(now + 1000, 9)), areas = listOf("head_temple_l"), answers = mapOf("feel" to listOf("Throbbing", "Pressing")), note = "Came on fast “like a wall”", group = 5)
        s.save(l); s.setGoodDay(100, true); val c = s.addCustom(" Jelly legs ", "weak", listOf("thigh")); s.updateMe { it.copy(favourites = listOf("migraine", c.id)) }; s.updateSettings { it.copy(simpleScale = true) }
        assertTrue(s.flush()); assertEquals('E'.code.toByte(), f.readBytes()[0]); assertFalse(String(f.readBytes()).contains("migraine"))
        val back = Store(f, TestSealer())
        assertEquals(l, back.logs.value.single()); assertEquals(9, back.logs.value[0].peak); assertEquals(listOf(GoodDay(100)), back.goodDays.value); assertEquals("Jelly legs", back.custom.value.single().name); assertTrue(back.settings.value.simpleScale); assertEquals(2, back.me.favourites.size)
        assertEquals(c.id, back.addCustom("JELLY LEGS", "general", emptyList()).id); assertEquals(1, back.custom.value.size)
    }

    @Test fun aDiaryThatWontOpenIsNeverOverwritten() {
        val f = file(); Store(f, TestSealer()).apply { save(Log(1, "cough", time = now, level = 3)); flush() }; val before = f.readBytes()
        val s = Store(f, TestSealer(broken = true)); assertTrue(s.openFailed.value); s.save(Log(2, "rash", time = now, level = 3)); assertFalse(s.flush()); assertArrayEquals(before, f.readBytes())
        s.retryOpen(); s.retryOpen(); assertEquals("one copy only", 1, f.parentFile!!.listFiles()!!.count { it.name.contains("unreadable") })
        s.startAfresh(); assertFalse(s.openFailed.value); assertTrue(s.logs.value.isEmpty())
    }

    @Test fun aFailedWriteKeepsTheLastGoodFile() {
        val f = file(); val k = TestSealer(); val s = Store(f, k); s.save(Log(1, "rash", time = now, level = 3)); assertTrue(s.flush()); val good = f.readBytes()
        k.broken = true; s.save(Log(2, "rash", time = now, level = 4)); assertFalse(s.flush()); assertTrue(s.writeFailed.value); assertArrayEquals(good, f.readBytes())
        k.broken = false; s.save(Log(3, "rash", time = now, level = 5)); assertTrue(s.flush()); assertEquals(3, Store(f, TestSealer()).logs.value.size)
    }

    @Test fun goodDaysAndSymptomsCantShareADay() {
        val s = Store(file(), null); val d = epochDay(now); s.setGoodDay(d, true); assertEquals(0, Stats.dayPeak(s.logs.value, s.goodDays.value, d)); assertNull(Stats.dayPeak(s.logs.value, s.goodDays.value, d - 1))
        s.save(Log(1, "rash", time = now, level = 6)); assertTrue(s.goodDays.value.isEmpty()); assertEquals(6, Stats.dayPeak(s.logs.value, s.goodDays.value, d))
        s.setGoodDay(d - 1, true); assertEquals(Stats.Days(1, 1, 5), Stats.days(s.logs.value, s.goodDays.value, d - 6, d))
    }

    @Test fun symptomsThatGoOnCanBeRatedAndEnded() {
        val s = Store(file(), null); s.save(Log(1, "nausea", time = now, level = 4, ongoing = true)); s.rate(1, 8, now + 5000); assertEquals(8, s.logs.value[0].latest); s.rate(1, 2, now + 9000); assertEquals(2, s.logs.value[0].latest); assertEquals(8, s.logs.value[0].peak)
        s.finish(1, now - 50_000); assertEquals("can't end before it began", now, s.logs.value[0].end); assertFalse(s.logs.value[0].ongoing)
    }

    @Test fun removingYourOwnSymptomKeepsItsEntries() {
        val s = Store(file(), null); val c = s.addCustom("Fizzy arm", "nerve", emptyList()); s.updateMe { it.copy(favourites = listOf(c.id)) }; s.save(Log(1, c.id, c.name, now, 3)); s.deleteCustom(c.id)
        assertTrue(s.me.favourites.isEmpty()); assertEquals("Fizzy arm", Library.get(s.logs.value[0].symptom, s.custom.value, s.logs.value[0].name).name)
    }

    @Test fun deletingEverythingLeavesNothingBehind() {
        val f = file(); Store(f, TestSealer()).apply { save(Log(1, "cough", time = now, level = 3)); flush() }; Store(f, TestSealer(broken = true))
        val s = Store(f, TestSealer()); s.updateSettings { it.copy(name = "Jon") }; s.clearAll(); assertTrue(s.flush()); assertTrue(s.logs.value.isEmpty()); assertEquals("Jon", s.settings.value.name); assertTrue(f.parentFile!!.listFiles()!!.none { it.name.contains("unreadable") })
    }

    @Test fun numbersAreHonest() {
        val l = listOf(Log(1, "a", "A", now, 4), Log(2, "a", "A", now - DAY_MS, 6), Log(3, "b", "B", now, 9)); val t = Stats.top(l); assertEquals("a", t[0].symptom); assertEquals(5f, t[0].average, 0.01f); assertEquals(6, t[0].worst); assertEquals(3, Stats.parts(l).sum())
        assertNull(Stats.typicalLength(l)); assertEquals(HOUR_MS, Stats.typicalLength((1L..3L).map { Log(it, "a", time = now, level = 1, end = now + it * HOUR_MS / 2) }))
        assertEquals("1 h 30 min", Dates.span(90 * 60_000)); assertEquals("2 days 3 h", Dates.span(51 * HOUR_MS)); assertEquals("1 day", Dates.span(24 * HOUR_MS))
    }

    @Test fun ukNumbersOnlyInTheUk() { assertEquals("999", Emergency.forCountry("GB")!!.emergency); assertEquals("111", Emergency.forCountry("gb")!!.advice!!.number); for (c in Emergency.places.filter { it.code != "GB" && it.code != "IE" }) { assertNotEquals(c.code, "999", c.emergency); assertNotEquals(c.code, "111", c.advice?.number) }; assertEquals("911", Emergency.forCountry("US")!!.emergency); assertNull(Emergency.forCountry("JP")); assertNull(Emergency.forCountry("")) }
    @Test fun crisisWords() { assertTrue(CrisisPhrases.matches("I want to end my life")); assertFalse(CrisisPhrases.matches("this headache is killing me")); assertFalse(CrisisPhrases.matches("I want to diet")) }
    @Test fun missingTranslationFallsBackToEnglish() { assertEquals("Save", t("Save")); assertEquals("3 entries", tn(3, "%d entry", "%d entries")); assertEquals("1 entry", tn(1, "%d entry", "%d entries")) }

    /* ---- Stage 2 ---- */

    /** The sample was written by version 0.1.0 itself. */
    @Test fun aStageOneDiaryOpensWithNothingLost() {
        val f = file(); File("src/test/resources/stage1.dat").copyTo(f, true); val s = Store(f, null); assertFalse(s.openFailed.value); val own = s.custom.value.single(); assertEquals("Jelly legs", own.name)
        assertEquals("Jon", s.me.name); assertEquals(1L, s.me.id); assertEquals(listOf("migraine", own.id), s.me.favourites); assertEquals(2, s.logs.value.size); val l = s.logs.value.first { it.id == 5L }; assertEquals("After lunch", l.note); assertEquals(9, l.peak); assertEquals(3L, l.group); assertEquals(listOf("Throbbing"), l.answers["feel"]); assertEquals(l.time + HOUR_MS, l.end)
        assertTrue(l.triggers.isEmpty() && l.tried.isEmpty() && l.photos.isEmpty()); assertTrue(s.logs.value.first { it.id == 6L }.ongoing); assertTrue(s.settings.value.simpleScale && s.settings.value.onboarded && !s.settings.value.rough); assertEquals(1, s.goodDays.value.size); assertTrue("weight" !in s.settings.value.readings && s.settings.value.readings.isNotEmpty() && s.settings.value.factors.isNotEmpty())
        s.updateMe { it.copy(favourites = listOf("cough")) }; assertTrue(s.flush()); assertEquals("the old list doesn't come back", listOf("cough"), Store(f, null).me.favourites)
    }

    @Test fun everythingNewSurvivesSavingAndOpening() {
        val f = file(); val s = Store(f, TestSealer()); s.updateSettings { it.copy(onboarded = true, ownTriggers = listOf("Night shift")) }; val m = s.addMed(" Ibuprofen ", "1 tablet"); s.saveDose(Dose(7, m.id, now, "1 tablet", 2)); s.saveReading(Reading(8, "bp", now, 121.0, 79.0)); s.saveCheckIn(CheckIn(100, 3, mapOf("sleep" to 2), "OK")); s.setFlow(99, 3); s.addAir(now, 1009.5f)
        val l = Log(1, "rash", "Rash", now, 4, triggers = listOf("Pollen"), tried = mapOf("Cold pack" to 3), photos = listOf(55)); assertTrue(s.photos.save(55, byteArrayOf(1, 2, 3))); s.save(l); assertTrue(s.flush()); val b = Store(f, TestSealer())
        assertEquals(l, b.logs.value.single()); assertEquals(s.meds.value, b.meds.value); assertEquals("Ibuprofen", b.meds.value[0].name); assertEquals(s.doses.value, b.doses.value); assertEquals(s.readings.value, b.readings.value); assertEquals(s.checkIns.value, b.checkIns.value); assertEquals(s.flow.value, b.flow.value); assertEquals(1009.5f, b.air.value.single().hpa, 0.01f); assertEquals(listOf("Night shift"), b.settings.value.ownTriggers)
        assertArrayEquals(byteArrayOf(1, 2, 3), b.photos.open(55)); assertFalse("kept encrypted", File(f.parentFile, "photos/55.pic").readBytes().contentEquals(byteArrayOf(1, 2, 3)))
    }

    @Test fun picturesAreOnlyRemovedOnceTheChangeIsSafe() {
        val f = file(); val k = TestSealer(); val s = Store(f, k); s.photos.save(1, byteArrayOf(9)); s.photos.save(2, byteArrayOf(8)); s.save(Log(1, "rash", time = now, level = 3, photos = listOf(1, 2))); assertTrue(s.flush())
        k.broken = true; s.save(s.logs.value[0].copy(photos = listOf(1))); s.flush(); assertEquals(setOf(1L, 2L), s.photos.ids()); k.broken = false
        s.photos.tidy(setOf(1)); assertEquals(setOf(1L), s.photos.ids()); s.clearAll(); s.flush(); assertTrue(s.photos.ids().isEmpty())
    }

    @Test fun eachPersonIsKeptApart() {
        val s = Store(file(), null); s.save(Log(1, "rash", time = now, level = 3)); s.setGoodDay(5, true); s.savePerson(Person(2, "Ella")); s.updateSettings { it.copy(active = 2) }; val m = s.addMed("Ibuprofen", ""); s.saveDose(Dose(3, m.id, now, person = 2)); s.photos.save(4, byteArrayOf(1)); s.save(Log(2, "cough", time = now, level = 2, person = 2, photos = listOf(4))); s.setGoodDay(5, true, 2); s.setFlow(9, 2)
        assertEquals(2, s.goodDays.value.size); assertEquals(2L, s.flow.value.single().person); s.deletePerson(1); assertEquals(2, s.people.value.size); s.deletePerson(2); s.flush(); assertEquals(1L, s.me.id); assertEquals(1L, s.logs.value.single().id); assertTrue(s.meds.value.isEmpty() && s.doses.value.isEmpty() && s.flow.value.isEmpty()); assertEquals(1, s.goodDays.value.size); assertTrue(s.photos.ids().isEmpty())
        s.savePerson(Person(6, "Mum")); s.clearAll(); assertEquals(listOf(1L), s.people.value.map { it.id })
    }

    @Test fun readingsAreKeptInOneUnitAndShownInAnother() {
        val c = Settings(); val f = Settings(fahrenheit = true, mgdl = true, stones = true); val temp = Readings.find("temp"); val g = Readings.find("glucose"); val w = Readings.find("weight")
        assertEquals(38.0, Readings.keep(temp, 100.4, f), 0.001); assertEquals("100.4 °F", Readings.text(Reading(1, "temp", now, 38.0), f)); assertEquals("38.0 °C", Readings.text(Reading(1, "temp", now, 38.0), c)); assertEquals("99 mg/dL", Readings.text(Reading(1, "glucose", now, 5.5), f)); assertEquals(5.5, Readings.keep(g, 99.1, f), 0.01)
        assertEquals("11 st 0 lb", Readings.text(Reading(1, "weight", now, Readings.keep(w, 154.0, f)), f)); assertEquals("121/79 mmHg", Readings.text(Reading(1, "bp", now, 121.0, 79.0), c)); assertEquals(37.5, Readings.number("37,5")!!, 0.0); assertNull(Readings.number("3.7.5")); assertFalse(Readings.plausible(temp, 380.0)); assertTrue(Readings.plausible(temp, 38.0))
        assertTrue("weight is only shown if it's added", "weight" !in c.readings)
    }

    @Test fun cyclesAreCountedFromWhatWasMarked() {
        fun p(start: Long, n: Int) = (0 until n).map { Flow(start + it, 3) }
        val l = p(100, 5) + p(128, 4) + p(157, 5) + p(185, 5) + Flow(172, 1)
        assertEquals(listOf(185L, 157L, 128L, 100L), Cycle.starts(l)); assertEquals(listOf(28, 29, 28), Cycle.lengths(l)); assertEquals(28, Cycle.usual(l)); assertEquals(1, Cycle.day(l, 185)); assertEquals(11, Cycle.day(l, 195)); assertNull("too long ago to say", Cycle.day(l, 400)); assertNull(Cycle.day(emptyList(), 10)); assertNull(Cycle.usual(p(1, 3)))
        assertEquals("a break of two days is the same period", 1, Cycle.starts(listOf(Flow(10, 3), Flow(13, 3))).size); assertEquals(2, Cycle.starts(listOf(Flow(10, 3), Flow(24, 3))).size)
    }

    @Test fun airPressureIsThinnedAndSensible() { val s = Store(file(), null); s.addAir(now, 1010f); assertTrue("nothing before set-up", s.air.value.isEmpty()); s.updateSettings { it.copy(onboarded = true) }; s.addAir(now, 1010f); s.addAir(now + 60_000, 1011f); s.addAir(now + 31 * 60_000, 0f); s.addAir(now + 31 * 60_000, 1012f); assertEquals(listOf(1010f, 1012f), s.air.value.map { it.hpa }) }

    @Test fun triggersAndHelpAreCountedHonestly() {
        val a = Log(1, "a", time = now, level = 1, group = 7, triggers = listOf("Stress"), tried = mapOf("Rest" to 3, "Water" to 0)); val b = a.copy(id = 2, tried = emptyMap()); val c = Log(3, "a", time = now, level = 1, triggers = listOf("Stress", "Heat"), tried = mapOf("Rest" to 1))
        assertEquals(listOf("Stress" to 2, "Heat" to 1), Stats.triggers(listOf(a, b, c))); val h = Stats.helped(listOf(a, b, c), listOf(Dose(1, 9, now, "", 2), Dose(2, 9, now, "", 4), Dose(3, 9, now, "", 0))) { "Ibuprofen" }
        assertEquals(Stats.Helped("Rest", 1, 0, 1), h[0]); assertEquals(Stats.Helped("Ibuprofen", 0, 1, 0), h[1]); assertEquals("not said isn't counted", 2, h.size)
    }
    @Test fun anEmptyCheckInIsNotKept() { val s = Store(file(), null); s.saveCheckIn(CheckIn(5, 3)); s.saveCheckIn(CheckIn(5, 0)); assertTrue(s.checkIns.value.isEmpty()) }

    /* ---- Stage 3 ---- */

    /** The sample was written by version 0.2.0 itself. */
    @Test fun aStageTwoDiaryOpensWithNothingLost() {
        val f = file(); File("src/test/resources/stage2.dat").copyTo(f, true); val s = Store(f, null); assertFalse(s.openFailed.value); assertEquals(listOf("Jon", "Ella"), s.people.value.map { it.name }); assertTrue(s.me.cycle); assertEquals(listOf("migraine"), s.me.favourites)
        val l = s.logs.value.single(); assertEquals(listOf("Poor sleep"), l.triggers); assertEquals(mapOf("Rest" to 2), l.tried); assertEquals(listOf(77L), l.photos); assertEquals("Ibuprofen", s.meds.value.single().name); assertEquals(3, s.doses.value.single().helped); assertEquals(80.0, s.readings.value.single().b!!, 0.0); assertEquals("ok", s.checkIns.value.single().note); assertEquals(199L, s.flow.value.single().day); assertEquals(1001f, s.air.value.single().hpa, 0.01f)
        assertEquals(listOf("temp", "weight"), s.settings.value.readings); assertEquals(listOf("Night shift"), s.settings.value.ownTriggers); assertEquals(6, s.settings.value.flareLevel); assertTrue(s.visits.value.isEmpty())
    }

    @Test fun appointmentsSurviveSavingAndGoWithTheirPerson() {
        val f = file(); val s = Store(f, TestSealer()); val v = Visit(4, "GP", now, "Headaches", listOf(ToAsk("Why?"), ToAsk("Tests?", true)), "Come back in May"); s.saveVisit(v); s.savePerson(Person(2, "Ella")); s.saveVisit(Visit(5, person = 2)); assertTrue(s.flush()); assertEquals(v, Store(f, TestSealer()).visits.value.first { it.id == 4L })
        s.deletePerson(2); assertEquals(listOf(4L), s.visits.value.map { it.id }); s.clearAll(); assertTrue(s.visits.value.isEmpty())
    }

    private val noon = java.time.LocalDate.now().atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    @Test fun aSymptomCountsOnEveryDayItLasted() {
        val d = epochDay(noon); val a = Log(1, "cough", time = noon - 5 * DAY_MS, level = 3, end = noon - 2 * DAY_MS, updates = listOf(Rating(noon - 4 * DAY_MS, 7), Rating(noon - 3 * DAY_MS, 2)))
        assertEquals(mapOf(d - 5 to 3, d - 4 to 7, d - 3 to 7, d - 2 to 2), Stats.peaks(listOf(a), emptyList(), noon).toSortedMap())
        val going = Log(2, "cough", time = noon - 20 * DAY_MS, level = 5, ongoing = true); assertEquals("nobody has said for days, so it stops counting", (d - 20..d - 17).toSet(), Stats.peaks(listOf(going), emptyList(), noon).keys)
        assertEquals("a clear day gives way to a symptom", 3, Stats.peaks(listOf(a), listOf(GoodDay(d - 5)), noon)[d - 5]); val dst = Log(3, "cough", time = noon, level = 4, end = noon + 1000); assertEquals(setOf(d), Stats.peaks(listOf(dst), emptyList(), noon).keys)
    }

    @Test fun gapsAreOnlyCalledClearWithEnoughBehindThem() {
        val bad = List(12) { 6 + it % 3 }; val fine = List(12) { 1 + it % 3 }; assertTrue(Insight.chance(bad, fine) < 0.01); assertEquals(Insight.chance(bad, fine), Insight.chance(bad, fine), 0.0); assertTrue(Insight.chance(List(12) { it % 7 }, List(12) { (it + 3) % 7 }) > 0.2)
        fun links(n: Int, hi: Int): List<Insight.Link> { val days = HashMap<Long, Int>(); val c = mutableListOf<CheckIn>(); for (i in 0 until n) { days[1000L + 2 * i] = hi + i % 2; c += CheckIn(1000L + 2 * i, factors = mapOf("sleep" to 1)); days[1001L + 2 * i] = 2 + i % 2; c += CheckIn(1001L + 2 * i, factors = mapOf("sleep" to 3)) }; return Insight.links(days, c, emptyList(), emptyList()) }
        val l = links(10, 6).first { it.about == "Last night's sleep" }; assertTrue(l.clear); assertEquals("Poor", l.a.label); assertEquals(6.5, l.a.average, 0.01); assertEquals(10, l.a.days); assertEquals("clear ones come first", l, links(10, 6).first())
        assertFalse("four days each isn't enough", links(4, 9).first { it.about == "Last night's sleep" }.let { it.enough || it.clear }); assertFalse("no gap", links(10, 2).any { it.clear })
        assertFalse("half a point isn't worth saying", Insight.links((0L until 400L).associateWith { if (it % 2 == 0L) (if (it % 4 == 0L) 3 else 4) else 3 }, (0L until 400L).map { CheckIn(it, factors = mapOf("stress" to if (it % 2 == 0L) 3 else 1)) }, emptyList(), emptyList()).any { it.about == "Stress" && it.clear })
    }
    @Test fun aDayWithSomethingElseCountsAsADayWithoutThisSymptom() { val d = epochDay(noon); val o = Insight.outcome(listOf(Log(1, "rash", time = noon, level = 4), Log(2, "cough", time = noon - DAY_MS, level = 5)), listOf(GoodDay(d - 2)), "rash", noon); assertEquals(mapOf(d to 4, d - 1 to 0, d - 2 to 0), o) }
    @Test fun periodAndPressureDaysAreCompared() {
        val flow = listOf(100L, 128L, 156L).flatMap { s -> (0L..4L).map { Flow(s + it, 3) } }; val days = (95L..175L).associateWith { d -> if (flow.any { it.day == d }) 7 else 2 }; val air = (95L..175L).map { Air(java.time.LocalDate.ofEpochDay(it).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), if (it % 3 == 0L) 1000f else 1012f) }
        val l = Insight.links(days, emptyList(), flow, air); assertTrue(l.first { it.about == "Period" }.clear); val b = l.first { it.about == "Before a period" }; assertEquals(15, b.a.days); assertFalse(b.clear); val a = l.first { it.about == "Air pressure" }; assertEquals(27, a.a.days); assertFalse(a.clear)
    }

    @Test fun flareUpsAreRunsOfThreeDaysOrMore() {
        val days = mapOf(1L to 7, 2L to 6, 3L to 8, 4L to 2, 10L to 6, 11L to 6, 20L to 9, 22L to 7, 23L to 6, 30L to 6, 31L to 0, 32L to 6, 33L to 6)
        assertEquals("a day nobody logged doesn't end one, a clear day does", listOf(Insight.Flare(20, 23, 9), Insight.Flare(1, 3, 8)), Insight.flares(days, 6)); assertTrue(Insight.flares(days, 10).isEmpty())
        val f = Insight.Flare(epochDay(noon), epochDay(noon) + 2, 8); assertEquals(listOf("Stress", "Last night's sleep: poor (2 days)"), Insight.before(f, listOf(Log(1, "rash", time = noon, level = 7, triggers = listOf("Stress")), Log(2, "rash", time = noon - 9 * DAY_MS, level = 7, triggers = listOf("Heat"))), (1L..2L).map { CheckIn(f.from - it, factors = mapOf("sleep" to 1, "stress" to it.toInt())) }))
    }

    @Test fun conditionsAreAPlainAToZ() {
        assertTrue(Conditions.all.size >= 200); Conditions.all.forEach { c -> assertTrue(c.english, c.items.isNotEmpty() && c.what.isNotBlank()); c.items.flatten().forEach { assertTrue("${c.english}: $it", Library.has(it)) }; assertTrue(c.url.startsWith("https://www.nhs.uk/") && c.url.endsWith("/")) }
        val col = java.text.Collator.getInstance(I18n.locale); val names = Conditions.sorted().map { it.name }; assertEquals(names.sortedWith(col), names)
        // Every condition with a match is there, whatever it is, and the order never depends on how many symptoms match.
        for (want in listOf(listOf("headache"), listOf("fatigue", "knee_pain", "headache"), listOf("chest_pain", "cough_at_night"))) { val got = Conditions.including(want); assertEquals(Conditions.sorted().filter { c -> c.items.flatten().any { it in want } }.map { it.page }, got.map { it.first.page }); got.forEach { (c, has) -> assertEquals(c.items.filter { l -> l.any { it in want } }.map { it[0] }, has) } }
        assertTrue("a serious one isn't hidden", Conditions.including(listOf("headache")).any { it.first.page == "brain-tumours" }); assertTrue("knee pain finds joint pain", Conditions.including(listOf("knee_pain")).any { it.first.page == "osteoarthritis" }); assertEquals("and says it by its general name", listOf("joint_pain"), Conditions.including(listOf("knee_pain")).first { it.first.page == "osteoarthritis" }.second); assertTrue(Conditions.including(listOf("headache_on_one_side")).any { it.first.page == "sinusitis-sinus-infection" }); assertTrue(Conditions.including(listOf("ear_fluttering")).isEmpty())
    }
    @Test fun theReferenceNeverAdvisesOrRanks() { val words = Regex("\\b(un)?(likely|probabl[ey]|treat\\w*|cured?|should|dose|risk of|chance|diagnos\\w*)\\b", RegexOption.IGNORE_CASE); Conditions.all.filter { it.english != "ME/CFS" }.forEach { assertFalse(it.what, words.containsMatchIn(it.what)) } }
}
