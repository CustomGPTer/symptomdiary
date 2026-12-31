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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.ImeAction

/** A search box with a clear button. */
@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    OutlinedTextField(value, onChange, modifier.fillMaxWidth().testTag("search"), singleLine = true, shape = CircleShape, textStyle = Type.body.copy(color = p.ink),
        placeholder = { Text(hint, style = Type.body, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = p.inkSoft) },
        trailingIcon = if (value.isNotEmpty()) ({ Box(Modifier.size(48.dp).clip(CircleShape).clickable { onChange("") }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, t("Clear‖button"), tint = p.inkSoft) } }) else null,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface))
}

/** Choosing symptoms: your own list, by pointing at a body, or the whole library. Several can be chosen at once. */
@Composable
fun PickScreen(store: Store, nav: Nav, toFavourites: Boolean) {
    val p = LocalPalette.current
    val mine = rememberMine(store); val s = mine.me; val logs = mine.logs
    val custom by store.custom.collectAsState()
    val kept = LocalDraft.current
    var q by rememberDraft("q") { mutableStateOf("") }
    var way by rememberDraft("way") { mutableIntStateOf(if (toFavourites || s.favourites.isEmpty() && logs.isEmpty()) 1 else 0) }
    var chosen by rememberDraft("chosen") { mutableStateOf(listOf<String>()) }
    var areas by rememberDraft("areas") { mutableStateOf(listOf<String>()) }
    var category by rememberDraft("category") { mutableIntStateOf(-1) }
    var adding by rememberDraft("adding") { mutableStateOf(false) }
    Unsaved(chosen.isNotEmpty() || adding)
    val toggle = { id: String -> chosen = if (id in chosen) chosen - id else chosen + id }
    val hits = remember(q, custom, I18n.locale) { Library.search(q, custom) }
    OnBack(!nav.support && nav.urgent == null && (q.isNotEmpty() || category >= 0 && way == 2)) { if (q.isNotEmpty()) q = "" else category = -1 }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (toFavourites) t("Add to your quick list") else t("What are you feeling?"), onBack = { nav.back() }, closeIcon = Icons.Outlined.Close)
        SearchBox(q, { q = it }, t("Search, or say it your way"), Modifier.padding(horizontal = 20.dp))
        if (q.isBlank()) { Gap(12.dp); Box(Modifier.padding(horizontal = 20.dp)) { Segmented(listOf(t("Yours"), t("Body"), t("All")), way) { way = it } } }
        Gap(8.dp)
        Box(Modifier.weight(1f)) {
            when {
                q.isNotBlank() -> LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    items(hits, key = { it.id }) { SymptomRow(it, it.id in chosen, matched(it, q)) { toggle(it.id) } }
                    item {
                        Gap(8.dp)
                        CalmCard(Modifier.fillMaxWidth().testTag("add_own"), onClick = { adding = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBubble(Icons.Outlined.Add, 42.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                                Column { Text(t("Add “%s”", q.trim()), style = Type.bodyMedium, color = p.ink); Text(t("As your own symptom"), style = Type.small, color = p.inkSoft) }
                            }
                        }
                        Gap(20.dp)
                    }
                }
                way == 0 -> {
                    val recent = logs.map { it.symptom }.distinct().filter { it !in s.favourites && (Library.has(it) || custom.any { c -> c.id == it }) }.take(12)
                    val own = custom.map { it.id }.filter { it !in s.favourites && it !in recent }
                    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                        if (s.favourites.isEmpty() && recent.isEmpty() && own.isEmpty()) item { EmptyState(t("Nothing here yet"), t("What you log most will gather here. For now, search, point at the body, or look through the whole list.")) }
                        if (s.favourites.isNotEmpty()) { item { SectionLabel(t("Quick list")) }; items(s.favourites, key = { "f$it" }) { id -> SymptomRow(Library.get(id, custom), id in chosen) { toggle(id) } } }
                        if (recent.isNotEmpty()) { item { SectionLabel(t("Logged lately")) }; items(recent, key = { "r$it" }) { id -> SymptomRow(Library.get(id, custom), id in chosen) { toggle(id) } } }
                        if (own.isNotEmpty()) { item { SectionLabel(t("Your own")) }; items(own, key = { "o$it" }) { id -> SymptomRow(Library.get(id, custom), id in chosen) { toggle(id) } } }
                        item { Gap(20.dp) }
                    }
                }
                way == 1 -> BodyPick(areas, { areas = it }, custom, chosen, toggle)
                category < 0 -> LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
                    items(Library.categories.size) { i ->
                        CalmCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { category = i }, padding = PaddingValues(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBubble(categoryIcon(i), 42.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                                Text(t(Library.categories[i]), style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
                                val n = Library.all.count { it.category == i && it.id in chosen }
                                if (n > 0) Pill("$n", p.accent) else Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint)
                            }
                        }
                    }
                }
                else -> LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                    item { Row(Modifier.clip(CircleShape).clickable { category = -1 }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, tint = p.accent, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(t(Library.categories[category]), style = Type.heading, color = p.ink) } }
                    items(Library.all.filter { it.category == category }.sortedBy { it.name }, key = { it.id }) { SymptomRow(it, it.id in chosen) { toggle(it.id) } }
                    item { Gap(20.dp) }
                }
            }
        }
        AnimatedVisibility(chosen.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth().background(p.surface)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
                Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text(chosen.joinToString(", ") { Library.get(it, custom).name }, style = Type.small, color = p.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis); Gap(10.dp)
                    PrimaryButton(if (toFavourites) t("Add to quick list") else tn(chosen.size, "Rate %d symptom", "Rate %d symptoms"), Modifier.fillMaxWidth().testTag("pick_next"), color = p.accent) {
                        if (toFavourites) { store.updateMe { it.copy(favourites = (it.favourites + chosen).distinct()) }; nav.back() }
                        else nav.replace(Route.Rate(chosen, areas = areas))
                    }
                }
            }
        }
    }
    if (adding) OwnForm(q.trim(), onClose = { adding = false; kept?.forget("own_") }) { name, kind -> val c = store.addCustom(name, kind, Body.parts(areas)); if (c.id !in chosen) chosen = chosen + c.id; adding = false; kept?.forget("own_"); q = "" }
}

