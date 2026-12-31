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

/**
 * The A to Z. Symptoms are ticked by the person, and every condition that can include one of them is listed from A to Z.
 * It never says which is likelier, leaves any out, or suggests what to do about one.
 */
@Composable
fun LookupScreen(store: Store, platform: Platform, nav: Nav, start: List<String>) {
    val p = LocalPalette.current; val mine = rememberMine(store); val custom by store.custom.collectAsState()
    val lately = remember(mine) { Stats.top(mine.logs.filter { it.time > platform.now() - 90 * DAY_MS }).map { it.symptom } }
    val offered = (start + lately).distinct().filter { Library.has(it) }.take(14)
    var chosen by rememberSaveable { mutableStateOf(start.filter { Library.has(it) }) }; var q by rememberSaveable { mutableStateOf("") }
    val rows = remember(chosen, q) { val all = if (chosen.isEmpty()) Conditions.sorted().map { it to emptyList() } else Conditions.including(chosen); if (q.isBlank()) all else all.filter { (c, _) -> (c.name + " " + c.english).contains(q.trim(), ignoreCase = true) } }
    val unknown = chosen.filter { !Conditions.knows(it) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Conditions A to Z"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).testTag("lookup"), contentPadding = PaddingValues(horizontal = 20.dp)) {
            item { Text(t("A reference list, always in A to Z order. It can't tell you which of these you have, if any. Most symptoms have many possible causes, and some everyday ones aren't listed. No doctor has checked this list, so read the NHS page for the full picture."), style = Type.body, color = p.inkSoft); Gap(12.dp)
                CalmCard(Modifier.fillMaxWidth(), onClick = { nav.go(Route.UrgentList) }, padding = PaddingValues(14.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.HealthAndSafety, null, tint = p.accent); Spacer(Modifier.width(12.dp)); Text(t("When to get help now"), style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } }
                if (offered.isNotEmpty()) { SectionLabel(t("Can include")); ChipFlow { offered.forEach { id -> SelectChip(Library.get(id, custom).name, id in chosen, Modifier.testTag("want_$id"), tint = p.accent) { chosen = if (id in chosen) chosen - id else chosen + id } } } }
                Gap(12.dp); SearchBox(q, { q = it }, t("Find a condition"), Modifier)
                if (unknown.isNotEmpty()) { Gap(8.dp); Text(t("Nothing in the list includes %s.", unknown.joinToString { Library.get(it, custom).name }), style = Type.small, color = p.inkSoft) }
                SectionLabel(tn(rows.size, "%d condition, A to Z", "%d conditions, A to Z")) }
            items(rows, key = { it.first.page }) { (c, has) ->
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 8.dp).testTag("condition_${c.page}"), onClick = { nav.go(Route.ConditionOf(c.page, chosen)) }, padding = PaddingValues(horizontal = 16.dp, vertical = 13.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(c.name, style = Type.bodyMedium, color = p.ink); Text(if (has.isEmpty()) t(c.what) else t("Can include: %s", has.joinToString { Library.get(it, custom).name.small() }), style = Type.small, color = p.inkSoft) }; Icon(Icons.Outlined.ChevronRight, null, tint = p.inkFaint) } } }
            item { if (rows.isEmpty()) EmptyState(t("Nothing matches"), t("Try another word, or untick a symptom.")); Gap(28.dp) }
        }
    }
}

@Composable
fun ConditionScreen(store: Store, platform: Platform, nav: Nav, r: Route.ConditionOf) {
    val p = LocalPalette.current; val c = Conditions.find(r.page); val mine = rememberMine(store); val custom by store.custom.collectAsState(); if (c == null) { LaunchedEffect(Unit) { nav.backFrom(r) }; return }
    val logged = remember(mine) { mine.logs.map { it.symptom }.toSet() }; var asked by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar("", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(c.name, style = Type.display, color = p.ink); Gap(6.dp); Text(t(c.what) + ".", style = Type.body, color = p.inkSoft); Gap(18.dp)
            CalmCard(Modifier.fillMaxWidth()) {
                Text(t("Can include"), style = Type.heading, color = p.ink); Gap(10.dp)
                // Names for a flare of a condition the person already knows they have are only shown if they've logged one.
                c.items.filter { l -> Library.get(l[0], custom).category != 25 || l.any { it in logged } }.forEach { ids -> val yours = ids.filter { it in logged }; Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { if (yours.isNotEmpty()) Icon(Icons.Outlined.Check, null, tint = p.accent, modifier = Modifier.size(18.dp)) else Box(Modifier.size(5.dp).background(p.inkFaint, CircleShape)) }; Spacer(Modifier.width(10.dp)); Text(Library.get(ids[0], custom).name + yours.filter { it != ids[0] }.let { y -> if (y.isEmpty()) "" else " (" + y.joinToString { Library.get(it, custom).name.small() } + ")" }, style = Type.body, color = p.ink) } }
                if (c.items.any { l -> l.any { it in logged } }) { Gap(10.dp); Text(t("A tick is something in your diary. Many conditions share the same symptoms, so ticks don't mean you have this one."), style = Type.small, color = p.inkSoft) }
            }
            Gap(16.dp); PrimaryButton(t("Read about it on nhs.uk"), Modifier.fillMaxWidth().testTag("read_nhs"), icon = Icons.AutoMirrored.Outlined.OpenInNew) { platform.openUrl(c.url) }; Gap(10.dp)
            SecondaryButton(if (asked) t("Added to your questions") else t("Add to my questions"), Modifier.fillMaxWidth().testTag("ask_about"), icon = if (asked) Icons.Outlined.Check else Icons.Outlined.Add) { if (!asked) { addQuestion(store, platform.now(), t("Could this be %s?", c.name)); asked = true } }
            Gap(12.dp); Text(t("Opens in your browser. Your symptoms aren't sent."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}
