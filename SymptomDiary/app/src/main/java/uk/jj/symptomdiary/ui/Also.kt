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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import java.time.LocalDate

/** Everything kept for the person on screen, and nobody else. */
class Mine(val me: Person, val many: Boolean, val logs: List<Log>, val good: List<GoodDay>, val meds: List<Med>, val doses: List<Dose>, val readings: List<Reading>, val checkIns: List<CheckIn>, val flow: List<Flow>)

@Composable
fun rememberMine(store: Store): Mine {
    val s by store.settings.collectAsState(); val people by store.people.collectAsState()
    val logs by store.logs.collectAsState(); val good by store.goodDays.collectAsState(); val meds by store.meds.collectAsState(); val doses by store.doses.collectAsState()
    val readings by store.readings.collectAsState(); val checks by store.checkIns.collectAsState(); val flow by store.flow.collectAsState()
    return remember(s.active, people, logs, good, meds, doses, readings, checks, flow) {
        val me = people.firstOrNull { it.id == s.active } ?: people.first(); val id = me.id
        Mine(me, people.size > 1, logs.filter { it.person == id }, good.filter { it.person == id }, meds.filter { it.person == id }, doses.filter { it.person == id }, readings.filter { it.person == id }, checks.filter { it.person == id }, flow.filter { it.person == id })
    }
}

/** Now, a little while ago, or a chosen day and time. */
@Composable
fun WhenRow(at: Long, opened: Long, onAt: (Long) -> Unit) {
    val p = LocalPalette.current
    var picking by remember { mutableStateOf("") }
    Text(Dates.relative(localDate(at), localDate(opened)) + ", " + Dates.time(at), style = Type.heading, color = p.ink); Gap(12.dp)
    ChipFlow {
        listOf(0L to "Now", 15L to "15 min ago", 60L to "1 hour ago", 180L to "3 hours ago").forEach { (m, w) -> SelectChip(t(w), at == opened - m * 60_000, tint = p.accent) { onAt(opened - m * 60_000) } }
        SelectChip(t("Choose the day"), false) { picking = "day" }; SelectChip(t("Choose the time"), false) { picking = "time" }
    }
    if (picking.isNotEmpty() && !LocalLocked.current) WhenDialog(picking == "day", at, opened, { picking = "" }) { onAt(it); picking = "" }
}

/* ---------------- Medicines ---------------- */

@Composable
fun MedicinesScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val mine = rememberMine(store); val meds = mine.meds.filter { !it.gone }
    val kept = LocalDraft.current
    var adding by rememberDraft("adding") { mutableStateOf(false) }
    var dose by rememberDraft("dose") { mutableStateOf<Dose?>(null) }
    var gone by remember { mutableStateOf<Med?>(null) }
    val now = seenNow(platform)
    // A form that's been closed or saved starts empty the next time.
    fun shut() { adding = false; dose = null; kept?.forget("med_"); kept?.forget("dose_") }
    if (adding) { MedForm({ shut() }) { n, u -> val m = store.addMed(n, u); shut(); dose = Dose(0, m.id, platform.now(), m.usual, person = mine.me.id) }; return }
    dose?.let { d -> DoseForm(d, store.meds.value.firstOrNull { it.id == d.med }?.name ?: "", platform, onClose = { shut() }, onDelete = if (d.id != 0L) ({ store.deleteDose(d.id); shut() }) else null) { x -> store.saveDose(if (x.id == 0L) x.copy(id = store.nextId()) else x); shut(); platform.toast(t("Saved")) }; return }
    Unsaved(false)
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Medicines"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (meds.isEmpty()) EmptyState(t("What do you take?"), t("Add a tablet, cream, inhaler or anything else. Then log it in two taps and note whether it helped."))
            else {
                Text(t("Tap one when you take it."), style = Type.body, color = p.inkSoft); Gap(14.dp)
                meds.forEach { m ->
                    val last = mine.doses.firstOrNull { it.med == m.id }
                    CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("med_${m.name}"), onClick = { dose = Dose(0, m.id, platform.now(), m.usual, person = mine.me.id) }, padding = PaddingValues(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBubble(Icons.Outlined.Medication, 44.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) { Text(m.name, style = Type.bodyMedium, color = p.ink); Text(listOf(m.usual, if (last == null) t("Not logged yet") else t("Last taken %s", ago(last.time, now).small() + ", " + Dates.time(last.time))).filter { it.isNotBlank() }.joinToString(" · "), style = Type.small, color = p.inkSoft) }
                            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { gone = m }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, t("Remove %s", m.name), tint = p.inkSoft, modifier = Modifier.size(20.dp)) }
                        }
                    }
                }
            }
            if (mine.doses.isNotEmpty()) {
                SectionLabel(t("Lately"))
                mine.doses.take(30).forEach { d -> DoseRow(d, mine.meds.firstOrNull { it.id == d.med }?.name ?: t("Removed medicine"), now) { dose = d }; Gap(8.dp) }
            }
            Gap(14.dp); Text(t("The app keeps a record of what you took. It never suggests a dose: follow the label, your doctor or your pharmacist."), style = Type.small, color = p.inkSoft); Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add a medicine"), Modifier.fillMaxWidth().testTag("add_med"), icon = Icons.Outlined.Add) { adding = true } }
    }
    gone?.let { m -> Ask(t("Remove %s?", m.name), t("It leaves your list. What you've already logged stays in your diary."), t("Remove"), danger = true, onNo = { gone = null }) { store.saveMed(m.copy(gone = true)); gone = null } }
}

