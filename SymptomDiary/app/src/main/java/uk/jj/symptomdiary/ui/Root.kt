// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.clearAndSetSemantics

/** Things that need the phone itself; swapped out in tests. */
interface Platform {
    /** Somewhere private for a file that's only needed for a moment. */
    val scratch: java.io.File
    fun dial(number: String)
    fun text(number: String, body: String)
    fun openUrl(url: String)
    fun applyLauncher(icon: String, name: String)
    fun canUseBiometric(): Boolean
    fun askBiometric(onSuccess: () -> Unit)
    fun toast(text: String)
    fun now(): Long = System.currentTimeMillis()
    /** Two-letter country, used only to choose which emergency numbers to show. */
    fun country(): String = "GB"
    val versionName: String
    /** True when the phone has a camera. The permission is only asked for the first time a photo is added. */
    fun hasCamera(): Boolean = false
    fun askCamera(onResult: (Boolean) -> Unit) = onResult(false)
    /** The camera itself, on the whole screen. */
    @Composable fun Camera(onShot: (ByteArray) -> Unit, onClose: () -> Unit) {}
    fun hasPressure(): Boolean = false
    /** One reading of the air pressure, in hPa, if the phone can give one. */
    fun pressure(onValue: (Float) -> Unit) {}
    /** Turns the screen right down for rough-day mode, or back to normal. */
    fun dim(on: Boolean) {}
    /** Keeps the screen on while something is being read out. */
    fun awake(on: Boolean) {}
    /** Hands a finished PDF on: to another app, to a place the person picks, or to a printer. */
    fun pdf(way: PdfWay, name: String, write: (java.io.OutputStream) -> Unit) {}
    /** Lets the person pick where one backup goes, then writes it off the main thread. Null when they changed their mind. */
    fun saveBackup(name: String, write: (java.io.OutputStream) -> Unit, done: (Boolean?) -> Unit) {}
    /** Lets the person pick a backup. The way to read it can be opened more than once. */
    fun pickBackup(onPicked: (() -> java.io.InputStream) -> Unit) {}
    /** A folder for automatic backups. The app is given that folder and no other. */
    fun pickFolder(onPicked: (String) -> Unit) {}
    fun folderName(uri: String): String = ""
    /** Makes a backup in the chosen folder now. */
    fun backupToFolder(done: (Boolean) -> Unit) {}
    fun canNotify(): Boolean = false
    fun askNotify(onResult: (Boolean) -> Unit) = onResult(false)
    /** The phone's own page for this app's notifications. */
    fun openNotificationSettings() {}
    /** Set again whenever what they depend on changes. */
    fun remindersChanged() {}
    /** The chosen language, or empty to follow the phone. */
    fun language(): String = ""
    fun setLanguage(tag: String) {}
    /** The country the phone says it's in, whatever was chosen in Settings. */
    fun autoCountry(): String = country()
}

enum class PdfWay { SHARE, SAVE, PRINT }

sealed interface Route {
    data object Tabs : Route
    /** Choosing what to log. [toFavourites]: choosing symptoms for the quick list instead. */
    data class Pick(val toFavourites: Boolean = false) : Route
    /** Rating what was chosen. With [editId] an existing entry is reopened. */
    data class Rate(val symptoms: List<String>, val editId: Long? = null, val areas: List<String> = emptyList()) : Route
    data class Detail(val id: Long) : Route
    data object QuickList : Route
    data object Medicines : Route
    data object Readings : Route
    data class ReadingOf(val kind: String) : Route
    data class CheckIn(val day: Long) : Route
    data object Factors : Route
    data object Cycle : Route
    data object People : Route
    data object Together : Route
    data object Year : Route
    data object Flares : Route
    data object PhotoTime : Route
    /** The A to Z. With [symptoms], only the conditions that can include one of them. */
    data class Lookup(val symptoms: List<String> = emptyList()) : Route
    data class ConditionOf(val page: String, val symptoms: List<String> = emptyList()) : Route
    data object Visits : Route
    data class VisitOf(val id: Long) : Route
    data class Room(val id: Long) : Route
    data class ReportFor(val visit: Long? = null) : Route
    data object OwnSymptoms : Route
    data object Settings : Route
    data object AppIcon : Route
    data object LockSetup : Route
    data object Help : Route
    data object UrgentList : Route
    data object Privacy : Route
    data object Backup : Route
    data object Reminders : Route
    data object Language : Route
    data object Country : Route
    data object Breathe : Route
    data object Licences : Route
}

