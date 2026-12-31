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
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.LocalDate
import java.time.YearMonth

private fun avg(v: Double) = String.format(I18n.locale, "%.1f", v).removeSuffix(".0").removeSuffix(",0")

/** Choosing one symptom, or all of them together. */
@Composable
private fun SymptomChips(mine: Mine, custom: List<Custom>, chosen: String?, logs: List<Log> = mine.logs, onPick: (String?) -> Unit) {
    val top = remember(logs) { Stats.top(logs).take(10) }
    if (top.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectChip(t("Everything"), chosen == null, tint = LocalPalette.current.accent) { onPick(null) }
        top.forEach { SelectChip(Library.get(it.symptom, custom, it.name).name, chosen == it.symptom, Modifier.testTag("chip_${it.symptom}"), tint = LocalPalette.current.accent) { onPick(it.symptom) } }
    }
}

/* ---------------- What goes together ---------------- */

@Composable
fun TogetherScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current; val mine = rememberMine(store); val custom by store.custom.collectAsState(); val air by store.air.collectAsState(); val now = seenNow(platform)
    var symptom by rememberSaveable { mutableStateOf<String?>(null) }
    val links = remember(mine, symptom, air) { Insight.links(Insight.outcome(mine.logs, mine.good, symptom, now), mine.checkIns, if (mine.me.cycle) mine.flow else emptyList(), if (mine.many) emptyList() else air) }
    val clear = links.filter { it.clear }; val even = links.filter { it.enough && !it.clear }; val few = links.filter { !it.enough }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("What goes together"), onBack = { nav.back() }); SymptomChips(mine, custom, symptom) { symptom = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(6.dp); Text(t("Your days, set beside each other. A gap is only shown when it's bigger than chance would often give."), style = Type.body, color = p.inkSoft)
            if (links.isEmpty() || clear.isEmpty() && even.isEmpty()) { Gap(10.dp); EmptyState(t("Not enough days yet"), t("This needs at least five days of each kind. Evening check-ins help most, and marking days with no symptoms.")) }
            if (clear.isNotEmpty()) { SectionLabel(t("A clear gap")); clear.forEach { l -> CalmCard(Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("clear"), border = p.accent.copy(alpha = 0.45f)) {
                Text(l.about, style = Type.heading, color = p.ink); Gap(14.dp); val hi = maxOf(l.a.average, l.b.average).coerceAtLeast(0.1)
                listOf(l.a, l.b).forEachIndexed { i, s -> if (i > 0) Gap(12.dp); Row(verticalAlignment = Alignment.Bottom) { Text(s.label, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Text(avg(s.average), style = Type.heading, color = p.ink) }; Gap(5.dp); Bar((s.average / hi).toFloat(), p.level(s.average.toFloat()), Modifier.fillMaxWidth(), 10.dp); Gap(3.dp); Text(tn(s.days, "average worst rating over %d day", "average worst rating over %d days"), style = Type.small, color = p.inkSoft) }
            } } }
            if (even.isNotEmpty()) { SectionLabel(t("No clear gap")); CalmCard(Modifier.fillMaxWidth()) { even.forEachIndexed { i, l -> if (i > 0) Gap(12.dp); Text(l.about, style = Type.bodyMedium, color = p.ink); Text(t("%s: %s", l.a.label, avg(l.a.average)) + "  ·  " + t("%s: %s", l.b.label, avg(l.b.average)), style = Type.small, color = p.inkSoft) } } }
            if (few.isNotEmpty()) { SectionLabel(t("Needs more days")); CalmCard(Modifier.fillMaxWidth()) { few.forEachIndexed { i, l -> if (i > 0) Gap(14.dp); Text(l.about, style = Type.bodyMedium, color = p.ink); Text(listOf(l.a, l.b).joinToString("  ·  ") { t("%s: %d of %d", it.label, it.days.coerceAtMost(Insight.ENOUGH), Insight.ENOUGH) }, style = Type.small, color = p.inkSoft) } } }
            Gap(14.dp); Text(t("This shows what happened on the same days. It can't show what caused what, and a gap can still be chance. Days you didn't log are left out."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}

/* ---------------- Year in colour ---------------- */

@Composable
fun YearScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current; val mine = rememberMine(store); val custom by store.custom.collectAsState(); val s by store.settings.collectAsState(); val now = seenNow(platform); val today = localDate(now)
    var symptom by rememberSaveable { mutableStateOf<String?>(null) }; var year by rememberSaveable { mutableIntStateOf(today.year) }; var month by rememberSaveable { mutableIntStateOf(0) }; var day by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    val days = remember(mine, symptom) { Insight.outcome(mine.logs, mine.good, symptom, now) }; val first = remember(days) { days.keys.minOrNull()?.let { LocalDate.ofEpochDay(it).year } ?: today.year }
    OnBack(month > 0) { month = 0 }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Year in colour"), onBack = { if (month > 0) month = 0 else nav.back() }); SymptomChips(mine, custom, symptom) { symptom = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val back = if (month > 0) month > 1 || year > first else year > first; val on = if (month > 0) YearMonth.of(year, month) < YearMonth.from(today) else year < today.year
                androidx.compose.material3.IconButton(onClick = { day = Long.MIN_VALUE; if (month > 0) YearMonth.of(year, month).minusMonths(1).let { year = it.year; month = it.monthValue } else year-- }, enabled = back) { Icon(Icons.Outlined.ChevronLeft, t("Before"), tint = if (back) p.ink else p.line) }
                Text(if (month > 0) Dates.written(YearMonth.of(year, month), "LLLL yyyy").replaceFirstChar { it.titlecase(I18n.locale) } else "$year", style = Type.title, color = p.ink, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                androidx.compose.material3.IconButton(onClick = { day = Long.MIN_VALUE; if (month > 0) YearMonth.of(year, month).plusMonths(1).let { year = it.year; month = it.monthValue } else year++ }, enabled = on) { Icon(Icons.Outlined.ChevronRight, t("After"), tint = if (on) p.ink else p.line) }
            }
            if (month == 0) {
                CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
                    (0..3).forEach { r -> if (r > 0) Gap(10.dp); Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { (1..3).forEach { c -> val m = r * 3 + c; MonthTile(YearMonth.of(year, m), days, today, Modifier.weight(1f)) { month = m } } } }
                }
                Gap(14.dp); val y = days.filterKeys { LocalDate.ofEpochDay(it).year == year }
                if (y.isNotEmpty()) CalmCard(Modifier.fillMaxWidth()) { val calm = y.count { it.value == 0 }; Text(tn(y.size, "%d day logged", "%d days logged"), style = Type.heading, color = p.ink); Text(tn(y.size - calm, "%d day with symptoms", "%d days with symptoms") + " · " + tn(calm, "%d day with none", "%d days with none"), style = Type.body, color = p.inkSoft) }
            } else {
                val ym = YearMonth.of(year, month); val lead = ym.atDay(1).dayOfWeek.value - 1
                CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(14.dp)) {
                    Row(Modifier.fillMaxWidth()) { (0L..6L).forEach { Text(Dates.letter(LocalDate.of(2024, 1, 1).plusDays(it)), style = Type.small, color = p.inkFaint, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }; Gap(4.dp)
                    (0 until (lead + ym.lengthOfMonth() + 6) / 7).forEach { w -> Row(Modifier.fillMaxWidth()) { (0..6).forEach { c -> val n = w * 7 + c - lead + 1; if (n !in 1..ym.lengthOfMonth()) Spacer(Modifier.weight(1f).aspectRatio(1f)) else {
                        val d = ym.atDay(n); val e = d.toEpochDay(); val v = days[e]; val open = d <= today; val bg = if (v != null && v > 0) p.level(v) else Color.Transparent
                        Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(RoundedCornerShape(12.dp)).background(bg).border(if (e == day) 2.5.dp else 1.5.dp, if (e == day) p.ink else if (v == 0) p.accent else Color.Transparent, RoundedCornerShape(12.dp)).testTag("day_$d").clickable(enabled = open) { day = e }.semantics { contentDescription = Dates.day(d) + ", " + said(v) }, contentAlignment = Alignment.Center) { Text("$n", style = Type.smallMedium, color = if (v != null && v > 0) readableOn(bg) else if (open) p.ink else p.inkFaint.copy(alpha = 0.5f)) } } } } }
                }
                if (day != Long.MIN_VALUE) { SectionLabel(Dates.relative(LocalDate.ofEpochDay(day), today)); val list = remember(mine, day) { allItems(mine)[day] ?: emptyList() }; val on = mine.logs.filter { epochDay(it.time) < day && Stats.lastDay(it, now) >= day }
                    on.forEach { ItemRow(LogItem(it), mine, custom, s, now, nav); Gap(8.dp) }; list.forEach { ItemRow(it, mine, custom, s, now, nav); Gap(8.dp) }; if (list.isEmpty() && on.isEmpty()) Text(t("Nothing logged."), style = Type.body, color = p.inkSoft) }
            }
            Gap(16.dp); YearKey(); Gap(28.dp)
        }
    }
}