/** Which everyday word matched, when it isn't in the name itself. */
private fun matched(s: Symptom, q: String): String? {
    val n = q.trim().lowercase(); if (s.name.lowercase().contains(n) || s.words.isBlank()) return null
    return s.words.split(',').map { it.trim() }.firstOrNull { it.contains(n) }
}

@Composable
private fun SymptomRow(s: Symptom, on: Boolean, also: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    val bg by animateColorAsState(if (on) p.accentSoft else p.surface, tween(180), label = "row")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 7.dp).clip(RoundedCornerShape(20.dp)).background(bg).border(1.dp, if (on) p.accent else p.line, RoundedCornerShape(20.dp)).testTag("s_${s.id}")
            .toggleable(on, role = Role.Checkbox) { onClick() }.padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) { Text(s.name, style = Type.bodyMedium, color = p.ink); if (also != null) Text(t("Also called: %s", also), style = Type.small, color = p.inkSoft) }
        Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) p.accent else Color.Transparent).border(1.5.dp, if (on) p.accent else p.inkFaint, CircleShape), contentAlignment = Alignment.Center) { if (on) Icon(Icons.Outlined.Check, null, tint = readableOn(p.accent), modifier = Modifier.size(17.dp)) }
    }
}

/** Point at where it is, then choose from what people feel there. */
@Composable
private fun BodyPick(areas: List<String>, onAreas: (List<String>) -> Unit, custom: List<Custom>, chosen: List<String>, toggle: (String) -> Unit) {
    val p = LocalPalette.current
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val found = remember(areas, custom) { if (areas.isEmpty()) emptyList() else Library.forParts(Body.parts(areas), custom) }
    LazyColumn(state = list, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
        item { BodyChooser(areas, onAreas) }
        if (areas.isEmpty()) item { Text(t("Tap where you feel it. Tap again to take it off."), style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) }
        else {
            item { SectionLabel(areas.joinToString { Body.name(it) }) }
            items(found, key = { it.id }) { SymptomRow(it, it.id in chosen) { toggle(it.id) } }
        }
        item { Gap(20.dp) }
    }
}

