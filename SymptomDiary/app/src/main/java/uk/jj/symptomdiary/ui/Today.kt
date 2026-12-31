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
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val mine = rememberMine(store); val logs = mine.logs; val good = mine.good; val me = mine.me
    val custom by store.custom.collectAsState()
    var now by remember { mutableLongStateOf(platform.now()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = platform.now() } }
    androidx.lifecycle.compose.LifecycleResumeEffect(platform) { now = platform.now(); onPauseOrDispose {} }
    val today = localDate(now); val day = today.toEpochDay()
    val todays = logs.filter { epochDay(it.time) == day }
    val going = logs.filter { it.ongoing }
    val isGood = good.any { it.day == day }
    val lasting = remember(logs, day) { day in Stats.peaks(logs, emptyList(), now) }
    val hour = hourOf(now); val sky = skyAt(hour, p.dark)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().heightIn(min = 268.dp).clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))) {
            DuskField(hour, Modifier.matchParentSize())
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 12.dp, top = 10.dp, bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Dates.day(today), style = Type.smallMedium, color = sky.ink, modifier = Modifier.weight(1f))
                    Box(Modifier.size(48.dp).clip(CircleShape).testTag("rough_on").clickable(role = Role.Button) { store.updateSettings { it.copy(rough = true) } }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ModeNight, t("Rough-day mode"), tint = sky.ink) }
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { nav.go(Route.Settings) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Settings, t("Settings"), tint = sky.ink) }
                }
                Gap(14.dp)
                val hi = t(when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; else -> "Good evening" })
                Text(if (me.id != 1L) t("%s's diary", me.shown()) else if (me.name.isBlank()) hi else "$hi, ${me.name}", style = Type.display, color = sky.ink, modifier = Modifier.fillMaxWidth(0.78f))
                Gap(8.dp)
                Text(when {
                    isGood -> t("No symptoms today. That's worth remembering.")
                    todays.isEmpty() && going.isEmpty() -> t("Nothing logged yet today.")
                    todays.isEmpty() -> tn(going.size, "%d symptom still going.", "%d symptoms still going.")
                    else -> tn(todays.size, "%d symptom logged today.", "%d symptoms logged today.")
                }, style = Type.body, color = sky.ink, modifier = Modifier.fillMaxWidth(0.72f))
                if (mine.many) Row(Modifier.padding(top = 14.dp).clip(CircleShape).background(sky.ink.copy(alpha = 0.14f)).testTag("who").clickable(role = Role.Button, onClickLabel = t("Change person")) { nav.go(Route.People) }.padding(start = 5.dp, top = 5.dp, bottom = 5.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) { Face(me, 32.dp); Spacer(Modifier.width(10.dp)); Text(me.shown(), style = Type.smallMedium, color = sky.ink); Spacer(Modifier.width(6.dp)); Icon(Icons.Outlined.UnfoldMore, null, tint = sky.ink, modifier = Modifier.size(18.dp)) }
            }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Gap(18.dp)
            PrimaryButton(t("Log a symptom"), Modifier.fillMaxWidth().testTag("log_big"), icon = Icons.Outlined.Add, color = p.accent) { nav.go(Route.Pick()) }
            // Only offered when it could be true: nothing logged today, nothing still going, and nothing from yesterday that lasted into today.
            if (todays.isEmpty() && going.isEmpty() && !lasting) {
                Gap(10.dp)
                SecondaryButton(if (isGood) t("No symptoms today") else t("I've had no symptoms today"), Modifier.fillMaxWidth().testTag("good"), icon = if (isGood) Icons.Filled.CheckCircle else Icons.Outlined.WbSunny) { store.setGoodDay(day, !isGood, me.id) }
                if (isGood) Text(t("Tap again to undo. Logging a symptom later will clear it."), style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }

            if (going.isNotEmpty()) {
                SectionLabel(t("Still going"))
                going.forEach { l -> GoingCard(l, Library.get(l.symptom, custom, l.name).name, now, s.simpleScale, onRate = { v -> store.rate(l.id, v, platform.now()); now = platform.now() }, onOver = { store.finish(l.id, platform.now()) }) { nav.go(Route.Detail(l.id)) }; Gap(10.dp) }
            }

            visitForToday(store.visits.collectAsState().value, me.id, now)?.let { v -> val soon = epochDay(v.time!!) <= day
                Gap(16.dp); CalmCard(Modifier.fillMaxWidth().testTag("visit_card"), onClick = { nav.go(if (soon) Route.Room(v.id) else Route.VisitOf(v.id)) }, border = if (soon) p.accent.copy(alpha = 0.45f) else null) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(Icons.AutoMirrored.Outlined.EventNote, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(v.title(), style = Type.bodyMedium, color = p.ink); Text(whenSaid(v, now) + " · " + if (soon) t("Open it in large print") else t("Get ready"), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } }
            }
            // Asked once, an hour or more after a medicine was taken, while it can still be remembered.
            mine.doses.firstOrNull { it.helped == 0 && now - it.time in HOUR_MS..DAY_MS }?.let { d ->
                Gap(16.dp); CalmCard(Modifier.fillMaxWidth().testTag("did_it_help"), border = p.accent.copy(alpha = 0.45f)) { Text(t("Did %s help?", mine.meds.firstOrNull { it.id == d.med }?.name ?: t("your medicine")), style = Type.heading, color = p.ink); Text(t("Taken at %s", (if (epochDay(d.time) == day) "" else t("Yesterday") + ", ") + Dates.time(d.time)), style = Type.small, color = p.inkSoft); Gap(12.dp); HelpChips(0) { v -> store.saveDose(d.copy(helped = v)) } }
            }
            if (s.checkIn && hour >= 17 && mine.checkIns.none { it.day == day }) { Gap(16.dp); CalmCard(Modifier.fillMaxWidth().testTag("evening"), onClick = { nav.go(Route.CheckIn(day)) }) { Row(verticalAlignment = Alignment.CenterVertically) { IconBubble(Icons.Outlined.NightsStay, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(t("How was the day?"), style = Type.bodyMedium, color = p.ink); Text(t("A quick look back, under a minute"), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } } }

            SectionLabel(t("One tap")) { TextButtonCalm(t("Edit"), color = p.accent) { nav.go(Route.QuickList) } }
            if (me.favourites.isEmpty()) CalmCard(Modifier.fillMaxWidth(), onClick = { nav.go(Route.Pick(toFavourites = true)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(Icons.AutoMirrored.Outlined.PlaylistAdd, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                    Column { Text(t("Make your quick list"), style = Type.bodyMedium, color = p.ink); Text(t("The symptoms you get most, one tap away"), style = Type.small, color = p.inkSoft) }
                }
            } else me.favourites.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { id -> QuickTile(Library.get(id, custom), logs.firstOrNull { it.symptom == id }, now, Modifier.weight(1f).fillMaxHeight()) { nav.go(Route.Rate(listOf(id))) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            SectionLabel(t("Also log"))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AlsoTile(Icons.Outlined.Medication, t("Medicine"), "also_med", Modifier.weight(1f)) { nav.go(Route.Medicines) }
                AlsoTile(Icons.Outlined.MonitorHeart, t("Reading"), "also_read", Modifier.weight(1f)) { nav.go(Route.Readings) }
                if (me.cycle) AlsoTile(Icons.Outlined.CalendarMonth, Cycle.day(mine.flow, day)?.let { t("Day %d", it) } ?: t("Cycle"), "also_cycle", Modifier.weight(1f)) { nav.go(Route.Cycle) }
                AlsoTile(Icons.Outlined.NightsStay, t("Check-in"), "also_day", Modifier.weight(1f)) { nav.go(Route.CheckIn(day)) }
            }

            SectionLabel(t("Last 14 days"))
            CalmCard(Modifier.fillMaxWidth()) { FortnightWave(logs, good, today) }

            val items = remember(mine, day) { dayItems(mine, day) }
            if (items.isNotEmpty()) {
                SectionLabel(t("Today"))
                items.forEach { ItemRow(it, mine, custom, s, now, nav); Gap(8.dp) }
            }
            Gap(28.dp)
        }
    }
}

@Composable
private fun AlsoTile(icon: ImageVector, label: String, tag: String, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    CalmCard(modifier.fillMaxHeight().testTag(tag), onClick = onClick, padding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Icon(icon, null, tint = p.accent, modifier = Modifier.size(24.dp)); Gap(6.dp); Text(label, style = Type.smallMedium, color = p.ink, textAlign = TextAlign.Center, maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(9.sp, Type.smallMedium.fontSize, 0.5.sp)) }
    }
}

@Composable
private fun QuickTile(sy: Symptom, last: Log?, now: Long, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    CalmCard(modifier.testTag("quick_${sy.id}"), onClick = onClick, padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        ButtonText(sy.name, Type.bodyMedium, p.ink, 3, TextAlign.Start)
        Spacer(Modifier.weight(1f)); Gap(6.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (last != null) { Box(Modifier.size(10.dp).clip(CircleShape).background(p.level(last.peak))); Spacer(Modifier.width(7.dp)) }
            ButtonText(if (last == null) t("Not logged yet") else ago(last.time, now), Type.small.copy(fontSize = Type.small.fontSize * 0.92f), p.inkSoft, 3, TextAlign.Start)
        }
    }
}

/** "Today", "Yesterday" or "5 days ago", by calendar day. */
fun ago(time: Long, now: Long): String = when (val d = (epochDay(now) - epochDay(time)).toInt()) { in Int.MIN_VALUE..0 -> t("Today"); 1 -> t("Yesterday"); else -> t("%d days ago", d) }

@Composable
private fun GoingCard(l: Log, name: String, now: Long, simple: Boolean, onRate: (Int) -> Unit, onOver: () -> Unit, onOpen: () -> Unit) {
    val p = LocalPalette.current
    var rating by remember(l.id) { mutableStateOf<Float?>(null) }
    CalmCard(Modifier.fillMaxWidth(), border = p.level(l.latest).copy(alpha = 0.55f), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelDisc(l.latest, simple = simple); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Text(name, style = Type.heading, color = p.ink); Text(Dates.going(now - l.time), style = Type.small, color = p.inkSoft) }
        }
        Gap(12.dp)
        val r = rating
        if (r != null) {
            LevelPicker(Math.round(r), simple) { rating = it.toFloat() }
            Gap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(t("Cancel"), Modifier.weight(1f)) { rating = null }
                PrimaryButton(t("Save"), Modifier.weight(1f).testTag("rate_save"), color = p.accent) { onRate(Math.round(r)); rating = null }
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(t("Rate again"), Modifier.weight(1f).testTag("rate_again")) { rating = l.latest.toFloat() }
            PrimaryButton(t("It's over"), Modifier.weight(1f).testTag("over"), color = p.accent, onClick = onOver)
        }
    }
}

