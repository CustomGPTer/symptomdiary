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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId

/** How long ago the last backup was, for Settings. */
fun backupLine(s: Settings): String = when {
    s.backup.problem -> t("The last one didn't work")
    s.backup.lastAt > 0 -> t("Last backup: %s", Dates.relative(dayOf(s.backup.lastAt), java.time.LocalDate.now()))
    else -> t("None yet")
}
private fun dayOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
fun PasswordField(value: String, onChange: (String) -> Unit, label: String, tag: String, shown: Boolean) {
    val p = LocalPalette.current
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth().testTag(tag), singleLine = true, shape = RoundedCornerShape(20.dp), textStyle = Type.body.copy(color = p.ink),
        placeholder = { Text(label, style = Type.body, color = p.inkSoft) }, visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, cursorColor = p.accent, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface))
}

/**
 * Backups. A password comes first and everything is locked with it, so a copy can sit in a cloud folder without anyone
 * else being able to read it.
 */
@Composable
fun BackupScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState(); val b = s.backup
    val scope = rememberCoroutineScope()
    var setting by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf<(() -> InputStream)?>(null) }
    var off by remember { mutableStateOf(false) }
    val file = restoring
    if (file != null) { RestoreScreen(store, platform, file, onClose = { restoring = null }) { restoring = null; nav.home(0) }; return }
    if (setting || !b.ready) { PasswordScreen(b.ready, onBack = { if (setting) setting = false else nav.back() }, onRestore = if (b.ready) null else ({ platform.pickBackup { restoring = it } })) { key, salt ->
        store.updateSettings { it.copy(backup = it.backup.copy(key = key, salt = salt, lastHash = "")) }; setting = false }; return }

    fun one() {
        busy = true; val key = Vault.bytes(b.key); val salt = Vault.bytes(b.salt); val mark = Backup.mark(store)
        platform.saveBackup(Backup.fileName(s.appTitle, java.time.LocalDate.now()), { out -> Backup.proved(store, platform.scratch, { out }, key, salt, System.currentTimeMillis()) }) { ok ->
            busy = false
            if (ok == true) { store.updateSettings { it.copy(backup = it.backup.copy(lastAt = System.currentTimeMillis(), lastHash = mark, problem = false)) }; platform.toast(t("Backup saved")) }
            else if (ok == false) platform.toast(t("The backup couldn't be saved. Check there's free space, or choose somewhere else."))
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(t("Backup"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            CalmCard(Modifier.fillMaxWidth(), border = if (b.problem) p.danger.copy(alpha = 0.55f) else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(if (b.problem) Icons.Outlined.ErrorOutline else Icons.Outlined.VerifiedUser, 52.dp, tint = if (b.problem) p.danger else p.accent, bg = if (b.problem) p.danger.copy(alpha = 0.12f) else p.accentSoft); Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(backupLine(s), style = Type.heading, color = p.ink)
                        Text(if (b.problem) t("The folder may have been moved, or there may be no space. Choose it again, or save a backup somewhere else.") else if (b.lastAt == 0L) t("Your password is set. Now save your first backup.") else t("Locked with your password."), style = Type.small, color = p.inkSoft)
                    }
                }
                Gap(18.dp)
                PrimaryButton(if (busy) t("Saving…") else t("Save a backup"), Modifier.fillMaxWidth().testTag("backup_now"), icon = Icons.Outlined.SaveAlt, enabled = !busy) { one() }
                Gap(10.dp); Text(t("Pick somewhere that isn't only on this phone, such as Google Drive or a memory card. A copy that's only here is lost if the phone is."), style = Type.small, color = p.inkSoft)
            }

            SectionLabel(t("Automatic"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                SwitchRow(Icons.Outlined.Autorenew, t("Back up by itself"), t("Once a day at most, and only when something has changed. The last 7 are kept."), b.auto) { v ->
                    if (!v) store.updateSettings { it.copy(backup = it.backup.copy(auto = false)) }
                    else if (b.folder.isNotEmpty()) store.updateSettings { it.copy(backup = it.backup.copy(auto = true)) }
                    else platform.pickFolder { f -> store.updateSettings { it.copy(backup = it.backup.copy(folder = f, auto = true, made = emptyList(), lastHash = "")) }; busy = true; platform.backupToFolder { busy = false } }
                }
                if (b.folder.isNotEmpty()) {
                    Divider(); ListRow(Icons.Outlined.FolderOpen, t("Folder"), platform.folderName(b.folder).ifBlank { t("Chosen") }) { platform.pickFolder { f -> store.updateSettings { it.copy(backup = it.backup.copy(folder = f, made = emptyList(), lastHash = "")) }; busy = true; platform.backupToFolder { ok -> busy = false; if (ok) platform.toast(t("Backup saved")) } } }
                    Divider(); ListRow(Icons.Outlined.PlayArrow, t("Back up to the folder now"), null) { if (!busy) { busy = true; platform.backupToFolder { ok -> busy = false; platform.toast(if (ok) t("Backup saved") else t("The backup couldn't be saved. Check there's free space, or choose somewhere else.")) } } }
                }
            }

            SectionLabel(t("Your copy"))
            CalmCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                ListRow(Icons.Outlined.Restore, t("Restore a backup"), t("Replaces what's in the app now")) { platform.pickBackup { restoring = it } }; Divider()
                ListRow(Icons.Outlined.Key, t("Change the password"), t("Backups you've already made keep the old one")) { setting = true }; Divider()
                ListRow(Icons.Outlined.LinkOff, t("Stop using backups"), t("Forgets the password and the folder. Files you've made stay where they are.")) { off = true }
            }
            Gap(28.dp)
        }
    }
    if (off) Ask(t("Stop using backups?"), t("The app forgets your password and the folder. Backups you've made aren't deleted, and still open with their password."), t("Stop"), onNo = { off = false }) { off = false; scope.launch { store.updateSettings { it.copy(backup = BackupPlan()) }; nav.back() } }
}