private fun said(v: Int?) = when (v) { null -> t("not logged"); 0 -> t("no symptoms"); else -> t("worst %d", v) }

@Composable
private fun MonthTile(m: YearMonth, days: Map<Long, Int>, today: LocalDate, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current; val name = m.format(java.time.format.DateTimeFormatter.ofPattern("LLL", I18n.locale)).replaceFirstChar { it.titlecase(I18n.locale) }
    val v = (1..m.lengthOfMonth()).map { days[m.atDay(it).toEpochDay()] }; val ahead = m.atDay(1) > today
    Column(modifier.clip(RoundedCornerShape(10.dp)).testTag("month_${m.monthValue}").clickable(enabled = !ahead, onClick = onClick).semantics { contentDescription = m.format(java.time.format.DateTimeFormatter.ofPattern("LLLL", I18n.locale)) + ". " + tn(v.count { it != null && it > 0 }, "%d day with symptoms", "%d days with symptoms") + ", " + tn(v.count { it == 0 }, "%d day with none", "%d days with none") }.padding(3.dp)) {
        Text(name, style = Type.smallMedium, color = if (ahead) p.inkFaint else p.ink, maxLines = 1); Gap(5.dp)
        Canvas(Modifier.fillMaxWidth().aspectRatio(7f / 6f)) {
            val c = size.width / 7; val lead = m.atDay(1).dayOfWeek.value - 1; val g = c * 0.1f; val r = androidx.compose.ui.geometry.CornerRadius(c * 0.24f)
            v.forEachIndexed { i, x -> if (m.atDay(i + 1) > today) return@forEachIndexed; val at = Offset(((i + lead) % 7) * c + g, ((i + lead) / 7) * c + g); val sz = androidx.compose.ui.geometry.Size(c - 2 * g, c - 2 * g)
                when { x == null -> drawCircle(p.line, c * 0.11f, at + Offset(sz.width / 2, sz.height / 2)); x == 0 -> drawRoundRect(p.accent, at + Offset(c * 0.05f, c * 0.05f), androidx.compose.ui.geometry.Size(sz.width - c * 0.1f, sz.height - c * 0.1f), r, style = Stroke(c * 0.1f)); else -> drawRoundRect(p.level(x), at, sz, r) } }
        }
    }
}

