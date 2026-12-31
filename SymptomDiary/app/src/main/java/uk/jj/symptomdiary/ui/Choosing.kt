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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.symptomdiary.data.*
import uk.jj.symptomdiary.logic.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import java.util.Locale

/** Minutes after midnight as a clock time. */
fun clock(minute: Int): String = "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)

/** Two quiet reminders, both off to start with. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var picking by remember { mutableStateOf(false) }; var refused by remember { mutableStateOf(false) }
    // The permission is only asked for when a reminder is first turned on.
    fun turn(on: Boolean, change: (Settings, Boolean) -> Settings) {
        fun set(v: Boolean) { store.updateSettings { change(it, v) }; platform.remindersChanged() }
        if (!on || platform.canNotify()) { refused = false; set(on) } else platform.askNotify { ok -> refused = !ok; if (ok) set(true) }
    }
    // Looked at again on coming back, in case it was changed in the phone's settings.
    var allowed by remember { mutableStateOf(platform.canNotify()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(s.remind, s.remindVisits, refused) { allowed = platform.canNotify(); onPauseOrDispose { } }
    val blocked = !allowed && (refused || s.remind || s.remindVisits)
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Reminders"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(t("Both are off unless you turn them on. The words never mention symptoms or health, so they stay private on a lock screen."), style = Type.body, color = p.inkSoft); Gap(16.dp)
            if (blocked) { CalmCard(Modifier.fillMaxWidth().padding(bottom = 14.dp), border = p.danger.copy(alpha = 0.55f)) { Text(t("Notifications are turned off for this app"), style = Type.heading, color = p.ink); Gap(4.dp); Text(t("Your phone won't show reminders until you allow them."), style = Type.body, color = p.inkSoft); Gap(10.dp); SecondaryButton(t("Open phone settings"), Modifier.fillMaxWidth()) { platform.openNotificationSettings() } } }
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                SwitchRow(Icons.Outlined.WbTwilight, t("Daily moment"), t("Skipped on days you've already logged"), s.remind, Modifier.testTag("remind")) { v -> turn(v) { x, y -> x.copy(remind = y) } }
                if (s.remind) { Divider(); ListRow(Icons.Outlined.Schedule, t("Time"), clock(s.remindAt)) { picking = true } }
                Divider(); SwitchRow(Icons.AutoMirrored.Outlined.EventNote, t("Before appointments"), t("The evening before, so there's time to get ready"), s.remindVisits, Modifier.testTag("remind_visits")) { v -> turn(v) { x, y -> x.copy(remindVisits = y) } }
            }
            SectionLabel(t("What it will say"))
            CalmCard(Modifier.fillMaxWidth()) {
                Row { Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF8A4470)), contentAlignment = Alignment.Center) { Icon(androidx.compose.ui.res.painterResource(uk.jj.symptomdiary.R.drawable.ic_notify), null, tint = Color.White, modifier = Modifier.size(24.dp)) }; Spacer(Modifier.width(14.dp)); Column { Text(s.appTitle, style = Type.bodyMedium, color = p.ink); Text(t("A moment for you. How was today?"), style = Type.body, color = p.inkSoft) } }
            }
            Gap(12.dp); Text(t("It may arrive a few minutes late, because the app doesn't ask to wake your phone at an exact time."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
    if (picking && !LocalLocked.current) {
        val st = rememberTimePickerState(s.remindAt / 60, s.remindAt % 60, true)
        AlertDialog({ picking = false }, containerColor = p.surface, text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(st) } },
            confirmButton = { TextButtonCalm(t("OK"), color = p.accent) { store.updateSettings { it.copy(remindAt = st.hour * 60 + st.minute) }; platform.remindersChanged(); picking = false } }, dismissButton = { TextButtonCalm(t("Cancel")) { picking = false } })
    }
}

/** A language's name in that language, so it can be found by someone who can't read the one on screen. */
fun languageName(tag: String): String = when (tag) { "en" -> "English"; "zh-CN" -> "简体中文"; "pt-BR" -> "Português (Brasil)"; else -> Locale.forLanguageTag(tag).let { it.getDisplayLanguage(it).replaceFirstChar { c -> c.titlecase(it) } } }

@Composable
fun LanguageScreen(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    var now by remember { mutableStateOf(platform.language()) }
    fun choose(tag: String) { now = tag; platform.setLanguage(tag) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Language"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) { Option(t("Same as the phone"), null, now.isEmpty(), "lang_auto") { choose("") } }
            Gap(12.dp)
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) { I18n.available.forEachIndexed { i, l -> if (i > 0) Divider(20.dp); Option(languageName(l), null, now == l, "lang_$l") { choose(l) } } }
            Gap(12.dp); Text(t("Anything you wrote yourself stays as you wrote it. The helplines stay the ones for your country."), style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}

fun countryName(code: String): String = Locale("", code).getDisplayCountry(I18n.locale).ifBlank { code }

/** Which country's numbers to show, for when the phone gets it wrong or someone is travelling. */
@Composable
fun CountryScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val list = remember(I18n.locale) { val by = java.text.Collator.getInstance(I18n.locale); Emergency.places.sortedWith { a, b -> by.compare(countryName(a.code), countryName(b.code)) } }
    val auto = platform.autoCountry()
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Help numbers"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp).testTag("countries")) {
            item { Text(t("Sets which emergency number and helplines you see. If yours isn't here, choose the first option and the app will point you to a worldwide list."), style = Type.body, color = p.inkSoft); Gap(14.dp) }
            item { Option(t("Worked out from the phone"), auto.takeIf { it.isNotBlank() }?.let { countryName(it) }, s.country.isEmpty(), "country_auto") { store.updateSettings { it.copy(country = "") } }; Divider(20.dp) }
            items(list, key = { it.code }) { c -> Option(countryName(c.code), c.emergency, s.country == c.code, "country_${c.code}") { store.updateSettings { it.copy(country = c.code) } }; Divider(20.dp) }
            item { Gap(28.dp) }
        }
    }
}

@Composable
private fun Option(title: String, sub: String?, on: Boolean, tag: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().testTag(tag).clickable(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = Type.bodyMedium, color = p.ink); if (sub != null) Text(sub, style = Type.small, color = p.inkSoft) }
        if (on) Icon(Icons.Filled.CheckCircle, null, tint = p.accent) else Box(Modifier.size(22.dp).border(1.5.dp, p.inkFaint, CircleShape))
    }
}