/** Pages that can be opened again after Android closed the app, as words. */
private fun Route.words(): org.json.JSONArray? {
    fun a(vararg v: Any?) = org.json.JSONArray().apply { v.forEach { put(if (it is List<*>) org.json.JSONArray(it) else it ?: org.json.JSONObject.NULL) } }
    return when (this) {
        Route.Tabs -> a("tabs"); is Route.Pick -> a("pick", toFavourites); is Route.Rate -> a("rate", symptoms, editId, areas); is Route.Detail -> a("detail", id); Route.QuickList -> a("quick")
        Route.Medicines -> a("medicines"); Route.Readings -> a("readings"); is Route.ReadingOf -> a("reading", kind); is Route.CheckIn -> a("checkin", day); Route.People -> a("people")
        Route.Visits -> a("visits"); is Route.VisitOf -> a("visit", id); is Route.Room -> a("room", id); Route.OwnSymptoms -> a("own"); Route.Settings -> a("settings"); Route.AppIcon -> a("icon")
        else -> null
    }
}

private fun routeOf(w: org.json.JSONArray): Route? = runCatching {
    fun list(i: Int) = w.getJSONArray(i).let { a -> (0 until a.length()).map { a.getString(it) } }
    when (w.getString(0)) {
        "tabs" -> Route.Tabs; "pick" -> Route.Pick(w.getBoolean(1)); "rate" -> Route.Rate(list(1), if (w.isNull(2)) null else w.getLong(2), list(3)); "detail" -> Route.Detail(w.getLong(1)); "quick" -> Route.QuickList
        "medicines" -> Route.Medicines; "readings" -> Route.Readings; "reading" -> Route.ReadingOf(w.getString(1)); "checkin" -> Route.CheckIn(w.getLong(1)); "people" -> Route.People
        "visits" -> Route.Visits; "visit" -> Route.VisitOf(w.getLong(1)); "room" -> Route.Room(w.getLong(1)); "own" -> Route.OwnSymptoms; "settings" -> Route.Settings; "icon" -> Route.AppIcon
        else -> null
    }
}.getOrNull()

open class Nav {
    /** A backup picked after Android had closed the screen that asked for it. */
    var restoring by mutableStateOf<(() -> java.io.InputStream)?>(null)
    val stack = mutableStateListOf<Route>(Route.Tabs)
    private val drafts = mutableMapOf<Route, Kept>()
    fun draft(route: Route): Kept? = if (route in stack) drafts.getOrPut(route) { Kept() } else null
    private fun discard(route: Route) { drafts.remove(route)?.clear() }

    /** True while any open page holds something that hasn't been saved. */
    val unsaved: Boolean get() = stack.any { drafts[it]?.unsaved == true }

    /** The open pages and what's half-finished on them, or null when there's nothing to lose. */
    fun pack(): String? {
        if (!unsaved) return null
        val a = org.json.JSONArray()
        stack.forEach { r -> r.words()?.let { w -> a.put(org.json.JSONObject().put("at", w).put("kept", drafts[r]?.pack()).put("unsaved", drafts[r]?.unsaved == true)) } }
        return org.json.JSONObject().put("version", uk.jj.symptomdiary.BuildConfig.VERSION_CODE).put("tab", tab).put("screens", a).toString()
    }

    /** Opens again what [pack] put away. What an older version wrote is let go. */
    fun unpack(text: String) {
        val o = runCatching { org.json.JSONObject(text) }.getOrNull() ?: return
        if (o.optInt("version") != uk.jj.symptomdiary.BuildConfig.VERSION_CODE) return
        val a = o.optJSONArray("screens") ?: return
        val back = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { x -> x.optJSONArray("at")?.let(::routeOf)?.let { it to Kept(x.optJSONObject("kept"), x.optBoolean("unsaved")) } } }
        if (back.none { it.second.unsaved }) return
        drafts.clear(); stack.clear(); stack.add(Route.Tabs); tab = o.optInt("tab").coerceIn(0, 3)
        back.forEach { (r, k) -> if (r != Route.Tabs && r !in stack) { stack.add(r); drafts[r] = k } }
    }

    var tab by mutableIntStateOf(0)
    var diaryFilter by mutableStateOf<String?>(null)
    var diaryQuery by mutableStateOf("")
    var diarySearching by mutableStateOf(false)
    val diaryList = androidx.compose.foundation.lazy.LazyListState()
    /** The support card, shown straight away when crisis words are written or chosen. */
    private val supporting = mutableStateOf(false)
    var support get() = supporting.value; set(on) { if (on != supporting.value) Taps.moved(); supporting.value = on }
    /** The safety card on show, if any. */
    private val card = mutableStateOf<Urgent?>(null)
    var urgent get() = card.value; set(u) { if (u != card.value) Taps.moved(); card.value = u }
    val top get() = stack.last()
    /** Opens a screen. A second quick tap on the same thing doesn't open it twice. */
    fun go(r: Route) { if (top != r) { Taps.moved(); stack.add(r) } }
    fun replace(r: Route) { Taps.moved(); discard(top); stack.removeAt(stack.lastIndex); stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { Taps.moved(); discard(top); stack.removeAt(stack.lastIndex); true } else if (tab != 0) { tab = 0; true } else false
    /** Goes back only if this screen is still the one showing. */
    fun backFrom(r: Route) { if (top == r) back() }
    fun home(tab: Int = 0) { if (stack.size > 1) Taps.moved(); drafts.clear(); while (stack.size > 1) stack.removeAt(stack.lastIndex); this.tab = tab }
}

