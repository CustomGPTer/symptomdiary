// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** A folder like the one a person would choose, with a switch to make it full. */
class FakeFolder : DocumentsProvider() {
    companion object { val dir: File = Files.createTempDirectory("folder").toFile(); var full = false; var cut = false; val gone = mutableListOf<String>() }
    override fun onCreate() = true
    override fun queryRoots(p: Array<out String>?) = MatrixCursor(arrayOf("root_id"))
    override fun queryDocument(id: String?, p: Array<out String>?) = MatrixCursor(arrayOf("document_id"))
    override fun queryChildDocuments(id: String?, p: Array<out String>?, s: String?) = MatrixCursor(arrayOf("document_id"))
    override fun isChildDocument(parent: String?, id: String?) = true
    override fun createDocument(parent: String?, type: String?, name: String): String { var n = name; var i = 1; while (File(dir, n).exists()) n = "$name (${i++})"; File(dir, n).createNewFile(); return n }
    override fun deleteDocument(id: String) { gone += id; File(dir, id).delete() }
    override fun openDocument(id: String, mode: String, s: CancellationSignal?): ParcelFileDescriptor {
        if (full && 'w' in mode) throw java.io.FileNotFoundException("full")
        if (cut && 'r' in mode) File(dir, id).let { it.writeBytes(it.readBytes().dropLast(40).toByteArray()) }
        return ParcelFileDescriptor.open(File(dir, id), ParcelFileDescriptor.parseMode(if ('w' in mode) "rwt" else "r"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class KeepingTest {
    private val c get() = ApplicationProvider.getApplicationContext<SymptomApp>()
    private val now = 1_798_700_000_000L
    private val zone = ZoneId.systemDefault()
    private fun ms(d: LocalDateTime) = d.atZone(zone).toInstant().toEpochMilli()
    private fun file() = File(Files.createTempDirectory("sd").toFile(), "symptomdiary.dat")
    private val salt = ByteArray(16) { it.toByte() }
    private val key by lazy { Vault.key("blue kettle 42", salt, 1000) }
    private fun full(): Store { val s = Store(file(), TestSealer()); s.updateSettings { it.copy(onboarded = true, name = "Jon", appTitle = "Notes & things", rough = true) }; repeat(3) { s.photos.save(50L + it, kotlin.random.Random(it).nextBytes(300_000)) }; s.save(Log(1, "migraine", "Migraine", now, 7, note = "Ünïcode ✓", photos = listOf(50, 51))); s.save(Log(2, "cough", "Cough", now, 3, photos = listOf(52))); s.saveVisit(Visit(4, "GP", now + DAY_MS)); return s }
    private fun sealed(s: Store) = ByteArrayOutputStream().also { Backup.write(s, it, key, salt, now, 1000) }.toByteArray()

    @Before fun load() { I18n.load(c, "en"); Library.load(c); Conditions.load(c) }

    @Test fun aBackupComesBackExactly() {
        val a = full(); val b = sealed(a); assertFalse(String(b, Charsets.ISO_8859_1).contains("Migraine")); assertArrayEquals(key, Backup.keyFor(ByteArrayInputStream(b), "blue kettle 42"))
        val f = Backup.read(ByteArrayInputStream(b), key); assertEquals(2, f.entries); assertEquals(3, f.photos); assertEquals(now, f.made)
        val s = Store(file(), TestSealer()); s.updateSettings { it.copy(onboarded = true, lockEnabled = true, pinHash = "h", pinSalt = "s", launcherIcon = "sage", backup = BackupPlan(key = "k", salt = "s")) }; s.save(Log(9, "rash", "Rash", now, 2, photos = listOf(99))); s.photos.save(99, byteArrayOf(1))
        assertTrue(Backup.restore(s, { ByteArrayInputStream(b) }, key)); assertEquals(a.logs.value, s.logs.value); assertEquals(a.visits.value, s.visits.value); assertArrayEquals(a.photos.open(51), s.photos.open(51)); assertNull("a picture from the old diary doesn't linger", s.photos.open(99))
        val x = s.settings.value; assertTrue(x.lockEnabled); assertEquals("h", x.pinHash); assertEquals("sage", x.launcherIcon); assertEquals("k", x.backup.key); assertFalse(x.rough); assertEquals("this phone keeps its own name for the app", "Symptom Diary", x.appTitle)
    }
    @Test fun nothingPrivateToThePhoneIsInABackup() { val s = full(); s.updateSettings { it.copy(pinHash = "PINHASH", backup = BackupPlan(key = "SECRETKEY")) }; val j = s.export().toString(); assertFalse("PINHASH" in j); assertFalse("SECRETKEY" in j) }

    @Test fun aWrongPasswordOrABadFileChangesNothing() {
        val b = sealed(full()); val s = Store(file(), TestSealer()); s.save(Log(9, "rash", "Rash", now, 2)); val was = s.logs.value
        fun why(x: ByteArray, k: ByteArray = key) = runCatching { Backup.read(ByteArrayInputStream(x), k) }.exceptionOrNull()?.javaClass?.simpleName
        assertEquals("WrongPassword", why(b, Vault.key("blue kettle 43", salt, 1000))); assertEquals("NotABackup", why("not a backup at all, only words in a file".toByteArray())); assertEquals("NotABackup", why(ByteArray(5)))
        for (n in listOf(1, 20, 300_000)) assertEquals("cut by $n", "Damaged", why(b.dropLast(n).toByteArray())); assertEquals("Damaged", why(b.copyOf().also { it[b.size - 100] = (it[b.size - 100] + 1).toByte() })); assertEquals("extra bytes", "Damaged", why(b + ByteArray(30)))
        val piece = (1 shl 18) + 20; val swapped = b.copyOf().also { System.arraycopy(b, 36 + piece, it, 36, piece); System.arraycopy(b, 36, it, 36 + piece, piece) }; assertNotNull("out of order", why(swapped))
        assertTrue(runCatching { Backup.restore(s, { ByteArrayInputStream(b.dropLast(1).toByteArray()) }, key) }.isFailure); assertEquals(was, s.logs.value); assertTrue(s.photos.ids().isEmpty())
    }
    /** Every backup is made privately and opened again before it's handed over. If that fails, nothing is written and nothing is left behind. */
    @Test fun aBackupIsProvedBeforeItsSaved() {
        val s = Store(file(), TestSealer()); for (i in 1L..3L) s.photos.save(i, picture(i.toInt())); s.save(Log(9, "rash", "Rash", now, 2, photos = listOf(1, 2, 3))); val dir = java.nio.file.Files.createTempDirectory("proof").toFile(); val out = ByteArrayOutputStream()
        Backup.proved(s, dir, { out }, key, salt, now, 1000); val f = Backup.read(ByteArrayInputStream(out.toByteArray()), key); assertEquals(1, f.entries); assertEquals(3, f.photos); assertEquals(0, dir.listFiles()!!.size)
        var asked = false; assertTrue(runCatching { Backup.proved(s, dir, { asked = true; throw java.io.IOException("full") }, key, salt, now, 1000) }.isFailure); assertTrue(asked); assertEquals(0, dir.listFiles()!!.size)
    }
    @Test fun aSmallDamagedFileIsntCalledAWrongPassword() { val s = Store(file(), TestSealer()); s.save(Log(9, "rash", "Rash", now, 2)); val b = sealed(s); assertTrue(b.size < 5000); assertEquals("WrongPassword", runCatching { Backup.read(ByteArrayInputStream(b), ByteArray(32)) }.exceptionOrNull()!!.javaClass.simpleName) }
    @Test fun everyBackupIsSealedDifferently() { val s = full(); assertFalse(sealed(s).contentEquals(sealed(s))) }
    @Test fun theMarkOnlyMovesWhenTheDiaryDoes() { val s = full(); val a = Backup.mark(s); s.addAir(now, 1001f); assertEquals(a, Backup.mark(s)); s.save(Log(77, "cough", "Cough", now, 2)); assertNotEquals(a, Backup.mark(s)) }
    @Test fun namesAreDiscreetAndSafe() { assertEquals("Notes-things-backup-2026-12-31.dat", Backup.fileName("Notes & things", LocalDate.of(2026, 12, 31)).replace("--", "-")); assertEquals("Diary-backup-2026-12-31.dat", Backup.fileName("/../", LocalDate.of(2026, 12, 31))) }
    @Test fun sevenDaysAreKept() { val l = (1..9).flatMap { d -> listOf("2026-12-0$d\ta$d", "2026-12-0$d\tb$d") }; val gone = Backup.old(l); assertEquals(11, gone.size); assertTrue("2026-12-09\ta9" in gone && "2026-12-09\tb9" !in gone && "2026-12-02\tb2" in gone && "2026-12-03\tb3" !in gone) }

    @Test fun automaticBackupsInAFolder() {
        Robolectric.buildContentProvider(FakeFolder::class.java).create(ProviderInfo().apply { authority = "fake.folder"; exported = true; grantUriPermissions = true; readPermission = android.Manifest.permission.MANAGE_DOCUMENTS; writePermission = android.Manifest.permission.MANAGE_DOCUMENTS })
        val tree = DocumentsContract.buildTreeDocumentUri("fake.folder", "root").toString(); val s = full(); File(FakeFolder.dir, "holiday.jpg").writeText("mine")
        assertFalse("no password yet", BackupFiles.make(c, s)); s.updateSettings { it.copy(backup = BackupPlan(key = Vault.text(key), salt = Vault.text(salt), auto = true, folder = tree)) }; assertTrue(BackupFiles.due(s)); assertTrue(BackupFiles.make(c, s))
        assertFalse("nothing has changed", BackupFiles.due(s)); s.save(Log(5, "cough", "Cough", now, 2)); assertFalse("not twice in a day", BackupFiles.due(s)); assertTrue(BackupFiles.due(s, System.currentTimeMillis() + DAY_MS))
        val made = FakeFolder.dir.listFiles()!!.single { "backup" in it.name }; assertEquals(2, Backup.read(made.inputStream(), key).entries)
        assertTrue(BackupFiles.make(c, s)); assertEquals("only today's newest stays", 1, FakeFolder.dir.listFiles()!!.count { "backup" in it.name }); assertTrue(File(FakeFolder.dir, "holiday.jpg").exists())
        val good = FakeFolder.dir.listFiles()!!.single { "backup" in it.name }.name; FakeFolder.full = true; assertFalse(BackupFiles.make(c, s)); assertTrue(s.settings.value.backup.problem); assertTrue("the last good one is kept", File(FakeFolder.dir, good).exists()); FakeFolder.full = false
        FakeFolder.cut = true; assertFalse("read back and found short", BackupFiles.make(c, s)); FakeFolder.cut = false; assertTrue(BackupFiles.make(c, s)); assertFalse(s.settings.value.backup.problem)
    }

    @Test fun aStageThreeDiaryOpensWithNothingLost() {
        val f = file(); File("src/test/resources/stage3.dat").copyTo(f, true); val s = Store(f, null); assertFalse(s.openFailed.value); assertEquals(listOf("Jon", "Ella"), s.people.value.map { it.name }); val l = s.logs.value.single(); assertEquals("After lunch", l.note); assertEquals(listOf(77L), l.photos); val v = s.visits.value.single(); assertEquals("Come back in May", v.notes); assertEquals(2, v.questions.size)
        val x = s.settings.value; assertTrue(x.simpleScale); assertFalse(x.remind || x.remindVisits || x.backup.ready || x.backup.auto); assertEquals("", x.country); assertEquals(1, s.goodDays.value.size)
    }
    @Test fun newSettingsSurviveSaving() { val f = file(); val s = Store(f, TestSealer()); val b = BackupPlan("k", "s", true, "content://x", 5, "h", true, listOf("2026-12-31\tu")); s.updateSettings { it.copy(language = "de", country = "IE", remind = true, remindAt = 1230, remindVisits = true, backup = b) }; assertTrue(s.flush()); val x = Store(f, TestSealer()).settings.value; assertEquals(b, x.backup); assertEquals("de", x.language); assertEquals("IE", x.country); assertEquals(1230, x.remindAt); assertTrue(x.remind && x.remindVisits) }

    @Test fun remindersFallAtTheRightTime() {
        val d = LocalDateTime.of(2026, 12, 31, 19, 0); assertEquals(ms(d.withHour(20)), Reminders.next(1200, ms(d))); assertEquals(ms(d.plusDays(1).withHour(18)), Reminders.next(1080, ms(d))); assertEquals(ms(d.plusDays(1)), Reminders.next(1140, ms(d)))
        val v = Visit(1, "GP", ms(d.plusDays(3).withHour(9))); assertEquals(ms(d.plusDays(2).withHour(18)), Reminders.forVisit(v, ms(d))); assertEquals("made the night before", ms(d.plusDays(3).withHour(7)), Reminders.forVisit(v, ms(d.plusDays(2)))); assertNull(Reminders.forVisit(v, ms(d.plusDays(3).withHour(8)))); assertNull(Reminders.forVisit(Visit(2), ms(d)))
        val z = ZoneId.of("Europe/London"); val eve = java.time.ZonedDateTime.of(2026, 3, 28, 21, 0, 0, 0, z).toInstant().toEpochMilli(); val at = java.time.Instant.ofEpochMilli(Reminders.next(1200, eve, z)).atZone(z); assertEquals("right through a clock change", 20, at.hour); assertEquals(29, at.dayOfMonth)
    }
    @Test fun remindersAreQuietAndOffUntilAsked() {
        val s = full(); s.delete(1); s.delete(2); val am = shadowOf(c.getSystemService(AlarmManager::class.java)); val nm = shadowOf(c.getSystemService(NotificationManager::class.java)); val t0 = LocalDate.now().atTime(19, 0).atZone(zone).toInstant().toEpochMilli(); shadowOf(c).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val had = am.scheduledAlarms.size; Reminders.schedule(c, s, t0); assertEquals(had, am.scheduledAlarms.size); assertFalse(Reminders.fire(c, s, Reminders.Kind.DAY, t0)); assertEquals(0, nm.size())
        s.updateSettings { it.copy(remind = true, remindVisits = true) }; s.saveVisit(Visit(4, "GP", t0 + 14 * 3_600_000L)); Reminders.schedule(c, s, t0); assertEquals(had + 2, am.scheduledAlarms.size); Reminders.schedule(c, s, t0); assertEquals("never doubled", had + 2, am.scheduledAlarms.size)
        assertTrue(Reminders.fire(c, s, Reminders.Kind.DAY, t0)); assertTrue(Reminders.fire(c, s, Reminders.Kind.VISIT, t0)); assertEquals(2, nm.size())
        nm.allNotifications.forEach { n -> val w = (n.extras.getCharSequence("android.title").toString() + " " + n.extras.getCharSequence("android.text")).lowercase(); listOf("symptom", "health", "pain", "doctor", "gp", "appointment").forEach { assertFalse("$w says $it", it in w.replace("symptom diary", "")) } }
        s.save(Log(88, "cough", "Cough", t0, 2)); assertFalse("already logged today", Reminders.fire(c, s, Reminders.Kind.DAY, t0)); s.updateSettings { it.copy(remind = false, remindVisits = false) }; Reminders.schedule(c, s, t0); assertEquals(had, am.scheduledAlarms.size)
        shadowOf(c).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS); s.updateSettings { it.copy(remindVisits = true) }; if (android.os.Build.VERSION.SDK_INT >= 33) assertFalse(Reminders.fire(c, s, Reminders.Kind.VISIT, t0))
    }

    @Test fun breathingKeepsTime() {
        for (b in Breathing.all) { assertTrue("no long holds", b.hold <= 4 && b.rest <= 4); assertEquals(BreathStep.IN, Breathing.at(b, 0f).step); assertEquals(BreathStep.OUT, Breathing.at(b, b.inhale + b.hold + 0.1f).step); var x = 0f; while (x < 60) { val n = Breathing.at(b, x); assertTrue(n.full in 0f..1f); assertTrue(n.left in 1..6); x += 0.05f }; for (m in listOf(1, 3, 5)) { assertEquals(0, Breathing.seconds(b, m) % b.length); assertTrue(Breathing.seconds(b, m) in m * 60 - 10..m * 60 + 10) } }
        val b = Breathing.all[0]; assertEquals(0f, Breathing.at(b, 0f).full, 0.001f); assertEquals(1f, Breathing.at(b, 4f).full, 0.001f); assertEquals(4, Breathing.at(b, 0f).left)
    }

    @Test fun helpNumbers() {
        assertEquals("999", Emergency.forCountry("gb")!!.emergency); assertEquals("111", Emergency.forCountry("JE")!!.advice!!.number); assertEquals("112", Emergency.forCountry("pl")!!.emergency); assertNull(Emergency.forCountry("JP")); assertNull(Emergency.forCountry("")); assertTrue(Help.lines("JP").isEmpty())
        assertEquals(Emergency.places.size, Emergency.places.map { it.code }.toSet().size)
        Emergency.places.forEach { p -> assertTrue(p.code, p.code in java.util.Locale.getISOCountries()); (p.lines.map { it.number } + p.emergency + listOfNotNull(p.advice?.number)).forEach { assertTrue("${p.code} $it", it.all(Char::isDigit)) }; p.lines.forEach { l -> assertEquals("${p.code} ${l.name}: what's shown is what's dialled", l.number, l.shown.substringBefore(" ext").filter(Char::isDigit)); assertTrue(l.action in listOf("call", "text")) }; assertEquals("the emergency number comes last", p.emergency, Help.lines(p.code).last().number) }
        assertEquals("The advice number is dialled as shown", "1800022222", Emergency.forCountry("AU")!!.advice!!.shown.filter(Char::isDigit))
    }

    @Test fun theWidgetsGoodDayCanBeUndone() {
        val s = c.store; val today = epochDay(System.currentTimeMillis()); s.updateSettings { it.copy(onboarded = true) }; GoodDayReceiver().onReceive(c, Intent()); assertTrue(s.goodDays.value.any { it.day == today }); GoodDayReceiver().onReceive(c, Intent()); assertTrue(s.goodDays.value.none { it.day == today })
        s.save(Log(3, "cough", "Cough", System.currentTimeMillis(), 4)); GoodDayReceiver().onReceive(c, Intent()); assertTrue("a day with a symptom can't be marked clear by accident", s.goodDays.value.none { it.day == today })
    }

    @Test fun onlyThePermissionsItNeeds() { val i = c.packageManager.getPackageInfo(c.packageName, android.content.pm.PackageManager.GET_PERMISSIONS); assertFalse(i.requestedPermissions!!.any { "INTERNET" in it || "EXACT_ALARM" in it || "LOCATION" in it || "NETWORK" in it }) }
}
