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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

/** Anything that can appear in the diary. */
sealed interface Item { val time: Long; val key: String }
data class LogItem(val l: Log) : Item { override val time get() = l.time; override val key get() = "l${l.id}" }
data class DoseItem(val d: Dose) : Item { override val time get() = d.time; override val key get() = "m${d.id}" }
data class ReadItem(val r: Reading) : Item { override val time get() = r.time; override val key get() = "r${r.id}" }
/** Things about the whole day sit at the end of it. */
data class DayItem(val c: CheckIn?, val f: Flow?, val clear: Boolean, val day: Long) : Item { override val time get() = Long.MIN_VALUE; override val key get() = "d$day-${c != null}-${f != null}-$clear" }

fun allItems(m: Mine): Map<Long, List<Item>> {
    val out = HashMap<Long, MutableList<Item>>(); fun put(d: Long, i: Item) { out.getOrPut(d) { mutableListOf() } += i }
    m.logs.forEach { put(epochDay(it.time), LogItem(it)) }; m.doses.forEach { put(epochDay(it.time), DoseItem(it)) }; m.readings.forEach { put(epochDay(it.time), ReadItem(it)) }
    val sick = m.logs.map { epochDay(it.time) }.toSet()
    m.good.filter { it.day !in sick }.forEach { put(it.day, DayItem(null, null, true, it.day)) }; m.checkIns.forEach { put(it.day, DayItem(it, null, false, it.day)) }; if (m.me.cycle) m.flow.forEach { put(it.day, DayItem(null, it, false, it.day)) }
    return out.mapValues { (_, l) -> l.sortedByDescending { it.time } }
}
fun dayItems(m: Mine, day: Long): List<Item> = allItems(m)[day]?.filterNot { it is DayItem && it.clear } ?: emptyList()

@Composable
fun ItemRow(i: Item, m: Mine, custom: List<Custom>, s: Settings, now: Long, nav: Nav) {
    val p = LocalPalette.current
    when (i) {
        is LogItem -> LogRow(i.l, Library.get(i.l.symptom, custom, i.l.name).name, now, s.simpleScale) { nav.go(Route.Detail(i.l.id)) }
        is DoseItem -> DoseRow(i.d, m.meds.firstOrNull { it.id == i.d.med }?.name ?: t("Removed medicine"), now, day = false) { nav.go(Route.Medicines) }
        is ReadItem -> Small(Icons.Outlined.MonitorHeart, t(Readings.find(i.r.kind).english), Dates.time(i.r.time), Readings.text(i.r, s)) { nav.go(Route.ReadingOf(i.r.kind)) }
        is DayItem -> when {
            i.clear -> Small(Icons.Outlined.WbSunny, t("No symptoms"), null, null, null)
            i.f != null -> Small(Icons.Outlined.CalendarMonth, t("Period"), null, t(FLOWS[i.f.amount])) { nav.go(Route.Cycle) }
            else -> { val c = i.c!!; Small(Icons.Outlined.NightsStay, if (c.overall > 0) t("Overall: %s", t(Factors.days[c.overall - 1]).small()) else t("Check-in"), (c.factors.mapNotNull { (k, v) -> Factors.find(k)?.let { t(it.ask) + ": " + t(it.answers[(v - 1).coerceIn(0, 2)]).small() } } + c.note).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }, null, if (epochDay(now) - i.day <= 1) ({ nav.go(Route.CheckIn(i.day)) }) else null) }
        }
    }
}

@Composable
private fun Small(icon: ImageVector, title: String, sub: String?, value: String?, onClick: (() -> Unit)?) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(icon, 42.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); NameAndValue(Modifier.weight(1f), 10.dp, { Column { Text(title, style = Type.bodyMedium, color = p.ink); if (sub != null) Text(sub, style = Type.small, color = p.inkSoft) } }) { if (value != null) Text(value, style = Type.bodyMedium, color = p.ink) } } }
}

