// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** How bad it is: a slider from 0 to 10 with plain words, or three big buttons in simple mode. */
@Composable
fun LevelPicker(level: Int, simple: Boolean, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    if (simple) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(2 to "Mild", 5 to "Moderate", 8 to "Severe").forEach { (v, w) ->
            val on = levelWord(level) == t(w) || (v == 8 && level == 10); val c = p.level(v)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) c else p.inset).border(2.dp, if (on) p.ink else Color.Transparent, RoundedCornerShape(20.dp)).testTag("simple_$v")
                .selectable(on, role = Role.RadioButton) { onChange(v) }.padding(vertical = 16.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t(w), style = Type.bodyMedium, color = if (on) readableOn(c) else p.ink, textAlign = TextAlign.Center)
            }
        }
    } else Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelDisc(level, 56.dp); Spacer(Modifier.width(14.dp))
            Column { Text(levelWord(level), style = Type.heading, color = p.ink); Text(levelHint(level), style = Type.small, color = p.inkSoft) }
        }
        LevelSlider(level.toFloat(), p.level(level), { onChange(Math.round(it)) }, t("Rated %d", level) + ", " + levelWord(level))
    }
}

/** What is being filled in for one symptom before it's saved. */
internal class Draft(val id: String, from: Log?, areas: List<String>) {
    var level by mutableIntStateOf(from?.level ?: 5)
    val areas = mutableStateListOf<String>().apply { addAll(from?.areas ?: areas) }
    val answers = mutableStateMapOf<String, List<String>>().apply { from?.answers?.let { putAll(it) } }
    var note by mutableStateOf(from?.note ?: "")
    val triggers = mutableStateListOf<String>().apply { addAll(from?.triggers ?: emptyList()) }
    val tried = mutableStateMapOf<String, Int>().apply { putAll(from?.tried ?: emptyMap()) }
    val photos = mutableStateListOf<Long>().apply { addAll(from?.photos ?: emptyList()) }
    var open by mutableStateOf(from != null)
    var touched by mutableStateOf(from != null)
    /** Typed in "Something else" and not added yet. It's kept with the entry when that's saved. */
    var trigger by mutableStateOf(""); var trying by mutableStateOf("")
    val typing get() = trigger.isNotBlank() || trying.isNotBlank()

    fun words() = Words.say(mapOf("level" to level, "areas" to areas.toList(), "answers" to answers.toMap(), "note" to note, "triggers" to triggers.toList(), "tried" to tried.toMap(), "photos" to photos.toList(), "open" to open, "touched" to touched, "trigger" to trigger, "trying" to trying))
    @Suppress("UNCHECKED_CAST")
    fun read(m: Map<String, Any?>) {
        level = m["level"] as Int; areas.clear(); areas.addAll(m["areas"] as List<String>); answers.clear(); answers.putAll(m["answers"] as Map<String, List<String>>); note = m["note"] as String
        triggers.clear(); triggers.addAll(m["triggers"] as List<String>); tried.clear(); tried.putAll(m["tried"] as Map<String, Int>); photos.clear(); photos.addAll(m["photos"] as List<Long>)
        open = m["open"] as Boolean; touched = m["touched"] as Boolean; trigger = m["trigger"] as String; trying = m["trying"] as String
    }
}

/** From one time to another, with the days as well when they aren't the same one. */
private fun spell(from: Long, to: Long): String {
    val day = { x: Long -> if (epochDay(from) == epochDay(to)) "" else Dates.short(localDate(x)) + ", " }
    return t("From %s to %s", day(from) + Dates.time(from), day(to) + Dates.time(to))
}

private val LASTED = listOf(5L, 15L, 30L, 60L, 120L, 240L, 480L, 720L, 1440L)

