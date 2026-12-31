// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import uk.jj.symptomdiary.data.Store
import uk.jj.symptomdiary.logic.Backup
import uk.jj.symptomdiary.logic.Vault
import java.time.LocalDate

/** Password-locked backups in a folder the person chose. The newest seven days are kept; nothing else in the folder is touched. */
object BackupFiles {
    /** Makes one now. True once the file has been read back and matches. */
    @Synchronized
    fun make(c: Context, store: Store): Boolean {
        val b = store.settings.value.backup; if (!b.ready || b.folder.isEmpty() || store.openFailed.value) return false
        val ok = runCatching {
            val r = c.contentResolver; val tree = Uri.parse(b.folder); val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); val mark = Backup.mark(store); val now = System.currentTimeMillis(); val key = Vault.bytes(b.key)
            val doc = DocumentsContract.createDocument(r, parent, "application/octet-stream", Backup.fileName(store.settings.value.appTitle, LocalDate.now())) ?: error("no file")
            try {
                Backup.proved(store, c.cacheDir, { r.openOutputStream(doc, "w") ?: error("no file") }, key, Vault.bytes(b.salt), now)
                check(Backup.read(r.openInputStream(doc) ?: error("no file"), key).made == now)
            } catch (e: Throwable) { runCatching { DocumentsContract.deleteDocument(r, doc) }; throw e }
            val made = b.made + "${LocalDate.now()}\t$doc"; val gone = Backup.old(made).filter { runCatching { DocumentsContract.deleteDocument(r, Uri.parse(it.substringAfter('\t'))) }.getOrElse { e -> e is java.io.FileNotFoundException } }
            store.updateSettings { s -> if (s.backup.folder != b.folder || s.backup.key != b.key) s else s.copy(backup = s.backup.copy(lastAt = now, lastHash = mark, problem = false, made = made - gone.toSet())) }
        }.isSuccess
        if (!ok) store.updateSettings { it.copy(backup = it.backup.copy(problem = true)) }
        return ok
    }

    /** Writes one backup to a place the person picked. Null when no password is set, or the diary can't be read. */
    fun writer(c: Context, store: Store): ((java.io.OutputStream) -> Unit)? {
        val b = store.settings.value.backup; if (!b.ready || store.openFailed.value) return null
        return { out -> Backup.proved(store, c.cacheDir, { out }, Vault.bytes(b.key), Vault.bytes(b.salt), System.currentTimeMillis()) }
    }
    /** Notes that one has been made. [mark] is what the diary looked like when it was. */
    fun saved(store: Store, mark: String) = store.updateSettings { it.copy(backup = it.backup.copy(lastAt = System.currentTimeMillis(), lastHash = mark, problem = false)) }

    /** True at most once a day, and only when the diary has changed since the last one. */
    fun due(store: Store, now: Long = System.currentTimeMillis()): Boolean { val b = store.settings.value.backup; return b.auto && b.ready && b.folder.isNotEmpty() && !store.openFailed.value && now - b.lastAt > 20 * 3_600_000L && Backup.mark(store) != b.lastHash }

    /** Asked for when the app is put away. Android runs it shortly after, even if the app is closed. */
    fun soon(c: Context) { runCatching { c.getSystemService(JobScheduler::class.java).schedule(JobInfo.Builder(7, ComponentName(c, BackupJob::class.java)).setMinimumLatency(1000).setOverrideDeadline(60_000).build()) } }
}

class BackupJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        val store = (application as SymptomApp).store
        Thread({ if (BackupFiles.due(store)) BackupFiles.make(this, store); jobFinished(p, false) }, "symptomdiary-backup").start(); return true
    }
    override fun onStopJob(p: JobParameters) = true
}
