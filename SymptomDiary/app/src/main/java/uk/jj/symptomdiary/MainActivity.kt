// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import uk.jj.symptomdiary.logic.t
import uk.jj.symptomdiary.ui.LockGate
import uk.jj.symptomdiary.ui.SymptomRoot
import uk.jj.symptomdiary.ui.Nav
import uk.jj.symptomdiary.ui.Platform

class MainActivity : FragmentActivity() {

    /** What has to outlast this screen being built again, which Android does when the text size changes. */
    class Held : androidx.lifecycle.ViewModel() { val gate = LockGate(); val nav = Nav(); var begun = false; var stoppedAt = 0L }
    private val held: Held by viewModels()
    private val gate get() = held.gate
    private val nav get() = held.nav

    private var cameraAnswer: ((Boolean) -> Unit)? = null
    private val cameraAsk = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> cameraAnswer?.invoke(ok); cameraAnswer = null }

    private var toSave: ((java.io.OutputStream) -> Unit)? = null
    private val savePlace = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val write = toSave; toSave = null
        if (uri != null) lifecycleScope.launch {
            // Android can close this screen while a place is being picked. The pages went with it, so no empty file is left behind.
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { fill(uri, write) }
            platform.toast(if (ok) t("Saved") else if (write == null) t("The PDF wasn't saved. Please try again.") else t("The PDF couldn't be saved. Check there's free space."))
        }
    }

    private var backupTo: Pair<(java.io.OutputStream) -> Unit, (Boolean?) -> Unit>? = null
    private val backupPlace = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val x = backupTo; backupTo = null
        if (uri == null) x?.second?.invoke(null)
        else lifecycleScope.launch {
            // If this screen was closed while the place was being picked, the backup is made all the same.
            val store = (application as SymptomApp).store; val mark = uk.jj.symptomdiary.logic.Backup.mark(store); val write = if (x != null) x.first else BackupFiles.writer(applicationContext, store)
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { fill(uri, write) }
            if (x != null) x.second(ok) else { if (ok) BackupFiles.saved(store, mark); platform.toast(if (ok) t("Backup saved") else t("The backup couldn't be saved. Check there's free space, or choose somewhere else.")) }
        }
    }
    /** Writes a whole file in the place that was picked. One that can't be finished is taken away again rather than left empty or cut short. */
    private fun fill(uri: Uri, write: ((java.io.OutputStream) -> Unit)?): Boolean {
        // With nothing to write, only the empty file the picker made is taken away. Something already there is left as it was.
        val ok = write != null && runCatching { contentResolver.openOutputStream(uri, "wt")!!.use(write) }.isSuccess
        if (!ok && (write != null || runCatching { contentResolver.openFileDescriptor(uri, "r")!!.use { it.statSize } }.getOrDefault(-1L) == 0L)) runCatching { android.provider.DocumentsContract.deleteDocument(contentResolver, uri) }
        return ok
    }
    private var backupFrom: ((() -> java.io.InputStream) -> Unit)? = null
    private val backupPick = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> val f = backupFrom; backupFrom = null; if (uri != null) (f ?: { nav.restoring = it }).invoke { contentResolver.openInputStream(uri) ?: throw java.io.IOException() } }
    private var folderAnswer: ((String) -> Unit)? = null
    private val folderPick = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        val f = folderAnswer; folderAnswer = null; if (uri == null) return@registerForActivityResult
        val rights = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val old = (application as SymptomApp).store.settings.value.backup.folder
        if (runCatching { contentResolver.takePersistableUriPermission(uri, rights) }.isFailure) { platform.toast(t("That folder can't be used. Choose another.")); return@registerForActivityResult }
        // Only the folder in use is kept: access to an earlier one is given back.
        if (old.isNotEmpty() && old != uri.toString()) runCatching { contentResolver.releasePersistableUriPermission(Uri.parse(old), rights) }
        if (f != null) f(uri.toString())
        else if ((application as SymptomApp).store.settings.value.backup.ready) { (application as SymptomApp).store.updateSettings { it.copy(backup = it.backup.copy(folder = uri.toString(), auto = true, made = emptyList(), lastHash = "")) }; platform.backupToFolder { ok -> if (ok) platform.toast(t("Backup saved")) } }
    }
    private var notifyAnswer: ((Boolean) -> Unit)? = null
    private val notifyAsk = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> notifyAnswer?.invoke(ok && Reminders.allowed(this)); notifyAnswer = null }

    private val platform: Platform = object : Platform {
        override val scratch: java.io.File get() = cacheDir
        override fun saveBackup(name: String, write: (java.io.OutputStream) -> Unit, done: (Boolean?) -> Unit) { backupTo = write to done; runCatching { backupPlace.launch(name) }.onFailure { backupTo = null; done(null); toast(t("There's no app here to save files with.")) } }
        override fun pickBackup(onPicked: (() -> java.io.InputStream) -> Unit) { backupFrom = onPicked; runCatching { backupPick.launch(arrayOf("*/*")) }.onFailure { backupFrom = null; toast(t("There's no app here to open files with.")) } }
        override fun pickFolder(onPicked: (String) -> Unit) { folderAnswer = onPicked; runCatching { folderPick.launch(null) }.onFailure { folderAnswer = null; toast(t("There's no app here to save files with.")) } }
        override fun folderName(uri: String): String = runCatching { android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfter(':').ifBlank { "" } }.getOrDefault("")
        override fun backupToFolder(done: (Boolean) -> Unit) { lifecycleScope.launch { done(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { BackupFiles.make(applicationContext, (application as SymptomApp).store) }) } }
        override fun canNotify() = Reminders.allowed(this@MainActivity)
        override fun askNotify(onResult: (Boolean) -> Unit) {
            if (android.os.Build.VERSION.SDK_INT < 33 || Reminders.allowed(this@MainActivity)) { onResult(Reminders.allowed(this@MainActivity)); return }
            notifyAnswer = onResult; notifyAsk.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        override fun openNotificationSettings() = launch(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
        override fun remindersChanged() = Reminders.schedule(applicationContext, (application as SymptomApp).store)
        override fun language() = (application as SymptomApp).language()
        override fun setLanguage(tag: String) = (application as SymptomApp).setLanguage(tag)
        override fun awake(on: Boolean) { if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        override fun pdf(way: uk.jj.symptomdiary.ui.PdfWay, name: String, write: (java.io.OutputStream) -> Unit) {
            if (way == uk.jj.symptomdiary.ui.PdfWay.SAVE) { toSave = write; runCatching { savePlace.launch("$name.pdf") }.onFailure { toSave = null; toast(t("There's no app here to save files with.")) }; return }
            lifecycleScope.launch {
                // The copy handed to another app is made in the cache and cleared the next time the app starts.
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { java.io.File(java.io.File(cacheDir, "share").apply { mkdirs() }, "$name.pdf").also { x -> x.outputStream().use(write) } }.getOrNull() }
                if (f == null) { toast(t("The PDF couldn't be made. Check there's free space.")); return@launch }
                if (way == uk.jj.symptomdiary.ui.PdfWay.PRINT) { runCatching { getSystemService(android.print.PrintManager::class.java).print(name, PdfPrinter(f, name), null) }.onFailure { toast(t("Printing isn't available on this phone.")) }; return@launch }
                val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, "$packageName.files", f)
                val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(name, uri) }
                launch(Intent.createChooser(i, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }
        override fun hasCamera() = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
        override fun askCamera(onResult: (Boolean) -> Unit) {
            if (ContextCompat.checkSelfPermission(this@MainActivity, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) { onResult(true); return }
            cameraAnswer = onResult; cameraAsk.launch(android.Manifest.permission.CAMERA)
        }
        @androidx.compose.runtime.Composable override fun Camera(onShot: (ByteArray) -> Unit, onClose: () -> Unit) = uk.jj.symptomdiary.ui.CameraScreen(onShot, onClose)
        private val sensors by lazy { getSystemService(android.hardware.SensorManager::class.java) }
        private val gauge by lazy { sensors?.getDefaultSensor(android.hardware.Sensor.TYPE_PRESSURE) }
        override fun hasPressure() = gauge != null
        override fun pressure(onValue: (Float) -> Unit) {
            val g = gauge ?: return
            // One value is enough: the sensor is let go as soon as it answers, or after five seconds without one.
            val l = object : android.hardware.SensorEventListener {
                var done = false
                override fun onSensorChanged(e: android.hardware.SensorEvent) { if (!done) { done = true; sensors?.unregisterListener(this); onValue(e.values[0]) } }
                override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
            }
            if (sensors?.registerListener(l, g, android.hardware.SensorManager.SENSOR_DELAY_NORMAL) == true) window.decorView.postDelayed({ if (!l.done) sensors?.unregisterListener(l) }, 5000)
        }
        override fun dim(on: Boolean) { window.attributes = window.attributes.apply { screenBrightness = if (on) 0.12f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        override fun dial(number: String) = launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        override fun text(number: String, body: String) =
            launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number")).putExtra("sms_body", body))
        override fun openUrl(url: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        override fun applyLauncher(icon: String, name: String) = LauncherSwitcher.apply(this@MainActivity, icon, name)
        override fun canUseBiometric(): Boolean =
            BiometricManager.from(this@MainActivity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        override fun askBiometric(onSuccess: () -> Unit) {
            val prompt = BiometricPrompt(this@MainActivity, ContextCompat.getMainExecutor(this@MainActivity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            })
            runCatching {
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder().setTitle(t("Unlock")).setNegativeButtonText(t("Use PIN"))
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
                )
            }
        }
        override fun toast(text: String) = android.widget.Toast.makeText(this@MainActivity, text, android.widget.Toast.LENGTH_LONG).show()
        override fun country(): String = (application as SymptomApp).store.settings.value.country.ifEmpty { autoCountry() }
        override fun autoCountry(): String {
            // The country the phone is in now, from the network; then its SIM; then the phone's own region setting. Never the language chosen for the app.
            val tm = getSystemService(android.telephony.TelephonyManager::class.java); val own = (application as SymptomApp).phoneLocales()
            return listOf({ tm?.networkCountryIso }, { tm?.simCountryIso }).firstNotNullOfOrNull { ask -> runCatching { ask() }.getOrNull()?.takeIf { it.isNotBlank() } } ?: (0 until own.size()).map { own[it].country }.firstOrNull { it.length == 2 }.orEmpty()
        }
        override val versionName: String = BuildConfig.VERSION_NAME
    }

    private fun launch(i: Intent) {
        // A tablet may have nothing to ring with, or no browser. A button that does nothing would be worse than saying so.
        runCatching { startActivity(i) }.onFailure { platform.toast(t("There's no app here that can do that.")) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val store = (application as SymptomApp).store
        if (!held.begun) {
            held.begun = true
            gate.locked = store.settings.value.lockEnabled
            // Closed by Android while it was out of sight: what was half-written is opened again. Closed by the person, it's let go.
            val draft = store.takeDraft()
            if (savedInstanceState != null && store.settings.value.onboarded) draft?.let { nav.unpack(it) }
        }
        // Screen privacy: hides the app in the recent-apps view and blocks screenshots, unless the person turns it off.
        lifecycleScope.launch {
            store.settings.collect { s ->
                if (s.screenPrivacy) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        if (savedInstanceState == null) Thread { runCatching { java.io.File(cacheDir, "share").listFiles()?.forEach { it.delete() } } }.start()
        // Photos taken for an entry that was never saved are cleared on a fresh start.
        if (savedInstanceState == null && !store.openFailed.value) Thread { store.photos.tidy(store.logs.value.flatMap { it.photos }.toSet()) }.start()
        if (savedInstanceState == null) arrive(intent)
        setContent { SymptomRoot(store, platform, gate, nav, showSplash = savedInstanceState == null) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); arrive(intent) }

    /** Goes where a reminder or the widget points. The lock, if there is one, still comes first. */
    private fun arrive(i: Intent) {
        val store = (application as SymptomApp).store; val where = i.getStringExtra(Reminders.OPEN) ?: return; i.removeExtra(Reminders.OPEN)
        if (!store.settings.value.onboarded || store.openFailed.value) return
        val now = System.currentTimeMillis(); val visit = if (where == "visit") store.visits.value.filter { it.time != null && it.time > now }.minByOrNull { it.time!! } else null
        val to = when (where) {
            "day" -> uk.jj.symptomdiary.ui.Route.CheckIn(uk.jj.symptomdiary.logic.epochDay(now))
            "visit" -> visit?.let { uk.jj.symptomdiary.ui.Route.VisitOf(it.id) }
            "log" -> uk.jj.symptomdiary.ui.Route.Pick()
            else -> null
        } ?: return
        // Anything half written, on any screen, isn't thrown away: it stays open.
        if (nav.unsaved || nav.top == to) return
        nav.home(0)
        // Someone else's appointment opens in their diary, so the page for the day and the PDF are about them.
        if (visit != null && visit.person != store.me.id && store.people.value.any { it.id == visit.person }) store.updateSettings { it.copy(active = visit.person) }
        nav.go(to)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        (application as SymptomApp).loadWords()
    }

    override fun onStop() {
        super.onStop()
        held.stoppedAt = SystemClock.elapsedRealtime()
        val store = (application as SymptomApp).store; store.flush(); store.keepDraft(if (isFinishing) null else runCatching { nav.pack() }.getOrNull())
        Thread { if (BackupFiles.due(store)) BackupFiles.soon(applicationContext) }.start()
    }

    override fun onStart() {
        super.onStart()
        val store = (application as SymptomApp).store
        if (store.settings.value.lockEnabled && held.stoppedAt > 0 && SystemClock.elapsedRealtime() - held.stoppedAt > 30_000) gate.locked = true
    }
}

/** Gives a finished PDF to the print system as it is. */
private class PdfPrinter(private val file: java.io.File, private val name: String) : android.print.PrintDocumentAdapter() {
    override fun onLayout(old: android.print.PrintAttributes?, new: android.print.PrintAttributes?, cancel: android.os.CancellationSignal?, done: LayoutResultCallback, extras: Bundle?) {
        if (cancel?.isCanceled == true) { done.onLayoutCancelled(); return }
        done.onLayoutFinished(android.print.PrintDocumentInfo.Builder("$name.pdf").setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), old != new)
    }
    override fun onWrite(pages: Array<out android.print.PageRange>?, to: android.os.ParcelFileDescriptor, cancel: android.os.CancellationSignal?, done: WriteResultCallback) {
        runCatching { file.inputStream().use { i -> java.io.FileOutputStream(to.fileDescriptor).use { i.copyTo(it) } } }.onSuccess { done.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES)) }.onFailure { done.onWriteFailed(null) }
    }
}
