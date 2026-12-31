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

/** First run: what it is, how it helps, privacy, an optional starter list, and the honest note. Every step can be skipped. */
@Composable
fun Onboarding(store: Store, platform: Platform) {
    val p = LocalPalette.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var packs by rememberSaveable { mutableStateOf(listOf<String>()) }
    var dropped by rememberSaveable { mutableStateOf(listOf<String>()) }
    var name by rememberSaveable { mutableStateOf("") }
    val last = 5
    var restoring by remember { mutableStateOf<(() -> java.io.InputStream)?>(null) }
    restoring?.let { f -> Box(Modifier.fillMaxSize()) { RestoreScreen(store, platform, f, onClose = { restoring = null }) { restoring = null } }; return }
    fun finish() { store.updateMe { it.copy(name = name.trim(), favourites = Packs.symptomsFor(packs) - dropped.toSet()) }; store.updateSettings { it.copy(onboarded = true, name = name.trim(), packs = packs) } }
    val next = { if (page == 3 && packs.isEmpty()) page = 5 else if (page < last) page++ else finish() }
    androidx.activity.compose.BackHandler(page > 0) { page = if (page == 5 && packs.isEmpty()) 3 else page - 1 }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 18.dp, start = 24.dp, end = 24.dp)) {
            for (i in 0..last) Box(Modifier.weight(1f).padding(horizontal = 3.dp).height(4.dp).clip(CircleShape).background(if (i <= page) p.accent else p.inset))
        }
        AnimatedContent(page, transitionSpec = { (slideInHorizontally(tween(380)) { it / 4 } + fadeIn(tween(320))) togetherWith (slideOutHorizontally(tween(260)) { -it / 4 } + fadeOut(tween(200))) },
            modifier = Modifier.weight(1f), label = "page") { pg ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp)) {
                Gap(30.dp)
                when (pg) {
                    0 -> {
                        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(34.dp))) {
                            DuskField(18, Modifier.fillMaxSize())
                            GlowFigure(listOf("forehead", "shoulder_r", "belly", "knee_l", "wrist_l"), Modifier.fillMaxSize().padding(vertical = 18.dp))
                        }
                        Gap(28.dp)
                        Text(t("Your symptoms, all in one calm place"), style = Type.display, color = p.ink)
                        Gap(12.dp)
                        Text(t("Log how you feel in a few seconds. Over time you'll see what comes, when, and how bad it gets, and you'll have something clear to show a doctor."), style = Type.body, color = p.inkSoft)
                    }
                    1 -> {
                        Text(t("How it works"), style = Type.display, color = p.ink); Gap(20.dp)
                        Point(Icons.Outlined.TouchApp, t("Tap what you feel"), t("From your own quick list, by pointing at a body, or by searching over 1,000 symptoms in everyday words."))
                        Point(Icons.Outlined.Tune, t("Slide how bad it is"), t("That's enough. Add where, when and what it's like only if you want to."))
                        Point(Icons.Outlined.WbTwilight, t("Good days count too"), t("One tap says you had no symptoms, so your diary shows the good as well as the bad."))
                        Point(Icons.Outlined.Insights, t("See the pattern"), t("Your entries become simple pictures of how often, how bad, where and when."))
                    }
                    2 -> {
                        Text(t("Private by design"), style = Type.display, color = p.ink); Gap(20.dp)
                        Point(Icons.Outlined.WifiOff, t("No internet"), t("The app doesn't have permission to go online, so nothing can be sent anywhere."))
                        Point(Icons.Outlined.EnhancedEncryption, t("Encrypted"), t("Your diary is locked with a key kept inside this phone."))
                        Point(Icons.Outlined.PersonOff, t("No account"), t("No sign-up, no adverts, no tracking. It's yours alone."))
                        Point(Icons.Outlined.Lock, t("Lock and disguise"), t("Add a PIN or fingerprint, or change the app's name and icon, in Settings."))
                    }
                    3 -> {
                        Text(t("Want a head start?"), style = Type.display, color = p.ink); Gap(8.dp)
                        Text(t("Choose anything that fits and we'll fill your quick list. You can change it at any time, or skip this."), style = Type.body, color = p.inkSoft); Gap(18.dp)
                        ChipFlow { Packs.all.forEach { k -> SelectChip(t(k.name), k.id in packs, tint = p.accent) { packs = if (k.id in packs) packs - k.id else packs + k.id } } }
                    }
                    4 -> {
                        Text(t("Your quick list"), style = Type.display, color = p.ink); Gap(8.dp)
                        Text(t("These will be one tap away on Today. Take off any you don't need."), style = Type.body, color = p.inkSoft); Gap(18.dp)
                        ChipFlow { Packs.symptomsFor(packs).forEach { id -> SelectChip(Library.get(id, emptyList()).name, id !in dropped, tint = p.accent) { dropped = if (id in dropped) dropped - id else dropped + id } } }
                    }
                    else -> {
                        Text(t("One honest thing"), style = Type.display, color = p.ink); Gap(12.dp)
                        Text(t("Symptom Diary is a record, not a doctor. It can't diagnose you or tell you if something is serious."), style = Type.body, color = p.inkSoft); Gap(14.dp)
                        CalmCard(Modifier.fillMaxWidth(), border = p.danger.copy(alpha = 0.5f)) {
                            val n = Emergency.forCountry(platform.country())
                            Text(t("In an emergency"), style = Type.heading, color = p.ink); Gap(6.dp)
                            Text(if (n?.advice != null) t("Call %s if a life could be at risk. For urgent advice, call %s.", n.emergency, n.advice.shown) else if (n != null) t("Call %s if a life could be at risk.", n.emergency) else t("Call your local emergency number if a life could be at risk."), style = Type.body, color = p.inkSoft)
                        }
                        Gap(24.dp)
                        Text(t("What should we call you?"), style = Type.bodyMedium, color = p.ink); Gap(8.dp)
                        Field(name, { name = it.take(24) }, t("Optional"), single = true, tag = "name")
                    }
                }
                Gap(24.dp)
            }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (page == 0) TextButtonCalm(t("I have a backup"), Modifier.testTag("have_backup")) { platform.pickBackup { restoring = it } }
            PrimaryButton(t(when { page == 0 -> "Get started"; page == last -> "Open my diary"; page == 3 && packs.isEmpty() -> "Skip"; else -> "Next" }), Modifier.fillMaxWidth().testTag("next")) { next() }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, body: String) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(bottom = 22.dp)) {
        IconBubble(icon, 50.dp, tint = p.accent, bg = p.accentSoft)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { Text(title, style = Type.heading, color = p.ink); Gap(3.dp); Text(body, style = Type.body, color = p.inkSoft) }
    }
}