@Composable
fun DiaryScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val mine = rememberMine(store); val custom by store.custom.collectAsState()
    val now = seenNow(platform); val today = localDate(now)
    val top = remember(mine.logs) { Stats.top(mine.logs).take(8) }
    // A filter left over from someone else, or from a symptom since deleted, is dropped.
    val filter = nav.diaryFilter?.takeIf { f -> f.startsWith("#") || mine.logs.any { it.symptom == f } }
    val q = nav.diaryQuery.trim().lowercase()
    fun has(vararg x: String?) = q.isEmpty() || x.any { it != null && it.lowercase().contains(q) }
    val shown = remember(mine, filter, q, custom) { allItems(mine).mapValues { (_, l) -> l.filter { i -> when (i) {
        is LogItem -> (filter == null || i.l.symptom == filter) && has(Library.get(i.l.symptom, custom, i.l.name).name, i.l.note, i.l.areas.joinToString { Body.name(it) }, i.l.answers.values.flatten().joinToString { t(it) }, i.l.triggers.joinToString { t(it) }, i.l.tried.keys.joinToString { t(it) })
        is DoseItem -> (filter == null || filter == "#med") && has(mine.meds.firstOrNull { it.id == i.d.med }?.name, i.d.amount)
        is ReadItem -> (filter == null || filter == "#read") && has(t(Readings.find(i.r.kind).english))
        is DayItem -> filter == null && has(i.c?.note, if (i.clear) t("No symptoms") else null, i.f?.let { t("Period") })
    } } }.filterValues { it.isNotEmpty() } }
    val days = shown.keys.sortedDescending()
    Column(Modifier.fillMaxSize()) {
        TopBar(if (mine.many) t("%s's diary", mine.me.shown()) else t("Diary"), onBack = null) { androidx.compose.material3.IconButton(onClick = { nav.diarySearching = !nav.diarySearching; if (!nav.diarySearching) nav.diaryQuery = "" }) { Icon(if (nav.diarySearching) Icons.Outlined.Close else Icons.Outlined.Search, if (nav.diarySearching) t("Close search") else t("Search"), tint = p.ink) } }
        if (nav.diarySearching) { SearchBox(nav.diaryQuery, { nav.diaryQuery = it }, t("Symptoms, places and notes"), Modifier.padding(horizontal = 20.dp)); Gap(8.dp) }
        if (top.size > 1 || mine.doses.isNotEmpty() || mine.readings.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectChip(t("All"), filter == null, tint = p.accent) { nav.diaryFilter = null }
            if (mine.doses.isNotEmpty()) SelectChip(t("Medicines"), filter == "#med", tint = p.accent) { nav.diaryFilter = if (filter == "#med") null else "#med" }
            if (mine.readings.isNotEmpty()) SelectChip(t("Readings"), filter == "#read", tint = p.accent) { nav.diaryFilter = if (filter == "#read") null else "#read" }
            top.forEach { SelectChip(Library.get(it.symptom, custom, it.name).name, filter == it.symptom, tint = p.accent) { nav.diaryFilter = if (filter == it.symptom) null else it.symptom } }
        }
        if (days.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
            if (filter == null && q.isEmpty()) EmptyState(t("Your diary is ready"), t("Everything you log will be kept here, day by day.")) else EmptyState(t("Nothing matches"), t("Try another word or symptom."))
        } else LazyColumn(state = nav.diaryList, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
            days.forEach { d -> val list = shown.getValue(d)
                item(key = "day$d") { Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(Dates.relative(java.time.LocalDate.ofEpochDay(d), today), style = Type.heading, color = p.ink, modifier = Modifier.weight(1f)); val n = list.count { it !is DayItem || !it.clear }; if (n > 0) Text(tn(n, "%d entry", "%d entries"), style = Type.small, color = p.inkSoft) } }
                items(list, key = { it.key }) { ItemRow(it, mine, custom, s, now, nav); Gap(8.dp) }
            }
            item { Gap(24.dp) }
        }
    }
}

