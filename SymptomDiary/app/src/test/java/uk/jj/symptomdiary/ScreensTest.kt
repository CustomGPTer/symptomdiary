// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.testTag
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

fun picture(n: Int = 0): ByteArray {
    val b = android.graphics.Bitmap.createBitmap(600, 800, android.graphics.Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(b); c.drawColor(0xFFE9C4B0.toInt())
    val pt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFC96A5E.toInt() }; for ((x, y, r) in listOf(Triple(260f, 330f, 70f), Triple(360f, 420f, 48f), Triple(250f, 500f, 36f))) c.drawCircle(x, y, r * (1f - n * 0.13f), pt)
    return java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

class FakePlatform(var clock: Long, private val where: String = "GB") : Platform {
    override val scratch: File = Files.createTempDirectory("scratch").toFile()
    val dialled = mutableListOf<String>(); val urls = mutableListOf<String>()
    override fun dial(number: String) { dialled += number }
    override fun text(number: String, body: String) { dialled += "sms:$number" }
    override fun openUrl(url: String) { urls += url }
    override fun applyLauncher(icon: String, name: String) {}
    override fun canUseBiometric() = false
    override fun askBiometric(onSuccess: () -> Unit) {}
    override fun toast(text: String) {}
    override fun now() = clock
    override fun country() = where
    override val versionName = "1.0.0"
    override fun autoCountry() = where
    var backupFile: File? = null; var folders = 0; var may = true; var tongue = ""
    override fun saveBackup(name: String, write: (java.io.OutputStream) -> Unit, done: (Boolean?) -> Unit) { val f = File(Files.createTempDirectory("bk").toFile(), name); f.outputStream().use(write); backupFile = f; done(true) }
    override fun pickBackup(onPicked: (() -> java.io.InputStream) -> Unit) { backupFile?.let { f -> onPicked { f.inputStream() } } }
    override fun pickFolder(onPicked: (String) -> Unit) = onPicked("content://folder/1")
    override fun folderName(uri: String) = "Diary backups"
    override fun backupToFolder(done: (Boolean) -> Unit) { folders++; done(true) }
    override fun canNotify() = may
    override fun language() = tongue
    override fun setLanguage(tag: String) { tongue = tag; I18n.load(androidx.test.core.app.ApplicationProvider.getApplicationContext(), tag.ifEmpty { "en" }) }
    var camera = true; var gauge = 1013.2f; var dimmed = false
    override fun hasCamera() = camera
    override fun askCamera(onResult: (Boolean) -> Unit) = onResult(true)
    /** Stands in for the camera: one tap gives a small drawn picture. */
    @androidx.compose.runtime.Composable override fun Camera(onShot: (ByteArray) -> Unit, onClose: () -> Unit) {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().testTag("fake_camera").clickable { onShot(picture()) })
    }
    override fun hasPressure() = true
    override fun pressure(onValue: (Float) -> Unit) = onValue(gauge)
    override fun dim(on: Boolean) { dimmed = on }
    var lit = false; val pdfs = mutableListOf<PdfWay>()
    override fun awake(on: Boolean) { lit = on }
    override fun pdf(way: PdfWay, name: String, write: (java.io.OutputStream) -> Unit) { pdfs += way }   // the PDF writer itself only exists on a real phone
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [35])
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    /** The tests tap faster than a person would. The ones about double taps put the real gap back. */
    @org.junit.Before fun quickTaps() { tapGap = 0 }
    private fun twice(tag: String) { Thread.sleep(tapGap + 50); compose.onNodeWithTag(tag).performTouchInput { click(); advanceEventTime(60); click() }; settle() }
    private fun at(h: Int, m: Int = 40) = java.time.LocalDate.now().atTime(h, m).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private var now = at(18)

    private fun store(seed: Boolean = true, set: (Settings) -> Settings = { it }): Store {
        val s = Store(File(Files.createTempDirectory("sd").toFile(), "symptomdiary.dat"), null)
        s.updateSettings { set(it.copy(onboarded = true, theme = ThemeMode.LIGHT, reduceMotion = true, name = "Jon")) }; s.updateMe { it.copy(name = "Jon", favourites = if (seed) listOf("migraine", "fatigue", "stomach_cramps", "lower_back_pain", "sensitivity_to_light", "joint_pain") else emptyList()) }
        if (seed) {
            val days = listOf(0 to 6, 1 to 4, 2 to 3, 4 to 7, 5 to 8, 6 to 5, 7 to 2, 9 to 4, 10 to 6, 11 to 3, 13 to 5, 16 to 4, 20 to 7)
            days.forEachIndexed { i, (d, l) -> s.save(Log(100L + i, if (i % 3 == 0) "migraine" else if (i % 3 == 1) "fatigue" else "lower_back_pain", if (i % 3 == 0) "Migraine" else if (i % 3 == 1) "Fatigue" else "Lower back pain", now - d * DAY_MS - (2 + i % 5) * HOUR_MS, l, end = now - d * DAY_MS - (2 + i % 5) * HOUR_MS + (40 + 25 * i) * 60_000L,
                areas = if (i % 3 == 0) listOf("head_temple_l", "forehead") else if (i % 3 == 2) listOf("lowerback") else emptyList(), answers = if (i % 3 == 0) mapOf("feel" to listOf("Throbbing", "Pressing"), "with" to listOf("Light hurts", "Feeling sick"), "impact" to listOf("A lot")) else emptyMap(), note = if (i == 0) "Started after a long drive in low sun." else "")) }
            s.save(Log(200, "stomach_cramps", "Stomach cramps", now - 95 * 60_000L, 5, ongoing = true, updates = listOf(Rating(now - 40 * 60_000L, 6)), areas = listOf("lowerbelly")))
            s.setGoodDay(epochDay(now) - 3, true); s.setGoodDay(epochDay(now) - 8, true)
        }
        return s
    }
    private fun show(s: Store, nav: Nav = Nav(), gate: LockGate = LockGate(), splash: Boolean = false, where: String = "GB"): FakePlatform {
        val p = FakePlatform(now, where); compose.mainClock.autoAdvance = false
        compose.setContent { SymptomRoot(s, p, gate, nav, showSplash = splash) }
        compose.mainClock.advanceTimeBy(if (splash) 16 else 1000); return p
    }
    /** Lets a tap reach the screen first, then runs the frames that follow it. */
    private fun settle(ms: Long = 700) { compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(300); compose.waitForIdle() }
    private fun shot(n: String) = compose.onRoot().captureRoboImage("build/shots/$n.png")
    private fun tap(tag: String) { compose.onNodeWithTag(tag).performClick(); settle() }
    private fun tapText(s: String) { compose.onAllNodesWithText(s).onFirst().performClick(); settle() }

    @Test fun opening() {
        val s = store(false) { it.copy(reduceMotion = false) }; show(s, splash = true)
        var t = 16L; for (at in listOf(400L, 850L, 1250L, 1700L, 2300L)) { compose.mainClock.advanceTimeBy(at - t); t = at; shot("01_opening_$at") }
    }
    @Test fun openingEndsByItself() { show(store(), splash = true); settle(1500); compose.onNodeWithTag("log_big").assertExists() }

    @Test fun setUp() {
        val s = store(false) { it.copy(onboarded = false, name = "") }; show(s); shot("02_welcome")
        tap("next"); shot("02_how"); tap("next"); shot("02_private"); tap("next"); tapText("Migraine and headaches"); tapText("IBS"); shot("02_lists"); tap("next"); shot("02_quick"); tapText("Bloating"); tap("next"); shot("02_honest")
        compose.onNodeWithTag("name").performTextInput("Sam"); tap("next"); assertTrue(s.settings.value.onboarded); assertEquals("Sam", s.settings.value.name); assertEquals(11, s.me.favourites.size); assertFalse("bloating" in s.me.favourites); shot("03_today_new")
    }
    @Test fun setUpCanBeSkipped() { val s = store(false) { it.copy(onboarded = false) }; show(s); repeat(5) { tap("next") }; assertTrue(s.settings.value.onboarded); assertTrue(s.me.favourites.isEmpty()) }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun today() { show(store()); shot("04_today_evening") }
    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun todayMorningDark() { now = at(8); show(store { it.copy(theme = ThemeMode.DARK) }); shot("04_today_morning_dark") }
    @Test fun todayNight() { now = at(23); show(store()); shot("04_today_night") }
    @Test fun goodDay() {
        val s = store(false); show(s); tap("good"); assertEquals(1, s.goodDays.value.size); shot("05_good_day"); tap("good"); assertTrue(s.goodDays.value.isEmpty())
    }
    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun stillGoing() {
        val s = store(); show(s); tap("rate_again"); shot("06_rate_again"); tap("rate_save"); assertEquals(2, s.logs.value.first { it.id == 200L }.updates.size); tap("over"); assertFalse(s.logs.value.first { it.id == 200L }.ongoing); assertEquals(now, s.logs.value.first { it.id == 200L }.end)
    }

    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun quickLog() {
        val s = store(); val n = s.logs.value.size; show(s); tap("quick_migraine"); shot("07_rate"); tap("save"); assertEquals(n + 1, s.logs.value.size); val l = s.logs.value.first(); assertEquals("migraine", l.symptom); assertEquals(5, l.level); assertEquals(now, l.time); compose.onNodeWithTag("log_big").assertExists()
    }
    @Test @Config(qualifiers = "w411dp-h2900dp-xhdpi") fun fullLog() {
        val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("migraine"))); settle(); tap("more_migraine"); tapText("Throbbing"); tapText("Light hurts"); tapText("A lot"); tapText("Point at the body"); shot("08_detail")
        compose.onNodeWithTag("body_front").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.05f)) }; settle(); compose.onNodeWithTag("note_migraine").performTextInput("After the drive"); tap("ended"); tapText("1 h"); shot("08_detail_done"); tap("save")
        val l = s.logs.value.first { it.note == "After the drive" }; assertEquals(listOf("forehead"), l.areas); assertEquals(listOf("A lot"), l.answers["impact"]); assertEquals(listOf("Throbbing"), l.answers["feel"]); assertEquals(now, l.end); assertEquals(now - HOUR_MS, l.time)
    }
    @Test fun pickByWords() {
        val s = store(); show(s); tap("log"); shot("09_pick_yours"); compose.onNodeWithTag("search").performTextInput("the runs"); settle(); shot("09_pick_search"); tap("s_diarrhoea"); compose.onNodeWithTag("search").performTextClearance(); settle(); tapText("All"); shot("09_pick_all"); tapText("Head and face"); shot("09_pick_category"); tapText("Brain zaps"); tap("pick_next"); shot("09_rate_two"); tap("save")
        val two = s.logs.value.filter { it.group != 0L }; assertEquals(setOf("diarrhoea", "brain_zaps"), two.map { it.symptom }.toSet()); assertEquals(1, two.map { it.group }.toSet().size)
    }
    @Test fun pickByBody() {
        val s = store(); show(s); tap("log"); tapText("Body"); shot("10_body_front")
        compose.onNodeWithTag("body_front").performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.58f, height * 318 / 440f)) }; settle(); compose.onAllNodesWithText("Left knee").onFirst().assertExists(); shot("10_body_knee"); tap("flip"); shot("10_body_back")
    }
    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun ownSymptom() {
        val s = store(); show(s); tap("log"); compose.onNodeWithTag("search").performTextInput("fizzy arm"); settle(); tap("add_own"); shot("09_own"); tap("own_add"); assertEquals("Fizzy arm", s.custom.value.single().name); tap("pick_next"); tap("save"); assertEquals("Fizzy arm", s.logs.value.first().name)
    }
    @Test fun closeUps() {
        val s = store(false); compose.mainClock.autoAdvance = false
        compose.setContent { SDTheme(ThemeMode.LIGHT, 0, true) { androidx.compose.foundation.layout.Column { listOf(Body.head to "head_temple_l", Body.belly to "belly_low_r").let { r -> androidx.compose.foundation.layout.Row { r.forEach { (v, a) -> BodyFigure(v, setOf(a), androidx.compose.ui.Modifier.weight(1f)) } } }; androidx.compose.foundation.layout.Row { listOf(Body.hands[true]!! to "hand_thumb_l", Body.hands[false]!! to "hand_ring_r").forEach { (v, a) -> BodyFigure(v, setOf(a), androidx.compose.ui.Modifier.weight(1f)) } }; androidx.compose.foundation.layout.Row { listOf(Body.feet[true]!! to "foot_big_l", Body.feet[false]!! to "foot_arch_r").forEach { (v, a) -> BodyFigure(v, setOf(a), androidx.compose.ui.Modifier.weight(1f)) } } } } }
        settle(); shot("11_closeups"); assertNotNull(s)
    }

    @Test fun urgentCardOpensOnceThenStaysClose() {
        val s = store(); val nav = Nav(); val p = show(s, nav); nav.go(Route.Rate(listOf("chest_pain"))); settle(); shot("12_urgent"); tap("call_now"); assertEquals(listOf("999"), p.dialled); tap("urgent_close"); compose.onNodeWithText("When to get help now").assertExists(); shot("12_urgent_line")
        nav.back(); settle(); nav.go(Route.Rate(listOf("chest_pain"))); settle(); assertNull(nav.urgent); compose.onNodeWithText("When to get help now").assertExists()
    }
    @Test fun outsideTheUk() { val nav = Nav(); val p = show(store(), nav, where = "FR"); nav.go(Route.Rate(listOf("chest_pain"))); settle(); tap("call_now"); assertEquals(listOf(Emergency.forCountry("FR")!!.emergency), p.dialled); compose.onAllNodesWithText("999", substring = true).assertCountEquals(0); shot("12_urgent_abroad") }
    @Test fun supportCard() { val nav = Nav(); show(store(), nav); nav.go(Route.Rate(listOf("thoughts_of_suicide"))); settle(); assertTrue(nav.support); shot("13_support"); tap("support_close"); assertFalse(nav.support) }
    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun crisisWordsInANoteOpenSupport() { val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("fatigue"))); settle(); tap("more_fatigue"); compose.onNodeWithTag("note_fatigue").performTextInput("I want to end my life"); settle(); tap("save"); assertTrue(nav.support) }

    @Test fun diary() { val nav = Nav(); show(store(), nav); tap("tab_Diary"); shot("14_diary"); nav.go(Route.Detail(100)); settle(); shot("14_entry") }
    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun deleteEntry() { val s = store(); val nav = Nav().apply { tab = 1 }; show(s, nav); nav.go(Route.Detail(100)); settle(); tap("delete"); tap("yes"); assertTrue(s.logs.value.none { it.id == 100L }); settle(); assertEquals(Route.Tabs, nav.top); assertEquals(1, nav.tab) }
    @Test fun editEntry() { val s = store(); val nav = Nav(); show(s, nav); val before = s.logs.value.first { it.id == 100L }; nav.go(Route.Rate(listOf("migraine"), editId = 100)); settle(); tap("save"); assertEquals(before, s.logs.value.first { it.id == 100L }) }
    @Test @Config(qualifiers = "w411dp-h2000dp-xhdpi") fun patterns() { val nav = Nav().apply { tab = 2 }; show(store(), nav); shot("15_patterns") }
    @Test fun emptyScreens() { val nav = Nav().apply { tab = 2 }; show(store(false), nav); shot("16_patterns_empty"); nav.tab = 1; settle(); shot("16_diary_empty") }
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun settings() { val nav = Nav(); show(store(), nav); nav.go(Route.Settings); settle(); shot("17_settings") }
    @Test fun others() { val nav = Nav().apply { tab = 3 }; show(store(), nav); shot("18_more"); for ((r, n) in listOf(Route.QuickList to "quicklist", Route.UrgentList to "urgentlist", Route.Help to "help", Route.Privacy to "privacy", Route.AppIcon to "icon", Route.LockSetup to "lock", Route.Licences to "licences", Route.OwnSymptoms to "own")) { nav.go(r); settle(); shot("18_$n"); nav.back(); settle() } }
    @Test fun lockHidesEverything() { val salt = Pin.newSalt(); val s = store { it.copy(lockEnabled = true, pinSalt = salt, pinHash = Pin.hash("2580", salt)) }; show(s, gate = LockGate().apply { locked = true }); shot("19_lock"); compose.onNodeWithTag("log_big").assertDoesNotExist(); "2580".forEach { tapText(it.toString()) }; compose.onNodeWithTag("log_big").assertExists() }
    @Test fun simpleScale() { val s = store { it.copy(simpleScale = true) }; val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("knee_pain"))); settle(); tap("simple_8"); shot("20_simple"); tap("save"); assertEquals(8, s.logs.value.first().level) }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.5f) fun smallPhoneBigText() { val nav = Nav(); show(store(), nav); shot("21_small_today"); nav.go(Route.Rate(listOf("chest_pain"))); settle(); shot("21_small_urgent"); tap("urgent_close"); shot("21_small_rate"); nav.home(); nav.go(Route.Pick()); settle(); shot("21_small_pick") }
    @Test fun rateDark() { val nav = Nav(); show(store { it.copy(theme = ThemeMode.DARK) }, nav); nav.go(Route.Rate(listOf("migraine"))); settle(); shot("22_rate_dark"); nav.home(); nav.go(Route.Pick()); settle(); tapText("Body"); shot("22_body_dark") }

    /* ---- Stage 2 ---- */

    private fun rich(set: (Settings) -> Settings = { it }): Store {
        val s = store(set = set); val para = s.addMed("Paracetamol", "2 tablets"); val suma = s.addMed("Sumatriptan", "1 tablet"); s.addMed("Peppermint capsules", "")
        s.saveDose(Dose(900, para.id, now - 100 * 60_000L, "2 tablets")); s.saveDose(Dose(901, suma.id, now - 5 * DAY_MS, "1 tablet", 3)); s.saveDose(Dose(902, para.id, now - 6 * DAY_MS, "2 tablets", 2)); s.saveDose(Dose(903, para.id, now - 9 * DAY_MS, "2 tablets", 1))
        listOf(36.8, 37.9, 38.4, 37.6, 37.0).forEachIndexed { i, v -> s.saveReading(Reading(910L + i, "temp", now - (4 - i) * 20 * HOUR_MS, v)) }
        listOf(128 to 82, 134 to 85, 126 to 79, 131 to 84).forEachIndexed { i, (a, b) -> s.saveReading(Reading(920L + i, "bp", now - (3 - i) * 3 * DAY_MS - HOUR_MS, a.toDouble(), b.toDouble())) }
        s.saveCheckIn(CheckIn(epochDay(now) - 1, 4, mapOf("sleep" to 1, "stress" to 3), "Long drive"))
        for (i in 0..13) s.addAir(now - (13 - i) * DAY_MS, 1008f + 9f * kotlin.math.sin(i * 0.8f))
        s.saveAll(s.logs.value.mapIndexed { i, l -> if (i % 2 == 0) l.copy(triggers = listOf("Poor sleep", "Stress").take(1 + i % 4 / 2), tried = mapOf("Rest" to 2, "Dark, quiet room" to 3)) else l })
        return s
    }

    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun todayWithEverything() { val s = rich(); s.updateMe { it.copy(cycle = true) }; for (d in 0L..3L) s.setFlow(epochDay(now) - 9 + d, 3); s.savePerson(Person(2, "Ella", 2)); show(s); shot("30_today_full"); tap("helped_2"); assertEquals(2, s.doses.value.first { it.id == 900L }.helped); compose.onNodeWithTag("did_it_help").assertDoesNotExist() }

    @Test @Config(qualifiers = "w411dp-h2800dp-xhdpi") fun triggersTriedAndPhotos() {
        val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("migraine"))); settle(); tap("more_migraine"); tap("triggers_migraine"); tapText("Poor sleep"); compose.onNodeWithTag("own_trigger").performTextInput("night shift"); settle(); tap("own_trigger_add"); shot("31_triggers"); tap("triggers_migraine")
        tap("tried_migraine"); tapText("Cold pack"); tap("help_Cold pack_3"); shot("31_tried"); tap("tried_migraine"); tap("add_photo"); compose.onNodeWithTag("fake_camera").performClick(); settle(); assertEquals(1, s.photos.ids().size); Thread.sleep(400); settle(); shot("31_photo"); tap("save")
        val l = s.logs.value.first(); assertEquals(listOf("Poor sleep", "Night shift"), l.triggers); assertEquals(mapOf("Cold pack" to 3), l.tried); assertEquals(1, l.photos.size); assertEquals(listOf("Night shift"), s.settings.value.ownTriggers)
        nav.go(Route.Detail(l.id)); settle(); Thread.sleep(400); settle(); shot("31_detail"); compose.onNodeWithContentDescription("Photo").performClick(); settle(); Thread.sleep(400); settle(); shot("31_viewer"); tap("photo_close"); s.delete(l.id); s.flush(); assertTrue("the picture goes with the entry", s.photos.ids().isEmpty())
    }
    @Test @Config(qualifiers = "w411dp-h2800dp-xhdpi") fun anUnsavedPhotoIsNotKept() {
        val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Rate(listOf("rash"))); settle(); tap("more_rash"); tap("add_photo"); compose.onNodeWithTag("fake_camera").performClick(); settle(); assertEquals(1, s.photos.ids().size)
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); tap("yes"); assertTrue(s.photos.ids().isEmpty()); assertEquals(Route.Tabs, nav.top)
    }

    @Test fun medicines() {
        val s = rich(); val nav = Nav(); show(s, nav); nav.go(Route.Medicines); settle(); shot("32_medicines"); tap("med_Sumatriptan"); shot("32_dose"); tapText("1 hour ago"); tap("dose_save"); val d = s.doses.value.first { it.time == now - HOUR_MS }; assertEquals("1 tablet", d.amount); assertEquals(0, d.helped)
        tap("add_med"); compose.onNodeWithTag("med_name").performTextInput("Ibuprofen"); settle(); tap("med_add"); tap("dose_save"); assertEquals("Ibuprofen", s.meds.value.first { it.id == s.doses.value.first().med }.name)
    }
    @Test fun photosAreMadeUprightAndSmaller() {
        val big = android.graphics.Bitmap.createBitmap(4000, 3000, android.graphics.Bitmap.Config.RGB_565).also { android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawRect(0f, 0f, 2000f, 3000f, android.graphics.Paint().apply { color = android.graphics.Color.RED }) } }
        val raw = java.io.ByteArrayOutputStream().also { big.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray(); val out = upright(raw, 90)!!; val b = android.graphics.BitmapFactory.decodeByteArray(out, 0, out.size)
        assertEquals(1200, b.width); assertEquals(1600, b.height); assertTrue("the left side is now the top", android.graphics.Color.green(b.getPixel(600, 200)) < 60); assertTrue(android.graphics.Color.green(b.getPixel(600, 1400)) > 200); assertFalse("no camera details kept", String(out, Charsets.ISO_8859_1).contains("Exif")); assertNull(upright(byteArrayOf(1, 2), 0))
    }
    @Test fun medicinesEmpty() { val nav = Nav(); show(store(false), nav); nav.go(Route.Medicines); settle(); shot("32_medicines_empty") }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun readings() {
        val s = rich(); val nav = Nav(); show(s, nav); nav.go(Route.Readings); settle(); shot("33_readings"); assertTrue("weight stays out of sight", "weight" !in s.settings.value.readings); compose.onNodeWithTag("reading_weight").assertDoesNotExist()
        tap("reading_bp"); shot("33_bp"); val n = s.readings.value.size
        compose.onNodeWithTag("read_a").performTextInput("120"); settle(); tap("read_save"); assertEquals(n, s.readings.value.size); compose.onNodeWithTag("read_b").performTextInput("1200"); settle(); tap("read_save"); assertEquals("a slip is caught", n, s.readings.value.size)
        compose.onNodeWithTag("read_b").performTextReplacement("78"); settle(); tap("read_save"); assertEquals(n + 1, s.readings.value.size); assertEquals(78.0, s.readings.value.first { it.kind == "bp" }.b!!, 0.0)
        nav.back(); settle(); nav.go(Route.ReadingOf("temp")); settle(); tapText("°F"); shot("33_temp_f"); compose.onNodeWithTag("read_a").performTextInput("100,4"); settle(); tap("read_save"); assertEquals(38.0, s.readings.value.first { it.kind == "temp" }.a, 0.001)
    }

    @Test @Config(qualifiers = "w411dp-h2000dp-xhdpi") fun eveningCheckIn() {
        val s = rich(); val nav = Nav(); show(s, nav); tap("evening"); shot("34_checkin"); tap("overall_4"); tap("sleep_0"); tap("stress_2"); compose.onNodeWithTag("checkin_note").performTextInput("Better by tea time"); settle(); shot("34_checkin_filled"); tap("checkin_save")
        val c = s.checkIns.value.first { it.day == epochDay(now) }; assertEquals(4, c.overall); assertEquals(mapOf("sleep" to 1, "stress" to 3), c.factors); assertEquals("Better by tea time", c.note); compose.onNodeWithTag("evening").assertDoesNotExist()
    }
    @Test fun noCheckInCardInTheMorning() { now = at(9); show(store()); compose.onNodeWithTag("evening").assertDoesNotExist() }
    @Test @Config(qualifiers = "w411dp-h2000dp-xhdpi") fun leavingTheCheckInKeepsIt() { val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.CheckIn(epochDay(now))); settle(); tap("overall_2"); compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertEquals(2, s.checkIns.value.single().overall); assertEquals(Route.Tabs, nav.top) }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun cycle() {
        val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Cycle); settle(); shot("35_cycle_off"); tap("cycle_on"); assertTrue(s.me.cycle); val d = epochDay(now); listOf(6, 34, 63, 91).forEach { b -> for (i in 0..4) s.setFlow(d - b + i, listOf(3, 4, 3, 2, 1)[i]) }; settle(); shot("35_cycle"); compose.onNodeWithText("Day 7").assertExists()
        tap("flow_2"); assertEquals(2, s.flow.value.first { it.day == d }.amount)
    }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun people() {
        val s = rich(); val nav = Nav().apply { tab = 3 }; show(s, nav); shot("36_more"); compose.onNodeWithTag("who").assertDoesNotExist(); nav.go(Route.People); settle(); shot("36_people"); tap("add_person"); compose.onNodeWithTag("person_name").performTextInput("Ella"); settle(); shot("36_person"); tap("person_save")
        assertEquals("Ella", s.me.name); nav.home(); settle(); shot("36_ella_today"); compose.onNodeWithTag("did_it_help").assertDoesNotExist(); nav.go(Route.Rate(listOf("cough"))); settle(); tap("save"); val mineIs = s.logs.value.first(); assertEquals(s.me.id, mineIs.person)
        nav.home(); nav.tab = 1; settle(); shot("36_ella_diary"); compose.onAllNodesWithText("Migraine").assertCountEquals(0); s.updateSettings { it.copy(active = 1) }; settle(); compose.onNodeWithText("Cough").assertDoesNotExist()
    }

    @Test fun roughDay() {
        val s = rich(); val p = show(s); tap("rough_on"); assertTrue(s.settings.value.rough); assertTrue(p.dimmed); shot("37_rough"); val n = s.logs.value.size; tap("rough_migraine"); shot("37_rough_level"); tap("rough_8"); assertEquals(n + 1, s.logs.value.size); assertTrue(s.logs.value.first().ongoing); shot("37_rough_saved"); tap("rough_undo"); assertEquals(n, s.logs.value.size)
        tap("rough_stomach_cramps"); tap("rough_2"); assertEquals("one that's going is rated again", 2, s.logs.value.first { it.id == 200L }.latest); assertEquals(n, s.logs.value.size)
    }
    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun roughDayMedicineAndOver() {
        val s = rich { it.copy(rough = true) }; val p = show(s, splash = true); settle(); compose.onNodeWithTag("rough_off").assertExists(); val n = s.doses.value.size; tap("rough_med"); tap("rough_med_Paracetamol"); assertEquals(n + 1, s.doses.value.size); assertEquals("2 tablets", s.doses.value.first().amount)
        tap("rough_over"); assertTrue(s.logs.value.none { it.ongoing }); tap("rough_undo"); assertEquals(1, s.logs.value.count { it.ongoing }); tap("rough_off"); assertFalse(p.dimmed); compose.onNodeWithTag("log_big").assertExists()
    }
    @Test fun roughDayStillShowsUrgentHelp() { val s = store { it.copy(rough = true) }; s.updateMe { it.copy(favourites = listOf("chest_pain", "thoughts_of_suicide")) }; val nav = Nav(); show(s, nav); tap("rough_chest_pain"); assertNotNull(nav.urgent); tap("urgent_close"); compose.onNodeWithText("When to get help now").assertExists(); tapText("Back"); tap("rough_thoughts_of_suicide"); assertTrue(nav.support) }

    @Test @Config(qualifiers = "w411dp-h2600dp-xhdpi") fun fullDiaryAndPatterns() { val nav = Nav().apply { tab = 1 }; val s = rich(); show(s, nav); shot("38_diary_full"); nav.tab = 2; settle(); shot("38_patterns_full"); nav.diaryFilter = "#med"; nav.tab = 1; settle(); compose.onAllNodesWithText("Migraine").filter(hasClickAction().not()).assertCountEquals(0) }
    @Test @Config(qualifiers = "w411dp-h2000dp-xhdpi") fun newScreensDark() { val nav = Nav(); show(rich { it.copy(theme = ThemeMode.DARK) }, nav); for ((r, n) in listOf(Route.Readings to "readings", Route.CheckIn(epochDay(now) - 1) to "checkin", Route.Medicines to "medicines", Route.Factors to "factors", Route.People to "people", Route.Privacy to "privacy")) { nav.go(r); settle(); shot("39_dark_$n"); nav.back(); settle() } }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.5f) fun smallPhoneNewScreens() { val nav = Nav(); val s = rich(); s.updateMe { it.copy(cycle = true) }; show(s, nav); for ((r, n) in listOf(Route.ReadingOf("bp") to "bp", Route.CheckIn(epochDay(now)) to "checkin", Route.Cycle to "cycle", Route.Medicines to "medicines")) { nav.go(r); settle(); shot("40_small_$n"); nav.back(); settle() }; s.updateSettings { it.copy(rough = true) }; settle(); shot("40_small_rough") }

    /* ---- Stage 3 ---- */

    /** Four months of a believable diary, with poor sleep setting off worse days. */
    private fun long(set: (Settings) -> Settings = { it }): Store {
        val s = rich(set); val r = kotlin.random.Random(4); val add = mutableListOf<Log>(); var id = 5000L
        for (d in 21..330) { if (r.nextInt(100) < 14) continue
            val poor = r.nextInt(100) < 38; val day = epochDay(now) - d; val run = d in 40..45 || d in 120..124 || d in 233..240; s.saveCheckIn(CheckIn(day, if (poor || run) 2 else 4, mapOf("sleep" to if (poor) 1 else 3, "stress" to 1 + r.nextInt(3), "caffeine" to 1 + r.nextInt(3))))
            if (!poor && !run && r.nextInt(100) < 55) { s.setGoodDay(day, true); continue }
            val which = listOf(Triple("migraine", "Migraine", listOf("head_temple_l", "forehead")), Triple("fatigue", "Fatigue", emptyList()), Triple("lower_back_pain", "Lower back pain", listOf("lowerback")), Triple("stomach_cramps", "Stomach cramps", listOf("lowerbelly")), Triple("knee_pain", "Knee pain", listOf("knee_l")))[r.nextInt(5)]
            val start = now - d * DAY_MS - r.nextInt(9) * HOUR_MS; add += Log(id++, which.first, which.second, start, (if (run) 6 + r.nextInt(3) else if (poor) 4 + r.nextInt(4) else 1 + r.nextInt(4)), end = start + (30 + r.nextInt(240)) * 60_000L, areas = which.third, triggers = if (poor) listOf("Poor sleep") else emptyList(), tried = if (r.nextBoolean()) mapOf("Rest" to 1 + r.nextInt(3)) else emptyMap(), note = if (r.nextInt(6) == 0) "Had to stop work and lie down for a while." else "") }
        s.saveAll(add); s.saveVisit(Visit(70, "GP", now + 40 * 60_000L, "Headaches are getting in the way of work. I'd like to know what else I can try.", listOf(ToAsk("What could be causing this?"), ToAsk("Would a preventive medicine help?"), ToAsk("When should I come back?")))); return s
    }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun together() { val nav = Nav(); show(long(), nav); nav.go(Route.Together); settle(); compose.onAllNodesWithTag("clear").onFirst().assertExists(); shot("41_together"); compose.onNodeWithTag("chip_migraine").performClick(); settle(); shot("41_together_migraine") }
    @Test fun togetherWithTooLittle() { val nav = Nav(); show(store(false), nav); nav.go(Route.Together); settle(); compose.onNodeWithText("Not enough days yet").assertExists(); shot("41_together_empty") }
    @Test @Config(qualifiers = "w411dp-h1200dp-xhdpi") fun year() {
        val nav = Nav(); show(long(), nav); nav.go(Route.Year); settle(); shot("42_year"); val m = java.time.LocalDate.now().minusMonths(if (java.time.LocalDate.now().monthValue > 1) 1 else 0); tap("month_${m.monthValue}"); tap("day_${m.withDayOfMonth(15)}"); shot("42_month")
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); compose.onNodeWithTag("month_1").assertExists(); assertEquals(Route.Year, nav.top)
    }
    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun flares() { val s = long(); val nav = Nav(); show(s, nav); nav.go(Route.Flares); settle(); shot("43_flares"); val n = compose.onAllNodesWithTag("flare").fetchSemanticsNodes().size; assertTrue(n >= 2); tap("flare_9"); assertEquals(9, s.settings.value.flareLevel); assertTrue(compose.onAllNodesWithTag("flare").fetchSemanticsNodes().size < n) }

    @Test @Config(qualifiers = "w411dp-h1200dp-xhdpi") fun photosOverTime() {
        val s = store(); for (i in 0..4) { s.photos.save(800L + i, picture(i)); s.save(Log(700L + i, "rash", "Rash", now - (4 - i) * 6 * DAY_MS, 7 - i, photos = listOf(800L + i))) }
        val nav = Nav(); show(s, nav); nav.go(Route.PhotoTime); settle(); Thread.sleep(1500); settle(); shot("44_photos"); compose.onNodeWithText("24 days apart", substring = true).assertExists(); tap("thumb_2"); compose.onNodeWithText("12 days apart", substring = true).assertExists(); tap("frame_left"); tap("thumb_1"); compose.onNodeWithText("6 days apart", substring = true).assertExists(); tap("frame_left"); compose.onNodeWithTag("photo_close").assertExists()
    }

    @Test fun lookUp() {
        val s = store(); val nav = Nav(); val p = show(s, nav); nav.go(Route.Detail(100)); settle(); nav.go(Route.Lookup(listOf("migraine"))); settle(); shot("45_lookup"); compose.onNodeWithTag("lookup").performScrollToNode(hasTestTag("condition_migraine")); settle(); tap("condition_migraine"); shot("45_condition")
        assertEquals("migraine", (nav.top as Route.ConditionOf).page)
    }
    @Test @Config(qualifiers = "w411dp-h2000dp-xhdpi") fun conditionPage() {
        val s = store(); val nav = Nav(); val p = show(s, nav); nav.go(Route.ConditionOf("fibromyalgia", listOf("fatigue"))); settle(); shot("45_condition_full"); tap("read_nhs"); assertEquals(listOf("https://www.nhs.uk/conditions/fibromyalgia/"), p.urls); tap("ask_about"); tap("ask_about"); assertEquals(listOf("Could this be Fibromyalgia?"), s.visits.value.single().questions.map { it.text })
    }
    @Test fun lookUpFindsByName() { val nav = Nav(); show(store(false), nav); nav.go(Route.Lookup()); settle(); compose.onNodeWithTag("search").performTextInput("pcos"); settle(); compose.onNodeWithTag("lookup").performScrollToNode(hasTestTag("condition_polyendocrine-metabolic-ovarian-syndrome-pmos")); shot("45_lookup_search") }

    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun appointment() {
        val s = store(); val nav = Nav(); val p = show(s, nav); nav.go(Route.Visits); settle(); shot("46_visits_empty"); tap("add_visit"); compose.onNodeWithTag("visit_who").performTextInput("GP"); compose.onNodeWithTag("visit_concern").performTextInput("Headaches most days"); settle(); tap("ask_0"); compose.onNodeWithTag("visit_ask").performTextInput("Can I still drive?"); settle(); tap("visit_ask_add"); shot("46_visit"); tap("visit_open")
        val v = s.visits.value.single(); assertEquals("GP", v.who); assertEquals("Headaches most days", v.concern); assertEquals(2, v.questions.size); assertTrue(p.lit); shot("46_room"); tap("q_1"); assertTrue(s.visits.value.single().questions[1].done); compose.onNodeWithTag("room_notes").performTextInput("Blood test booked"); settle()
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertFalse(p.lit); assertEquals("Blood test booked", s.visits.value.single().notes); assertTrue("ticks stay", s.visits.value.single().questions[1].done)
    }
    @Test fun anEmptyAppointmentIsNotKept() { val s = store(); val nav = Nav(); show(s, nav); nav.go(Route.Visits); settle(); tap("add_visit"); compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; settle(); assertTrue(s.visits.value.isEmpty()); assertEquals(Route.Visits, nav.top) }
    @Test @Config(qualifiers = "w411dp-h1700dp-xhdpi") fun appointmentOnToday() { val s = long(); val nav = Nav(); show(s, nav); shot("46_today"); tap("visit_card"); assertEquals(Route.Room(70), nav.top); shot("46_room_long") }

    private fun wait(tag: String) { repeat(40) { settle(100); if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) { Thread.sleep(600); settle(); return }; Thread.sleep(100) }; fail("$tag never came") }
    @Test @Config(qualifiers = "w411dp-h1500dp-xhdpi") fun pdf() {
        val s = long(); s.photos.save(801, picture(1)); s.photos.save(802, picture(2)); s.save(Log(790, "rash", "Rash", now - 2 * DAY_MS, 5, photos = listOf(801, 802), note = "Private words here")); val nav = Nav(); val p = show(s, nav); nav.go(Route.ReportFor(70)); settle(); wait("pages"); shot("47_pdf"); tap("pdf_share"); assertEquals(listOf(PdfWay.SHARE), p.pdfs)
        tap("in_photos"); tap("in_notes"); tap("in_name"); tap("keep_fatigue"); wait("pages"); tap("pdf_save"); assertEquals(PdfWay.SAVE, p.pdfs[1]); shot("47_pdf_less")
    }
    /** The summary stays on one page, and the detail starts on the next, whatever is in the diary. */
    @Test fun theSummaryIsAlwaysOnePage() {
        val c = compose.activity
        fun g(i: Int) = androidx.core.content.res.ResourcesCompat.getFont(c, i)!!
        val f = uk.jj.symptomdiary.report.Fonts(g(R.font.newsreader_medium), g(R.font.dmsans_regular), g(R.font.dmsans_medium), g(R.font.dmsans_semibold)); val s = long(); val to = epochDay(now)
        val names = Library.all.sortedByDescending { it.english.length }.take(12); val heavy = (0 until 400).map { i -> val n = names[i % 12]; Log(9000L + i, n.id, n.english, now - (i % 88) * DAY_MS - i * 60_000L, 1 + i % 10, end = now - (i % 88) * DAY_MS + 26 * HOUR_MS, areas = listOf("lowerback", "knee_l"), triggers = Choices.triggers.flatMap { it.second }.take(9), tried = Choices.tried.associateWith { 1 + it.length % 3 }, note = "A long note that goes on and on. ".repeat(40)) }
        fun make(l: List<Log>, name: String, concern: String, q: Int, range: Long = 89) = uk.jj.symptomdiary.report.Report(f, uk.jj.symptomdiary.report.ReportData(name, l, s.goodDays.value, s.meds.value, s.doses.value, s.readings.value, s.checkIns.value, emptyList(), emptyList(), s.settings.value, now), uk.jj.symptomdiary.report.ReportChoice(to - range, to, concern = concern, questions = List(q) { "A question that is long enough to need two lines on the page, because some people write a great deal when they are worried, number $it?" }))
        val full = make(heavy, "Bartholomew-Alexander Featherstonehaugh", "I can't work. ".repeat(42), 9); assertEquals(1, full.summaryPages); assertTrue(full.count > 5); assertEquals(1, make(s.logs.value, "Jon", "", 0).summaryPages); assertEquals(1, make(s.logs.value, "", "Short", 5, 3000).summaryPages); assertEquals(1, make(emptyList(), "", "", 0).summaryPages)
        // What's left out is left out everywhere, and nothing is said that wasn't logged.
        val secret = s.logs.value + Log(1L, "low_mood", "Low mood", now - DAY_MS, 6, note = "Private words here"); fun less(o: Set<String>, notes: Boolean) = uk.jj.symptomdiary.report.Report(f, uk.jj.symptomdiary.report.ReportData("", secret, emptyList(), s.meds.value, s.doses.value, s.readings.value, s.checkIns.value, listOf(Flow(to - 1, 3)), emptyList(), s.settings.value, now), uk.jj.symptomdiary.report.ReportChoice(to - 29, to, o, notes = notes, medicines = notes, readings = notes)).words
        less(emptySet(), true).let { w -> assertTrue("Low mood" in w && "Private words here" in w && "Paracetamol" in w && "mmHg" in w); assertFalse("cycle and check-ins stay out until asked for", "Period" in w || "Long drive" in w) }; less(setOf("low_mood"), true).let { w -> assertFalse("Low mood" in w || "Private words here" in w) }; less(emptySet(), false).let { w -> assertTrue("Low mood" in w); assertFalse("Private words here" in w || "Paracetamol" in w || "mmHg" in w) }
        File("build/shots").mkdirs(); full.picture(0, 1190).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, File("build/shots/48_report_heavy_1.png").outputStream()); full.picture(1, 1190).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, File("build/shots/48_report_heavy_2.png").outputStream())
        val r = make(s.logs.value, "Jon", "Headaches are getting in the way of work. I'd like to know what else I can try.", 3); r.picture(0, 1190).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, File("build/shots/48_report_1.png").outputStream()); r.picture(1, 1190).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, File("build/shots/48_report_2.png").outputStream())
    }

    @Test @Config(qualifiers = "w411dp-h2600dp-xhdpi") fun stageThreeEntries() { val nav = Nav().apply { tab = 2 }; show(long(), nav); shot("49_patterns"); nav.tab = 3; settle(); shot("49_more"); nav.go(Route.Detail(100)); settle(); shot("49_detail"); tap("lookup_this"); assertEquals(Route.Lookup(listOf("migraine")), nav.top) }
    @Test @Config(qualifiers = "w411dp-h1300dp-xhdpi") fun stageThreeDark() { val nav = Nav(); show(long { it.copy(theme = ThemeMode.DARK) }, nav); for ((r, n) in listOf(Route.Year to "year", Route.Together to "together", Route.Flares to "flares", Route.Lookup(listOf("fatigue", "migraine")) to "lookup", Route.ConditionOf("migraine") to "condition", Route.Room(70) to "room")) { nav.go(r); settle(); shot("50_dark_$n"); nav.back(); settle() } }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.5f) fun stageThreeSmall() { val nav = Nav(); show(long(), nav); for ((r, n) in listOf(Route.Year to "year", Route.Together to "together", Route.Flares to "flares", Route.Lookup(listOf("fatigue")) to "lookup", Route.Room(70) to "room", Route.ReportFor() to "pdf", Route.VisitOf(70) to "visit")) { nav.go(r); settle(); if (n == "pdf") wait("pages"); shot("51_small_$n"); nav.back(); settle() } }

    /** Waits for work done away from the main thread, such as making a key. */
    private fun until(ms: Long = 20_000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { settle(100); if (ok()) return; Thread.sleep(50) }; fail("took too long") }
    private fun there(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun words(s: String) = compose.onAllNodesWithText(s).fetchSemanticsNodes().isNotEmpty()

    @Test @Config(qualifiers = "w411dp-h1100dp-xhdpi") fun backupAndRestore() {
        val s = store(); s.photos.save(77, picture()); s.save(s.logs.value.first { it.id == 100L }.copy(photos = listOf(77))); val nav = Nav().apply { go(Route.Backup) }; val p = show(s, nav); shot("40_backup_password")
        compose.onNodeWithTag("pass_set").assertIsNotEnabled(); compose.onNodeWithTag("pass_one").performTextInput("short"); compose.onNodeWithTag("pass_two").performTextInput("short"); settle(); compose.onNodeWithTag("pass_set").assertIsNotEnabled()
        compose.onNodeWithTag("pass_one").performTextReplacement("blue kettle 42"); compose.onNodeWithTag("pass_two").performTextReplacement("blue kettle 43"); settle(); assertTrue(words("Those two don't match yet.")); compose.onNodeWithTag("pass_set").assertIsNotEnabled()
        compose.onNodeWithTag("pass_two").performTextReplacement("blue kettle 42"); settle(); compose.onNodeWithTag("pass_set").performClick(); until { s.settings.value.backup.ready }; shot("40_backup"); tap("backup_now"); assertTrue(p.backupFile!!.length() > 1000); assertTrue(s.settings.value.backup.lastAt > 0); shot("40_backup_made")
        val before = s.logs.value; before.forEach { s.delete(it.id) }; assertTrue(s.logs.value.isEmpty()); tapText("Restore a backup"); shot("40_restore"); compose.onNodeWithTag("pass_open").performTextInput("wrong one"); tap("open_backup"); until { there("restore_problem") }; assertTrue(words("That password doesn't open this backup.")); shot("40_restore_wrong")
        compose.onNodeWithTag("pass_open").performTextReplacement("blue kettle 42"); tap("open_backup"); until { there("restore_now") }; shot("40_restore_found"); tap("restore_now"); until { nav.top == Route.Tabs }; assertEquals(before, s.logs.value); assertNotNull(s.photos.open(77))
    }
    @Test @Config(qualifiers = "w411dp-h1400dp-xhdpi") fun automaticBackupsAskForAFolder() {
        val s = store { it.copy(backup = BackupPlan(key = Vault.text(ByteArray(32)), salt = Vault.text(ByteArray(16)))) }; val p = show(s, Nav().apply { go(Route.Backup) }); compose.onAllNodes(isToggleable()).onFirst().performClick(); settle(); assertTrue(s.settings.value.backup.auto); assertEquals("content://folder/1", s.settings.value.backup.folder); assertEquals(1, p.folders); shot("40_backup_auto")
    }
    @Test fun aNewPhoneCanStartFromABackup() {
        val old = store(); val key = Vault.key("blue kettle 42", ByteArray(16), 1000); val f = File(Files.createTempDirectory("b").toFile(), "x.dat"); f.outputStream().use { Backup.write(old, it, key, ByteArray(16), now, 1000) }
        val s = store(false) { it.copy(onboarded = false, name = "") }; val p = show(s); p.backupFile = f; tap("have_backup"); compose.onNodeWithTag("pass_open").performTextInput("blue kettle 42"); tap("open_backup"); until { there("restore_now") }; tap("restore_now"); until { s.settings.value.onboarded }; settle(); assertEquals(old.logs.value, s.logs.value); compose.onNodeWithTag("log_big").assertExists()
    }
    @Test fun reminders() {
        val s = store(); val p = show(s, Nav().apply { go(Route.Reminders) }); shot("41_reminders_off"); p.may = false; compose.onAllNodes(isToggleable())[0].performClick(); settle(); assertFalse("refused, so it stays off", s.settings.value.remind); shot("41_reminders_refused")
        p.may = true; compose.onAllNodes(isToggleable())[0].performClick(); settle(); assertTrue(s.settings.value.remind); compose.onAllNodes(isToggleable())[1].performClick(); settle(); assertTrue(s.settings.value.remindVisits); shot("41_reminders")
    }
    @Test @Config(qualifiers = "w411dp-h1200dp-xhdpi") fun language() { try { val p = show(store(), Nav().apply { go(Route.Language) }); shot("42_language"); tap("lang_de"); assertEquals("de", p.tongue); shot("42_language_de") } finally { I18n.load(androidx.test.core.app.ApplicationProvider.getApplicationContext(), "en") } }
    @Test @Config(qualifiers = "w411dp-h3200dp-xhdpi") fun country() { val s = store(); show(s, Nav().apply { go(Route.Country) }); shot("43_country"); tap("country_FR"); assertEquals("FR", s.settings.value.country) }
    @Test @Config(qualifiers = "w411dp-h1000dp-xhdpi") fun helpElsewhere() { val p = show(store(), Nav().apply { go(Route.Help) }, where = "AU"); shot("43_help_au"); tapText("Lifeline"); assertEquals("131114", p.dialled.last()) }
    @Test fun helpByText() { val p = show(store(), Nav().apply { go(Route.Help) }, where = "US"); compose.onAllNodesWithText("988 Suicide & Crisis Lifeline")[1].performClick(); assertEquals("sms:988", p.dialled.last()) }
    @Test fun urgentElsewhere() { val n = Nav(); val p = show(store(), n, where = "DE"); n.urgent = UrgentCards.all.first { it.id == "chest" }; settle(); shot("43_urgent_de"); tap("call_now"); assertEquals("112", p.dialled.last()) }
    @Test fun urgentWhereNothingIsChecked() { val n = Nav(); show(store(), n, where = "JP"); n.urgent = UrgentCards.all.first { it.id == "chest" }; settle(); assertFalse(there("call_now")); assertTrue(words("Call your local emergency number now if:")) }
    @Test fun breathing() {
        val s = store { it.copy(reduceMotion = false) }; val p = show(s, Nav().apply { go(Route.Breathe) }); shot("44_breathe"); compose.onNodeWithTag("breathe_start").performClick(); compose.waitForIdle(); compose.mainClock.advanceTimeBy(1200); assertTrue(p.lit); shot("44_breathe_in"); compose.mainClock.advanceTimeBy(3000); compose.waitForIdle(); shot("44_breathe_out"); assertTrue(words("Breathe out"))
        compose.mainClock.advanceTimeBy(60_000); compose.waitForIdle(); compose.mainClock.advanceTimeBy(300); assertTrue(words("That's it. Take your time.")); assertFalse(p.lit)
    }
    @Test fun breathingOnARoughDay() { val n = Nav(); val p = show(store { it.copy(rough = true) }, n); n.go(Route.Breathe); settle(); assertTrue(p.dimmed); shot("44_breathe_rough") }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun smallNewScreens() { val n = Nav(); show(store { it.copy(backup = BackupPlan(key = Vault.text(ByteArray(32)), salt = Vault.text(ByteArray(16)))) }, n); for ((r, k) in listOf(Route.Backup to "backup", Route.Reminders to "reminders", Route.Breathe to "breathe", Route.Help to "help", Route.Country to "country")) { n.go(r); settle(); shot("45_small_$k"); n.back(); settle() } }
    @Test @Config(qualifiers = "w411dp-h2300dp-xhdpi") fun settingsNow() { show(store(), Nav().apply { go(Route.Settings) }); shot("46_settings"); }
    @Test @Config(qualifiers = "w411dp-h1100dp-xhdpi") fun darkNewScreens() { val n = Nav(); show(store { it.copy(theme = ThemeMode.DARK, backup = BackupPlan(key = Vault.text(ByteArray(32)), salt = Vault.text(ByteArray(16)), problem = true, lastAt = now)) }, n); for ((r, k) in listOf(Route.Backup to "backup", Route.Reminders to "reminders", Route.Help to "help")) { n.go(r); settle(); shot("45_dark_$k"); n.back(); settle() } }
    @Test fun widget() {
        val c = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        for ((k, w, h) in listOf(Triple("wide", 320, 130), Triple("tall", 180, 200), Triple("tiny", 120, 60))) for (lock in listOf(false, true)) {
            val s = store { it.copy(lockEnabled = lock) }; s.logs.value.filter { epochDay(it.time) == epochDay(System.currentTimeMillis()) || it.ongoing }.forEach { s.delete(it.id) }
            val parent = android.widget.FrameLayout(c); val v = DayWidget.views(c, s, w, h).apply(c, parent); val d = c.resources.displayMetrics.density
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec((w * d).toInt(), android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec((h * d).toInt(), android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
            val b = android.graphics.Bitmap.createBitmap(v.measuredWidth, v.measuredHeight, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File("build/shots/47_widget_${k}_$lock.png").apply { parentFile!!.mkdirs() }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /* ---- The ten languages ---- */

    /** Words that stay as they are: names, units and what the made-up diary says. */
    private val asIs = setOf("Symptom Diary", "%d st %d", "%d st %d lb", "mmol/L", "mg/dL", "L/min", "st lb", "Paracetamol", "Sumatriptan", "Peppermint capsules", "2 tablets", "1 tablet", "GP", "Ella", "Jon") + Emergency.places.flatMap { p -> p.lines.map { it.name } }

    /** Every screen in one language: nothing left in English, no word cut off and none broken in the middle. */
    private fun everywhere() = listOf(Route.Pick(), Route.Rate(listOf("migraine")), Route.Rate(listOf("diarrhoea", "period_pain")), Route.Detail(100), Route.QuickList, Route.Medicines, Route.Readings, Route.ReadingOf("temp"), Route.CheckIn(epochDay(now)), Route.Factors, Route.Cycle, Route.People, Route.Together, Route.Year, Route.Flares, Route.PhotoTime, Route.Lookup(), Route.ConditionOf(Conditions.all.first { it.english == "Migraine" }.page), Route.Visits, Route.VisitOf(70), Route.Room(70), Route.ReportFor(70), Route.OwnSymptoms, Route.Settings, Route.AppIcon, Route.LockSetup, Route.Help, Route.UrgentList, Route.Privacy, Route.Backup, Route.Reminders, Route.Language, Route.Country, Route.Breathe)

    /** Reads the whole screen the way a screen reader does: asks Android for each item in turn, all the way down. Gives back buttons with nothing to say. */
    private fun read(where: String, silent: MutableSet<String>): Int {
        settle(); var n = 0; val child = android.view.accessibility.AccessibilityNodeInfo::class.java.getMethod("getChildId", Int::class.javaPrimitiveType)
        fun views(v: android.view.View): List<android.view.View> = listOf(v) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
        for (v in views(compose.activity.window.decorView)) {
            val p = v.accessibilityNodeProvider ?: continue
            fun go(id: Int, depth: Int): Boolean {
                val i = try { p.createAccessibilityNodeInfo(id) } catch (e: Throwable) { throw AssertionError("$where: item $id: $e", e) } ?: return false
                n++; var said = !i.text.isNullOrBlank() || !i.contentDescription.isNullOrBlank() || !i.hintText.isNullOrBlank()
                if (depth < 60) for (k in 0 until i.childCount) if (go((child.invoke(i, k) as Long shr 32).toInt(), depth + 1)) said = true
                // A row cut off by the edge of the screen has its words out of sight, so it isn't counted.
                val box = android.graphics.Rect().also { i.getBoundsInScreen(it) }; if (i.isClickable && !said && box.height() > 40) silent += "$where: a button with no name at $box"
                return said
            }
            go(android.view.accessibility.AccessibilityNodeProvider.HOST_VIEW_ID, 0)
        }
        return n
    }
    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun readAloud() {
        val s = long(); s.updateMe { it.copy(cycle = true) }; s.photos.save(801, picture(1)); s.save(Log(1501, "rash", "Rash", now - DAY_MS, 5, photos = listOf(801))); val nav = Nav(); show(s, nav); val silent = sortedSetOf<String>()
        assertTrue(read("Today", silent) > 30); for (i in 1..3) { nav.tab = i; read("tab $i", silent) }
        for (r in everywhere()) { nav.go(r); assertTrue(read(r::class.simpleName!!, silent) > 3); nav.back(); settle(100) }
        for (u in UrgentCards.all) { nav.urgent = u; read("urgent ${u.id}", silent); nav.urgent = null; settle(50) }
        nav.go(Route.Pick()); settle(); tapText("Body"); assertTrue(read("Body, front", silent) > Body.front.areas.size); tap("flip"); assertTrue(read("Body, back", silent) > Body.back.areas.size)
        assertEquals("Buttons with nothing to say", emptySet<String>(), silent as Set<String>)
    }
    /** Every figure, each place found by name and chosen the way a screen reader chooses it. */
    @Test fun everyPlaceCanBeChosenByAScreenReader() {
        val on = androidx.compose.runtime.mutableStateOf(emptySet<String>()); val v = androidx.compose.runtime.mutableStateOf(Body.front); compose.mainClock.autoAdvance = false
        compose.setContent { SDTheme(ThemeMode.LIGHT, 0, true) { BodyFigure(v.value, on.value, onTap = { a -> on.value = if (a.id in on.value) on.value - a.id else on.value + a.id }) } }; settle(); val none = sortedSetOf<String>()
        for (x in Body.views) { v.value = x; on.value = emptySet(); read(x.id, none)
            for (a in x.areas) { val n = compose.onAllNodesWithContentDescription(a.name).onFirst(); n.assertIsOff(); n.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle(50); assertTrue(a.id in on.value); n.assertIsOn(); val b = n.fetchSemanticsNode().boundsInRoot; assertTrue("${a.id} is too small to find", b.width > 20 && b.height > 20) }
            assertEquals(x.areas.size, on.value.size) }
    }

    @Test @Config(qualifiers = "w411dp-h2400dp-xhdpi") fun aDoubleTapSavesOnce() {
        tapGap = 350; val s = store(); val n = s.logs.value.size; val nav = Nav(); show(s, nav); twice("quick_migraine"); assertEquals("opened once", 2, nav.stack.size); twice("save"); assertEquals("saved once", n + 1, s.logs.value.size); assertEquals(1, nav.stack.size)
    }
    @Test fun aDoubleTapInRoughDayMode() {
        tapGap = 350; val s = store { it.copy(rough = true) }; s.addMed("Paracetamol", "1 tablet"); val n = s.logs.value.size; show(s); twice("rough_migraine"); twice("rough_5"); assertEquals(n + 1, s.logs.value.size)
        twice("rough_undo"); assertEquals(n, s.logs.value.size)
        twice("rough_med"); twice("rough_med_Paracetamol"); assertEquals(1, s.doses.value.size)
    }

    private fun speak(tag: String, file: String = tag) {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>(); val left = sortedSetOf<String>(); val out = mutableListOf<String>()
        try {
            I18n.load(app, tag); I18n.missed = left
            val s = long(); s.updateMe { it.copy(cycle = true) }; for (d in 0L..3L) s.setFlow(epochDay(now) - 9 + d, 3); s.savePerson(Person(2, "Ella", 2)); s.photos.save(801, picture(1)); s.photos.save(802, picture(2))
            for ((n, w) in listOf(801L to 9L, 802L to 1L)) s.save(Log(700 + n, "rash", "Rash", now - w * DAY_MS, 5, photos = listOf(n)))
            val nav = Nav(); show(s, nav)
            fun look(where: String) {
                settle(); val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
                for (n in nodes) { val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(l); val r = l.firstOrNull() ?: continue; val x = r.layoutInput.text.text; if (x.isBlank()) continue
                    if ((0 until r.lineCount - 2).any { i -> r.getLineEnd(i + 1) - r.getLineStart(i + 1) == 1 && x[r.getLineStart(i + 1)].isLetter() }) fail("$tag squeezed to one letter a line on $where: $x")
                    if (r.multiParagraph.didExceedMaxLines || r.isLineEllipsized(r.lineCount - 1) || (0 until r.lineCount).any { r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2f }) out += "$where | CUT | $x"
                    for (i in 0 until r.lineCount - 1) { val e = r.getLineEnd(i); if (e in 1 until x.length && x[e - 1].isLetter() && x[e].isLetter() && x[e] !in '\u3000'..'\u9fff' && x[e - 1] !in '\u3000'..'\u9fff') out += "$where | BROKEN | ${x.substring(0, e)}/${x.substring(e)}" } }
            }
            look("today"); if (tag in setOf("de", "ru", "hi", "zh-CN")) shot("L_${file}_today")
            for (i in 1..3) { nav.tab = i; look("tab$i"); if (i == 2) shot("L_${file}_patterns") }
            val routes = everywhere()
            for (r in routes) { nav.go(r); val name = r::class.simpleName!!; look(name); if (name in setOf("Rate", "Settings", "Help", "VisitOf", "Readings", "Detail") && "period_pain" !in ((r as? Route.Rate)?.symptoms ?: emptyList())) shot("L_${file}_$name"); nav.back(); settle(100) }
            for (u in UrgentCards.all) { nav.urgent = u; look("urgent ${u.id}"); if (u.id == "chest") shot("L_${file}_urgent"); nav.urgent = null; settle(50) }
            s.updateSettings { it.copy(rough = true) }; look("rough")
            fun g(i: Int) = androidx.core.content.res.ResourcesCompat.getFont(app, i)!!
            val r = uk.jj.symptomdiary.report.Report(uk.jj.symptomdiary.report.Fonts(g(R.font.newsreader_medium), g(R.font.dmsans_regular), g(R.font.dmsans_medium), g(R.font.dmsans_semibold)), uk.jj.symptomdiary.report.ReportData("Jon", s.logs.value, s.goodDays.value, s.meds.value, s.doses.value, s.readings.value, s.checkIns.value, listOf(Flow(epochDay(now) - 2, 3)), emptyList(), s.settings.value, now), uk.jj.symptomdiary.report.ReportChoice(epochDay(now) - 89, epochDay(now), concern = "…", questions = listOf("…"), cycle = true, days = true))
            assertEquals(1, r.summaryPages); for (i in 0..1) r.picture(i, 900).compress(android.graphics.Bitmap.CompressFormat.PNG, 90, File("build/shots").apply { mkdirs() }.resolve("L_${file}_report$i.png").outputStream())
        } finally { I18n.missed = null; I18n.load(app, "en") }
        left.removeAll(asIs); if (tag == "en") left.clear(); File("build/shots").mkdirs(); File("build/shots/L_$file.txt").writeText((left.map { "ENGLISH | $it" } + out.distinct()).joinToString("\n"))
        assertTrue("$tag still has English: $left", left.isEmpty())
    }
    @Test @Config(qualifiers = "w320dp-h3400dp-xhdpi", fontScale = 1.5f) fun inEnglishSmallWithBigText() = speak("en", "en_small")
    @Test @Config(qualifiers = "w320dp-h3400dp-xhdpi", fontScale = 1.5f) fun inGermanSmallWithBigText() = speak("de", "de_small")
    @Test @Config(qualifiers = "w320dp-h3400dp-xhdpi", fontScale = 1.5f) fun inRussianSmallWithBigText() = speak("ru", "ru_small")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inGerman() = speak("de")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inRussian() = speak("ru")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inFrench() = speak("fr")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inChinese() = speak("zh-CN")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inHindi() = speak("hi")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inPortuguese() = speak("pt-BR")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inSpanish() = speak("es")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inIndonesian() = speak("id")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inTurkish() = speak("tr")
    @Test @Config(qualifiers = "w360dp-h3000dp-xhdpi") fun inItalian() = speak("it")
}
