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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import uk.jj.symptomdiary.LauncherSwitcher
import uk.jj.symptomdiary.R

@Composable
fun SettingsScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var clear by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(s.name) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Settings"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel(t("You"))
            CalmCard(Modifier.fillMaxWidth()) { Text(t("What should we call you?"), style = Type.bodyMedium, color = p.ink); Gap(10.dp); Field(name, { name = it.take(24); store.people.value.first { x -> x.id == 1L }.let { x -> store.savePerson(x.copy(name = name.trim())) }; store.updateSettings { st -> st.copy(name = name.trim()) } }, t("Optional"), single = true, tag = "name") }

            SectionLabel(t("Logging"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                SwitchRow(Icons.Outlined.Tune, t("Simple scale"), t("Mild, moderate or severe instead of 0 to 10"), s.simpleScale) { v -> store.updateSettings { it.copy(simpleScale = v) } }; Divider()
                SwitchRow(Icons.Outlined.DarkMode, t("Rough-day mode"), t("A dim screen with a few big buttons"), s.rough) { v -> store.updateSettings { it.copy(rough = v) }; if (v) nav.home() }
            }

            SectionLabel(t("Reminders and language"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.NotificationsNone, t("Reminders"), when { s.remind -> t("Every day at %s", clock(s.remindAt)); s.remindVisits -> t("Before appointments"); else -> t("Off") }) { nav.go(Route.Reminders) }; Divider()
                ListRow(Icons.Outlined.Translate, t("Language"), platform.language().let { if (it.isEmpty()) t("Same as the phone") else languageName(it) }) { nav.go(Route.Language) }; Divider()
                ListRow(Icons.Outlined.Public, t("Help numbers"), if (s.country.isEmpty()) t("Worked out from the phone") else countryName(s.country)) { nav.go(Route.Country) }
            }

            SectionLabel(t("Appearance"))
            CalmCard(Modifier.fillMaxWidth()) {
                Text(t("Theme"), style = Type.bodyMedium, color = p.ink); Gap(12.dp)
                Segmented(listOf(t("System"), t("Light‖theme"), t("Dark")), s.theme.ordinal) { i -> store.updateSettings { it.copy(theme = ThemeMode.entries[i]) } }; Gap(20.dp)
                Row(verticalAlignment = Alignment.CenterVertically) { Text(t("Accent colour"), style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Text(t(Accents[s.accent.coerceIn(0, Accents.lastIndex)].name), style = Type.small, color = p.inkSoft) }; Gap(12.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Accents.forEachIndexed { i, a -> val c = if (p.dark) a.dark else a.light
                        Box(Modifier.size(48.dp).clip(CircleShape).background(c).border(3.dp, if (i == s.accent) p.ink else Color.Transparent, CircleShape).selectable(i == s.accent, role = Role.RadioButton) { store.updateSettings { it.copy(accent = i) } }.semantics { contentDescription = t(a.name) }, contentAlignment = Alignment.Center) { if (i == s.accent) Icon(Icons.Outlined.Check, null, tint = readableOn(c), modifier = Modifier.size(20.dp)) } }
                }
            }
            Gap(12.dp)
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                SwitchRow(Icons.Outlined.MotionPhotosOff, t("Reduce motion"), t("Keeps animations to a minimum"), s.reduceMotion) { v -> store.updateSettings { it.copy(reduceMotion = v) } }; Divider()
                ListRow(Icons.Outlined.AppShortcut, t("App name and icon"), t("%s icon, named %s", t(LauncherSwitcher.iconNames[s.launcherIcon] ?: "Dusk"), t(LauncherSwitcher.label(s.launcherName)))) { nav.go(Route.AppIcon) }
            }

            SectionLabel(t("Privacy"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                SwitchRow(Icons.Outlined.Lock, t("App lock"), if (s.lockEnabled) (if (s.lockBiometric) t("On, with PIN or fingerprint") else t("On, with PIN")) else t("Off"), s.lockEnabled) { v -> if (v) nav.go(Route.LockSetup) else store.updateSettings { it.copy(lockEnabled = false, lockBiometric = false, pinHash = "", pinSalt = "") } }; Divider()
                SwitchRow(Icons.Outlined.VisibilityOff, t("Screen privacy"), t("Hides the app in recent apps and blocks screenshots"), s.screenPrivacy) { v -> store.updateSettings { it.copy(screenPrivacy = v) } }; Divider()
                ListRow(Icons.Outlined.Shield, t("How your diary is protected"), t("No internet, encrypted, no account")) { nav.go(Route.Privacy) }
            }

            SectionLabel(t("Your data"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.SaveAlt, t("Backup"), backupLine(s)) { nav.go(Route.Backup) }; Divider()
                Row(Modifier.fillMaxWidth().clickable { clear = 1 }.testTag("clear").padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DeleteOutline, null, tint = p.danger); Spacer(Modifier.width(18.dp))
                    Column { Text(t("Delete everything"), style = Type.bodyMedium, color = p.danger); Text(t("Removes every entry, photo, medicine and reading, for everyone kept here. This can't be undone."), style = Type.small, color = p.inkSoft) }
                }
            }

            SectionLabel(t("About"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { LauncherIconPreview(s.launcherIcon, 52.dp); Spacer(Modifier.width(14.dp)); Column { Text(s.appTitle, style = Type.heading, color = p.ink); Text(t("Version %s", platform.versionName), style = Type.small, color = p.inkSoft) } }
                    Gap(12.dp); Text(t("A private record of how you feel. It isn't a medical device, a diagnosis or a replacement for professional care."), style = Type.small, color = p.inkSoft)
                    Gap(8.dp); Text(t("Developed by Jonathan Jackson"), style = Type.small, color = p.inkSoft)
                    Text(t("Symptom Diary by Jonathan Jackson – torusapps.com. Free software under GPL-3.0."), style = Type.small, color = p.inkSoft)
                }
                Divider(); ListRow(Icons.Outlined.Apps, t("More apps"), "torusapps.com") { platform.openUrl("https://torusapps.com/") }
                Divider(); ListRow(Icons.Outlined.Lock, t("Privacy policy"), "torusapps.com/privacy") { platform.openUrl("https://torusapps.com/privacy/") }
                Divider(); ListRow(Icons.Outlined.Mail, t("Email"), "hello@torusapps.com") { platform.openUrl("mailto:hello@torusapps.com") }
                Divider(); ListRow(Icons.Outlined.Description, t("Licences"), null) { nav.go(Route.Licences) }
            }
            Gap(28.dp)
        }
    }
    if (clear > 0) Ask(if (clear == 1) t("Delete everything?") else t("Are you sure?"), if (clear == 1) t("Every entry, photo, medicine, reading and person you added will be deleted from this phone. Your settings stay.") else t("This really can't be undone."), if (clear == 1) t("Continue") else t("Delete everything"), t("Keep my diary"), danger = true, onNo = { clear = 0 }) { if (clear == 1) clear = 2 else { store.clearAll(); clear = 0; nav.home() } }
}

