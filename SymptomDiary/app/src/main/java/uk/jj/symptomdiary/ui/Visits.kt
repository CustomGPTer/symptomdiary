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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.jj.symptomdiary.R
import uk.jj.symptomdiary.report.*

/** How long after it starts an appointment is taken to be over. */
private const val OVER = 3 * HOUR_MS

/** The next appointment, or the newest one without a date. */
fun nextVisit(l: List<Visit>, person: Long, now: Long): Visit? = l.filter { it.person == person && (it.time == null || it.time > now - OVER) }.minWithOrNull(compareBy<Visit> { it.time ?: Long.MAX_VALUE }.thenByDescending { it.id })

/** The one to show on Today: anything today or tomorrow, then one from the last day so what was said can still be written down, then the rest of the week. */
fun visitForToday(l: List<Visit>, person: Long, now: Long): Visit? {
    val mine = l.filter { it.person == person && it.time != null }; val next = mine.filter { it.time!! > now - OVER }.minByOrNull { it.time!! }
    if (next != null && epochDay(next.time!!) <= epochDay(now) + 1) return next
    return mine.filter { it.time!! in now - DAY_MS..now - OVER }.maxByOrNull { it.time!! } ?: next?.takeIf { it.time!! - now < 7 * DAY_MS }
}

/** Puts a question with the next appointment, starting one if there isn't any. The same question isn't added twice. */
fun addQuestion(store: Store, now: Long, text: String) {
    val v = nextVisit(store.visits.value, store.me.id, now) ?: Visit(store.nextId(), person = store.me.id)
    if (v.questions.none { it.text.equals(text, ignoreCase = true) }) store.saveVisit(v.copy(questions = v.questions + ToAsk(text)))
}

fun Visit.title() = who.ifBlank { t("Appointment") }
internal fun whenSaid(v: Visit, now: Long): String = v.time?.let { x -> val d = localDate(x); val n = localDate(now); (if (d == n.plusDays(1)) t("Tomorrow") else Dates.relative(d, n)) + ", " + Dates.time(x) } ?: t("No date yet")