/** For the pages that save by themselves: what's been typed is saved when the app is put away too, so closing it from the recent apps loses nothing. */
@Composable
internal fun KeepTyped(keep: () -> Unit) { val latest by rememberUpdatedState(keep); androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { latest() } }

class LockGate { var locked by mutableStateOf(false) }

/** True while the app lock covers the diary. Dialogs check it so nothing pops up over the lock screen. */
val LocalLocked = staticCompositionLocalOf { false }

@Composable
fun SymptomRoot(store: Store, platform: Platform, gate: LockGate = remember { LockGate() }, nav: Nav = remember { Nav() }, showSplash: Boolean = true) {
    val settings by store.settings.collectAsState()
    val openFailed by store.openFailed.collectAsState()
    val writeFailed by store.writeFailed.collectAsState()
    // Rough-day mode skips the bright opening screen.
    var splash by rememberSaveable { mutableStateOf(showSplash && !store.settings.value.rough) }
    SDTheme(settings.theme, settings.accent, settings.reduceMotion) {
        val p = LocalPalette.current
        val locked = gate.locked && settings.lockEnabled
        // The diary is only built once it has been unlocked. After that the lock covers it rather than
        // replacing it, so a half-written entry is still there afterwards.
        var opened by remember { mutableStateOf(false) }
        if (!locked && !splash && settings.onboarded) opened = true
        StatusIcons(light = splash || (!locked && settings.onboarded && nav.top == Route.Breathe && !nav.support && nav.urgent == null) || (!locked && settings.onboarded && nav.stack.size == 1 && nav.tab == 0 && nav.restoring == null && skyAt(hourOf(platform.now()), p.dark).night && !nav.support && nav.urgent == null) || p.dark || settings.rough)
        androidx.lifecycle.compose.LifecycleResumeEffect(settings.onboarded, settings.air) { if (settings.onboarded && settings.air && platform.hasPressure()) platform.pressure { store.addAir(platform.now(), it) }; onPauseOrDispose { } }
        Box(Modifier.fillMaxSize().then(Taps.guard).background(p.bg)) {
            val picked = nav.restoring
            when {
                openFailed -> OpenFailedScreen(store)
                splash -> OpeningScreen(settings.appTitle) { splash = false }
                picked != null && !locked -> RestoreScreen(store, platform, picked, onClose = { nav.restoring = null }) { nav.restoring = null; nav.home(0) }
                !settings.onboarded -> Onboarding(store, platform)
                else -> {
                    if (opened) Box(Modifier.fillMaxSize().then(if (locked) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)) {
                        CompositionLocalProvider(LocalLocked provides locked) {
                            BackHandler(enabled = !locked && !nav.support && nav.urgent == null && (nav.stack.size > 1 || nav.tab != 0)) { nav.back() }
                            if (settings.rough && nav.stack.size == 1) RoughScreen(store, platform, nav)
                            else AnimatedContent(nav.top, transitionSpec = {
                                if (settings.reduceMotion) fadeIn(tween(120)) togetherWith fadeOut(tween(80))
                                else (fadeIn(tween(260)) + slideInVertically(tween(320, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith fadeOut(tween(160))
                            }, label = "route") { route -> val draft = remember(nav, route) { nav.draft(route) }; CompositionLocalProvider(LocalDraft provides draft) { RouteContent(route, store, platform, nav) } }
                        }
                    }
                    if (locked) LockScreen(settings, platform) { gate.locked = false }
                }
            }
            // What the person wrote stays behind the lock: these cards never show over it.
            var shown by remember { mutableStateOf<Urgent?>(null) }
            LaunchedEffect(nav.urgent) { nav.urgent?.let { shown = it } }
            AnimatedVisibility(nav.urgent != null && !locked, enter = fadeIn(tween(220)) + slideInVertically(tween(320)) { it / 10 }, exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 10 }) {
                BackHandler { nav.urgent = null }
                (nav.urgent ?: shown)?.let { UrgentSheet(it, platform) { nav.urgent = null } }
            }
            AnimatedVisibility(nav.support && !locked, enter = fadeIn(tween(220)) + slideInVertically(tween(320)) { it / 10 }, exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 10 }) {
                BackHandler { nav.support = false }
                SupportSheet(platform) { nav.support = false }
            }
            if (writeFailed && !openFailed && !locked && !splash) Box(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp).clip(RoundedCornerShape(18.dp)).background(p.danger).padding(14.dp)) {
                Text(t("Your last change couldn't be saved to the phone. Check there's free space; it will be tried again with your next change."), style = Type.small, color = readableOn(p.danger))
            }
        }
    }
}