@Composable
fun DetailScreen(store: Store, platform: Platform, nav: Nav, id: Long) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val logs by store.logs.collectAsState()
    val custom by store.custom.collectAsState()
    val route = remember { nav.top }
    val l = logs.firstOrNull { it.id == id }
    var ask by remember { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Long?>(null) }
    if (l == null) { LaunchedEffect(Unit) { nav.backFrom(route) }; return }
    val sy = Library.get(l.symptom, custom, l.name); val now = platform.now()
    Column(Modifier.fillMaxSize()) {
        TopBar(Dates.relative(localDate(l.time), localDate(now)), onBack = { nav.back() }) { androidx.compose.material3.IconButton(onClick = { nav.go(Route.Rate(listOf(l.symptom), editId = l.id)) }) { Icon(Icons.Outlined.Edit, t("Change entry"), tint = p.ink) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LevelDisc(l.peak, 64.dp, s.simpleScale); Spacer(Modifier.width(16.dp))
                    Column { Text(sy.name, style = Type.title, color = p.ink); Text(levelWord(l.peak), style = Type.body, color = p.inkSoft) }
                }
                Gap(16.dp)
                Fact(Icons.Outlined.Schedule, t("Started"), Dates.time(l.time))
                if (l.ongoing) Fact(Icons.Outlined.HourglassEmpty, t("Still going"), Dates.span(now - l.time)) else l.end?.let { Fact(Icons.Outlined.HourglassEmpty, t("Lasted"), t("%s, until %s", Dates.span(it - l.time), if (epochDay(it) == epochDay(l.time)) Dates.time(it) else Dates.short(localDate(it)) + " " + Dates.time(it))) }
                val alike = logs.filter { it.person == l.person && it.symptom == l.symptom && it.id != l.id && it.time < l.time }
                Fact(Icons.Outlined.History, t("Last time before this"), alike.firstOrNull()?.let { ago(it.time, now) } ?: t("This was the first"))
            }
            if (l.ongoing) { Gap(12.dp); PrimaryButton(t("It's over"), Modifier.fillMaxWidth(), color = p.accent) { store.finish(l.id, platform.now()) } }
            if (l.updates.isNotEmpty()) {
                SectionLabel(t("How it went"))
                CalmCard(Modifier.fillMaxWidth()) { (listOf(Rating(l.time, l.level)) + l.updates).forEach { r -> Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Text(Dates.time(r.time), style = Type.small, color = p.inkSoft, modifier = Modifier.width(56.dp)); Bar(r.level / 10f, p.level(r.level), Modifier.weight(1f)); Spacer(Modifier.width(12.dp)); Text("${r.level}", style = Type.bodyMedium, color = p.ink, modifier = Modifier.width(24.dp)) } } }
            }
            if (l.areas.isNotEmpty()) {
                SectionLabel(t("Where"))
                CalmCard(Modifier.fillMaxWidth()) {
                    val sel = l.areas.toSet()
                    val views = Body.views.filter { v -> v.areas.any { it.id in sel } }.let { v -> if (v.any { it.id == "front" } && v.any { it.id == "back" } && Body.back.areas.filter { it.id in sel }.all { a -> Body.front.areas.any { it.id == a.id } }) v.filter { it.id != "back" } else v }.take(2)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { views.forEach { BodyFigure(it, sel, Modifier.height(230.dp)) } }
                    Gap(12.dp); Text(l.areas.joinToString { Body.name(it) }, style = Type.body, color = p.ink)
                }
            }
            val said = Questions.forKind(sy.kind).mapNotNull { q -> l.answers[q.id]?.takeIf { it.isNotEmpty() }?.let { q to it } }
            if (said.isNotEmpty() || l.note.isNotBlank()) {
                SectionLabel(t("What it was like"))
                CalmCard(Modifier.fillMaxWidth()) {
                    said.forEachIndexed { i, (q, a) -> if (i > 0) Gap(14.dp); Text(t(q.ask), style = Type.small, color = p.inkSoft); Text(a.joinToString { t(it) }, style = Type.bodyMedium, color = p.ink) }
                    if (l.note.isNotBlank()) { if (said.isNotEmpty()) Gap(14.dp); Text(t("In your words"), style = Type.small, color = p.inkSoft); Text(l.note, style = Type.body, color = p.ink) }
                }
            }
            if (l.photos.isNotEmpty()) { SectionLabel(t("Photos")); CalmCard(Modifier.fillMaxWidth()) { PhotoRow(store, l.photos, { viewing = it }) } }
            if (l.triggers.isNotEmpty() || l.tried.isNotEmpty()) {
                SectionLabel(t("Before and after"))
                CalmCard(Modifier.fillMaxWidth()) {
                    if (l.triggers.isNotEmpty()) { Text(t("What might have set it off?"), style = Type.small, color = p.inkSoft); Text(l.triggers.joinToString { t(it) }, style = Type.bodyMedium, color = p.ink) }
                    if (l.tried.isNotEmpty()) { if (l.triggers.isNotEmpty()) Gap(14.dp); Text(t("What did you try?"), style = Type.small, color = p.inkSoft); l.tried.toSortedMap().forEach { (x, v) -> Text(t(x) + when (v) { 1 -> ": " + t("Didn't help").small(); 2 -> ": " + t("Helped a little").small(); 3 -> ": " + t("Helped a lot").small(); else -> "" }, style = Type.bodyMedium, color = p.ink) } }
                }
            }
            if (Conditions.knows(l.symptom)) { Gap(14.dp); CalmCard(Modifier.fillMaxWidth().testTag("lookup_this"), onClick = { nav.go(Route.Lookup(listOf(l.symptom))) }, padding = PaddingValues(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(Icons.AutoMirrored.Outlined.MenuBook, 42.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(t("Conditions that can include this"), style = Type.bodyMedium, color = p.ink); Text(t("A to Z, for reference"), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } } }
            Gap(20.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(t("Log again"), Modifier.weight(1f), icon = Icons.Outlined.Replay) { nav.replace(Route.Rate(listOf(l.symptom), areas = l.areas)) }
                SecondaryButton(t("Delete"), Modifier.weight(1f).testTag("delete"), icon = Icons.Outlined.DeleteOutline) { ask = true }
            }
            Gap(32.dp); Spacer(Modifier.navigationBarsPadding())
        }
    }
    viewing?.let { PhotoViewer(store, it, { viewing = null }) }
    if (ask) Ask(t("Delete this entry?"), if (l.photos.isEmpty()) t("It will be removed from your diary for good.") else t("It will be removed from your diary for good, with its photos."), t("Delete"), t("Keep it"), danger = true, onNo = { ask = false }) { ask = false; store.delete(l.id) }
}