@Composable
fun DoseRow(d: Dose, name: String, now: Long, day: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Outlined.Medication, 42.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = Type.bodyMedium, color = p.ink)
                Text(listOf(if (day) ago(d.time, now) + ", " + Dates.time(d.time) else Dates.time(d.time), d.amount, when (d.helped) { 1 -> t("Didn't help"); 2 -> t("Helped a little"); 3 -> t("Helped a lot"); else -> "" }).filter { it.isNotBlank() }.joinToString(" · "), style = Type.small, color = p.inkSoft)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint)
        }
    }
}

@Composable
private fun MedForm(onClose: () -> Unit, onAdd: (String, String) -> Unit) {
    val p = LocalPalette.current
    var name by rememberDraft("med_name") { mutableStateOf("") }; var usual by rememberDraft("med_usual") { mutableStateOf("") }
    val dirty = name.isNotBlank() || usual.isNotBlank(); Unsaved(dirty); val close = leaving(dirty, onClose)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(t("Add a medicine"), onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(8.dp); Text(t("Name"), style = Type.bodyMedium, color = p.ink); Gap(8.dp); Field(name, { name = it.take(60) }, t("As you'd say it"), single = true, tag = "med_name"); Gap(20.dp)
            Text(t("What you usually take"), style = Type.bodyMedium, color = p.ink); Gap(8.dp); Field(usual, { usual = it.take(60) }, t("Optional, such as 2 tablets"), single = true, tag = "med_usual"); Gap(8.dp)
            Text(t("Copy this from your label or prescription. It's filled in for you each time, and you can change it."), style = Type.small, color = p.inkSoft)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add"), Modifier.fillMaxWidth().testTag("med_add"), enabled = name.isNotBlank()) { onAdd(name, usual) } }
    }
}