private val iconColours = mapOf(
    "dusk" to listOf(Color(0xFF4A2450), Color(0xFFC0607A), Color(0xFFF0A67F)), "rose" to listOf(Color(0xFFB7506C), Color(0xFFE08A98), Color(0xFFF8C9BE)), "apricot" to listOf(Color(0xFFD9774E), Color(0xFFF2A67B), Color(0xFFFBD9B4)),
    "sage" to listOf(Color(0xFF3F6B57), Color(0xFF7FA98B), Color(0xFFCFE0C3)), "slate" to listOf(Color(0xFF3E5679), Color(0xFF7A95B8), Color(0xFFC6D4E6)), "night" to listOf(Color(0xFF160E24), Color(0xFF2E1C3E), Color(0xFF5B3354)),
)

@Composable
fun LauncherIconPreview(icon: String, size: Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(Brush.linearGradient(iconColours[icon] ?: iconColours.getValue("dusk"))), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.icon_front), null, Modifier.requiredSize(size * 1.5f)) }
}

@Composable
fun AppIconScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var icon by rememberDraft("icon") { mutableStateOf(s.launcherIcon) }
    var name by rememberDraft("name") { mutableStateOf(s.launcherName) }
    var title by rememberDraft("title") { mutableStateOf(s.appTitle) }
    var confirm by remember { mutableStateOf(false) }
    val changed = icon != s.launcherIcon || name != s.launcherName; val dirty = changed || title != s.appTitle; Unsaved(dirty); val close = leaving(dirty) { nav.back() }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Name and icon"), onBack = close)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(8.dp)
                LauncherIconPreview(icon, 96.dp)
                Gap(8.dp)
                Text(t(LauncherSwitcher.label(name)), style = Type.bodyMedium, color = p.ink)
                Text(t("How it will look on your home screen"), style = Type.small, color = p.inkFaint)
            }
            SectionLabel(t("Icon"))
            for (row in LauncherSwitcher.icons.chunked(3)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { i ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { icon = i }.padding(6.dp)) {
                            Box(Modifier.border(3.dp, if (i == icon) p.ink else Color.Transparent, RoundedCornerShape(24.dp)).padding(4.dp)) { LauncherIconPreview(i, 64.dp) }
                            Text(t(LauncherSwitcher.iconNames[i] ?: i), style = Type.small, color = if (i == icon) p.ink else p.inkSoft)
                        }
                    }
                }
                Gap(6.dp)
            }
            SectionLabel(t("Home-screen name"))
            Text(t("A neutral name such as Journal or Notes keeps things private if someone glances at your phone."), style = Type.small, color = p.inkSoft)
            Gap(12.dp)
            ChipFlow { LauncherSwitcher.names.forEach { (k, v) -> SelectChip(t(v), k == name, tint = p.accent) { name = k } } }
            SectionLabel(t("Name inside the app"))
            Field(title, { title = it.take(20) }, "Symptom Diary", single = true)
            Text(t("Shown on the opening screen and the lock screen."), style = Type.small, color = p.inkFaint, modifier = Modifier.padding(top = 6.dp))
            Gap(24.dp)
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
            PrimaryButton(t("Save"), Modifier.fillMaxWidth()) {
                store.updateSettings { it.copy(appTitle = title.trim().ifBlank { "Symptom Diary" }) }
                if (changed) confirm = true else nav.back()
            }
        }
    }
    if (confirm && !LocalLocked.current) AlertDialog(
        onDismissRequest = { confirm = false },
        containerColor = p.surface,
        title = { Text(t("Change your home-screen icon?"), style = Type.heading, color = p.ink) },
        text = { Text(t("Your phone will swap the icon now. It may disappear from your home screen for a moment; you'll find it in your app list, and you may need to drag it back."), style = Type.body, color = p.inkSoft) },
        confirmButton = { TextButtonCalm(t("Change it"), color = p.ink) {
            store.updateSettings { it.copy(launcherIcon = icon, launcherName = name) }
            store.flush()
            platform.applyLauncher(icon, name)
            confirm = false
            nav.back()
        } },
        dismissButton = { TextButtonCalm(t("Cancel")) { confirm = false } },
    )
}