/** Rating one or more symptoms. The slider is all that's needed; everything else is there if wanted. */
@Composable
fun RateScreen(store: Store, platform: Platform, nav: Nav, route: Route.Rate) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val custom by store.custom.collectAsState()
    val editing = remember { route.editId?.let { id -> store.logs.value.firstOrNull { it.id == id } } }
    val drafts = route.symptoms.mapIndexed { i, id -> rememberDraft("entry$i") {
        // Places pointed at on the body go only with symptoms that can be felt there.
        val sy = Library.get(id, store.custom.value); Draft(id, editing, route.areas.filter { a -> sy.parts.any { it in (Body.area(a)?.parts ?: emptyList()) } })
    } }
    val moment = rememberMoment(platform, "", editing?.time); val opened = moment.opened; val start = moment.at
    // 0 not said, 1 still going, 2 over
    val was = when { editing == null -> 0; editing.ongoing -> 1; editing.end != null -> 2; else -> 0 }; val ran = editing?.end?.let { (it - editing.time) / 60_000 } ?: 0L
    var state by rememberDraft("state") { mutableIntStateOf(was) }
    var lasted by rememberDraft("lasted") { mutableLongStateOf(ran) }
    var warned by rememberDraft("warned") { mutableStateOf(editing != null) }
    var picking by remember { mutableStateOf("") }
    var leaving by remember { mutableStateOf(false) }
    // The camera and a photo open over this page, so nothing filled in here is lost.
    var shooting by remember { mutableStateOf<Draft?>(null) }; var viewing by remember { mutableStateOf<Pair<Draft, Long>?>(null) }
    val dirty = moment.chosen && editing == null || state != was || state == 2 && lasted != ran || drafts.any { it.typing || it.touched && editing == null || it.note.isNotBlank() && it.note != (editing?.note ?: "") } || editing != null && (start != editing.time || drafts[0].let { it.level != editing.level || it.areas.toList() != editing.areas || it.answers.filterValues { v -> v.isNotEmpty() } != editing.answers || it.triggers.toList() != editing.triggers || it.tried.toMap() != editing.tried || it.photos.toList() != editing.photos })
    moment.Follow(platform, dirty); Unsaved(dirty || editing == null && drafts.size > 1)
    // Photos taken for an entry that isn't kept go with it.
    fun drop() { val kept = editing?.photos ?: emptyList(); drafts.flatMap { it.photos }.filter { it !in kept }.forEach { store.photos.delete(it) }; nav.back() }
    val leave: () -> Unit = { if (dirty) leaving = true else drop() }
    OnBack(!nav.support && nav.urgent == null && shooting == null && viewing == null) { leave() }

    // Safety first: the matching card opens in full once, then stays as a line under the symptom.
    LaunchedEffect(Unit) {
        if (!warned) {
            warned = true
            if (route.symptoms.any { it in UrgentCards.support }) nav.support = true
            else route.symptoms.firstNotNullOfOrNull { UrgentCards.forSymptom(it)?.takeIf { u -> u.id !in store.settings.value.urgentSeen } }?.let { u -> nav.urgent = u; store.updateSettings { it.copy(urgentSeen = it.urgentSeen + u.id) } }
        }
    }
    fun save() {
        val now = platform.now(); val start = moment.last(now)
        drafts.forEach { it.addTyped(store) }
        val end = if (state == 2) minOf(start + lasted * 60_000, now).coerceAtLeast(start) else null
        val group = if (editing != null) editing.group else if (drafts.size > 1) store.nextId() else 0L
        val made = drafts.map { d ->
            val sy = Library.get(d.id, custom, editing?.name ?: "")
            val base = editing ?: Log(store.nextId(), d.id, sy.name, start, d.level, group = group, person = store.me.id)
            base.copy(name = sy.name, time = start, level = d.level, end = end, ongoing = state == 1, areas = d.areas.toList(), answers = d.answers.filterValues { it.isNotEmpty() }.toMap(), note = d.note.trim(), triggers = d.triggers.toList(), tried = d.tried.toMap(), photos = d.photos.toList(), updates = base.updates.filter { it.time >= start })
        }
        store.saveAll(made)
        val worrying = made.any { it.note != (editing?.note ?: "") && CrisisPhrases.matches(it.note) }
        if (editing != null) nav.back() else { nav.home(); platform.toast(tn(made.size, "Saved", "%d symptoms saved")) }
        if (worrying) nav.support = true
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (editing != null) t("Change entry") else t("How bad is it?"), onBack = leave)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            drafts.forEach { d -> DraftCard(store, d, Library.get(d.id, custom, editing?.name ?: ""), s, nav, onPhoto = if (platform.hasCamera()) ({ platform.askCamera { ok -> if (ok) shooting = d else platform.toast(t("The camera is off for this app. You can allow it in your phone's Settings.")) } }) else null) { viewing = d to it }; Gap(14.dp) }

            SectionLabel(t("When did it start?"))
            CalmCard(Modifier.fillMaxWidth()) {
                Text(Dates.relative(localDate(start), localDate(opened)) + ", " + Dates.time(start), style = Type.heading, color = p.ink); Gap(12.dp)
                ChipFlow {
                    if (editing == null) listOf(0L to "Now", 15L to "15 min ago", 60L to "1 hour ago", 180L to "3 hours ago").forEach { (m, w) -> SelectChip(t(w), start == opened - m * 60_000, tint = p.accent) { moment.choose(opened - m * 60_000) } }
                    SelectChip(t("Choose the day"), false) { picking = "day" }; SelectChip(t("Choose the time"), false, Modifier.testTag("pick_time")) { picking = "time" }
                }
            }
            SectionLabel(t("Is it still going?"))
            CalmCard(Modifier.fillMaxWidth()) {
                ChipFlow { SelectChip(t("Still going"), state == 1, Modifier.testTag("still"), tint = p.accent) { state = if (state == 1) 0 else 1 }; SelectChip(t("It's over"), state == 2, Modifier.testTag("ended"), tint = p.accent) { state = if (state == 2) 0 else 2; if (lasted == 0L) lasted = if (editing?.ongoing == true) ((opened - start) / 60_000).coerceAtLeast(1) else LASTED.lastOrNull { it * 60_000 <= opened - start } ?: 5L } }
                if (state == 1) { Gap(10.dp); Text(t("It will stay on Today with a timer. Rate it again or end it from there."), style = Type.small, color = p.inkSoft) }
                if (state == 2) {
                    Gap(14.dp); Text(t("How long did it last?"), style = Type.smallMedium, color = p.ink); Gap(8.dp)
                    // Choosing a length that would run past now moves the start back, so nothing ends in the future.
                    ChipFlow { (LASTED + listOfNotNull(lasted.takeIf { it > 0 && it !in LASTED })).sorted().forEach { m -> SelectChip(Dates.span(m * 60_000), lasted == m, tint = p.accent) { lasted = m; if (start + m * 60_000 > opened) moment.choose(opened - m * 60_000) } } }
                    Gap(10.dp); Text(spell(start, minOf(start + lasted * 60_000, opened)), style = Type.small, color = p.inkSoft)
                }
            }
            Gap(24.dp)
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(t("Save"), Modifier.fillMaxWidth().testTag("save"), color = p.accent) { save() } }
    }
    shooting?.let { d -> platform.Camera({ jpeg -> val id = store.nextId(); if (store.photos.save(id, jpeg)) { d.photos.add(id); d.touched = true } else platform.toast(t("The photo couldn't be saved. Check there's free space.")); shooting = null }, { shooting = null }) }
    viewing?.let { (d, id) -> PhotoViewer(store, id, { viewing = null }) { d.photos.remove(id); d.touched = true; if (editing?.photos?.contains(id) != true) store.photos.delete(id); viewing = null } }
    }
    if (picking.isNotEmpty() && !LocalLocked.current) WhenDialog(picking == "day", start, opened, { picking = "" }) { moment.choose(it); picking = "" }
    if (leaving) Ask(t("Leave without saving?"), t("What you've filled in here will be lost."), t("Leave"), t("Keep editing"), danger = true, onNo = { leaving = false }) { leaving = false; drop() }
}

