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

@Composable
fun MoreScreen(store: Store, nav: Nav) {
    val mine = rememberMine(store)
    val custom by store.custom.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar(t("More"), onBack = null)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel(t("Your symptoms"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.TouchApp, t("Quick list"), if (mine.me.favourites.isEmpty()) t("Empty") else tn(mine.me.favourites.size, "%d symptom, one tap away", "%d symptoms, one tap away")) { nav.go(Route.QuickList) }; Divider()
                ListRow(Icons.Outlined.EditNote, t("Your own symptoms"), if (custom.isEmpty()) t("Add anything that isn't in the list") else tn(custom.size, "%d added by you", "%d added by you")) { nav.go(Route.OwnSymptoms) }
            }
            SectionLabel(t("For appointments"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.AutoMirrored.Outlined.EventNote, t("Appointments"), t("What to say and what to ask")) { nav.go(Route.Visits) }; Divider()
                ListRow(Icons.Outlined.Description, t("PDF for a doctor"), t("One page, with the detail behind")) { nav.go(Route.ReportFor()) }; Divider()
                ListRow(Icons.AutoMirrored.Outlined.MenuBook, t("Conditions A to Z"), t("A reference list, with links to nhs.uk")) { nav.go(Route.Lookup()) }
            }
            SectionLabel(t("Also kept here"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.Medication, t("Medicines"), t("What you take, and whether it helps")) { nav.go(Route.Medicines) }; Divider()
                ListRow(Icons.Outlined.MonitorHeart, t("Readings"), t("Temperature, blood pressure and more")) { nav.go(Route.Readings) }; Divider()
                ListRow(Icons.Outlined.NightsStay, t("Evening check-in"), t("What the day held")) { nav.go(Route.Factors) }; Divider()
                ListRow(Icons.Outlined.CalendarMonth, t("Cycle"), if (mine.me.cycle) t("On") else t("Off")) { nav.go(Route.Cycle) }; Divider()
                ListRow(Icons.Outlined.People, t("People"), if (mine.many) mine.me.shown() else t("Keep a diary for someone else too")) { nav.go(Route.People) }
            }
            SectionLabel(t("Safety"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.HealthAndSafety, t("When to get help now"), t("Signs that shouldn't wait")) { nav.go(Route.UrgentList) }; Divider()
                ListRow(Icons.Outlined.FavoriteBorder, t("Someone to talk to"), t("Support when things feel too much")) { nav.go(Route.Help) }; Divider()
                ListRow(Icons.Outlined.Air, t("Slow breathing"), t("A quiet minute or two")) { nav.go(Route.Breathe) }
            }
            SectionLabel(t("The app"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.Settings, t("Settings"), t("Look, lock, language and reminders")) { nav.go(Route.Settings) }; Divider()
                ListRow(Icons.Outlined.SaveAlt, t("Backup"), t("Keep a locked copy somewhere safe")) { nav.go(Route.Backup) }; Divider()
                ListRow(Icons.Outlined.Shield, t("How your diary is protected"), t("No internet, encrypted, no account")) { nav.go(Route.Privacy) }
            }
            Gap(28.dp)
        }
    }
}

@Composable
fun QuickListScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    val s = rememberMine(store).me
    val custom by store.custom.collectAsState()
    fun move(i: Int, by: Int) = store.updateMe { st -> st.copy(favourites = st.favourites.toMutableList().apply { val x = removeAt(i); add((i + by).coerceIn(0, size), x) }) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Quick list"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(t("These show on Today, in this order."), style = Type.body, color = p.inkSoft); Gap(14.dp)
            if (s.favourites.isEmpty()) EmptyState(t("Nothing here yet"), t("Add the symptoms you get most."))
            s.favourites.forEachIndexed { i, id ->
                val n = Library.get(id, custom).name
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(n, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
                    Mini(Icons.Outlined.KeyboardArrowUp, t("Move %s up", n), i > 0) { move(i, -1) }
                    Mini(Icons.Outlined.KeyboardArrowDown, t("Move %s down", n), i < s.favourites.lastIndex) { move(i, 1) }
                    Mini(Icons.Outlined.Close, t("Take %s off", n), true) { store.updateMe { it.copy(favourites = it.favourites - id) } }
                }
            }
            Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add symptoms"), Modifier.fillMaxWidth(), icon = Icons.Outlined.Add, color = p.accent) { nav.go(Route.Pick(toFavourites = true)) } }
    }
}

@Composable
private fun Mini(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = on, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, label, tint = if (on) p.inkSoft else p.line, modifier = Modifier.size(22.dp)) }
}