@Composable
private fun YearKey() {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(t("Mild"), style = Type.small, color = p.inkSoft); Spacer(Modifier.width(8.dp)); (1..10).forEach { Box(Modifier.weight(1f).height(12.dp).background(p.level(it), if (it == 1) RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp) else if (it == 10) RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp) else RoundedCornerShape(0.dp))) }; Spacer(Modifier.width(8.dp)); Text(t("Severe"), style = Type.small, color = p.inkSoft) }
    Gap(10.dp); Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(14.dp).border(1.5.dp, p.accent, RoundedCornerShape(4.dp))); Spacer(Modifier.width(8.dp)); Text(t("No symptoms"), style = Type.small, color = p.inkSoft); Spacer(Modifier.width(20.dp)); Box(Modifier.size(5.dp).background(p.inkFaint, CircleShape)); Spacer(Modifier.width(8.dp)); Text(t("Not logged"), style = Type.small, color = p.inkSoft) }
}

/* ---------------- Flare-ups ---------------- */

@Composable
fun FlaresScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current; val mine = rememberMine(store); val custom by store.custom.collectAsState(); val s by store.settings.collectAsState(); val now = seenNow(platform); val today = epochDay(now)
    var symptom by rememberSaveable { mutableStateOf<String?>(null) }
    val days = remember(mine, symptom) { Insight.outcome(mine.logs, mine.good, symptom, now) }; val list = remember(days, s.flareLevel) { Insight.flares(days, s.flareLevel) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Flare-ups"), onBack = { nav.back() }); SymptomChips(mine, custom, symptom) { symptom = it }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(8.dp)
            CalmCard(Modifier.fillMaxWidth()) {
                val last = list.firstOrNull()
                if (last == null) { Text(t("No flare-ups found"), style = Type.title, color = p.ink); Text(t("That means three days or more in a row rated %d or higher.", s.flareLevel), style = Type.body, color = p.inkSoft) }
                else if (last.to >= today - 1) { Text(t("In a flare-up now"), style = Type.title, color = p.ink); Text(tn(last.days, "%d day so far", "%d days so far"), style = Type.body, color = p.inkSoft) }
                else { Text(tn((today - last.to).toInt(), "%d day since your last one", "%d days since your last one"), style = Type.title, color = p.ink); Text(tn(list.size, "%d flare-up in your diary", "%d flare-ups in your diary"), style = Type.body, color = p.inkSoft) }
            }
            SectionLabel(t("Count a day when it reaches"))
            CalmCard(Modifier.fillMaxWidth()) { ChipFlow { (4..9).forEach { v -> SelectChip("$v", s.flareLevel == v, Modifier.testTag("flare_$v"), tint = p.accent) { store.updateSettings { it.copy(flareLevel = v) } } } } }
            if (list.isNotEmpty()) { SectionLabel(t("Each one")); list.take(40).forEach { f ->
                val who = remember(f, mine) { Insight.during(f, if (symptom == null) mine.logs else mine.logs.filter { it.symptom == symptom }, now) }; val before = remember(f, mine) { Insight.before(f, mine.logs, mine.checkIns) }
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("flare")) {
                    Row(verticalAlignment = Alignment.CenterVertically) { LevelDisc(f.worst, 46.dp); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(Dates.short(LocalDate.ofEpochDay(f.from)) + " – " + Dates.short(LocalDate.ofEpochDay(f.to)) + if (LocalDate.ofEpochDay(f.to).year != localDate(now).year) " " + LocalDate.ofEpochDay(f.to).year else "", style = Type.heading, color = p.ink); Text(tn(f.days, "%d day", "%d days") + " · " + t("worst %d", f.worst), style = Type.small, color = p.inkSoft) } }
                    Gap(12.dp); Row(Modifier.fillMaxWidth().height(34.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) { (f.from - 3..f.to + 1).filter { it <= today }.take(45).forEach { d -> val v = days[d]; Box(Modifier.weight(1f).fillMaxHeight(((v ?: 0) / 10f).coerceAtLeast(0.08f)).clip(RoundedCornerShape(3.dp)).background(if (v == null || v == 0) p.line else p.level(v))) } }
                    if (who.isNotEmpty()) { Gap(12.dp); Text(who.take(5).joinToString { Library.get(it.symptom, custom, it.name).name }, style = Type.bodyMedium, color = p.ink) }
                    if (before.isNotEmpty()) { Gap(8.dp); Text(t("Noted just before"), style = Type.small, color = p.inkSoft); Text(before.take(6).joinToString(", "), style = Type.body, color = p.ink) }
                }
            } }
            Gap(6.dp); Text(t("One day you didn't log won't break a flare-up. What came before it isn't always what caused it."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}

/* ---------------- Photos over time ---------------- */

@Composable
fun PhotoTimeScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current; val mine = rememberMine(store); val custom by store.custom.collectAsState(); val with = remember(mine) { mine.logs.filter { it.photos.isNotEmpty() } }
    var symptom by rememberSaveable { mutableStateOf(with.groupingBy { it.symptom }.eachCount().maxByOrNull { it.value }?.key) }
    val pics = remember(with, symptom) { with.filter { symptom == null || it.symptom == symptom }.sortedBy { it.time }.flatMap { l -> l.photos.map { l to it } } }
    var a by rememberSaveable(symptom) { mutableIntStateOf(0) }; var b by rememberSaveable(symptom) { mutableIntStateOf(Int.MAX_VALUE) }; var right by rememberSaveable { mutableStateOf(true) }; var open by remember { mutableStateOf<Long?>(null) }
    val i = a.coerceIn(0, (pics.size - 1).coerceAtLeast(0)); val j = b.coerceIn(0, (pics.size - 1).coerceAtLeast(0))
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(t("Photos over time"), onBack = { nav.back() }); SymptomChips(mine, custom, symptom, with) { symptom = it }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                if (pics.isEmpty()) { Gap(40.dp); EmptyState(t("No photos yet"), t("Add a photo when you log a symptom, such as a rash or swelling, and you can set two dates side by side here.")); return@Column }
                Gap(8.dp)
                if (pics.size > 1) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf(false to i, true to j).forEach { (r, n) -> val on = right == r; val (l, id) = pics[n]
                        Column(Modifier.weight(1f)) { Box(Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(22.dp)).border(if (on) 3.dp else 1.dp, if (on) p.accent else p.line, RoundedCornerShape(22.dp)).testTag(if (r) "frame_right" else "frame_left").clickable(onClickLabel = if (on) t("Open the photo") else t("Choose this side")) { if (on) open = id else right = r }) { Photo(store, id, 700, Modifier.fillMaxSize()) }; Gap(8.dp); Text(Dates.day(localDate(l.time)), style = Type.smallMedium, color = p.ink); Text(t("Rated %d", l.peak), style = Type.small, color = p.inkSoft) } } }
                    Gap(10.dp); val apart = kotlin.math.abs(epochDay(pics[j].first.time) - epochDay(pics[i].first.time)).toInt(); Text((if (apart == 0) t("Taken on the same day") else tn(apart, "%d day apart", "%d days apart")) + ". " + t("Tap a side, then a photo below to change it."), style = Type.small, color = p.inkSoft)
                }
                SectionLabel(tn(pics.size, "%d photo", "%d photos"))
                pics.withIndex().toList().chunked(3).forEach { row -> Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (n, x) -> val on = pics.size > 1 && (n == i || n == j)
                    Column(Modifier.weight(1f)) { Photo(store, x.second, 300, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).border(if (on) 2.dp else 0.dp, if (on) p.accent else Color.Transparent, RoundedCornerShape(16.dp)).testTag("thumb_$n").clickable { if (pics.size < 2) open = x.second else if (right) b = n else a = n }); Text(Dates.short(localDate(x.first.time)), style = Type.small, color = p.inkSoft) } }; repeat(3 - row.size) { Spacer(Modifier.weight(1f)) } } }
                Gap(24.dp); Spacer(Modifier.navigationBarsPadding())
            }
        }
        open?.let { id -> PhotoViewer(store, id, { open = null }) }
    }
}
