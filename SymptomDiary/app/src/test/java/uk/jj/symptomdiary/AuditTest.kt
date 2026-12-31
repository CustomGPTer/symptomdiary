// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import uk.jj.symptomdiary.ui.*
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Faults found when every line was read again after 1.0.1, each kept here so it can't come back. This half is about the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h2400dp-mdpi", sdk = [35])
class AuditScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun quickTaps() { tapGap = 0; I18n.load(ApplicationProvider.getApplicationContext(), "en") }
    private fun at(h: Int, day: Long = 0) = LocalDate.now().plusDays(day).atTime(h, 40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val now = at(18)
    private fun store() = Store(File(Files.createTempDirectory("sd").toFile(), "symptomdiary.dat"), null).also { it.updateSettings { s -> s.copy(onboarded = true, theme = ThemeMode.LIGHT, reduceMotion = true) } }
    private fun show(s: Store, nav: Nav = Nav(), clock: Long = now): FakePlatform { val p = FakePlatform(clock); compose.mainClock.autoAdvance = false; compose.setContent { SymptomRoot(s, p, LockGate(), nav, showSplash = false) }; compose.mainClock.advanceTimeBy(1000); return p }
    private fun settle(ms: Long = 700) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() }
    private fun there(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes(false).size
    private fun tap(tag: String) { assertEquals("$tag on the page", 1, there(tag)); compose.onNodeWithTag(tag).performClick(); settle() }
    private fun says(w: String) = compose.onAllNodesWithText(w, useUnmergedTree = true).fetchSemanticsNodes(false).size
    private fun back() { compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; settle() }

    @Test fun theBottomBarSaysWhichPageIsOpen() { show(store()); compose.onNodeWithTag("tab_Today").assertIsSelected(); compose.onNodeWithTag("tab_Diary").assertIsNotSelected() }

    /** Closed from the recent apps, the phone gives no second chance. */
    @Test fun leavingTheAppSavesWhatWasSaid() {
        val s = store(); s.saveVisit(Visit(5, "GP", at(9, 3))); val nav = Nav(); show(s, nav); nav.go(Route.Room(5)); settle(); compose.onNodeWithTag("room_notes").performTextInput("Blood test"); settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); assertEquals("Blood test", s.visits.value.single().notes)
    }
    @Test fun whatWasSaidIsNotWipedOnTheWayOut() {
        val s = store(); s.saveVisit(Visit(5, "GP", at(9))); val nav = Nav(); show(s, nav); nav.go(Route.VisitOf(5)); settle(); tap("visit_open"); compose.onNodeWithTag("room_notes").performTextInput("Blood test booked"); settle(); back(); assertEquals("Blood test booked", s.visits.value.single().notes); back(); assertEquals("Blood test booked", s.visits.value.single().notes)
    }
    @Test fun theCycleDayMovesOnOvernight() {
        val s = store(); s.updateMe { it.copy(cycle = true) }; s.setFlow(epochDay(now) - 2, 3); val nav = Nav(); val p = show(s, nav); nav.go(Route.Cycle); settle(); assertEquals(1, says("Day 3"))
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); p.clock = at(8, 1); compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle(); assertEquals(1, says("Day 4"))
    }
    @Test fun aDeletedAppointmentStaysDeleted() {
        val s = store(); s.saveVisit(Visit(5, "GP", at(9, 3))); val nav = Nav(); show(s, nav); nav.go(Route.VisitOf(5)); settle(); compose.onNodeWithTag("visit_concern").performTextInput("Headaches"); settle()
        s.deleteVisit(5); nav.home(); settle(); assertTrue(s.visits.value.isEmpty())
    }
    @Test fun crisisWordsAreNoticedHoweverTheyAreKept() {
        val s = store(); s.saveVisit(Visit(5, "GP", at(9, 3))); val nav = Nav(); show(s, nav); nav.go(Route.VisitOf(5)); settle(); compose.onNodeWithTag("visit_concern").performTextInput("I want to die"); settle(); tap("visit_open"); assertTrue("before the appointment page", nav.support)
        nav.support = false; settle(); compose.onNodeWithTag("room_notes").performTextInput("I feel suicidal"); settle(); back(); assertTrue("from the appointment page", nav.support)
    }
    @Test fun crisisWordsAreNoticedAfterAPause() {
        val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.CheckIn(epochDay(now))); settle(); compose.onNodeWithTag("checkin_note").performTextInput("I want to die"); settle()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); settle(); tap("checkin_save"); assertTrue(nav.support)
    }

    @Test fun thePdfThatGoesIsTheOneAsked() {
        val s = store(); s.saveAll((0 until 2500).map { Log(1000L + it, if (it % 2 == 0) "migraine" else "low_mood", "", now - it * 40 * 60_000L, 5, note = "Something was written about this one") }); val sent = mutableListOf<(java.io.OutputStream) -> Unit>()
        val p = object : Platform by FakePlatform(now) { override fun pdf(way: PdfWay, name: String, write: (java.io.OutputStream) -> Unit) { sent += write } }
        val nav = Nav(); compose.mainClock.autoAdvance = false; compose.setContent { SymptomRoot(s, p, LockGate(), nav, showSplash = false) }; compose.mainClock.advanceTimeBy(1000); nav.go(Route.ReportFor()); settle(); Thread.sleep(6000); settle()
        compose.onNodeWithTag("keep_low_mood").performClick(); compose.mainClock.advanceTimeBy(40); compose.onNodeWithTag("pdf_share").performClick(); compose.mainClock.advanceTimeBy(40)
        repeat(20) { Thread.sleep(400); settle() }; assertEquals("sent once", 1, sent.size)
        fun find(o: Any, deep: Int = 0): uk.jj.symptomdiary.report.Report? { if (o is uk.jj.symptomdiary.report.Report) return o; if (deep > 3) return null; o.javaClass.declaredFields.forEach { f -> f.isAccessible = true; val x = f.get(o) ?: return@forEach; if ("symptomdiary" in x.javaClass.name) find(x, deep + 1)?.let { return it } }; return null }
        assertFalse("what was just unticked isn't in it", "Low mood" in find(sent.single())!!.words)
    }

    @Test fun noClearDayWhereASymptomRanThrough() {
        val s = store(); s.save(Log(1, "migraine", "Migraine", at(20, -1), 6, end = at(9))); show(s); assertEquals(0, there("good"))
    }
    @Test fun noClearYesterdayWhereASymptomRanThrough() {
        val s = store(); s.save(Log(1, "migraine", "Migraine", at(8, -3), 6, ongoing = true, updates = listOf(Rating(at(9), 5)))); val nav = Nav(); show(s, nav); nav.go(Route.CheckIn(epochDay(now) - 1)); settle(); assertEquals(0, there("checkin_good"))
    }

    @Test fun endingALongOneInTheFormKeepsItsLength() {
        val s = store(); s.save(Log(1, "migraine", "Migraine", at(8, -2), 6, ongoing = true)); val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("migraine"), editId = 1)); settle(); tap("ended"); tap("save"); val l = s.logs.value.single(); assertEquals(at(8, -2), l.time); assertEquals(now, l.end)
    }

    @Test fun roughModeIsDimAgainAfterBreathing() {
        val s = store(); s.updateSettings { it.copy(rough = true) }; val nav = Nav(); val p = show(s, nav); assertTrue(p.dimmed); tap("rough_breathe"); assertTrue(p.dimmed); back(); assertTrue(p.dimmed)
    }

    @Test fun aTapWhileAPhotoLoadsStillCounts() {
        val s = store(); val pic = java.io.ByteArrayOutputStream().also { android.graphics.Bitmap.createBitmap(5200, 6800, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray(); listOf(71L, 72L, 73L).forEach { s.photos.save(it, pic) }; (0L..2L).forEach { d -> s.save(Log(1 + d, "rash", "Rash", now - (2 - d) * DAY_MS, 4, photos = listOf(71 + d))) }; val nav = Nav(); show(s, nav); nav.go(Route.PhotoTime); compose.waitForIdle(); compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithTag("thumb_1").performTouchInput { down(center) }; Thread.sleep(3000); compose.mainClock.advanceTimeBy(100); compose.waitForIdle(); compose.onNodeWithTag("thumb_1").performTouchInput { up() }; settle()
        assertEquals(1, compose.onAllNodesWithText("1 day apart", substring = true).fetchSemanticsNodes(false).size)
    }

    @Test fun anAppointmentThatIsOverStandsAside() {
        val s = store(); s.saveVisit(Visit(5, "Dentist", at(10))); s.saveVisit(Visit(6, "GP", at(10, 1))); show(s); assertEquals(1, there("visit_card")); assertEquals(1, says("GP"))
        addQuestion(s, now, "What next?"); assertTrue(s.visits.value.first { it.id == 5L }.questions.isEmpty()); assertEquals("What next?", s.visits.value.first { it.id == 6L }.questions.single().text)
    }
}

/** The other half: the parts of the app that talk to the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AuditPhoneTest {
    private val c get() = ApplicationProvider.getApplicationContext<SymptomApp>()
    private val zone = ZoneId.systemDefault()
    private fun ms(d: LocalDateTime) = d.atZone(zone).toInstant().toEpochMilli()
    private fun file() = File(Files.createTempDirectory("sd").toFile(), "symptomdiary.dat")
    @Before fun load() { I18n.load(c, "en"); Library.load(c); Conditions.load(c); shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) }
    private fun platform(a: MainActivity) = MainActivity::class.java.getDeclaredField("platform").also { it.isAccessible = true }.get(a) as Platform
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    /** Portuguese chosen for the app on a tablet with no signal is still a tablet in the UK. */
    @Test @Config(qualifiers = "pt-rBR") fun theHelpNumbersDontFollowTheLanguage() {
        val tm = shadowOf(c.getSystemService(android.telephony.TelephonyManager::class.java)); tm.setNetworkCountryIso(""); tm.setSimCountryIso("gb"); val p = platform(Robolectric.buildActivity(MainActivity::class.java).get()); assertEquals("GB", p.autoCountry().uppercase())
        tm.setNetworkCountryIso("ie"); assertEquals("IE", p.autoCountry().uppercase())
    }

    @Test fun twoThingsAtOnceBothReachTheFile() {
        repeat(40) { n ->
            val f = file(); val s = Store(f, null); s.saveAll((1L..400).map { Log(it, "cough", "Cough", it, 3) }); val go = java.util.concurrent.CyclicBarrier(2)
            val a = Thread { go.await(); repeat(12) { i -> s.updateSettings { it.copy(name = "a$i") } } }; val b = Thread { go.await(); repeat(12) { i -> s.save(Log(1000L + i, "rash", "Rash", 1000L + i, 4)) } }
            a.start(); b.start(); a.join(); b.join(); assertTrue(s.flush()); val r = Store(f, null); assertEquals("round $n", s.settings.value.name, r.settings.value.name); assertEquals("round $n", s.logs.value.size, r.logs.value.size)
        }
    }

    @Test fun anAppointmentIsMentionedOnce() {
        val s = Store(file(), TestSealer()); val am = shadowOf(c.getSystemService(AlarmManager::class.java)); val eve = LocalDateTime.now().withHour(18).withMinute(0).withSecond(1).withNano(0); s.updateSettings { it.copy(onboarded = true, remindVisits = true) }; s.saveVisit(Visit(4, "GP", ms(eve.plusDays(1).withHour(10)))); s.saveVisit(Visit(5, "GP", ms(eve.plusDays(2).withHour(9))))
        fun next() = am.scheduledAlarms.filter { shadowOf(it.operation).requestCode == 41 }.map { it.triggerAtMs }
        Reminders.schedule(c, s, ms(eve.minusHours(3))); assertEquals(listOf(ms(eve.withSecond(0))), next().map { it / 1000 * 1000 }); assertTrue(Reminders.fire(c, s, Reminders.Kind.VISIT, ms(eve))); Reminders.schedule(c, s, ms(eve))
        assertEquals("the next word is about the other one, the evening before it", listOf(ms(eve.plusDays(1).withSecond(0))), next().map { it / 1000 * 1000 }); assertFalse(Reminders.fire(c, s, Reminders.Kind.VISIT, ms(eve.plusHours(2))))
        // Moved to another day, it's something new.
        s.saveVisit(s.visits.value.first { it.id == 4L }.copy(time = ms(eve.plusDays(4).withHour(10)))); s.deleteVisit(5); Reminders.schedule(c, s, ms(eve.plusHours(1))); assertEquals(listOf(ms(eve.plusDays(3).withSecond(0))), next().map { it / 1000 * 1000 })
    }

    @Test fun someoneElsesAppointmentOpensInTheirDiary() {
        val s = c.store; s.updateSettings { it.copy(onboarded = true) }; s.savePerson(Person(2, "Ella")); s.saveVisit(Visit(9, "Paediatrics", System.currentTimeMillis() + 3 * HOUR_MS, person = 2)); assertEquals(1L, s.me.id)
        Robolectric.buildActivity(MainActivity::class.java, Reminders.open(c, "visit")).setup(); idle(); assertEquals("Ella", s.me.name)
    }

    @Test fun aRestoreLeavesTheNameAndLanguageAlone() {
        val a = Store(file(), null); a.updateSettings { it.copy(onboarded = true, appTitle = "Symptom Diary", language = "fr") }; val b = Store(file(), null); b.updateSettings { it.copy(onboarded = true, appTitle = "Notes", launcherName = "notes", language = "de") }
        assertTrue(b.restore(a.export())); assertEquals("Notes", b.settings.value.appTitle); assertEquals("de", b.settings.value.language)
    }

    @Test fun thePhonesLanguageIsFollowedWithTheAppClosed() { RuntimeEnvironment.setQualifiers("+fr"); c.onConfigurationChanged(c.resources.configuration); assertEquals("fr", I18n.locale.language) }

    private fun widget() = shadowOf(AppWidgetManager.getInstance(c)).createWidget(DayWidget::class.java, R.layout.widget_day)
    @Test fun theWidgetTurnsOverAtMidnight() {
        c.store.updateSettings { it.copy(onboarded = true) }; widget(); DayWidget.refresh(c); val midnight = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertTrue(shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.any { it.triggerAtMs in midnight..midnight + 60_000 })
    }
    @Test fun aLockedWidgetTellsNothing() {
        val s = Store(file(), null); s.updateSettings { it.copy(onboarded = true, lockEnabled = true, pinHash = "x") }
        fun looks() = DayWidget.views(c, s, 300, 120).apply(c, FrameLayout(c)).let { v -> v.findViewById<android.widget.TextView>(R.id.good).let { "${it.visibility} ${it.text}" } }
        val plain = looks(); s.setGoodDay(epochDay(System.currentTimeMillis()), true); assertEquals("a good day", plain, looks()); s.save(Log(1, "cough", "Cough", System.currentTimeMillis(), 5)); assertEquals("a bad day", plain, looks())
    }

    @Test fun aLinkNothingCanOpenSaysSo() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); shadowOf(c).checkActivities(true); ShadowToast.reset(); platform(a).dial("999"); assertNotNull(ShadowToast.getLatestToast())
    }

    @Test fun numbersTypedOnAHindiKeyboardAreRead() { assertEquals(37.5, Readings.number("३७.५")!!, 0.0001); assertEquals(120.0, Readings.number("١٢٠")!!, 0.0001); assertNull(Readings.number("..")) }

    /* ---- The phone closing the screen while a place is being picked ---- */
    private fun folder() { val i = android.content.pm.ProviderInfo().apply { authority = "place"; name = PlainFolder::class.java.name; packageName = c.packageName; exported = true; grantUriPermissions = true; readPermission = "android.permission.MANAGE_DOCUMENTS"; writePermission = readPermission }; Robolectric.buildContentProvider(PlainFolder::class.java).create(i); PlainFolder.dir.listFiles()?.forEach { it.delete() } }
    private fun doc(n: String) = android.provider.DocumentsContract.buildDocumentUri("place", n)
    /** Opens a picker, lets the phone throw the screen away behind it, and hands the answer to the screen that takes its place. */
    private fun pickAcross(answer: Uri, ask: (Platform) -> Unit): MainActivity {
        val one = Robolectric.buildActivity(MainActivity::class.java).setup(); ask(platform(one.get())); idle(); val code = shadowOf(one.get()).nextStartedActivityForResult.requestCode; val kept = Bundle(); one.pause().stop().saveInstanceState(kept).destroy()
        val two = Robolectric.buildActivity(MainActivity::class.java).create(kept).start().restoreInstanceState(kept); two.get().activityResultRegistry.dispatchResult(code, Activity.RESULT_OK, Intent().setData(answer)); two.resume(); repeat(40) { Thread.sleep(50); idle() }; return two.get()
    }
    private fun ready(): Store { val s = c.store; val salt = Vault.salt(); s.updateSettings { it.copy(onboarded = true, backup = BackupPlan(key = Vault.text(Vault.key("blue kettle 42", salt, 1000)), salt = Vault.text(salt))) }; s.save(Log(1, "cough", "Cough", 1000, 3)); return s }
    @Test fun aBackupIsStillMadeWhenTheScreenWasThrownAway() {
        folder(); val s = ready(); File(PlainFolder.dir, "b").createNewFile(); val key = Vault.bytes(s.settings.value.backup.key)
        pickAcross(doc("b")) { it.saveBackup("b", { o -> Backup.proved(s, c.cacheDir, { o }, key, Vault.bytes(s.settings.value.backup.salt), 5L) }) {} }
        val f = File(PlainFolder.dir, "b"); assertTrue("a file that looks like a backup but holds nothing", f.exists() && f.length() > 100); assertEquals(1, Backup.read(f.inputStream(), key).entries); assertTrue(s.settings.value.backup.lastAt > 0)
    }
    @Test fun noEmptyPdfIsLeftWhenTheScreenWasThrownAway() { folder(); ready(); File(PlainFolder.dir, "p.pdf").createNewFile(); ShadowToast.reset(); pickAcross(doc("p.pdf")) { it.pdf(PdfWay.SAVE, "p") { o -> o.write(1) } }; val f = File(PlainFolder.dir, "p.pdf"); assertTrue(!f.exists() || f.length() > 0); assertNotNull(ShadowToast.getLatestToast()) }
    @Test fun aFileThatWasAlreadyThereIsLeftAlone() { folder(); ready(); val f = File(PlainFolder.dir, "p.pdf"); f.writeBytes(ByteArray(500) { 7 }); pickAcross(doc("p.pdf")) { it.pdf(PdfWay.SAVE, "p") { o -> o.write(1) } }; assertEquals(500L, f.length()) }
    @Test fun aFolderPickedForBackupsIsUsedAllTheSame() {
        folder(); val s = ready(); val tree = android.provider.DocumentsContract.buildTreeDocumentUri("place", "root"); c.contentResolver.takePersistableUriPermission(tree, 3); pickAcross(tree) { it.pickFolder {} }; val b = s.settings.value.backup; assertEquals(tree.toString(), b.folder); assertTrue(b.auto)
    }
    @Test fun aBackupToRestoreIsOpenedAllTheSame() {
        folder(); ready(); File(PlainFolder.dir, "b").writeBytes(ByteArray(10)); val a = pickAcross(doc("b")) { it.pickBackup {} }; val nav = MainActivity::class.java.getDeclaredMethod("getNav").also { it.isAccessible = true }.invoke(a) as Nav; assertNotNull(nav.restoring); assertEquals(10, nav.restoring!!().use { it.readBytes().size })
    }
    @Test fun savingOverALongerPdfLeavesNoTail() {
        folder(); ready(); val f = File(PlainFolder.dir, "p.pdf"); f.writeBytes(ByteArray(5000) { 7 }); val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); platform(a).pdf(PdfWay.SAVE, "p") { o -> o.write(ByteArray(100)) }; idle()
        a.activityResultRegistry.dispatchResult(shadowOf(a).nextStartedActivityForResult.requestCode, Activity.RESULT_OK, Intent().setData(doc("p.pdf"))); repeat(40) { Thread.sleep(50); idle() }; assertEquals(100L, f.length())
    }
    @Test fun openingTheDiaryNeverMakesAKey() {
        FakeKeys.made = 0; java.security.Security.insertProviderAt(FakeKeys, 1)
        try { assertTrue(runCatching { KeystoreSealer().open(byteArrayOf(12) + ByteArray(40)) }.isFailure); assertEquals("a new key here would replace the one that opens the diary", 0, FakeKeys.made) } finally { java.security.Security.removeProvider(FakeKeys.name) }
    }
}