/** Logging or changing one dose. */
@Composable
fun DoseForm(d: Dose, name: String, platform: Platform, onClose: () -> Unit, onDelete: (() -> Unit)?, onSave: (Dose) -> Unit) {
    val p = LocalPalette.current
    val moment = rememberMoment(platform, "dose_", d.time.takeIf { d.id != 0L })
    var amount by rememberDraft("dose_amount") { mutableStateOf(d.amount) }; var helped by rememberDraft("dose_helped") { mutableIntStateOf(d.helped) }; var ask by remember { mutableStateOf(false) }
    val dirty = moment.chosen || amount != d.amount || helped != d.helped; moment.Follow(platform, dirty); Unsaved(dirty); val close = leaving(dirty, onClose)
    Column(Modifier.fillMaxSize().background(p.bg).imePadding()) {
        TopBar(name, onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel(t("When did you take it?")); CalmCard(Modifier.fillMaxWidth()) { WhenRow(moment.at, moment.opened) { moment.choose(it) } }
            SectionLabel(t("How much?")); Field(amount, { amount = it.take(60) }, t("Optional, such as 2 tablets"), single = true, tag = "dose_amount")
            SectionLabel(t("Did it help?")); CalmCard(Modifier.fillMaxWidth()) { HelpChips(helped) { helped = if (helped == it) 0 else it }; Gap(10.dp); Text(t("Too early to say? Leave it. Today will ask you later."), style = Type.small, color = p.inkSoft) }
            if (onDelete != null) { Gap(20.dp); SecondaryButton(t("Delete"), Modifier.fillMaxWidth(), icon = Icons.Outlined.DeleteOutline) { ask = true } }
            Gap(24.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(t("Save"), Modifier.fillMaxWidth().testTag("dose_save")) { onSave(d.copy(time = moment.last(platform.now()), amount = amount.trim(), helped = helped)) } }
    }
    if (ask && onDelete != null) Ask(t("Delete this entry?"), t("It will be removed from your diary for good."), t("Delete"), t("Keep it"), danger = true, onNo = { ask = false }) { ask = false; onDelete() }
}

@Composable
fun HelpChips(helped: Int, onPick: (Int) -> Unit) = ChipFlow { listOf(1 to "No", 2 to "A little", 3 to "A lot", 4 to "Not for a symptom").forEach { (v, w) -> SelectChip(t(w), helped == v, Modifier.testTag("helped_$v"), tint = LocalPalette.current.accent) { onPick(v) } } }

/* ---------------- Readings ---------------- */

private fun readingIcon(id: String): ImageVector = when (id) { "temp" -> Icons.Outlined.Thermostat; "bp" -> Icons.Outlined.Speed; "pulse" -> Icons.Outlined.MonitorHeart; "oxygen" -> Icons.Outlined.BubbleChart; "glucose" -> Icons.Outlined.WaterDrop; "peakflow" -> Icons.Outlined.Air; "weight" -> Icons.Outlined.MonitorWeight; else -> Icons.Outlined.Waves }

@Composable
fun ReadingsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState(); val mine = rememberMine(store); val now = seenNow(platform)
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Readings"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Readings.all.filter { it.id in s.readings }.forEach { k ->
                val last = mine.readings.firstOrNull { it.kind == k.id }
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("reading_${k.id}"), onClick = { nav.go(Route.ReadingOf(k.id)) }, padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(readingIcon(k.id), 44.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                        NameAndValue(Modifier.weight(1f), 12.dp, { Column { Text(t(k.english), style = Type.bodyMedium, color = p.ink); Text(if (last == null) t("Not logged yet") else ago(last.time, now), style = Type.small, color = p.inkSoft) } }) {
                            if (last != null) Text(Readings.text(last, s), style = Type.heading, color = p.ink) else Icon(Icons.Outlined.Add, null, tint = p.accent)
                        }
                    }
                }
            }
            if (platform.hasPressure() || store.air.value.isNotEmpty()) { SectionLabel(t("Air pressure")); AirCard(store, s, now) }
            SectionLabel(t("Show these"))
            CalmCard(Modifier.fillMaxWidth()) {
                ChipFlow { Readings.all.forEach { k -> SelectChip(t(k.english), k.id in s.readings, Modifier.testTag("show_${k.id}"), tint = p.accent) { store.updateSettings { it.copy(readings = if (k.id in it.readings) it.readings - k.id else it.readings + k.id) } } } }
                Gap(12.dp); Text(t("Hiding one keeps what you've already logged."), style = Type.small, color = p.inkSoft)
            }
            Gap(14.dp); Text(t("The app keeps your readings. It doesn't judge them. If one worries you, or you feel unwell, get medical advice."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}

/** What the phone's own sensor has seen. Only read while the app is open, so gaps are normal. */
@Composable
private fun AirCard(store: Store, s: Settings, now: Long) {
    val p = LocalPalette.current; val air by store.air.collectAsState()
    CalmCard(Modifier.fillMaxWidth()) {
        Row(Modifier.clip(RoundedCornerShape(14.dp)).toggleable(s.air, role = Role.Switch) { v -> store.updateSettings { it.copy(air = v) } }, verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(t("Keep air pressure"), style = Type.bodyMedium, color = p.ink); Text(t("Read by your phone, with no internet"), style = Type.small, color = p.inkSoft) }; CalmSwitch(s.air) }
        val recent = air.filter { it.time > now - 14 * DAY_MS }
        if (recent.isNotEmpty()) {
            Gap(14.dp); val last = recent.last()
            Text("${Math.round(last.hpa)} hPa", style = Type.title, color = p.ink)
            recent.firstOrNull { last.time - it.time in 20 * HOUR_MS..28 * HOUR_MS }?.let { b -> val d = Math.round(last.hpa - b.hpa); Text(if (d == 0) t("About the same as this time yesterday") else if (d > 0) t("Up %d since this time yesterday", d) else t("Down %d since this time yesterday", -d), style = Type.small, color = p.inkSoft) }
            if (recent.size > 1) { Gap(10.dp); Trail(recent.map { it.time to it.hpa.toDouble() }, now - 14 * DAY_MS, now, Modifier.fillMaxWidth().height(100.dp)) { "${Math.round(it)}" } }
        }
        Gap(10.dp); Text(t("Some people feel that the weather affects their headaches or joints. This is read when you open the app, so there will be gaps. Going up a hill or taking a flight changes it too."), style = Type.small, color = p.inkSoft)
    }
}