@Composable
private fun DraftCard(store: Store, d: Draft, sy: Symptom, s: Settings, nav: Nav, onPhoto: (() -> Unit)?, onView: (Long) -> Unit) {
    val p = LocalPalette.current; val simple = s.simpleScale
    CalmCard(Modifier.fillMaxWidth()) {
        Text(sy.name, style = Type.title, color = p.ink); Gap(12.dp)
        LevelPicker(d.level, simple) { d.level = it; d.touched = true }
        val u = UrgentCards.forSymptom(sy.id)
        if (u != null || sy.id in UrgentCards.support) {
            Gap(10.dp)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.danger.copy(alpha = 0.10f)).clickable(role = Role.Button) { if (u != null) nav.urgent = u else nav.support = true }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (u != null) Icons.Outlined.HealthAndSafety else Icons.Outlined.FavoriteBorder, null, tint = p.danger, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
                Text(if (u != null) t("When to get help now") else t("Someone to talk to, right now"), style = Type.smallMedium, color = p.ink, modifier = Modifier.weight(1f)); Icon(Icons.Outlined.ChevronRight, null, tint = p.inkSoft)
            }
        }
        Gap(6.dp)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).testTag("more_${sy.id}").clickable(role = Role.Button) { d.open = !d.open }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (d.open) t("Hide detail") else t("Add detail"), style = Type.smallMedium, color = p.accent, modifier = Modifier.weight(1f))
            Icon(if (d.open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = p.accent)
        }
        AnimatedVisibility(d.open) {
            Column {
                Questions.forKind(sy.kind).forEach { q ->
                    Text(t(q.ask), style = Type.bodyMedium, color = p.ink); Gap(8.dp)
                    val got = d.answers[q.id] ?: emptyList()
                    ChipFlow { q.options.forEach { o -> SelectChip(t(o), o in got, tint = p.accent) { d.touched = true; d.answers[q.id] = if (o in got) got - o else if (q.many) got + o else listOf(o) } } }
                    Gap(18.dp)
                }
                var where by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { where = !where }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(t("Where is it?"), style = Type.bodyMedium, color = p.ink); Text(if (d.areas.isEmpty()) t("Point at the body") else d.areas.joinToString { Body.name(it) }, style = Type.small, color = p.inkSoft) }
                    Icon(if (where) Icons.Outlined.ExpandLess else Icons.Outlined.AccessibilityNew, null, tint = p.accent)
                }
                AnimatedVisibility(where) { BodyChooser(d.areas.toList()) { d.areas.clear(); d.areas.addAll(it); d.touched = true } }
                Fold(t("What might have set it off?"), if (d.triggers.isEmpty()) t("Choose anything that came before") else d.triggers.joinToString { t(it) }, "triggers_${sy.id}", d.trigger.isNotBlank()) {
                    (Choices.triggers + ("Your own" to s.ownTriggers)).forEach { (g, l) -> if (l.isNotEmpty()) { Text(t(g), style = Type.small, color = p.inkSoft); Gap(6.dp); ChipFlow { l.forEach { x -> SelectChip(t(x), x in d.triggers, tint = p.accent) { d.touched = true; if (x in d.triggers) d.triggers.remove(x) else d.triggers.add(x) } } }; Gap(12.dp) } }
                    AddOwn(t("Something else"), "own_trigger", d.trigger, { d.trigger = it }) { d.addTyped(store) }
                }
                Fold(t("What did you try?"), if (d.tried.isEmpty()) t("And did it help?") else d.tried.keys.joinToString { t(it) }, "tried_${sy.id}", d.trying.isNotBlank()) {
                    ChipFlow { (Choices.tried + s.ownTried).forEach { x -> SelectChip(t(x), x in d.tried, tint = p.accent) { d.touched = true; if (x in d.tried) d.tried.remove(x) else d.tried[x] = 0 } } }; Gap(12.dp)
                    AddOwn(t("Something else"), "own_tried", d.trying, { d.trying = it }) { d.addTyped(store) }
                    if (d.tried.isNotEmpty()) { Gap(16.dp); Text(t("Did it help?"), style = Type.bodyMedium, color = p.ink); d.tried.toSortedMap().forEach { (x, v) -> Gap(10.dp); Text(t(x), style = Type.small, color = p.inkSoft); Gap(6.dp); ChipFlow { Choices.helped.forEachIndexed { i, w -> SelectChip(t(w), v == i + 1, Modifier.testTag("help_${x}_${i + 1}"), tint = p.accent) { d.touched = true; d.tried[x] = if (v == i + 1) 0 else i + 1 } } } } }
                }
                if (onPhoto != null || d.photos.isNotEmpty()) { Gap(14.dp); Text(t("Photos"), style = Type.bodyMedium, color = p.ink); Gap(8.dp); PhotoRow(store, d.photos.toList(), onView, if (d.photos.size < 6) onPhoto else null) }
                Gap(14.dp)
                Text(t("Anything else?"), style = Type.bodyMedium, color = p.ink); Gap(8.dp)
                Field(d.note, { d.note = it.take(2000) }, t("Your own words"), minHeight = 96.dp, tag = "note_${sy.id}")
            }
        }
    }
}