@Composable
private fun Fact(icon: ImageVector, label: String, value: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = p.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
        NameAndValue(Modifier.weight(1f), 12.dp, { Text(label, style = Type.body, color = p.inkSoft) }) { Text(value, style = Type.bodyMedium, color = p.ink) }
    }
}

@Composable
fun PatternsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val mine = rememberMine(store); val all = mine.logs; val good = mine.good
    val custom by store.custom.collectAsState()
    var range by rememberSaveable { mutableIntStateOf(1) }
    val to = epochDay(seenNow(platform))
    val first = (all.map { epochDay(it.time) } + good.map { it.day }).minOrNull() ?: to
    val from = when (range) { 0 -> to - 6; 1 -> to - 29; 2 -> to - 89; else -> first }.coerceAtLeast(first).coerceAtMost(to)
    val logs = all.filter { epochDay(it.time) in from..to }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Patterns"), onBack = null)
        Box(Modifier.padding(horizontal = 20.dp)) { Segmented(listOf(t("7 days"), t("30 days"), t("90 days"), t("All")), range) { range = it } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (all.isEmpty() && good.isEmpty()) { Gap(60.dp); EmptyState(t("Your pattern starts here"), t("Log for a few days and simple pictures of your symptoms will build up here.")); return@Column }
            val d = Stats.days(all, good, from, to); val total = (d.symptom + d.clear + d.unlogged).coerceAtLeast(1)
            SectionLabel(t("Your days"))
            CalmCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().height(18.dp).clip(CircleShape).background(p.inset)) {
                    if (d.symptom > 0) Box(Modifier.weight(d.symptom.toFloat()).fillMaxHeight().background(p.mid)); if (d.clear > 0) Box(Modifier.weight(d.clear.toFloat()).fillMaxHeight().background(p.accent)); if (d.unlogged > 0) Box(Modifier.weight(d.unlogged.toFloat()).fillMaxHeight())
                }
                Gap(14.dp)
                Key(p.mid, t("Days with symptoms"), d.symptom, total); Key(p.accent, t("Days with none"), d.clear, total); Key(p.inkFaint.copy(alpha = 0.4f), t("Days not logged"), d.unlogged, total)
                Gap(8.dp); Text(t("Days you didn't log aren't counted as good or bad."), style = Type.small, color = p.inkSoft)
            }
            SectionLabel(t("Look closer"))
            listOf(
                Triple(Icons.Outlined.CalendarViewMonth, "Year in colour", Route.Year) to Triple(Icons.AutoMirrored.Outlined.CompareArrows, "What goes together", Route.Together),
                Triple(Icons.Outlined.LocalFireDepartment, "Flare-ups", Route.Flares) to Triple(Icons.Outlined.PhotoLibrary, "Photos over time", Route.PhotoTime),
                Triple(Icons.AutoMirrored.Outlined.MenuBook, "Conditions A to Z", Route.Lookup(Stats.top(logs).take(3).map { it.symptom })) to Triple(Icons.Outlined.Description, "PDF for a doctor", Route.ReportFor()),
            ).forEachIndexed { i, (a, b) -> if (i > 0) Gap(10.dp); Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOf(a, b).forEach { (icon, name, to) -> CalmCard(Modifier.weight(1f).fillMaxHeight().testTag("closer_$name"), onClick = { nav.go(to) }, padding = PaddingValues(14.dp)) { IconBubble(icon, 40.dp, tint = p.accent, bg = p.accentSoft); Gap(10.dp); ButtonText(t(name), Type.bodyMedium, p.ink, 3, TextAlign.Start) } } } }
            if (logs.isNotEmpty()) {
                val top = Stats.top(logs)
                SectionLabel(t("Logged most"))
                CalmCard(Modifier.fillMaxWidth()) {
                    top.take(6).forEachIndexed { i, x ->
                        if (i > 0) Gap(16.dp)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.diaryFilter = x.symptom; nav.tab = 1 }) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(Library.get(x.symptom, custom, x.name).name, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Text(tn(x.times, "%d time", "%d times"), style = Type.small, color = p.inkSoft) }
                            Gap(6.dp); Bar(x.times / top[0].times.toFloat(), p.level(x.average), Modifier.fillMaxWidth()); Gap(4.dp)
                            Text(t("Usually %s, worst %d", String.format(I18n.locale, "%.1f", x.average).removeSuffix(".0").removeSuffix(",0"), x.worst), style = Type.small, color = p.inkSoft)
                        }
                    }
                }
                val before = Stats.triggers(logs)
                if (before.isNotEmpty()) { SectionLabel(t("Often came before")); CalmCard(Modifier.fillMaxWidth()) { before.take(6).forEachIndexed { i, (x, n) -> if (i > 0) Gap(12.dp); Row(verticalAlignment = Alignment.CenterVertically) { Text(t(x), style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Text(tn(n, "%d time", "%d times"), style = Type.small, color = p.inkSoft) }; Gap(6.dp); Bar(n / before[0].second.toFloat(), p.accent, Modifier.fillMaxWidth()) }; Gap(12.dp); Text(t("Coming before a symptom doesn't mean it caused it."), style = Type.small, color = p.inkSoft) } }
                val eased = Stats.helped(logs, mine.doses.filter { epochDay(it.time) in from..to }) { id -> mine.meds.firstOrNull { it.id == id }?.name }
                if (eased.isNotEmpty()) { SectionLabel(t("What you tried")); CalmCard(Modifier.fillMaxWidth()) { eased.take(8).forEachIndexed { i, h -> if (i > 0) Gap(14.dp); Row(verticalAlignment = Alignment.CenterVertically) { Text(t(h.name), style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Text(t("Helped %d of %d", h.lot + h.little, h.times), style = Type.small, color = p.inkSoft) }; Gap(6.dp); Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(p.inset)) { if (h.lot > 0) Box(Modifier.weight(h.lot.toFloat()).fillMaxHeight().background(p.accent)); if (h.little > 0) Box(Modifier.weight(h.little.toFloat()).fillMaxHeight().background(p.accent.copy(alpha = 0.45f))); if (h.none > 0) Box(Modifier.weight(h.none.toFloat()).fillMaxHeight()) } }; Gap(12.dp); Text(t("Darker is a lot, lighter is a little. Only times you said are counted."), style = Type.small, color = p.inkSoft) } }
                val heat = Body.heat(logs.flatMap { it.areas })
                if (heat.isNotEmpty()) {
                    SectionLabel(t("Where it's felt"))
                    CalmCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { listOf(Body.front to "Front", Body.back to "Back‖body").forEach { (v, n) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { BodyFigure(v, emptySet(), Modifier.height(290.dp), heat); Gap(6.dp); Text(t(n), style = Type.small, color = p.inkSoft) } } }
                        Gap(10.dp); val most = logs.flatMap { it.areas }.groupingBy { it }.eachCount().maxByOrNull { it.value }
                        if (most != null) Text(t("Most often: %s", Body.name(most.key)), style = Type.bodyMedium, color = p.ink)
                    }
                }
                SectionLabel(t("When it starts"))
                CalmCard(Modifier.fillMaxWidth()) {
                    val n = Stats.parts(logs); val m = n.max().coerceAtLeast(1)
                    listOf("Night" to "00–06", "Morning" to "06–12", "Afternoon" to "12–18", "Evening" to "18–24").forEachIndexed { i, (w, h) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.width(104.dp)) { Text(t(w), style = Type.smallMedium, color = p.ink); Text(h, style = Type.small.copy(fontSize = Type.small.fontSize * 0.88f), color = p.inkSoft) }; Bar(n[i] / m.toFloat(), p.accent, Modifier.weight(1f), 10.dp); Text("${n[i]}", style = Type.bodyMedium, color = p.ink, textAlign = TextAlign.End, modifier = Modifier.width(40.dp)) }
                    }
                }
                Stats.typicalLength(logs)?.let { Gap(12.dp); CalmCard(Modifier.fillMaxWidth()) { Fact(Icons.Outlined.HourglassEmpty, t("Usually lasts"), Dates.span(it)) } }
            }
            Gap(28.dp)
        }
    }
}

@Composable
private fun Key(c: Color, label: String, n: Int, total: Int) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(12.dp).clip(CircleShape).background(c)); Spacer(Modifier.width(12.dp)); Text(label, style = Type.body, color = p.ink, modifier = Modifier.weight(1f)); Text(t("%d of %d", n, total), style = Type.bodyMedium, color = p.ink) }
}