/** Light or dark status bar symbols, to suit what is behind them. */
@Composable
private fun StatusIcons(light: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    val dark = LocalPalette.current.dark
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { w ->
            androidx.core.view.WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !light; isAppearanceLightNavigationBars = !dark }
        }
    }
}

fun hourOf(ms: Long): Int = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).hour

/**
 * Keeps each screen clear of the phone's navigation buttons, so the end of a list is never stuck behind them. The ones
 * left out draw right to the edge, such as the camera and photos, and look after that themselves.
 */
@Composable
private fun RouteContent(route: Route, store: Store, platform: Platform, nav: Nav) =
    if (route == Route.Tabs || route == Route.Breathe || route == Route.PhotoTime || route is Route.Rate || route is Route.Detail) Screen(route, store, platform, nav)
    else Box(Modifier.fillMaxSize().navigationBarsPadding()) { Screen(route, store, platform, nav) }

@Composable
private fun Screen(route: Route, store: Store, platform: Platform, nav: Nav) {
    when (route) {
        Route.Tabs -> TabsHost(store, platform, nav)
        is Route.Pick -> PickScreen(store, nav, route.toFavourites)
        is Route.Rate -> RateScreen(store, platform, nav, route)
        is Route.Detail -> DetailScreen(store, platform, nav, route.id)
        Route.QuickList -> QuickListScreen(store, nav)
        Route.Medicines -> MedicinesScreen(store, platform, nav)
        Route.Readings -> ReadingsScreen(store, platform, nav)
        is Route.ReadingOf -> ReadingScreen(store, platform, nav, route.kind)
        is Route.CheckIn -> CheckInScreen(store, platform, nav, route.day)
        Route.Factors -> FactorsScreen(store, nav)
        Route.Cycle -> CycleScreen(store, platform, nav)
        Route.People -> PeopleScreen(store, nav)
        Route.Together -> TogetherScreen(store, platform, nav)
        Route.Year -> YearScreen(store, platform, nav)
        Route.Flares -> FlaresScreen(store, platform, nav)
        Route.PhotoTime -> PhotoTimeScreen(store, nav)
        is Route.Lookup -> LookupScreen(store, platform, nav, route.symptoms)
        is Route.ConditionOf -> ConditionScreen(store, platform, nav, route)
        Route.Visits -> VisitsScreen(store, platform, nav)
        is Route.VisitOf -> VisitScreen(store, platform, nav, route.id)
        is Route.Room -> RoomScreen(store, platform, nav, route.id)
        is Route.ReportFor -> ReportScreen(store, platform, nav, route.visit)
        Route.OwnSymptoms -> OwnSymptomsScreen(store, nav)
        Route.Settings -> SettingsScreen(store, platform, nav)
        Route.AppIcon -> AppIconScreen(store, platform, nav)
        Route.LockSetup -> LockSetupScreen(store, platform, nav)
        Route.Help -> HelpScreen(platform, nav)
        Route.UrgentList -> UrgentListScreen(nav)
        Route.Privacy -> PrivacyScreen(nav)
        Route.Backup -> BackupScreen(store, platform, nav)
        Route.Reminders -> RemindersScreen(store, platform, nav)
        Route.Language -> LanguageScreen(platform, nav)
        Route.Country -> CountryScreen(store, platform, nav)
        Route.Breathe -> BreatheScreen(store, platform, nav)
        Route.Licences -> LicencesScreen(nav)
    }
}