/**
 * Points through time joined by a line. The highest and lowest are marked at the side and the first and last day
 * underneath, so the shape can be read. No shaded "good" zone: the app doesn't judge.
 */
@Composable
fun Trail(points: List<Pair<Long, Double>>, from: Long, to: Long, modifier: Modifier, second: List<Pair<Long, Double>> = emptyList(), label: (Double) -> String) {
    val p = LocalPalette.current
    val all = points + second; if (all.isEmpty()) return
    val lo = all.minOf { it.second }; val hi = all.maxOf { it.second }; val pad = ((hi - lo) * 0.06).coerceAtLeast(hi * 0.002 + 0.05)
    val ink = androidx.compose.ui.text.rememberTextMeasurer(); val small = Type.small.copy(color = p.inkSoft)
    val top = ink.measure(label(hi), small); val low = ink.measure(label(lo), small); val flat = label(hi) == label(lo)
    Column {
        Canvas(modifier.semantics { contentDescription = points.takeLast(12).joinToString { Dates.short(localDate(it.first)) + ": " + label(it.second) } }) {
            val m = 7.dp.toPx(); val left = maxOf(top.size.width, low.size.width) + 12.dp.toPx(); val edge = top.size.height / 2f
            fun y(v: Double) = size.height - edge - (size.height - 2 * edge) * ((v - lo + pad) / (hi - lo + 2 * pad)).toFloat()
            fun at(q: Pair<Long, Double>) = Offset(left + m + (size.width - left - 2 * m) * ((q.first - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f), y(q.second))
            (if (flat) listOf(hi to top) else listOf(hi to top, lo to low)).forEach { (v, l) -> drawLine(p.line, Offset(left, y(v)), Offset(size.width, y(v)), 1.dp.toPx()); drawText(l, topLeft = Offset(0f, y(v) - l.size.height / 2f)) }
            listOf(points to p.accent, second to p.mid).forEach { (l, c) ->
                val o = l.sortedBy { it.first }.map { at(it) }
                if (o.size > 1) drawPath(smooth(o), c, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                if (o.size <= 40) o.forEach { drawCircle(p.surface, 5.dp.toPx(), it); drawCircle(c, 3.4.dp.toPx(), it) }
            }
        }
        Gap(4.dp); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(Dates.short(localDate(from)), style = small); Text(Dates.short(localDate(to)), style = small) }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, unit: String, tag: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Column(modifier) {
        Text(label, style = Type.small, color = p.inkSoft); Gap(6.dp)
        OutlinedTextField(value, { onChange(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)) }, Modifier.fillMaxWidth().testTag(tag), singleLine = true, shape = RoundedCornerShape(20.dp), textStyle = Type.title.copy(color = p.ink),
            suffix = { Text(unit, style = Type.small, color = p.inkSoft) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface))
    }
}

@Composable
fun ReadingScreen(store: Store, platform: Platform, nav: Nav, kind: String) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState(); val mine = rememberMine(store); val k = Readings.find(kind)
    val moment = rememberMoment(platform, "", null); val opened = moment.opened
    var a by rememberDraft("a") { mutableStateOf("") }; var b by rememberDraft("b") { mutableStateOf("") }
    val dirty = a.isNotBlank() || b.isNotBlank(); moment.Follow(platform, dirty); Unsaved(dirty); val close = leaving(dirty) { nav.back() }
    var bad by remember { mutableStateOf<String?>(null) }; var gone by remember { mutableStateOf<Reading?>(null) }
    val list = mine.readings.filter { it.kind == kind }; val stones = k.id == "weight" && s.stones
    fun save() {
        val x = Readings.number(a); val y = Readings.number(b)
        val kept = when { x == null -> null; stones -> Readings.keep(k, x * 14 + (y ?: 0.0), s); else -> Readings.keep(k, x, s) }
        bad = when {
            kept == null -> t("Type the number first.")
            k.id == "bp" && y == null -> t("Blood pressure needs both numbers.")
            !Readings.plausible(k, kept) || k.id == "bp" && !Readings.plausible(k, y!!) -> t("That doesn't look right. Please check it.")
            k.id == "bp" && y!! >= x!! -> t("The first number should be the higher one.")
            stones && (y ?: 0.0) >= 14 -> t("Pounds should be under 14.")
            else -> { store.saveReading(Reading(store.nextId(), kind, moment.last(platform.now()), kept, if (k.id == "bp") y else null, person = mine.me.id)); a = ""; b = ""; moment.again(platform.now()); platform.toast(t("Saved")); null }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(t(k.english), onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        k.id == "bp" -> { NumberField(a, { a = it; bad = null }, t("Higher number"), "", "read_a", Modifier.weight(1f)); NumberField(b, { b = it; bad = null }, t("Lower number"), "", "read_b", Modifier.weight(1f)) }
                        stones -> { NumberField(a, { a = it; bad = null }, t("Stones"), "st", "read_a", Modifier.weight(1f)); NumberField(b, { b = it; bad = null }, t("Pounds"), "lb", "read_b", Modifier.weight(1f)) }
                        else -> NumberField(a, { a = it; bad = null }, t("Your reading"), Readings.unit(k, s), "read_a", Modifier.weight(1f))
                    }
                }
                bad?.let { Gap(8.dp); Text(it, style = Type.small, color = p.danger) }
                val units = when (k.id) { "temp" -> listOf("°C", "°F"); "glucose" -> listOf("mmol/L", "mg/dL"); "weight" -> listOf("kg", "st lb"); else -> null }
                if (units != null) { Gap(12.dp); Segmented(units, if (when (k.id) { "temp" -> s.fahrenheit; "glucose" -> s.mgdl; else -> s.stones }) 1 else 0) { i -> a = ""; b = ""; store.updateSettings { st -> when (k.id) { "temp" -> st.copy(fahrenheit = i == 1); "glucose" -> st.copy(mgdl = i == 1); else -> st.copy(stones = i == 1) } } } }
                Gap(16.dp); WhenRow(moment.at, opened) { moment.choose(it) }; Gap(16.dp)
                PrimaryButton(t("Save"), Modifier.fillMaxWidth().testTag("read_save")) { save() }
            }
            if (list.size > 1) { SectionLabel(t("So far")); CalmCard(Modifier.fillMaxWidth()) { val l = list.take(60); Trail(l.map { it.time to Readings.show(k, it.a, s) }, l.last().time, l.first().time, Modifier.fillMaxWidth().height(130.dp), if (k.id == "bp") l.mapNotNull { r -> r.b?.let { r.time to it } } else emptyList()) { v -> Readings.label(k, v, s) } } }
            if (list.isNotEmpty()) {
                SectionLabel(t("Logged"))
                CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) { list.take(60).forEach { r -> Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(Readings.text(r, s), style = Type.bodyMedium, color = p.ink); Text(Dates.relative(localDate(r.time), localDate(opened)) + ", " + Dates.time(r.time), style = Type.small, color = p.inkSoft) }; Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { gone = r }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.DeleteOutline, t("Delete"), tint = p.inkSoft, modifier = Modifier.size(20.dp)) } } } }
            }
            Gap(28.dp)
        }
    }
    gone?.let { r -> Ask(t("Delete this reading?"), Readings.text(r, s), t("Delete"), t("Keep it"), danger = true, onNo = { gone = null }) { store.deleteReading(r.id); gone = null } }
}