/** Choosing the password. [change] is true when there's one already. */
@Composable
private fun PasswordScreen(change: Boolean, onBack: () -> Unit, onRestore: (() -> Unit)?, onSet: (key: String, salt: String) -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var one by remember { mutableStateOf("") }; var two by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }; var working by remember { mutableStateOf(false) }
    val short = one.length < Vault.MIN_PASSWORD
    OnBack(change) { onBack() }
    Unsaved(one.isNotEmpty() || two.isNotEmpty())
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (change) t("Change the password") else t("Backup"), onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Gap(4.dp); IconBubble(Icons.Outlined.Key, 56.dp, tint = p.accent, bg = p.accentSoft); Gap(16.dp)
            Text(t("Choose a backup password"), style = Type.title, color = p.ink); Gap(8.dp)
            Text(t("Your backup is locked with this before it leaves the app, so only you can open it. Use at least 8 characters. A few words together work well."), style = Type.body, color = p.inkSoft); Gap(18.dp)
            PasswordField(one, { one = it.take(128) }, t("Password"), "pass_one", shown); Gap(12.dp)
            PasswordField(two, { two = it.take(128) }, t("The same again"), "pass_two", shown); Gap(8.dp)
            TextButtonCalm(if (shown) t("Hide what I type") else t("Show what I type")) { shown = !shown }
            if (two.isNotEmpty() && one != two && two.length >= one.length) Text(t("Those two don't match yet."), style = Type.small, color = p.danger)
            Gap(10.dp)
            CalmCard(Modifier.fillMaxWidth(), border = p.high.copy(alpha = 0.6f)) { Text(t("Write it down somewhere safe"), style = Type.heading, color = p.ink); Gap(4.dp); Text(t("If you forget it, the backup can't be opened by anyone. There's no way to reset it."), style = Type.body, color = p.inkSoft) }
            if (onRestore != null) { Gap(18.dp); SecondaryButton(t("I already have a backup to restore"), Modifier.fillMaxWidth().testTag("have_backup"), icon = Icons.Outlined.Restore, onClick = onRestore) }
            Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            PrimaryButton(if (working) t("One moment…") else t("Set the password"), Modifier.fillMaxWidth().testTag("pass_set"), enabled = !short && one == two && !working) {
                working = true; val word = one
                scope.launch { val salt = Vault.salt(); val key = withContext(Dispatchers.Default) { Vault.key(word, salt) }; onSet(Vault.text(key), Vault.text(salt)) }
            }
        }
    }
}