@Composable
private fun TabsHost(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(nav.tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "tab") { tab ->
                when (tab) { 0 -> TodayScreen(store, platform, nav); 1 -> DiaryScreen(store, platform, nav); 2 -> PatternsScreen(store, platform, nav); else -> MoreScreen(store, nav) }
            }
        }
        // Docked to the bottom edge, full width.
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().background(p.surface).navigationBarsPadding().heightIn(min = 72.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            NavItem("Today", Icons.Outlined.WbTwilight, Icons.Filled.WbTwilight, nav.tab == 0) { nav.tab = 0 }
            NavItem("Diary", Icons.Outlined.AutoStories, Icons.Filled.AutoStories, nav.tab == 1) { nav.tab = 1 }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Box(Modifier.size(54.dp).clip(CircleShape).background(p.accent).testTag("log").clickable(role = Role.Button, onClickLabel = t("Log a symptom")) { nav.go(Route.Pick()) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Add, t("Log a symptom"), tint = readableOn(p.accent), modifier = Modifier.size(28.dp))
                }
            }
            NavItem("Patterns", Icons.Outlined.Insights, Icons.Filled.Insights, nav.tab == 2) { nav.tab = 2 }
            NavItem("More", Icons.Outlined.GridView, Icons.Filled.GridView, nav.tab == 3) { nav.tab = 3 }
        }
    }
}

@Composable
private fun RowScope.NavItem(label: String, icon: ImageVector, selectedIcon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.weight(1f).testTag("tab_$label").clip(RoundedCornerShape(20.dp)).selectable(selected, role = Role.Tab, onClick = onClick).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.clip(CircleShape).background(if (selected) p.accentSoft else p.surface).padding(horizontal = 16.dp, vertical = 4.dp)) {
            Icon(if (selected) selectedIcon else icon, null, tint = if (selected) p.accent else p.inkSoft, modifier = Modifier.size(24.dp))
        }
        Text(t(label), style = Type.small.copy(fontSize = Type.small.fontSize * 0.88f), color = if (selected) p.ink else p.inkSoft, maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(8.sp, Type.small.fontSize * 0.88f, 0.5.sp))
    }
}

/**
 * Shown when the diary is on the phone but could not be read just now. It is never treated as a new diary:
 * nothing is written until it opens, or until the person chooses to start again (the old file is kept).
 */
@Composable
private fun OpenFailedScreen(store: Store) {
    val p = LocalPalette.current
    var tried by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp), verticalArrangement = Arrangement.Center) {
        Text(t("Your diary couldn't be opened just now"), style = Type.title, color = p.ink)
        Gap(12.dp)
        Text(t("Your entries are still on this phone and nothing has been changed. This can happen for a moment after the phone restarts or an update. Try again in a little while."), style = Type.body, color = p.inkSoft)
        if (tried > 0) { Gap(12.dp); Text(t("It still couldn't be opened. If this keeps happening, you can start again below."), style = Type.body, color = p.inkSoft) }
        Gap(24.dp)
        PrimaryButton(t("Try again"), Modifier.fillMaxWidth()) { if (!store.retryOpen()) tried++ }
        Gap(12.dp)
        SecondaryButton(t("Start a new diary"), Modifier.fillMaxWidth()) { confirm = true }
    }
    if (confirm) Ask(t("Start a new diary?"), t("The diary that couldn't be opened stays on the phone as a separate file; it isn't deleted. The new diary starts empty."), t("Start new"), onNo = { confirm = false }) { confirm = false; store.startAfresh() }
}

/** A yes or no question. */
@Composable
fun Ask(title: String, body: String, yes: String, no: String = t("Cancel"), danger: Boolean = false, onNo: () -> Unit, onYes: () -> Unit) {
    if (LocalLocked.current) return
    val p = LocalPalette.current
    AlertDialog(onDismissRequest = onNo, containerColor = p.surface, title = { Text(title, style = Type.heading, color = p.ink) }, text = { Text(body, style = Type.body, color = p.inkSoft) },
        confirmButton = { TextButtonCalm(yes, Modifier.testTag("yes"), color = if (danger) p.danger else p.accent, onClick = onYes) }, dismissButton = { TextButtonCalm(no, onClick = onNo) })
}