/** One entry in a list. */
@Composable
fun LogRow(l: Log, name: String, now: Long, simple: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelDisc(l.peak, 42.dp, simple); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = Type.bodyMedium, color = p.ink)
                val bits = listOfNotNull(Dates.time(l.time), if (l.ongoing) t("Still going") else l.end?.takeIf { it > l.time }?.let { t("Lasted %s", Dates.span(it - l.time)) }, l.areas.takeIf { it.isNotEmpty() }?.joinToString { Body.name(it) })
                Text(bits.joinToString(" · "), style = Type.small, color = p.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (l.note.isNotBlank()) Text(l.note, style = Type.small, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint)
        }
    }
}

/**
 * The worst rating of each of the last 14 days, joined into a wave. A day with no symptoms sits at the bottom with an open ring;
 * a day with nothing logged is left as a small tick, because not logging isn't the same as a good day.
 */
@Composable
private fun FortnightWave(logs: List<Log>, good: List<GoodDay>, today: java.time.LocalDate) {
    val p = LocalPalette.current
    val days = (13 downTo 0).map { today.minusDays(it.toLong()) }
    val peaks = remember(logs, good) { Stats.peaks(logs, good) }; val levels = days.map { d -> peaks[d.toEpochDay()] }
    if (levels.all { it == null }) { EmptyState(t("Your pattern starts here"), t("Each day you log becomes a point on this wave.")); return }
    val said = days.zip(levels).joinToString { (d, l) -> "${Dates.short(d)}: " + (l?.toString() ?: t("nothing logged")) }
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = said }) {
        val padX = 10.dp.toPx(); val top = 12.dp.toPx(); val bottom = size.height - 12.dp.toPx()
        fun at(i: Int, v: Int) = Offset(padX + (size.width - 2 * padX) * i / 13f, bottom - (bottom - top) * v / 10f)
        for (g in listOf(0, 5, 10)) drawLine(p.line, Offset(padX, at(0, g).y), Offset(size.width - padX, at(0, g).y), 1.dp.toPx())
        // Only neighbouring logged days are joined, so a gap never looks like a measured line.
        var run = mutableListOf<Offset>()
        fun flush() { if (run.size > 1) { val path = smooth(run); drawPath(path, p.accent.copy(alpha = 0.15f), style = androidx.compose.ui.graphics.drawscope.Stroke(9.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)); drawPath(path, p.accent, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)) }; run = mutableListOf() }
        levels.forEachIndexed { i, v -> if (v == null) flush() else run.add(at(i, v)) }; flush()
        levels.forEachIndexed { i, v ->
            if (v == null) drawLine(p.inkFaint, at(i, 0) - Offset(0f, 4.dp.toPx()), at(i, 0) + Offset(0f, 4.dp.toPx()), 1.5.dp.toPx())
            else { drawCircle(p.surface, 7.dp.toPx(), at(i, v)); if (v == 0) drawCircle(p.accent, 4.5.dp.toPx(), at(i, v), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) else drawCircle(p.level(v), 5.dp.toPx(), at(i, v)) }
        }
    }
    Row(Modifier.fillMaxWidth()) { days.forEach { Text(Dates.letter(it), style = Type.small.copy(fontSize = Type.small.fontSize * 0.8f), color = if (it == today) p.accent else p.inkFaint, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
    Gap(8.dp)
    Text(t("The worst rating each day. A ring is a day with no symptoms, a tick is a day with nothing logged."), style = Type.small.copy(fontSize = Type.small.fontSize * 0.9f), color = p.inkSoft)
}