/** Opening a backup: the password, then what's inside, then a last check before anything changes. */
@Composable
fun RestoreScreen(store: Store, platform: Platform, file: () -> InputStream, onClose: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var word by remember { mutableStateOf("") }; var shown by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }; var wrong by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<Pair<ByteArray, Backup.Found>?>(null) }
    val empty = !store.settings.value.onboarded || (store.logs.value.isEmpty() && store.goodDays.value.isEmpty() && store.checkIns.value.isEmpty())
    OnBack { if (!working) onClose() }
    Unsaved(word.isNotEmpty() || found != null)
    Column(Modifier.fillMaxSize().background(p.bg).imePadding()) {
        TopBar(t("Restore a backup"), onBack = { if (!working) onClose() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            val f = found
            if (f == null) {
                Gap(4.dp); IconBubble(Icons.Outlined.Restore, 56.dp, tint = p.accent, bg = p.accentSoft); Gap(16.dp)
                Text(t("The backup's password"), style = Type.title, color = p.ink); Gap(8.dp)
                Text(t("This is the one you chose when the backup was made. Nothing changes until you've seen what's inside."), style = Type.body, color = p.inkSoft); Gap(18.dp)
                PasswordField(word, { word = it.take(128); wrong = null }, t("Password"), "pass_open", shown); Gap(8.dp)
                TextButtonCalm(if (shown) t("Hide what I type") else t("Show what I type")) { shown = !shown }
            } else {
                Gap(4.dp); IconBubble(Icons.Outlined.CheckCircle, 56.dp, tint = p.accent, bg = p.accentSoft); Gap(16.dp)
                Text(t("The backup is complete"), style = Type.title, color = p.ink); Gap(8.dp)
                Text(t("Made on %s.", Dates.full(dayOf(f.second.made))), style = Type.body, color = p.inkSoft); Gap(14.dp)
                CalmCard(Modifier.fillMaxWidth()) { Text(tn(f.second.entries, "%d entry", "%d entries"), style = Type.heading, color = p.ink); Text(tn(f.second.photos, "%d photo", "%d photos"), style = Type.body, color = p.inkSoft) }
                if (!empty) { Gap(14.dp); CalmCard(Modifier.fillMaxWidth(), border = p.danger.copy(alpha = 0.55f)) { Text(t("This replaces your diary"), style = Type.heading, color = p.ink); Gap(4.dp); Text(t("Everything in the app now is swapped for what's in the backup. Your lock, app name and icon stay as they are."), style = Type.body, color = p.inkSoft) } }
            }
            wrong?.let { Gap(10.dp); Text(it, style = Type.body, color = p.danger, modifier = Modifier.testTag("restore_problem")) }
            if (working) { Gap(20.dp); Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.accent, strokeWidth = 3.dp); Spacer(Modifier.width(14.dp)); Text(if (found == null) t("Opening and checking…") else t("Restoring…"), style = Type.body, color = p.inkSoft) } }
            Gap(20.dp)
        }
        Box(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            val f = found
            if (f == null) PrimaryButton(t("Open it"), Modifier.fillMaxWidth().testTag("open_backup"), enabled = word.isNotEmpty() && !working) {
                working = true; wrong = null; val w = word
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { val k = Backup.keyFor(file(), w); k to Backup.read(file(), k) } }
                    working = false
                    r.onSuccess { found = it }.onFailure { e -> wrong = when (e) { is Vault.WrongPassword -> t("That password doesn't open this backup."); is Vault.NotABackup -> t("This isn't a backup made by this app."); is Vault.Damaged -> t("This backup is damaged or only partly copied, so it can't be opened."); else -> t("The file couldn't be read. Try copying it to this phone first.") } }
                }
            } else PrimaryButton(if (empty) t("Restore it") else t("Replace my diary"), Modifier.fillMaxWidth().testTag("restore_now"), enabled = !working, color = if (empty) null else p.danger) {
                working = true
                scope.launch { val ok = withContext(Dispatchers.IO) { runCatching { Backup.restore(store, file, f.first) }.getOrDefault(false) }; working = false
                    if (ok) { platform.remindersChanged(); platform.toast(t("Your diary is back")); onDone() } else wrong = t("It couldn't be restored, and your diary hasn't been changed. Check there's free space.") }
            }
        }
    }
}