/* ---------------- Evening check-in ---------------- */

@Composable
fun CheckInScreen(store: Store, platform: Platform, nav: Nav, start: Long) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState(); val mine = rememberMine(store); val today = epochDay(seenNow(platform))
    var day by rememberDraft("day") { mutableLongStateOf(start) }
    val had = mine.checkIns.firstOrNull { it.day == day }
    var overall by rememberDraft("overall$day") { mutableIntStateOf(had?.overall ?: 0) }; val f = rememberDraft("factors$day") { mutableStateMapOf<String, Int>().apply { had?.factors?.let { putAll(it) } } }; var note by rememberDraft("note$day") { mutableStateOf(had?.note ?: "") }
    val none = !(day == today && mine.logs.any { it.ongoing }) && remember(mine.logs, day) { day !in Stats.peaks(mine.logs, emptyList(), platform.now()) }; val clear = mine.good.any { it.day == day }
    fun filled() = CheckIn(day, overall, f.toMap(), note.trim(), mine.me.id).takeIf { it != (had ?: CheckIn(day, person = mine.me.id)) }
    fun keep() { filled()?.let { store.saveCheckIn(it) } }
    Unsaved(filled() != null)
    // Leaving keeps what's been filled in, however it's done.
    // The note is looked at once, on the way out, however it was saved.
    var looked by rememberDraft("looked$day") { mutableStateOf(had?.note ?: "") }
    fun worrying(): Boolean { val w = note != looked && CrisisPhrases.matches(note); looked = note; return w }
    fun leave() { val worry = worrying(); keep(); nav.back(); if (worry) nav.support = true }
    KeepTyped { keep() }
    OnBack(!nav.support && nav.urgent == null) { leave() }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(t("How was the day?"), onBack = { leave() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Segmented(listOf(t("Yesterday"), t("Today")), if (day == today) 1 else 0) { i -> val worry = worrying(); keep(); day = today - 1 + i; if (worry) nav.support = true }; Gap(18.dp)
            CalmCard(Modifier.fillMaxWidth()) {
                Text(t("Overall"), style = Type.heading, color = p.ink); Gap(12.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { v -> val on = overall == v; val c = p.level(10 - v * 2)
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) c else p.inset).border(2.dp, if (on) p.ink else Color.Transparent, RoundedCornerShape(18.dp)).testTag("overall_$v").selectable(on, role = Role.RadioButton) { overall = if (on) 0 else v }.semantics { contentDescription = t(Factors.days[v - 1]) }.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { DayWave(v, if (on) readableOn(c) else p.inkSoft) } }
                }
                Gap(10.dp); Text(if (overall == 0) t("From very hard to very good") else t(Factors.days[overall - 1]), style = if (overall == 0) Type.small else Type.bodyMedium, color = if (overall == 0) p.inkSoft else p.ink)
            }
            if (none || clear) { Gap(12.dp); SecondaryButton(if (clear) t("No symptoms that day") else if (day == today) t("I've had no symptoms today") else t("I had no symptoms yesterday"), Modifier.fillMaxWidth().testTag("checkin_good"), icon = if (clear) Icons.Filled.CheckCircle else Icons.Outlined.WbSunny) { store.setGoodDay(day, !clear, mine.me.id) } }
            if (s.factors.isNotEmpty()) {
                SectionLabel(t("What the day held"))
                CalmCard(Modifier.fillMaxWidth()) { Factors.all.filter { it.id in s.factors }.forEachIndexed { i, x -> if (i > 0) Gap(18.dp); Text(t(x.ask), style = Type.bodyMedium, color = p.ink); Gap(8.dp); Choice3(x.answers.map { t(it) }, (f[x.id] ?: 0) - 1, x.id) { v -> if (f[x.id] == v + 1) f.remove(x.id) else f[x.id] = v + 1 } } }
            }
            SectionLabel(t("Anything to remember?")); Field(note, { note = it.take(2000) }, t("Your own words"), minHeight = 96.dp, tag = "checkin_note")
            Gap(10.dp); TextButtonCalm(t("Choose what this asks"), color = p.accent) { val worry = worrying(); keep(); nav.go(Route.Factors); if (worry) nav.support = true }; Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(t("Save"), Modifier.fillMaxWidth().testTag("checkin_save")) { leave() } }
    }
}