/** A chosen place that keeps to how it's opened: "w" writes over the start and leaves the rest, as real phones do. */
class PlainFolder : android.provider.DocumentsProvider() {
    companion object { val dir: File = Files.createTempDirectory("place").toFile() }
    override fun onCreate() = true
    override fun queryRoots(p: Array<out String>?) = android.database.MatrixCursor(arrayOf("root_id"))
    override fun queryDocument(id: String?, p: Array<out String>?) = android.database.MatrixCursor(arrayOf("document_id"))
    override fun queryChildDocuments(id: String?, p: Array<out String>?, s: String?) = android.database.MatrixCursor(arrayOf("document_id"))
    override fun deleteDocument(id: String) { File(dir, id).delete() }
    override fun openDocument(id: String, mode: String, s: android.os.CancellationSignal?): android.os.ParcelFileDescriptor {
        val m = if ('w' in mode) android.os.ParcelFileDescriptor.MODE_READ_WRITE or android.os.ParcelFileDescriptor.MODE_CREATE or (if ('t' in mode) android.os.ParcelFileDescriptor.MODE_TRUNCATE else 0) else android.os.ParcelFileDescriptor.MODE_READ_ONLY
        return android.os.ParcelFileDescriptor.open(File(dir, id), m)
    }
}

/** A key store that has lost its key for a moment. */
object FakeKeys : java.security.Provider("AndroidKeyStore", 1.0, "") {
    private fun readResolve(): Any = FakeKeys
    var made = 0
    init { put("KeyStore.AndroidKeyStore", Empty::class.java.name); put("KeyGenerator.AES", Maker::class.java.name) }
    class Empty : java.security.KeyStoreSpi() {
        override fun engineGetKey(a: String?, p: CharArray?) = null; override fun engineGetCertificateChain(a: String?) = null; override fun engineGetCertificate(a: String?) = null; override fun engineGetCreationDate(a: String?) = null
        override fun engineSetKeyEntry(a: String?, k: java.security.Key?, p: CharArray?, c: Array<out java.security.cert.Certificate>?) {}; override fun engineSetKeyEntry(a: String?, k: ByteArray?, c: Array<out java.security.cert.Certificate>?) {}; override fun engineSetCertificateEntry(a: String?, c: java.security.cert.Certificate?) {}
        override fun engineDeleteEntry(a: String?) {}; override fun engineAliases(): java.util.Enumeration<String> = java.util.Collections.emptyEnumeration(); override fun engineContainsAlias(a: String?) = false; override fun engineSize() = 0; override fun engineIsKeyEntry(a: String?) = false; override fun engineIsCertificateEntry(a: String?) = false
        override fun engineGetCertificateAlias(c: java.security.cert.Certificate?) = null; override fun engineStore(s: java.io.OutputStream?, p: CharArray?) {}; override fun engineLoad(s: java.io.InputStream?, p: CharArray?) {}
    }
    class Maker : javax.crypto.KeyGeneratorSpi() {
        override fun engineInit(r: java.security.SecureRandom?) {}; override fun engineInit(s: java.security.spec.AlgorithmParameterSpec?, r: java.security.SecureRandom?) {}; override fun engineInit(n: Int, r: java.security.SecureRandom?) {}
        override fun engineGenerateKey(): javax.crypto.SecretKey { made++; return javax.crypto.spec.SecretKeySpec(ByteArray(32), "AES") }
    }
}
