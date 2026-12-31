// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import uk.jj.symptomdiary.ui.*
import java.io.File
import java.nio.file.Files

/** How 1.0.1 keeps what's half-written, beyond the faults in FaultsTest. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class FixesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @org.junit.Before fun quickTaps() { tapGap = 0 }
    private val now = java.time.LocalDate.now().atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val pl = FakePlatform(now); private val dir = Files.createTempDirectory("fx").toFile(); private val gate = LockGate()
    private class Shift : Sealer { override fun seal(plain: ByteArray) = plain.map { (it + 1).toByte() }.toByteArray(); override fun open(sealed: ByteArray) = sealed.map { (it - 1).toByte() }.toByteArray() }
    private val s = Store(File(dir, "symptomdiary.dat"), Shift()).also { it.updateSettings { x -> x.copy(onboarded = true, reduceMotion = true, theme = ThemeMode.LIGHT) } }
    private val shownNav = androidx.compose.runtime.mutableStateOf(Nav())
    private var nav: Nav get() = shownNav.value; set(v) { shownNav.value = v }
    private fun show() { compose.setContent { androidx.compose.runtime.key(shownNav.value) { SymptomRoot(s, pl, gate, shownNav.value, showSplash = false) } }; compose.waitForIdle() }
    private fun go(r: Route) { compose.runOnIdle { nav.go(r) }; compose.waitForIdle() }
    private fun close() { compose.onAllNodesWithContentDescription("Back").onLast().performClick(); compose.waitForIdle() }
    private fun press(t: String) { compose.onAllNodesWithText(t).onLast().performClick(); compose.waitForIdle() }
    private fun tap(tag: String) { compose.onNodeWithTag(tag).let { n -> runCatching { n.performScrollTo() }; n.performClick() }; compose.waitForIdle() }
    private fun chip(t: String) { compose.onNodeWithText(t).performScrollTo().performClick(); compose.waitForIdle() }
    private fun type(tag: String, t: String) { compose.onNodeWithTag(tag).let { n -> runCatching { n.performScrollTo() }; n.performTextInput(t) }; compose.waitForIdle() }
    private fun shown(t: String) = compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun shot(n: String) { compose.waitForIdle(); compose.onAllNodes(isRoot()).let { r -> r[r.fetchSemanticsNodes().size - 1] }.captureRoboImage("build/shots/fx_$n.png") }
    /** As if Android had closed the app and opened it again. */
    private fun reopened(): Nav { val text = nav.pack()!!; s.keepDraft(text); assertFalse(File(dir, "symptomdiary.dat.draft").readText().contains("screens")); val n = Nav(); n.unpack(s.takeDraft()!!); assertNull("only once", s.takeDraft()); nav = n; compose.waitForIdle(); return n }
    private val two = Route.Rate(listOf("migraine", "fatigue"), areas = listOf("forehead"))

    @Test fun a_whole_entry_outlasts_android_closing_the_app() {
        show(); go(Route.Settings); go(two); tap("more_migraine"); chip("Throbbing"); tap("triggers_migraine"); type("own_trigger", "Paint \"fumes\""); type("note_migraine", "Bad\none"); chip("1 hour ago"); tap("ended"); chip("30 min"); val began = now - 3_600_000
        pl.clock += 900_000; val n = reopened(); assertEquals(listOf(Route.Tabs, Route.Settings, two), n.stack.toList()); assertTrue(n.unsaved); compose.onNodeWithTag("note_migraine").performScrollTo().assertTextContains("Bad\none"); compose.onNodeWithTag("own_trigger").assertExists() ; tap("save")
        val l = s.logs.value.sortedBy { it.symptom }; assertEquals(listOf("fatigue", "migraine"), l.map { it.symptom }); val m = l[1]; assertEquals("Bad\none", m.note); assertEquals(listOf("Paint \"fumes\""), m.triggers); assertEquals(listOf("Throbbing"), m.answers["feel"]); assertEquals(listOf("forehead"), m.areas); assertEquals(began, m.time); assertEquals(began + 30 * 60_000, m.end); assertFalse(nav.unsaved)
    }
    @Test fun the_other_forms_outlast_it_too() {
        val med = s.addMed("Ibuprofen", "1"); s.saveVisit(Visit(9, who = "GP")); show()
        go(Route.Medicines); tap("med_Ibuprofen"); type("dose_amount", "0"); tap("helped_2"); reopened(); compose.onNodeWithTag("dose_amount").assertTextContains("0", substring = true); tap("dose_save"); assertEquals(2, s.doses.value.single().helped); assertEquals(med.id, s.doses.value.single().med); assertFalse(nav.unsaved); compose.runOnIdle { nav.home() }; compose.waitForIdle()
        go(Route.ReadingOf("bp")); type("read_a", "120"); reopened(); type("read_b", "80"); tap("read_save"); assertEquals(80.0, s.readings.value.single().b!!, 0.0); assertFalse(nav.unsaved); compose.runOnIdle { nav.home() }; compose.waitForIdle()
        go(Route.VisitOf(9)); type("visit_concern", "Headaches"); type("visit_ask", "Drive?"); reopened(); close(); assertEquals("Headaches", s.visits.value.single().concern); assertEquals(listOf("Drive?"), s.visits.value.single().questions.map { it.text })
        go(Route.CheckIn(epochDay(now))); tap("overall_4"); type("checkin_note", "Slow"); reopened(); tap("checkin_save"); assertEquals(CheckIn(epochDay(now), 4, note = "Slow"), s.checkIns.value.single())
        go(Route.People); tap("add_person"); type("person_name", "Sam"); reopened(); tap("person_save"); assertEquals(listOf("", "Sam"), s.people.value.map { it.name }); assertEquals(Route.Tabs, nav.top)
        go(Route.Pick()); type("search", "migraine"); tap("s_migraine"); reopened(); tap("pick_next"); assertEquals(Route.Rate(listOf("migraine")), nav.top)
    }
    @Test fun nothing_is_kept_when_there_is_nothing_to_lose() { show(); go(Route.Rate(listOf("migraine"))); assertNull(nav.pack()); s.keepDraft("x"); s.clearAll(); assertNull(s.takeDraft()); val n = Nav(); n.unpack("rubbish"); n.unpack("{\"version\":1,\"screens\":[]}"); assertEquals(1, n.stack.size) }
    @Test fun a_form_that_was_closed_starts_empty_the_next_time() { show(); go(Route.Medicines); tap("add_med"); type("med_name", "Ibu"); close(); shot("ask"); press("Keep editing"); compose.onNodeWithTag("med_name").assertTextContains("Ibu"); close(); press("Leave"); assertFalse(nav.unsaved); tap("add_med"); compose.onNodeWithTag("med_name").assert(hasText("Ibu").not()); close(); assertFalse(shown("Leave without saving?")); assertTrue(s.meds.value.isEmpty()) }
    @Test fun looking_at_a_form_and_closing_it_never_asks() {
        s.addMed("Ibuprofen", "1"); s.save(Log(1, "migraine", "Migraine", now - 7_200_000, 5, end = now - 3_600_000)); show()
        for (r in listOf(Route.Rate(listOf("migraine")), Route.Rate(listOf("migraine"), editId = 1), Route.ReadingOf("temp"), Route.AppIcon, Route.CheckIn(epochDay(now)))) { go(r); close(); assertEquals("$r", Route.Tabs, nav.top) }
        go(Route.Medicines); tap("med_Ibuprofen"); close(); assertTrue(shown("Tap one when you take it.")); close(); assertEquals(Route.Tabs, nav.top); go(Route.People); tap("add_person"); close(); assertFalse(shown("Leave without saving?"))
    }
    @Test fun times_are_kept_when_chosen_or_already_there() {
        s.save(Log(1, "migraine", "Migraine", now - 7_200_000, 5)); show(); go(Route.Rate(listOf("migraine"), editId = 1)); pl.clock += 3_600_000; type("note_migraine", "Later"); tap("save"); assertEquals(now - 7_200_000, s.logs.value.single().time)
        val t = pl.clock; go(Route.Rate(listOf("fatigue"))); chip("15 min ago"); pl.clock += 3_600_000; tap("save"); assertEquals(t - 900_000, s.logs.value.first { it.symptom == "fatigue" }.time)
    }
    @Test fun what_was_typed_joins_your_own_choices_once() { s.updateSettings { it.copy(ownTriggers = listOf("Paint fumes")) }; show(); go(Route.Rate(listOf("migraine"))); tap("more_migraine"); tap("triggers_migraine"); type("own_trigger", "paint fumes"); tap("save"); assertEquals(listOf("Paint fumes"), s.logs.value.single().triggers); assertEquals(listOf("Paint fumes"), s.settings.value.ownTriggers) }
    @Test fun deleting_asks_and_then_deletes() {
        val m = s.addMed("Ibuprofen", ""); s.saveDose(Dose(5, m.id, now - 1000, "2")); s.saveVisit(Visit(9, who = "GP", questions = listOf(ToAsk("Is it safe to drive?"), ToAsk("What are my options?")))); show(); go(Route.Medicines); compose.onAllNodesWithText("Today", substring = true).onLast().performScrollTo().performClick(); compose.waitForIdle()
        chip("Delete"); shot("dose"); press("Keep it"); assertEquals(1, s.doses.value.size); chip("Delete"); tap("yes"); assertTrue(s.doses.value.isEmpty()); compose.runOnIdle { nav.home() }; compose.waitForIdle()
        go(Route.VisitOf(9)); compose.onAllNodesWithContentDescription("Remove")[0].performScrollTo().performClick(); compose.waitForIdle(); shot("question"); tap("yes"); assertEquals(listOf("What are my options?"), s.visits.value.single().questions.map { it.text })
        compose.onNodeWithContentDescription("Remove").performScrollTo().performClick(); compose.waitForIdle(); assertTrue("one of the app's own goes back to the list", s.visits.value.single().questions.isEmpty())
    }
    @Test fun touches_and_questions_never_get_past_the_lock() {
        s.updateSettings { it.copy(lockEnabled = true, pinSalt = "AAAAAAAAAAAAAAAAAAAAAA==", pinHash = "AAAAAAAAAAAAAAAAAAAAAA==") }; s.save(Log(1, "migraine", "Migraine", now, 5)); val r = Route.Rate(listOf("migraine"), editId = 1); show(); go(r); type("note_migraine", "More"); close(); assertTrue(shown("Leave without saving?")); compose.runOnIdle { gate.locked = true }; compose.waitForIdle(); assertFalse(shown("Leave without saving?"))
        for (y in 40 until compose.activity.window.decorView.height step 80) compose.onAllNodes(isRoot())[0].performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, y.toFloat().coerceAtMost(height - 2f))) }; compose.waitForIdle(); assertTrue(gate.locked); assertEquals(r, nav.top); assertEquals("", s.logs.value.single().note); compose.runOnIdle { gate.locked = false }; compose.waitForIdle(); if (shown("Leave without saving?")) press("Keep editing"); compose.onNodeWithTag("note_migraine").assertTextContains("More")
    }
}