/** Three choices, none of them chosen to begin with. Tapping the chosen one clears it. */
@Composable
private fun Choice3(options: List<String>, chosen: Int, tag: String, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEachIndexed { i, o -> val on = i == chosen
        Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 46.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.accent else p.inset).testTag("${tag}_$i").clickable(role = Role.RadioButton) { onPick(i) }.semantics { stateDescriptionOf(on) }.padding(horizontal = 6.dp, vertical = 8.dp), contentAlignment = Alignment.Center) { ButtonText(o, Type.smallMedium, if (on) readableOn(p.accent) else p.ink) } } }
}
private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.stateDescriptionOf(on: Boolean) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }

/** A small wave: choppy for a hard day, level for a good one. */
@Composable
private fun DayWave(v: Int, c: Color) = Canvas(Modifier.size(34.dp, 24.dp)) {
    val amp = size.height * (0.42f - 0.085f * (v - 1)); val turns = 3.2f - 0.55f * (v - 1)
    val path = androidx.compose.ui.graphics.Path(); for (i in 0..40) { val u = i / 40f; val y = size.height / 2 + amp * kotlin.math.sin(u * turns * 2 * Math.PI.toFloat()); if (i == 0) path.moveTo(0f, y) else path.lineTo(size.width * u, y) }
    drawPath(path, c, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

@Composable
fun FactorsScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current; val s by store.settings.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Evening check-in"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) { SwitchRow(Icons.Outlined.NightsStay, t("Offer it on Today"), t("From 5 in the evening, until it's done"), s.checkIn) { v -> store.updateSettings { it.copy(checkIn = v) } } }
            SectionLabel(t("Ask me about")); CalmCard(Modifier.fillMaxWidth()) { ChipFlow { Factors.all.forEach { x -> SelectChip(t(x.ask), x.id in s.factors, tint = p.accent) { store.updateSettings { it.copy(factors = if (x.id in it.factors) it.factors - x.id else it.factors + x.id) } } } } }
            Gap(12.dp); Text(t("Fewer questions are easier to keep up. Pick only what you think matters."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}

/* ---------------- Cycle ---------------- */

@Composable
fun CycleScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val mine = rememberMine(store); val today = localDate(seenNow(platform))
    var month by remember { mutableStateOf(today.withDayOfMonth(1)) }; var chosen by remember { mutableStateOf(today) }
    val flow = mine.flow.associate { it.day to it.amount }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Cycle"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (!mine.me.cycle) { EmptyState(t("Track your cycle"), t("Mark the days you bleed and see which day of your cycle you're on, beside everything else you log.")); PrimaryButton(t("Turn on"), Modifier.fillMaxWidth().testTag("cycle_on")) { store.updateMe { it.copy(cycle = true) } }; return@Column }
            val dayNo = Cycle.day(mine.flow, today.toEpochDay()); val usual = Cycle.usual(mine.flow)
            CalmCard(Modifier.fillMaxWidth()) {
                Text(if (dayNo != null) t("Day %d", dayNo) else t("No period marked yet"), style = Type.display, color = p.ink)
                Text(when { dayNo == null -> t("Mark the first day of your last period below."); usual != null -> t("Your cycles are usually about %d days", usual); else -> t("Your usual length will show after three cycles.") }, style = Type.body, color = p.inkSoft)
            }
            Gap(14.dp)
            CalmCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Outlined.ChevronLeft, t("Month before"), tint = p.ink) }
                    Text(Dates.written(month, "LLLL yyyy").replaceFirstChar { it.titlecase(I18n.locale) }, style = Type.heading, color = p.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    val next = month.plusMonths(1) <= today; androidx.compose.material3.IconButton(onClick = { month = month.plusMonths(1) }, enabled = next) { Icon(Icons.Outlined.ChevronRight, t("Month after"), tint = if (next) p.ink else p.line) }
                }
                Row(Modifier.fillMaxWidth()) { (0L..6L).forEach { Text(Dates.letter(LocalDate.of(2024, 1, 1).plusDays(it)), style = Type.small, color = p.inkFaint, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
                val lead = month.dayOfWeek.value - 1
                (0 until (lead + month.lengthOfMonth() + 6) / 7).forEach { w -> Row(Modifier.fillMaxWidth()) { (0..6).forEach { c -> val n = w * 7 + c - lead + 1
                    if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).aspectRatio(1f)) else { val d = month.withDayOfMonth(n); val a = flow[d.toEpochDay()] ?: 0; val open = d <= today; val on = d == chosen; val bg = if (a > 0) p.level(1 + a * 2) else Color.Transparent
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(CircleShape).background(bg).border(if (on) 2.dp else 1.dp, if (on) p.ink else if (d == today) p.accent else Color.Transparent, CircleShape).testTag("cal_${d}").clickable(enabled = open) { chosen = d }.semantics { contentDescription = Dates.day(d) + if (a > 0) ", " + t(FLOWS[a]) else "" }, contentAlignment = Alignment.Center) { Text("$n", style = Type.smallMedium, color = if (a > 0) readableOn(bg) else if (open) p.ink else p.inkFaint.copy(alpha = 0.5f)) } } } } }
            }
            Gap(14.dp)
            CalmCard(Modifier.fillMaxWidth()) { Text(Dates.relative(chosen, today), style = Type.heading, color = p.ink); Gap(10.dp); ChipFlow { FLOWS.forEachIndexed { i, w -> SelectChip(t(w), (flow[chosen.toEpochDay()] ?: 0) == i, Modifier.testTag("flow_$i"), tint = p.accent) { store.setFlow(chosen.toEpochDay(), i) } } } }
            val len = Cycle.lengths(mine.flow).take(6)
            if (len.isNotEmpty()) { SectionLabel(t("Last cycles")); CalmCard(Modifier.fillMaxWidth()) { len.forEach { n -> Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Bar(n / 45f, p.accent, Modifier.weight(1f)); Text(tn(n, "%d day", "%d days"), style = Type.bodyMedium, color = p.ink, textAlign = TextAlign.End, modifier = Modifier.width(84.dp)) } } } }
            Gap(14.dp); Text(t("This looks back only. It doesn't predict fertile days or your next period, and it isn't contraception."), style = Type.small, color = p.inkSoft)
            Gap(10.dp); TextButtonCalm(t("Turn off cycle tracking")) { store.updateMe { it.copy(cycle = false) } }; Gap(24.dp)
        }
    }
}
val FLOWS = listOf("None", "Spotting", "Light", "Medium", "Heavy")

