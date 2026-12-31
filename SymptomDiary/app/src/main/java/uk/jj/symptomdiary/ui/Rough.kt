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
import kotlinx.coroutines.delay

/** Calm, dark and low contrast whatever the theme: nothing moves and nothing is bright. */
private val RoughPalette = palette(true, 0).copy(bg = Color(0xFF0B080C), surface = Color(0xFF17111A), inset = Color(0xFF1F1722), line = Color(0xFF2B2130), ink = Color(0xFFC9B9C4), inkSoft = Color(0xFF9A8A96), inkFaint = Color(0xFF75676F), accent = Color(0xFFB98AA6), low = Color(0xFF4A3447), mid = Color(0xFF7A4C5E), high = Color(0xFFA8776A))

/**
 * Rough-day mode: a dim screen with a few big buttons. Tap a symptom, tap how bad, done. It stays on,
 * even after closing the app, until it's turned off.
 */
@Composable
fun RoughScreen(store: Store, platform: Platform, nav: Nav) {
    val settings by store.settings.collectAsState(); val custom by store.custom.collectAsState()
    val mine = rememberMine(store)
    var bright by remember { mutableStateOf(false) }
    DisposableEffect(bright) { platform.dim(!bright); onDispose { platform.dim(false) } }
    CompositionLocalProvider(LocalPalette provides RoughPalette, LocalReduceMotion provides true) {
        val p = LocalPalette.current
        var step by remember { mutableStateOf<String?>(null) }   // null: the list, "med": medicines, otherwise a symptom
        var undo by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
        LaunchedEffect(undo) { if (undo != null) { delay(8000); undo = null } }
        OnBack(step != null && !nav.support && nav.urgent == null) { step = null }
        val now = platform.now()
        fun log(id: String, level: Int) {
            val now = platform.now()
            val open = mine.logs.firstOrNull { it.ongoing && it.symptom == id }; val name = Library.get(id, custom).name
            if (open != null) { val before = open; store.rate(open.id, level, now); undo = t("%s rated again", name) to { store.saveAll(listOf(before)) } }
            else { val l = Log(store.nextId(), id, name, now, level, ongoing = true, person = mine.me.id); val clear = mine.good.any { it.day == epochDay(now) }; store.save(l); undo = t("%s saved", name) to { store.delete(l.id); if (clear) store.setGoodDay(epochDay(now), true, l.person) } }
            step = null
        }
        Column(Modifier.fillMaxSize().background(p.bg).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (step) { null -> t("Keep it simple"); "med" -> t("What did you take?"); else -> Library.get(step.orEmpty(), custom).name }, style = Type.title, color = p.ink, modifier = Modifier.weight(1f))
                Box(Modifier.size(52.dp).clip(CircleShape).clickable(role = Role.Button) { bright = !bright }, contentAlignment = Alignment.Center) { Icon(if (bright) Icons.Outlined.BrightnessLow else Icons.Outlined.BrightnessHigh, if (bright) t("Dim the screen") else t("Brighten the screen"), tint = p.inkSoft) }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    null -> {
                        val going = mine.logs.filter { it.ongoing }
                        val list = (going.map { it.symptom } + mine.me.favourites + mine.logs.map { it.symptom }).distinct().filter { Library.has(it) || custom.any { c -> c.id == it } }.take(5)
                        if (list.isEmpty()) { Text(t("Log a symptom once, or make a quick list, and it will be here as a big button."), style = Type.body, color = p.inkSoft); Big(t("Log a symptom"), Icons.Outlined.Add) { store.updateSettings { it.copy(rough = false) }; nav.go(Route.Pick()) } }
                        list.forEach { id -> val l = going.firstOrNull { it.symptom == id }; Big(Library.get(id, custom).name, null, if (l != null) Dates.going(now - l.time) else null, "rough_$id") {
                            step = id; if (id in UrgentCards.support) nav.support = true else UrgentCards.forSymptom(id)?.takeIf { it.id !in settings.urgentSeen }?.let { u -> nav.urgent = u; store.updateSettings { it.copy(urgentSeen = it.urgentSeen + u.id) } } } }
                        if (mine.meds.any { !it.gone }) Big(t("I took something"), Icons.Outlined.Medication, tag = "rough_med") { step = "med" }
                        if (going.isNotEmpty()) Big(if (going.size == 1) t("It's over") else t("They're all over"), Icons.Outlined.Check, tag = "rough_over") { store.saveAll(going.map { it.copy(ongoing = false, end = maxOf(platform.now(), it.time)) }); undo = t("Marked as over") to { store.saveAll(going) } }
                        Big(t("Breathe slowly"), Icons.Outlined.Air, tag = "rough_breathe") { nav.go(Route.Breathe) }
                    }
                    "med" -> { mine.meds.filter { !it.gone }.forEach { m -> Big(m.name, null, m.usual.ifBlank { null }, "rough_med_${m.name}") { if (step == "med") { val d = Dose(store.nextId(), m.id, platform.now(), m.usual, person = mine.me.id); store.saveDose(d); undo = t("%s saved", m.name) to { store.deleteDose(d.id) }; step = null } } }; Big(t("Back"), Icons.AutoMirrored.Outlined.ArrowBack) { step = null } }
                    else -> {
                        // A second quick tap can arrive after the first has been dealt with, so each button checks it's still wanted.
                        val id = step.orEmpty()
                        listOf(2 to "Mild", 5 to "Moderate", 8 to "Severe").forEach { (v, w) -> Big(t(w), null, tag = "rough_$v", fill = p.level(v)) { if (step == id) log(id, v) } }
                        UrgentCards.forSymptom(id)?.let { u -> Big(t("When to get help now"), Icons.Outlined.HealthAndSafety) { nav.urgent = u } }
                        Big(t("Back"), Icons.AutoMirrored.Outlined.ArrowBack) { step = null }
                    }
                }
                Gap(8.dp)
            }
            undo?.let { u -> val (w, back) = u; Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp)).background(p.inset).padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(w, style = Type.body, color = p.ink, modifier = Modifier.weight(1f)); TextButtonCalm(t("Undo"), Modifier.testTag("rough_undo"), color = p.accent) { if (undo === u) { Taps.moved(); undo = null; back() } } } }
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) { SecondaryButton(t("Back to the full app"), Modifier.fillMaxWidth().testTag("rough_off")) { store.updateSettings { it.copy(rough = false) } } }
        }
    }
}

@Composable
private fun Big(text: String, icon: ImageVector?, sub: String? = null, tag: String = "", fill: Color? = null, onClick: () -> Unit) {
    val p = LocalPalette.current; val c = fill ?: p.surface
    Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(RoundedCornerShape(26.dp)).background(c).border(1.dp, p.line, RoundedCornerShape(26.dp)).testTag(tag).clickable(role = Role.Button) { Taps.moved(); onClick() }.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, tint = p.accent, modifier = Modifier.size(26.dp)); Spacer(Modifier.width(16.dp)) }
        val ink = if (fill != null) readableOn(fill) else p.ink
        Column { Text(text, style = Type.title.copy(fontSize = Type.title.fontSize * 0.92f), color = ink); if (sub != null) Text(sub, style = Type.small, color = if (fill != null) ink else p.inkSoft) }
    }
}