@Composable
fun VisitsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current; val all by store.visits.collectAsState(); val mine = rememberMine(store); val now = seenNow(platform); val list = all.filter { it.person == mine.me.id }
    val (past, ahead) = list.partition { it.time != null && it.time < now - DAY_MS }
    fun new() { val v = Visit(store.nextId(), person = mine.me.id); store.saveVisit(v); nav.go(Route.VisitOf(v.id)) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Appointments"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (list.isEmpty()) EmptyState(t("Get the most from ten minutes"), t("Write down what you want to get across and ask. On the day, open it in large print with your symptoms summed up."))
            listOf("Coming up" to ahead.sortedBy { it.time ?: Long.MAX_VALUE }, "Been and gone" to past.sortedByDescending { it.time }).forEach { (n, l) -> if (l.isNotEmpty()) { SectionLabel(t(n)); l.forEach { v -> CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("visit"), onClick = { nav.go(Route.VisitOf(v.id)) }, padding = PaddingValues(16.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(Icons.AutoMirrored.Outlined.EventNote, 44.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(v.title(), style = Type.bodyMedium, color = p.ink); Text(whenSaid(v, now) + if (v.questions.isEmpty()) "" else " · " + tn(v.questions.size, "%d question", "%d questions"), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } } } } }
            SectionLabel(t("For a doctor or nurse")); CalmCard(Modifier.fillMaxWidth(), onClick = { nav.go(Route.ReportFor()) }, padding = PaddingValues(16.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(Icons.Outlined.Description, 44.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(t("Make a PDF of your symptoms"), style = Type.bodyMedium, color = p.ink); Text(t("One page that sums it up, with the detail behind"), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } }
            Gap(24.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add an appointment"), Modifier.fillMaxWidth().testTag("add_visit"), icon = Icons.Outlined.Add) { new() } }
    }
}

private val asks = listOf("What could be causing this?", "What tests might help?", "What are my options?", "Are there side effects to watch for?", "What should I do if it gets worse?", "When should I come back?")

@Composable
fun VisitScreen(store: Store, platform: Platform, nav: Nav, id: Long) {
    val p = LocalPalette.current; val all by store.visits.collectAsState(); val v = all.firstOrNull { it.id == id }; if (v == null) { LaunchedEffect(Unit) { nav.backFrom(Route.VisitOf(id)) }; return }
    val now = platform.now(); var who by rememberDraft("who") { mutableStateOf(v.who) }; var concern by rememberDraft("concern") { mutableStateOf(v.concern) }; var notes by rememberDraft("notes") { mutableStateOf(v.notes) }; var extra by rememberDraft("extra") { mutableStateOf("") }; var drop by remember { mutableStateOf<ToAsk?>(null) }; var picking by remember { mutableStateOf("") }; var ask by remember { mutableStateOf(false) }
    fun keep(f: (Visit) -> Visit = { it }) { val old = store.visits.value.firstOrNull { it.id == id } ?: return; val n = f(old).copy(who = who.trim(), concern = concern.trim(), notes = notes.trim()); if (n != old) store.saveVisit(n) }
    // What's been written is looked at once, on the way out of this page, however it was saved.
    val kept = LocalDraft.current; var looked by rememberDraft("looked") { mutableStateOf("${v.concern} ${v.notes}") }
    fun worrying(): Boolean { val said = "$concern $notes"; val w = said != looked && CrisisPhrases.matches(said); looked = said; return w }
    // A question typed but not added goes in with the rest.
    fun keepAll() { val x = extra.trim(); extra = ""; keep { if (x.isEmpty()) it else it.copy(questions = it.questions + ToAsk(x)) } }
    Unsaved(who.trim() != v.who || concern.trim() != v.concern || notes.trim() != v.notes || extra.isNotBlank())
    // The next page can change what's kept here, such as what was said, so this one reads it afresh on the way back.
    fun go(r: Route) { keepAll(); val worry = worrying(); kept?.forget(""); nav.go(r); if (worry) nav.support = true }
    KeepTyped { keep() }
    fun leave() { val worry = worrying(); val blank = who.isBlank() && concern.isBlank() && notes.isBlank() && extra.isBlank() && v.questions.isEmpty() && v.time == null; if (blank) store.deleteVisit(id) else keepAll(); nav.back(); if (worry) nav.support = true }
    OnBack(!nav.support && nav.urgent == null) { leave() }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(v.title(), onBack = { leave() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth()) {
                Text(t("Who with?"), style = Type.bodyMedium, color = p.ink); Gap(8.dp); Field(who, { who = it.take(40) }, t("Such as GP or physio"), single = true, tag = "visit_who"); Gap(18.dp)
                Text(t("When?"), style = Type.bodyMedium, color = p.ink); Text(whenSaid(v, now), style = Type.small, color = p.inkSoft); Gap(8.dp)
                ChipFlow { SelectChip(t("Choose the day"), false, Modifier.testTag("visit_day")) { picking = "day" }; if (v.time != null) { SelectChip(t("Choose the time"), false) { picking = "time" }; SelectChip(t("Clear‖button"), false) { keep { it.copy(time = null) } } } }
            }
            SectionLabel(t("What I'd like help with")); Field(concern, { concern = it.take(600) }, t("The one thing you most want to get across"), minHeight = 96.dp, tag = "visit_concern")
            SectionLabel(t("Questions to ask"))
            CalmCard(Modifier.fillMaxWidth()) {
                v.questions.forEachIndexed { i, q -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(q.text, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { if (asks.any { q.text == t(it) }) keep { x -> x.copy(questions = x.questions - q) } else drop = q }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, t("Remove"), tint = p.inkSoft, modifier = Modifier.size(20.dp)) } } }
                Row(verticalAlignment = Alignment.CenterVertically) { Field(extra, { extra = it.take(160) }, t("Your own question"), Modifier.weight(1f), single = true, tag = "visit_ask"); Spacer(Modifier.width(8.dp)); val on = extra.isNotBlank(); Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) p.accent else p.inset).testTag("visit_ask_add").clickable(enabled = on, role = Role.Button) { keep { it.copy(questions = it.questions + ToAsk(extra.trim())) }; extra = "" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, t("Add"), tint = if (on) readableOn(p.accent) else p.inkFaint) } }
                val more = asks.filter { a -> v.questions.none { it.text == t(a) } }; if (more.isNotEmpty()) { Gap(14.dp); Text(t("Often useful"), style = Type.small, color = p.inkSoft); Gap(8.dp); ChipFlow { more.forEach { a -> SelectChip(t(a), false, Modifier.testTag("ask_${asks.indexOf(a)}")) { keep { it.copy(questions = it.questions + ToAsk(t(a))) } } } } }
            }
            if (v.time != null && v.time < now || notes.isNotBlank()) { SectionLabel(t("What was said")); Field(notes, { notes = it.take(4000) }, t("Advice, results and what happens next"), minHeight = 96.dp, tag = "visit_notes") }
            Gap(18.dp); SecondaryButton(t("Make a PDF for them"), Modifier.fillMaxWidth().testTag("visit_pdf"), icon = Icons.Outlined.Description) { go(Route.ReportFor(id)) }; Gap(6.dp); TextButtonCalm(t("Delete this appointment"), color = p.danger) { ask = true }; Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(t("Open for the appointment"), Modifier.fillMaxWidth().testTag("visit_open"), icon = Icons.Outlined.OpenInFull) { go(Route.Room(id)) } }
    }
    if (picking.isNotEmpty() && !LocalLocked.current) WhenDialog(picking == "day", v.time ?: java.time.LocalDate.now().atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), now, { picking = "" }, ahead = true) { x -> keep { it.copy(time = x) }; picking = if (picking == "day" && v.time == null) "time" else "" }
    drop?.let { q -> Ask(t("Remove this question?"), t("It's only kept in this app, so it can't be brought back.‖question"), t("Remove"), t("Keep it"), danger = true, onNo = { drop = null }) { drop = null; keep { x -> x.copy(questions = x.questions - q) } } }
    if (ask) Ask(t("Delete this appointment?"), t("Your questions and notes for it will go too."), t("Delete"), t("Keep it"), danger = true, onNo = { ask = false }) { ask = false; store.deleteVisit(id); nav.backFrom(Route.VisitOf(id)) }
}