/* ---------------- People ---------------- */

val FaceColours = listOf(Color(0xFF8A4470), Color(0xFFC4663B), Color(0xFF4F7A5F), Color(0xFF4C6A92), Color(0xFFB04D68), Color(0xFF7A6A2F))

@Composable
fun Face(who: Person, size: androidx.compose.ui.unit.Dp = 44.dp) { val c = FaceColours[who.colour.coerceIn(0, FaceColours.lastIndex)]; Box(Modifier.size(size).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { val n = who.name.trim(); if (n.isEmpty()) Icon(Icons.Outlined.Person, null, tint = readableOn(c), modifier = Modifier.size(size * 0.5f)) else Text(n.take(1).uppercase(I18n.locale), style = Type.heading.copy(fontSize = Type.heading.fontSize * (size.value / 46f).coerceAtMost(1.2f)), color = readableOn(c)) } }

fun Person.shown(): String = name.ifBlank { if (id == 1L) t("Me") else t("No name") }

@Composable
fun PeopleScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    val people by store.people.collectAsState(); val s by store.settings.collectAsState()
    // Whose page is open: null for none, 0 for someone new.
    val kept = LocalDraft.current; var editing by rememberDraft("editing") { mutableStateOf<Long?>(null) }; var gone by remember { mutableStateOf<Person?>(null) }
    fun shut() { editing = null; kept?.forget("person_") }
    editing?.let { id -> if (id == 0L) Person(0, colour = people.size % FaceColours.size) else people.firstOrNull { it.id == id } }?.let { e -> PersonForm(e, { shut() }, if (e.id > 1 && people.any { it.id == e.id }) ({ gone = e }) else null) { x -> val made = if (x.id == 0L) x.copy(id = store.nextId()) else x; store.savePerson(made); if (made.id == 1L) store.updateSettings { it.copy(name = made.name) }; if (x.id == 0L) { store.updateSettings { it.copy(active = made.id) }; shut(); nav.home() } else shut() }
        gone?.let { g -> Ask(t("Remove %s?", g.shown()), t("Everything kept for them will be deleted from this phone: entries, photos, medicines and readings. This can't be undone."), t("Remove"), danger = true, onNo = { gone = null }) { store.deletePerson(g.id); gone = null; shut() } }; return }
    Unsaved(false)
    Column(Modifier.fillMaxSize()) {
        TopBar(t("People"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(t("Keep a separate diary for a child, a parent or anyone you look after."), style = Type.body, color = p.inkSoft); Gap(14.dp)
            people.forEach { x -> val on = x.id == s.active
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("person_${x.name}"), onClick = { store.updateSettings { it.copy(active = x.id) }; nav.home() }, border = if (on) p.accent else null, padding = PaddingValues(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Face(x); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(x.shown(), style = Type.bodyMedium, color = p.ink); if (on) Text(t("On screen now"), style = Type.small, color = p.accent) }; Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { editing = x.id }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Edit, t("Change %s", x.shown()), tint = p.inkSoft, modifier = Modifier.size(20.dp)) } }
                } }
            Gap(10.dp); Text(t("Anyone who can open the app can see every diary in it."), style = Type.small, color = p.inkSoft); Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add someone"), Modifier.fillMaxWidth().testTag("add_person"), icon = Icons.Outlined.PersonAdd) { editing = 0L } }
    }
}