/** The figure with its front, back and close-up views. */
@Composable
fun BodyChooser(areas: List<String>, onAreas: (List<String>) -> Unit) {
    val p = LocalPalette.current
    var back by rememberSaveable { mutableStateOf(false) }
    var close by rememberSaveable { mutableStateOf<String?>(null) }
    val view = Body.views.firstOrNull { it.id == close } ?: if (back) Body.back else Body.front
    val flip = { a: BodyArea -> onAreas(if (a.id in areas) areas - a.id else areas + a.id) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (close != null) SecondaryButton(t("Whole body"), icon = Icons.Outlined.ZoomOutMap) { close = null }
            else SecondaryButton(if (back) t("Show the front") else t("Show the back"), Modifier.testTag("flip"), icon = Icons.Outlined.Cameraswitch) { back = !back }
        }
        Gap(10.dp)
        AnimatedContent(view.id, transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) }, label = "view", contentAlignment = Alignment.TopCenter) { id ->
            BodyFigure(Body.views.first { it.id == id }, areas.toSet(), Modifier.height(if (id == "front" || id == "back") 440.dp else 330.dp), onTap = flip)
        }
        // A closer look at the last place touched, if it has one.
        val near = if (close == null) areas.lastOrNull { Body.closeUp(it) != null && view.areas.any { a -> a.id == it } } else null
        if (near != null) { Gap(6.dp); TextButtonCalm(t("Look closer: %s", Body.name(near)), color = p.accent) { close = Body.closeUp(near)!!.id } }
        if (areas.isNotEmpty()) { Gap(4.dp); Text(areas.joinToString { Body.name(it) }, style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center) }
    }
}

/** Naming the person's own symptom and saying roughly what kind it is, so the right questions are asked. */
@Composable
fun OwnForm(start: String, onClose: () -> Unit, onAdd: (String, String) -> Unit) {
    val p = LocalPalette.current
    val given = start.replaceFirstChar { it.uppercase() }.take(60)
    var name by rememberDraft("own_name") { mutableStateOf(given) }
    var kind by rememberDraft("own_kind") { mutableStateOf("general") }
    val close = leaving(name != given || kind != "general", onClose)
    Column(Modifier.fillMaxSize().background(p.bg).imePadding()) {
        TopBar(t("Your own symptom"), onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Gap(8.dp); Text(t("What do you call it?"), style = Type.bodyMedium, color = p.ink); Gap(8.dp)
            Field(name, { name = it.take(60) }, t("Your own words"), single = true, tag = "own_name"); Gap(22.dp)
            Text(t("What kind of thing is it?"), style = Type.bodyMedium, color = p.ink); Gap(4.dp)
            Text(t("This decides which questions you're offered when you log it."), style = Type.small, color = p.inkSoft); Gap(12.dp)
            ChipFlow { listOf("general" to "Something else", "pain" to "Pain", "skin" to "Skin", "stomach" to "Stomach", "breath" to "Breathing", "nerve" to "Tingling or numbness", "energy" to "Energy", "mood" to "Mood", "sleep" to "Sleep", "move" to "Movement").forEach { (k, n) -> SelectChip(t(n), kind == k, tint = p.accent) { kind = k } } }
            Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add"), Modifier.fillMaxWidth().testTag("own_add"), enabled = name.isNotBlank(), color = if (name.isNotBlank()) p.accent else null) { onAdd(name.trim(), kind) } }
    }
}

fun categoryIcon(i: Int): ImageVector = when (Library.categories.getOrNull(i)) {
    "Head and face" -> Icons.Outlined.Face; "Eyes" -> Icons.Outlined.Visibility; "Ears and hearing" -> Icons.Outlined.Hearing; "Nose and throat" -> Icons.Outlined.Air
    "Mouth and teeth" -> Icons.Outlined.SentimentSatisfied; "Chest and breathing" -> Icons.Outlined.Air; "Heart and circulation" -> Icons.Outlined.MonitorHeart; "Stomach and digestion" -> Icons.Outlined.Restaurant
    "Bowels" -> Icons.Outlined.Wc; "Bladder and kidneys" -> Icons.Outlined.WaterDrop; "Joints and muscles" -> Icons.Outlined.FitnessCenter; "Back and neck" -> Icons.Outlined.AirlineSeatReclineNormal
    "Nerves and senses" -> Icons.Outlined.Bolt; "Movement and balance" -> Icons.AutoMirrored.Outlined.DirectionsWalk; "Skin" -> Icons.Outlined.Texture; "Hair and nails" -> Icons.Outlined.ContentCut
    "Energy and whole body" -> Icons.Outlined.BatteryChargingFull; "Sleep" -> Icons.Outlined.Bedtime; "Mood and feelings" -> Icons.Outlined.Mood; "Thinking and memory" -> Icons.Outlined.Psychology
    "Periods and hormones" -> Icons.Outlined.CalendarMonth; "Sexual health" -> Icons.Outlined.FavoriteBorder; "Pregnancy and after birth" -> Icons.Outlined.PregnantWoman; "Babies and children" -> Icons.Outlined.ChildCare
    "Treatment and medicines" -> Icons.Outlined.Medication; else -> Icons.Outlined.EventRepeat
}