@Composable
fun OwnSymptomsScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    val custom by store.custom.collectAsState()
    val kept = LocalDraft.current; var adding by rememberDraft("adding") { mutableStateOf(false) }; Unsaved(adding)
    var gone by remember { mutableStateOf<Custom?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Your own symptoms"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (custom.isEmpty()) EmptyState(t("Nothing here yet"), t("If something you feel isn't in the list, add it in your own words."))
            custom.forEach { c -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(20.dp)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(c.name, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f)); Mini(Icons.Outlined.DeleteOutline, t("Remove %s", c.name), true) { gone = c } } }
        }
        Box(Modifier.navigationBarsPadding().padding(20.dp)) { PrimaryButton(t("Add your own"), Modifier.fillMaxWidth(), icon = Icons.Outlined.Add, color = p.accent) { adding = true } }
    }
    if (adding) OwnForm("", { adding = false; kept?.forget("own_") }) { n, k -> store.addCustom(n, k, listOf("whole")); adding = false; kept?.forget("own_") }
    gone?.let { c -> Ask(t("Remove %s?", c.name), t("It leaves your list. Entries you've already made with it stay in your diary."), t("Remove"), danger = true, onNo = { gone = null }) { store.deleteCustom(c.id); gone = null } }
}

@Composable
fun UrgentListScreen(nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar(t("When to get help now"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(t("General advice for everyone, based on NHS guidance. The app never checks your entries for you, so trust how you feel."), style = Type.body, color = p.inkSoft); Gap(14.dp)
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) { UrgentCards.all.distinctBy { it.title + it.now }.forEachIndexed { i, u -> if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 20.dp).height(1.dp).background(p.line)); ListRow(null, listTitle(u)) { nav.urgent = u } } }
            Gap(28.dp)
        }
    }
}

/** Short names for the list of safety cards. */
private fun listTitle(u: Urgent) = t(when (u.id) {
    "chest" -> "Chest pain"; "stroke" -> "Signs of a stroke"; "head" -> "Sudden, severe headache"; "breath" -> "Trouble breathing"; "coughblood" -> "Coughing up blood"; "allergy" -> "Severe allergic reaction"; "vomitblood" -> "Vomiting blood"
    "stomach" -> "Severe stomach pain"; "bleed" -> "Heavy bleeding"; "seizure" -> "Seizure"; "sight" -> "Sudden loss of vision"; "spine" -> "Numbness around the genitals or bottom"; "sepsis" -> "Rash that doesn't fade, or a stiff neck with fever"
    "testicle" -> "Sudden severe testicle pain"; "erection" -> "Painful erection"; "clot" -> "Swelling and pain in one leg"; "faint" -> "Fainting"; "pee" -> "Can't pee"; "child" -> "Unusually sleepy child"; "baby" -> "Baby moving less than usual"; else -> "Bleeding in pregnancy" })

/** One safety card in full. The advice is the same for everyone. */
@Composable
fun UrgentSheet(u: Urgent, platform: Platform, onClose: () -> Unit) {
    val p = LocalPalette.current
    val n = Emergency.forCountry(platform.country())
    Column(Modifier.fillMaxSize().background(p.bg).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Gap(32.dp); IconBubble(Icons.Outlined.HealthAndSafety, 56.dp, tint = p.danger, bg = p.danger.copy(alpha = 0.12f)); Gap(18.dp)
            Text(t(u.title), style = Type.display, color = p.ink); Gap(16.dp)
            CalmCard(Modifier.fillMaxWidth(), border = p.danger.copy(alpha = 0.55f)) {
                Text(when { u.maternity -> t("Ring straight away if:"); n != null -> t("Call %s now if:", n.emergency); else -> t("Call your local emergency number now if:") }, style = Type.heading, color = p.ink); Gap(10.dp)
                u.now.forEach { Row(Modifier.padding(vertical = 5.dp)) { Box(Modifier.padding(top = 9.dp).size(7.dp).clip(CircleShape).background(p.danger)); Spacer(Modifier.width(12.dp)); Text(t(it), style = Type.body, color = p.ink) } }
            }
            if (u.otherwise.isNotBlank()) { Gap(14.dp); Text(t(u.otherwise), style = Type.body, color = p.inkSoft) }
            Gap(14.dp); Text(t("This is general advice, not a judgement about you. If you're worried, get help."), style = Type.small, color = p.inkSoft); Gap(20.dp)
        }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (n != null) {
                @Composable fun now(m: Modifier) = PrimaryButton(t("Call %s", n.emergency), m.testTag("call_now"), icon = Icons.Outlined.Call, color = p.danger) { platform.dial(n.emergency) }
                @Composable fun advice(m: Modifier) { n.advice?.let { a -> SecondaryButton(t("Call %s", a.shown), m, icon = Icons.Outlined.Call) { platform.dial(a.number) } } }
                if (crowded()) { now(Modifier.fillMaxWidth()); advice(Modifier.fillMaxWidth()) }
                else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { now(Modifier.weight(1f).fillMaxHeight()); advice(Modifier.weight(1f).fillMaxHeight()) }
            }
            SecondaryButton(t("Carry on logging"), Modifier.fillMaxWidth().testTag("urgent_close"), onClick = onClose)
        }
    }
}