@Composable
fun LockSetupScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    var first by remember { mutableStateOf<String?>(null) }
    var entry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var bio by remember { mutableStateOf(false) }
    val canBio = remember { platform.canUseBiometric() }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("App lock"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Gap(10.dp)
            Text(if (first == null) t("Choose a 4 to 6 digit PIN") else t("Enter it again to confirm"), style = Type.heading, color = p.ink, textAlign = TextAlign.Center)
            Gap(6.dp)
            Text(error ?: t("You'll need it to open the app. If you forget it, the only way back in is to clear the app's data."), style = Type.small, color = if (error != null) p.danger else p.inkSoft, textAlign = TextAlign.Center)
            Gap(22.dp)
            PinDots(entry.length, maxOf(4, entry.length))
            Gap(22.dp)
            PinPad(onDigit = { if (entry.length < 6) { entry += it; error = null } }, onBack = { entry = entry.dropLast(1) })
            if (canBio && first != null) {
                Gap(8.dp)
                Row(Modifier.clip(CircleShape).toggleable(bio, role = Role.Switch) { bio = it }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Fingerprint, null, tint = p.ink); Spacer(Modifier.width(10.dp))
                    Text(t("Also unlock with fingerprint or face"), style = Type.smallMedium, color = p.ink, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(10.dp))
                    CalmSwitch(bio)
                }
            }
        }
        Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp)) {
            PrimaryButton(if (first == null) t("Next") else t("Turn on lock"), Modifier.fillMaxWidth(), enabled = entry.length >= 4) {
                if (first == null) { first = entry; entry = "" }
                else if (first == entry) {
                    val salt = Pin.newSalt()
                    store.updateSettings { it.copy(lockEnabled = true, lockBiometric = bio, pinSalt = salt, pinHash = Pin.hash(entry, salt), pinLength = entry.length) }
                    nav.back()
                } else { error = t("Those didn't match. Let's start again."); first = null; entry = "" }
            }
        }
    }
}