/** A heading that opens to show more. */
@Composable
private fun Fold(title: String, sub: String, tag: String, typing: Boolean, content: @Composable () -> Unit) {
    val p = LocalPalette.current; var open by remember { mutableStateOf(typing) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).testTag(tag).clickable(role = Role.Button) { open = !open }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = Type.bodyMedium, color = p.ink); Text(sub, style = Type.small, color = p.inkSoft) }
        Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = p.accent)
    }
    AnimatedVisibility(open) { Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) { content() } }
}

/** The way an existing choice is written, if what was typed is really that one. */
private fun known(x: String, all: List<String>) = all.firstOrNull { it.equals(x, ignoreCase = true) || t(it).equals(x, ignoreCase = true) }

/** Adds what was typed in "Something else" to the entry, and to the person's own choices if it's new. */
private fun Draft.addTyped(store: Store) {
    fun tidy(x: String) = x.trim().replaceFirstChar { it.uppercase() }
    val s = store.settings.value
    if (trigger.isNotBlank()) { val x = tidy(trigger); val k = known(x, Choices.triggers.flatMap { it.second } + s.ownTriggers); if (k == null) store.updateSettings { it.copy(ownTriggers = it.ownTriggers + x) }; (k ?: x).let { if (it !in triggers) triggers.add(it) }; trigger = ""; touched = true }
    if (trying.isNotBlank()) { val x = tidy(trying); val k = known(x, Choices.tried + s.ownTried); if (k == null) store.updateSettings { it.copy(ownTried = it.ownTried + x) }; tried.putIfAbsent(k ?: x, 0); trying = ""; touched = true }
}