@Composable
fun SupportSheet(platform: Platform, onClose: () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.bg).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Gap(36.dp); IconBubble(Icons.Outlined.Favorite, 56.dp, tint = p.accent, bg = p.accentSoft); Gap(18.dp)
            Text(t("You don't have to carry this alone"), style = Type.display, color = p.ink); Gap(10.dp)
            Text(t("If you're thinking about ending your life or hurting yourself, please reach out to someone now. Talking helps, and there are people there for exactly this."), style = Type.body, color = p.inkSoft); Gap(20.dp)
            HelpLines(platform); Gap(16.dp)
            Text(t("Your diary will be right here when you come back to it."), style = Type.small, color = p.inkSoft); Gap(20.dp)
        }
        Box(Modifier.padding(20.dp)) { PrimaryButton(t("Back to my diary"), Modifier.fillMaxWidth().testTag("support_close"), onClick = onClose) }
    }
}

@Composable
fun HelpLines(platform: Platform) {
    val p = LocalPalette.current
    val lines = Help.lines(platform.country())
    lines.forEach { l ->
        CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { if (l.action == "text") platform.text(l.number, l.word) else platform.dial(l.number) }, padding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBubble(if (l.action == "text") Icons.Outlined.Sms else Icons.Outlined.Call, 44.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.name, style = Type.bodyMedium, color = p.ink); Text(t(l.detail), style = Type.small, color = p.inkSoft)
                    if (l.shown != l.name) Text(l.shown, style = Type.bodyMedium, color = p.accent)
                }
            }
        }
    }
    if (lines.isEmpty()) CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) { Text(t("In immediate danger"), style = Type.heading, color = p.ink); Gap(4.dp); Text(t("Call your local emergency number now."), style = Type.body, color = p.inkSoft) }
    // Outside the UK there may be more to choose from than this app has checked.
    if (!Emergency.inUk(platform.country())) CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { platform.openUrl("https://findahelpline.com/") }) { Text(t("Find a free helpline"), style = Type.heading, color = p.ink); Gap(4.dp); Text(t("findahelpline.com lists crisis lines in your country. It opens in your browser."), style = Type.body, color = p.inkSoft) }
}

@Composable
fun HelpScreen(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Someone to talk to"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) { Text(t("Living with symptoms can wear anyone down. These people are there to listen."), style = Type.body, color = p.inkSoft); Gap(16.dp); HelpLines(platform); Gap(6.dp); TextButtonCalm(t("Numbers for another country")) { nav.go(Route.Country) }; Gap(24.dp) }
    }
}

@Composable
fun PrivacyScreen(nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar(t("How your diary is protected"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            listOf(
                Triple(Icons.Outlined.WifiOff, "No internet", "The app doesn't have permission to go online. Links, such as our website, open in your browser instead."),
                Triple(Icons.Outlined.EnhancedEncryption, "Encrypted on this phone", "Your diary and your photos are encrypted with AES-256. The key is kept in your phone's secure key store and can't be copied out."),
                Triple(Icons.Outlined.PhotoCamera, "Photos stay here", "The camera is only asked for when you add a photo. What it takes goes into your diary, never into your gallery."),
                Triple(Icons.Outlined.Share, "You choose what leaves", "A PDF is only made when you ask for one, and only goes where you send it. Once it's out of the app it isn't encrypted."),
                Triple(Icons.Outlined.PersonOff, "No account, no tracking", "There's no sign-up, no adverts and nothing that counts what you do."),
                Triple(Icons.Outlined.Key, "Backups only you can open", "A backup is made only if you ask for one. It's locked with your password before it leaves the app, and nobody can open it without that, including us."),
                Triple(Icons.Outlined.CloudOff, "Left out of phone backups", "Your diary isn't included in Google's automatic backups. If you lose the phone or remove the app, it goes too, unless you've made a backup of your own."),
                Triple(Icons.Outlined.VisibilityOff, "Hidden from view", "Screenshots and the recent-apps picture are blocked unless you turn that off in Settings."),
                Triple(Icons.Outlined.Lock, "Your own lock", "An optional PIN or fingerprint keeps other people out of the app on an unlocked phone."),
            ).forEach { (i, a, b) -> Row(Modifier.fillMaxWidth().padding(bottom = 22.dp)) { IconBubble(i, 46.dp, tint = p.accent, bg = p.accentSoft); Spacer(Modifier.width(16.dp)); Column(Modifier.weight(1f)) { Text(t(a), style = Type.heading, color = p.ink); Gap(2.dp); Text(t(b), style = Type.body, color = p.inkSoft) } } }
        }
    }
}

@Composable
fun LicencesScreen(nav: Nav) {
    val p = LocalPalette.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fonts = remember { listOf("newsreader", "dmsans").joinToString("\n\n") { f -> runCatching { ctx.assets.open("licences/$f-OFL.txt").bufferedReader().readText() }.getOrDefault("") } }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Licences"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("Symptom Diary by Jonathan Jackson – torusapps.com. Free software under GPL-3.0.", style = Type.body, color = p.ink); Gap(12.dp)
            Text("Kotlin, Kotlin coroutines, AndroidX (with CameraX), Jetpack Compose and Guava ListenableFuture: Apache License 2.0.\nNewsreader and DM Sans fonts: SIL Open Font License 1.1.", style = Type.body, color = p.inkSoft); Gap(16.dp)
            Text(fonts, style = Type.small, color = p.inkSoft); Gap(28.dp)
        }
    }
}