@Composable
private fun PersonForm(e: Person, onClose: () -> Unit, onDelete: (() -> Unit)?, onSave: (Person) -> Unit) {
    val p = LocalPalette.current; var name by rememberDraft("person_name") { mutableStateOf(e.name) }; var c by rememberDraft("person_colour") { mutableIntStateOf(e.colour) }
    val dirty = name != e.name || c != e.colour; Unsaved(dirty); val close = leaving(dirty, onClose)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (e.id == 0L) t("Add someone") else t("Change"), onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(10.dp); Face(e.copy(name = name, colour = c), 88.dp); Gap(20.dp); Field(name, { name = it.take(24) }, t("Name"), single = true, tag = "person_name"); Gap(20.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { FaceColours.forEachIndexed { i, x -> Box(Modifier.size(48.dp).clip(CircleShape).background(x).border(3.dp, if (i == c) p.ink else Color.Transparent, CircleShape).selectable(i == c, role = Role.RadioButton) { c = i }.semantics { contentDescription = t("Colour %d", i + 1) }, contentAlignment = Alignment.Center) { if (i == c) Icon(Icons.Outlined.Check, null, tint = readableOn(x)) } } }
            if (onDelete != null) { Gap(28.dp); TextButtonCalm(t("Remove from this phone"), color = p.danger, onClick = onDelete) }
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Save"), Modifier.fillMaxWidth().testTag("person_save"), enabled = name.isNotBlank() || e.id == 1L) { onSave(e.copy(name = name.trim(), colour = c)) } }
    }
}
