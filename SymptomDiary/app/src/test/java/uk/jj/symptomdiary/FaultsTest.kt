// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import uk.jj.symptomdiary.ui.*
import java.io.File
import java.nio.file.Files

/** Faults Symptom Diary shared with its sister apps, each checked the way someone would come across it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class FaultsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @org.junit.Before fun quickTaps() { tapGap = 0 }
    private val now = java.time.LocalDate.now().atTime(8, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val pl = FakePlatform(now); private val nav = Nav(); private val gate = LockGate()
    private val s = Store(File(Files.createTempDirectory("fa").toFile(), "symptomdiary.dat"), null).also { it.updateSettings { x -> x.copy(onboarded = true, reduceMotion = true, theme = ThemeMode.LIGHT) } }
    private fun show() { compose.setContent { SymptomRoot(s, pl, gate, nav, showSplash = false) }; compose.waitForIdle() }
    private fun go(r: Route) { compose.runOnIdle { nav.go(r) }; compose.waitForIdle() }
    private fun phoneBack() { compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun close() { compose.onAllNodesWithContentDescription("Back").onLast().performClick(); compose.waitForIdle() }
    private fun tap(tag: String) { compose.onNodeWithTag(tag).let { n -> runCatching { n.performScrollTo() }; n.performClick() }; compose.waitForIdle() }
    private fun type(tag: String, t: String) { compose.onNodeWithTag(tag).let { n -> runCatching { n.performScrollTo() }; n.performTextInput(t) }; compose.waitForIdle() }
    private fun shown(t: String) = compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun asked() = shown("Leave without saving?")
    private val rate = Route.Rate(listOf("migraine"))

    @Test fun an_entry_starts_when_it_was_written() { show(); go(rate); pl.clock += 3 * 3_600_000L; tap("more_migraine"); type("note_migraine", "Bad one"); tap("save"); assertEquals(pl.clock, s.logs.value.single().time) }
    @Test fun a_dose_gets_the_time_it_was_written() { s.addMed("Ibuprofen", ""); show(); go(Route.Medicines); tap("med_Ibuprofen"); pl.clock += 3 * 3_600_000L; type("dose_amount", "2 tablets"); tap("dose_save"); assertEquals(pl.clock, s.doses.value.single().time) }
    @Test fun a_reading_gets_the_time_it_was_written() { show(); go(Route.ReadingOf("temp")); pl.clock += 3 * 3_600_000L; type("read_a", "37.5"); tap("read_save"); assertEquals(pl.clock, s.readings.value.single().time) }
    @Test fun a_trigger_typed_but_not_added_is_kept() { show(); go(rate); tap("more_migraine"); tap("triggers_migraine"); type("own_trigger", "Paint fumes"); tap("save"); assertEquals(listOf("Paint fumes"), s.logs.value.single().triggers) }
    @Test fun something_tried_but_not_added_is_kept() { show(); go(rate); tap("more_migraine"); tap("tried_migraine"); type("own_tried", "Cold flannel"); tap("save"); assertEquals(setOf("Cold flannel"), s.logs.value.single().tried.keys) }
    @Test fun a_question_typed_but_not_added_is_kept() { s.saveVisit(Visit(9, who = "GP")); show(); go(Route.VisitOf(9)); type("visit_ask", "Is it safe to drive?"); close(); assertEquals(listOf("Is it safe to drive?"), s.visits.value.single().questions.map { it.text }) }
    @Test fun leaving_after_choosing_still_going_asks() { show(); go(rate); tap("still"); close(); assertEquals(rate, nav.top) }
    @Test fun leaving_after_changing_an_entry_to_over_asks() { s.save(Log(1, "migraine", "Migraine", now - 7_200_000, 5, ongoing = true)); show(); go(rate.copy(editId = 1)); tap("ended"); close(); assertEquals(rate.copy(editId = 1), nav.top) }
    @Test fun closing_a_half_written_medicine_asks() { show(); go(Route.Medicines); tap("add_med"); type("med_name", "Ibuprofen"); close(); assertTrue(asked()) }
    @Test fun closing_a_changed_dose_asks() { s.addMed("Ibuprofen", ""); show(); go(Route.Medicines); tap("med_Ibuprofen"); type("dose_amount", "2 tablets"); phoneBack(); assertTrue(asked()) }
    @Test fun a_dose_is_not_deleted_by_one_tap() { val m = s.addMed("Ibuprofen", ""); s.saveDose(Dose(5, m.id, now - 1000, "2")); show(); go(Route.Medicines); compose.onAllNodesWithText("Today", substring = true).onLast().performScrollTo().performClick(); compose.waitForIdle(); compose.onNodeWithText("Delete").performScrollTo().performClick(); compose.waitForIdle(); assertEquals(1, s.doses.value.size) }
    @Test fun a_question_of_your_own_is_not_removed_by_one_tap() { s.saveVisit(Visit(9, who = "GP", questions = listOf(ToAsk("Is it safe to drive?")))); show(); go(Route.VisitOf(9)); compose.onNodeWithContentDescription("Remove").performScrollTo().performClick(); compose.waitForIdle(); assertEquals(1, s.visits.value.single().questions.size) }
    @Test fun closing_a_half_typed_reading_asks() { show(); go(Route.ReadingOf("temp")); type("read_a", "37.5"); close(); assertEquals(Route.ReadingOf("temp"), nav.top) }
    @Test fun closing_a_half_written_symptom_asks() { show(); go(Route.OwnSymptoms); compose.onNodeWithText("Add your own").performClick(); compose.waitForIdle(); type("own_name", "Buzzing"); close(); assertTrue(asked()) }
    @Test fun closing_a_half_written_person_asks() { show(); go(Route.People); tap("add_person"); type("person_name", "Sam"); close(); assertTrue(asked()) }
    @Test fun closing_a_changed_name_and_icon_asks() { show(); go(Route.AppIcon); compose.onNodeWithText("Notes").performScrollTo().performClick(); compose.waitForIdle(); close(); assertEquals(Route.AppIcon, nav.top) }
    @Test fun coming_back_the_next_day_shows_that_day() {
        s.save(Log(1, "migraine", "Migraine", now, 5, end = now + 60_000)); compose.runOnIdle { nav.tab = 1 }; show(); assertTrue(compose.onAllNodesWithText("Today").fetchSemanticsNodes().size == 2)
        val a = compose.activityRule.scenario; a.moveToState(Lifecycle.State.CREATED); pl.clock += DAY_MS; a.moveToState(Lifecycle.State.RESUMED); compose.waitForIdle(); assertTrue("yesterday's entry under Today", shown("Yesterday"))
    }
}

/** The app itself, as Android runs it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [29, 35], application = SymptomApp::class)
class FaultsPhoneTest {
    @get:Rule val compose = createEmptyComposeRule()
    @org.junit.Before fun quickTaps() { tapGap = 0 }
    private val app get() = ApplicationProvider.getApplicationContext<SymptomApp>()
    private fun navOf(a: MainActivity): Nav = runCatching { MainActivity::class.java.getDeclaredMethod("getNav").apply { isAccessible = true }.invoke(a) as Nav }.getOrElse { MainActivity::class.java.getDeclaredField("nav").apply { isAccessible = true }.get(a) as Nav }
    private fun ready() { Store::class.java.getDeclaredField("sealer").apply { isAccessible = true }.set(app.store, null); app.store.updateSettings { it.copy(onboarded = true, reduceMotion = true) } }
    private fun open(where: String? = null) = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java).apply { where?.let { putExtra(Reminders.OPEN, it) } })
    private val rate = Route.Rate(listOf("migraine"))
    private fun started() = open().setup().also { compose.waitUntil(15_000) { compose.onAllNodesWithTag("log_big").fetchSemanticsNodes().isNotEmpty() } }
    private fun go(a: MainActivity, r: Route) { compose.runOnIdle { navOf(a).go(r) }; compose.waitForIdle() }
    private fun write(a: MainActivity) { go(a, rate); compose.onNodeWithTag("more_migraine").performScrollTo().performClick(); compose.onNodeWithTag("note_migraine").performScrollTo().performTextInput("Bad one"); compose.waitForIdle() }
    private fun widget() = Intent(app, MainActivity::class.java).putExtra(Reminders.OPEN, "log")

    @Test fun a_change_of_text_size_keeps_a_half_written_entry() { ready(); val c = started(); write(c.get()); c.recreate(); compose.waitForIdle(); assertEquals(rate, navOf(c.get()).top); compose.onNodeWithTag("note_migraine").assertTextContains("Bad one") }
    @Test fun android_closing_the_app_keeps_a_half_written_entry() {
        ready(); val c = started(); write(c.get()); val b = android.os.Bundle(); c.saveInstanceState(b).pause().stop(); val e = open().create(b).start().postCreate(b).resume().visible(); compose.waitForIdle(); assertEquals(rate, navOf(e.get()).top)
    }
    @Test fun the_widget_never_wipes_a_half_typed_reading() { ready(); val c = started(); val r = Route.ReadingOf("temp"); go(c.get(), r); compose.onNodeWithTag("read_a").performTextInput("37.5"); compose.waitForIdle(); c.newIntent(widget()); compose.waitForIdle(); assertEquals(r, navOf(c.get()).top); compose.onNodeWithTag("read_a").assertTextContains("37.5", substring = true) }
    @Test fun the_widget_never_wipes_what_an_appointment_is_about() { ready(); app.store.saveVisit(Visit(9, who = "GP")); val c = started(); val r = Route.VisitOf(9); go(c.get(), r); compose.onNodeWithTag("visit_concern").performTextInput("Headaches"); compose.waitForIdle(); c.newIntent(widget()); compose.waitForIdle(); assertEquals(r, navOf(c.get()).top); compose.onNodeWithTag("visit_concern").assertTextContains("Headaches") }
    @Test fun the_widget_opens_its_page_when_nothing_would_be_lost() { ready(); val c = started(); go(c.get(), rate); compose.waitForIdle(); c.newIntent(widget()); compose.waitForIdle(); assertEquals(Route.Pick(), navOf(c.get()).top) }
}