/** Large print for the room: what to say, the last four weeks in three lines, and questions to tick off. The screen stays on. */
@Composable
fun RoomScreen(store: Store, platform: Platform, nav: Nav, id: Long) {
    val p = LocalPalette.current; val all by store.visits.collectAsState(); val v = all.firstOrNull { it.id == id }; if (v == null) { LaunchedEffect(Unit) { nav.backFrom(Route.Room(id)) }; return }
    val mine = rememberMine(store); val custom by store.custom.collectAsState(); val now = platform.now(); val to = epochDay(now); val from = to - 27; var notes by rememberDraft("notes") { mutableStateOf(v.notes) }; Unsaved(notes.trim() != v.notes)
    DisposableEffect(Unit) { platform.awake(true); onDispose { platform.awake(false) } }
    val first by rememberDraft("first") { mutableStateOf(v.notes) }
    fun keep() { val old = store.visits.value.firstOrNull { it.id == id } ?: return; if (notes.trim() != old.notes) store.saveVisit(old.copy(notes = notes.trim())) }
    fun leave() { keep(); nav.back(); if (notes.trim() != first && CrisisPhrases.matches(notes)) nav.support = true }
    KeepTyped { keep() }
    OnBack(!nav.support && nav.urgent == null) { leave() }
    val logs = remember(mine) { mine.logs.filter { epochDay(it.time) in from..to } }; val big = Type.title.copy(lineHeight = Type.title.lineHeight * 1.08f)
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(v.title(), onBack = { leave() }, closeIcon = Icons.Outlined.Close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            if (v.concern.isNotBlank()) { Text(v.concern, style = Type.display, color = p.ink); Gap(8.dp) }
            SectionLabel(t("The last four weeks")); val d = Stats.days(mine.logs, mine.good, from, to, now)
            if (logs.isEmpty() && d.symptom == 0) Text(t("Nothing logged."), style = big, color = p.inkSoft) else {
                Text(tn(d.symptom, "%d day with symptoms", "%d days with symptoms") + if (d.unlogged > 0) ", " + tn(d.unlogged, "%d not logged", "%d not logged") else "", style = big, color = p.ink); Gap(10.dp)
                Stats.top(logs).take(4).forEach { x -> Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) { LevelDisc(x.worst, 50.dp); Spacer(Modifier.width(16.dp)); Column { Text(Library.get(x.symptom, custom, x.name).name, style = big, color = p.ink); Text(tn(x.times, "%d time", "%d times") + ", " + t("worst %d out of 10", x.worst), style = Type.body, color = p.inkSoft) } } }
            }
            if (v.questions.isNotEmpty()) { SectionLabel(t("Questions to ask")); v.questions.forEachIndexed { i, q -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).testTag("q_$i").clickable(role = Role.Checkbox) { store.saveVisit(v.copy(questions = v.questions.mapIndexed { n, x -> if (n == i) x.copy(done = !x.done) else x }, notes = notes.trim())) }.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.ToggleableState] = if (q.done) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(if (q.done) p.accent else Color.Transparent).border(2.dp, if (q.done) p.accent else p.inkFaint, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { if (q.done) Icon(Icons.Outlined.Check, null, tint = readableOn(p.accent)) }; Spacer(Modifier.width(16.dp)); Text(q.text, style = big, color = if (q.done) p.inkFaint else p.ink) } } }
            SectionLabel(t("What was said")); Field(notes, { notes = it.take(4000) }, t("Advice, results and what happens next"), minHeight = 120.dp, tag = "room_notes"); Gap(28.dp)
        }
    }
}