@Composable
private fun AddOwn(hint: String, tag: String, x: String, onType: (String) -> Unit, onAdd: () -> Unit) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field(x, { onType(it.take(40)) }, hint, Modifier.weight(1f), single = true, tag = tag); Spacer(Modifier.width(8.dp))
        val on = x.isNotBlank(); Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) p.accent else p.inset).testTag("${tag}_add").clickable(enabled = on, role = Role.Button) { onAdd() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, t("Add"), tint = if (on) readableOn(p.accent) else p.inkFaint) }
    }
}

/** Choosing a day or a time. Nothing in the future can be chosen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhenDialog(day: Boolean, start: Long, now: Long, onClose: () -> Unit, ahead: Boolean = false, onPick: (Long) -> Unit) {
    val p = LocalPalette.current
    val zone = ZoneId.systemDefault(); val at = Instant.ofEpochMilli(start).atZone(zone)
    val put = { d: LocalDate, h: LocalTime -> onPick(d.atTime(h).atZone(zone).toInstant().toEpochMilli().let { if (ahead) it else it.coerceAtMost(now) }) }
    if (day) {
        val last = localDate(now)
        val st = rememberDatePickerState(at.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(), selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(last) || ahead
            override fun isSelectableYear(year: Int) = year <= last.year + if (ahead) 3 else 0
        })
        DatePickerDialog(onClose, confirmButton = { TextButtonCalm(t("OK"), color = p.accent) { st.selectedDateMillis?.let { put(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), at.toLocalTime()) } ?: onClose() } }, dismissButton = { TextButtonCalm(t("Cancel"), onClick = onClose) }) { DatePicker(st) }
    } else {
        val st = rememberTimePickerState(at.hour, at.minute, true)
        AlertDialog(onClose, containerColor = p.surface, text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(st) } },
            confirmButton = { TextButtonCalm(t("OK"), color = p.accent) { put(at.toLocalDate(), LocalTime.of(st.hour, st.minute)) } }, dismissButton = { TextButtonCalm(t("Cancel"), onClick = onClose) })
    }
}