/* ---------------- The PDF ---------------- */

/** The pages, with what they were made from. */
private class Made(val choice: ReportChoice, val named: Boolean, val mine: Mine, val report: Report)

@Composable
fun ReportScreen(store: Store, platform: Platform, nav: Nav, visit: Long?) {
    val p = LocalPalette.current; val mine = rememberMine(store); val s by store.settings.collectAsState(); val custom by store.custom.collectAsState(); val visits by store.visits.collectAsState(); val now = remember { platform.now() }; val to = epochDay(now)
    val v = visit?.let { id -> visits.firstOrNull { it.id == id } }
    val first = (mine.logs.map { epochDay(it.time) } + mine.good.map { it.day }).minOrNull() ?: to
    var range by rememberSaveable { mutableIntStateOf(1) }; var out by rememberSaveable { mutableStateOf(listOf<String>()) }; var named by rememberSaveable { mutableStateOf(true) }
    var detail by rememberSaveable { mutableStateOf(true) }; var notes by rememberSaveable { mutableStateOf(true) }; var meds by rememberSaveable { mutableStateOf(true) }; var reads by rememberSaveable { mutableStateOf(true) }; var days by rememberSaveable { mutableStateOf(false) }; var cycle by rememberSaveable { mutableStateOf(false) }; var photos by rememberSaveable { mutableStateOf(false) }
    val from = (when (range) { 0 -> to - 13; 1 -> to - 29; 2 -> to - 89; else -> first }).coerceAtLeast(minOf(first, to))
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fonts = remember {
        fun g(id: Int) = androidx.core.content.res.ResourcesCompat.getFont(ctx, id)!!
        Fonts(g(R.font.newsreader_medium), g(R.font.dmsans_regular), g(R.font.dmsans_medium), g(R.font.dmsans_semibold)) }
    val choice = ReportChoice(from, to, out.toSet(), v?.concern ?: "", v?.questions?.map { it.text } ?: emptyList(), detail, notes, meds, reads, days, cycle && mine.me.cycle, photos)
    val logs = remember(mine, from) { mine.logs.filter { epochDay(it.time) <= to && Stats.lastDay(it, now) >= from } }
    val made by produceState<Made?>(null, choice, named, mine) { value = withContext(Dispatchers.Default) { Made(choice, named, mine, Report(fonts, ReportData(if (named) mine.me.name else "", mine.logs, mine.good, mine.meds, mine.doses, mine.readings, mine.checkIns, if (mine.me.cycle) mine.flow else emptyList(), custom, s, now) { store.photos.open(it) }, choice)) } }
    val report = made?.report
    val file = t("Symptom summary") + " " + localDate(now)
    // The pages on show can be a moment behind what's ticked. Nothing goes out until they match, so something just unticked is never sent.
    var wanted by remember { mutableStateOf<PdfWay?>(null) }; val ready = made?.takeIf { it.choice == choice && it.named == named && it.mine === mine }?.report
    LaunchedEffect(ready, wanted) { val r = ready; val w = wanted; if (r != null && w != null) { wanted = null; platform.pdf(w, file) { o -> r.write(o) } } }
    fun send(w: PdfWay) { wanted = w }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("PDF for a doctor"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (mine.logs.isEmpty()) { Box(Modifier.padding(20.dp)) { EmptyState(t("Nothing to show yet"), t("Log a few symptoms first, then come back to make a PDF.")) }; return@Column }
            Box(Modifier.padding(horizontal = 20.dp)) { Segmented(listOf(t("2 weeks"), t("30 days"), t("90 days"), t("All")), range) { range = it } }; Gap(16.dp)
            val r = report
            if (r == null) Box(Modifier.fillMaxWidth().height(330.dp), contentAlignment = Alignment.Center) { Text(t("Getting it ready…"), style = Type.body, color = p.inkSoft) }
            else LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.testTag("pages")) { items(r.count, key = { "$it-${r.hashCode()}" }) { i -> Column(horizontalAlignment = Alignment.CenterHorizontally) { PageView(r, i, Modifier.width(236.dp).aspectRatio(Report.W / Report.H.toFloat()).clip(RoundedCornerShape(10.dp)).border(1.dp, p.line, RoundedCornerShape(10.dp))); Gap(6.dp); Text(t("Page %d of %d", i + 1, r.count), style = Type.small, color = p.inkSoft) } } }
            Column(Modifier.padding(horizontal = 20.dp)) {
                SectionLabel(t("What goes in"))
                CalmCard(Modifier.fillMaxWidth()) { ChipFlow {
                    @Composable fun chip(l: String, on: Boolean, tag: String, f: () -> Unit) = SelectChip(t(l), on, Modifier.testTag("in_$tag"), tint = p.accent, onClick = f)
                    if (mine.me.name.isNotBlank()) chip("Name", named, "name") { named = !named }; chip("Day by day", detail, "detail") { detail = !detail }; chip("My notes", notes, "notes") { notes = !notes }
                    if (mine.doses.isNotEmpty()) chip("Medicines", meds, "meds") { meds = !meds }; if (mine.readings.isNotEmpty()) chip("Readings", reads, "reads") { reads = !reads }; if (mine.checkIns.isNotEmpty()) chip("Check-ins", days, "days") { days = !days }
                    if (mine.me.cycle) chip("Cycle", cycle, "cycle") { cycle = !cycle }; if (logs.any { it.photos.isNotEmpty() }) chip("Photos", photos, "photos") { photos = !photos }
                } }
                val top = Stats.top(logs); if (top.size > 1) { SectionLabel(t("Symptoms")); CalmCard(Modifier.fillMaxWidth()) { ChipFlow { top.forEach { x -> SelectChip(Library.get(x.symptom, custom, x.name).name, x.symptom !in out, Modifier.testTag("keep_${x.symptom}"), tint = p.accent) { out = if (x.symptom in out) out - x.symptom else out + x.symptom } } }; Gap(10.dp); Text(t("Untick anything you'd rather keep to yourself."), style = Type.small, color = p.inkSoft) } }
                Gap(14.dp); Text(t("The PDF isn't locked. Anyone who gets it can read it."), style = Type.small, color = p.inkSoft); Gap(20.dp)
            }
        }
        if (mine.logs.isNotEmpty()) {
            // Side by side when they fit; on a narrow phone, with large text or in a language with longer words, Share takes its own line.
            val conf = androidx.compose.ui.platform.LocalConfiguration.current; val roomy = conf.screenWidthDp / conf.fontScale >= if (I18n.locale.language in setOf("en", "zh", "hi")) 330 else 480
            @Composable fun share(m: Modifier) = PrimaryButton(t("Share"), m.testTag("pdf_share"), icon = Icons.Outlined.Share, enabled = report != null) { send(PdfWay.SHARE) }
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!roomy) share(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (roomy) share(Modifier.weight(1.3f).fillMaxHeight()); SecondaryButton(t("Save"), Modifier.weight(1f).fillMaxHeight().testTag("pdf_save")) { send(PdfWay.SAVE) }; SecondaryButton(t("Print"), Modifier.weight(1f).fillMaxHeight().testTag("pdf_print")) { send(PdfWay.PRINT) } }
            }
        }
    }
}

@Composable
private fun PageView(r: Report, page: Int, modifier: Modifier) {
    val img by produceState<ImageBitmap?>(null, r, page) { value = withContext(Dispatchers.Default) { r.picture(page, 720).asImageBitmap() } }
    val i = img; if (i != null) Image(i, t("Page %d of %d", page + 1, r.count), modifier, contentScale = ContentScale.FillBounds) else Box(modifier.background(Color.White))
}
