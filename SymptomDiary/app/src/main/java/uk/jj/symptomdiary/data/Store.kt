// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import uk.jj.symptomdiary.logic.epochDay
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals the data file. On a phone this uses a key held in the Android Keystore, which never leaves the phone. */
interface Sealer {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

class KeystoreSealer : Sealer {
    private val alias = "symptomdiary_data_key"

    /** With [make], a first key is made when there has never been one. One that's there but can't be read just now is never replaced. */
    private fun key(make: Boolean): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        if (!make || ks.containsAlias(alias)) throw java.security.KeyStoreException("The diary's key can't be read just now")
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(make = true))
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val iv = sealed.copyOfRange(1, 1 + n)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(make = false), GCMParameterSpec(128, iv))
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }
}

/** Everything lives in one private, encrypted file. First byte: 'E' sealed, 'P' plain (tests only). */
class Store(private val file: File, private val sealer: Sealer?) {

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "symptomdiary-store").apply { isDaemon = true } }

    private val _logs = MutableStateFlow<List<Log>>(emptyList())
    private val _good = MutableStateFlow<List<GoodDay>>(emptyList())
    private val _custom = MutableStateFlow<List<Custom>>(emptyList())
    private val _people = MutableStateFlow(listOf(Person(1)))
    private val _meds = MutableStateFlow<List<Med>>(emptyList())
    private val _doses = MutableStateFlow<List<Dose>>(emptyList())
    private val _readings = MutableStateFlow<List<Reading>>(emptyList())
    private val _checkIns = MutableStateFlow<List<CheckIn>>(emptyList())
    private val _flow = MutableStateFlow<List<Flow>>(emptyList())
    private val _air = MutableStateFlow<List<Air>>(emptyList())
    private val _visits = MutableStateFlow<List<Visit>>(emptyList())
    private val _settings = MutableStateFlow(Settings())
    private val _openFailed = MutableStateFlow(false)
    private val _writeFailed = MutableStateFlow(false)
    /** Every logged symptom, newest first. */
    val logs: StateFlow<List<Log>> = _logs.asStateFlow()
    val goodDays: StateFlow<List<GoodDay>> = _good.asStateFlow()
    val custom: StateFlow<List<Custom>> = _custom.asStateFlow()
    val settings: StateFlow<Settings> = _settings.asStateFlow()
    val people: StateFlow<List<Person>> = _people.asStateFlow()
    val meds: StateFlow<List<Med>> = _meds.asStateFlow()
    /** Newest first, like the entries. */
    val doses: StateFlow<List<Dose>> = _doses.asStateFlow()
    val readings: StateFlow<List<Reading>> = _readings.asStateFlow()
    val checkIns: StateFlow<List<CheckIn>> = _checkIns.asStateFlow()
    val flow: StateFlow<List<Flow>> = _flow.asStateFlow()
    /** Oldest first. */
    val air: StateFlow<List<Air>> = _air.asStateFlow()
    val visits: StateFlow<List<Visit>> = _visits.asStateFlow()
    val photos = PhotoFiles(File(file.parentFile, "photos"), sealer)
    /** Whose diary is on screen. */
    val me: Person get() = _people.value.firstOrNull { it.id == _settings.value.active } ?: _people.value.first()
    /** True when the diary file is there but could not be read. Nothing is written until it is read or the person starts again. */
    val openFailed: StateFlow<Boolean> = _openFailed.asStateFlow()
    /** True when the last change could not be written to storage (it is kept in memory and goes into the next write). */
    val writeFailed: StateFlow<Boolean> = _writeFailed.asStateFlow()
    @Volatile private var lastWriteOk = true
    private val order = Any()

    init { load() }

    private fun load() {
        if (!file.exists()) {
            // A write cut short before its last step leaves the previous good file aside: use it.
            val aside = File(file.parentFile, file.name + ".old")
            if (aside.exists()) runCatching { aside.renameTo(file) }
            if (!file.exists()) return
        }
        runCatching {
            val raw = file.readBytes()
            val body = when (raw.firstOrNull()) {
                'E'.code.toByte() -> sealer!!.open(raw.copyOfRange(1, raw.size))
                else -> raw.copyOfRange(1, raw.size)
            }
            loadFrom(JSONObject(String(body, Charsets.UTF_8)))
            _openFailed.value = false
        }.onFailure {
            // An existing diary that cannot be read right now is not a new diary: say so, write nothing,
            // and keep one copy of the file so nothing is lost whatever happens next.
            if (!_openFailed.value) runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable-" + System.currentTimeMillis())) }
            _openFailed.value = true
        }
    }

    /** Tries reading the diary again after it could not be opened. True when it opened. */
    fun retryOpen(): Boolean { load(); return !_openFailed.value }

    /** Starts a fresh diary after the old one could not be opened, at the person's request. The unreadable file stays beside it. */
    fun startAfresh() {
        runCatching { file.renameTo(File(file.parentFile, file.name + ".unreadable-" + System.currentTimeMillis())) }
        empty()
        _people.value = listOf(Person(1)); _settings.value = Settings()
        _openFailed.value = false
    }

    private fun empty() {
        _logs.value = emptyList(); _good.value = emptyList(); _custom.value = emptyList(); _meds.value = emptyList(); _doses.value = emptyList()
        _readings.value = emptyList(); _checkIns.value = emptyList(); _flow.value = emptyList(); _air.value = emptyList(); _visits.value = emptyList()
    }

    /** Reads everything first, so nothing in memory changes unless all of it can be read. [settle] is given the settings before they are used. */
    private fun loadFrom(o: JSONObject, settle: (Settings) -> Settings = { it }) {
        val logs = o.optJSONArray("logs").objects().map { Log.fromJson(it) }.sortedByDescending { it.time }
        val good = o.optJSONArray("goodDays").objects().map { GoodDay.fromJson(it) }
        val custom = o.optJSONArray("custom").objects().map { Custom.fromJson(it) }
        val settings = settle(o.optJSONObject("settings")?.let { Settings.fromJson(it) } ?: Settings())
        // A diary from before there were several people: everything in it belongs to its owner, quick list included.
        val people = o.optJSONArray("people").objects().map { Person.fromJson(it) }.ifEmpty { listOf(Person(1, settings.name, 0, settings.favourites)) }
        val meds = o.optJSONArray("meds").objects().map { Med.fromJson(it) }
        val doses = o.optJSONArray("doses").objects().map { Dose.fromJson(it) }.sortedWith(compareByDescending<Dose> { it.time }.thenByDescending { it.id })
        val readings = o.optJSONArray("readings").objects().map { Reading.fromJson(it) }.sortedWith(compareByDescending<Reading> { it.time }.thenByDescending { it.id })
        val checkIns = o.optJSONArray("checkIns").objects().map { CheckIn.fromJson(it) }
        val flow = o.optJSONArray("flow").objects().map { Flow.fromJson(it) }
        val air = o.optJSONArray("air").objects().map { Air.fromJson(it) }.sortedBy { it.time }
        val visits = o.optJSONArray("visits").objects().map { Visit.fromJson(it) }
        // Everything has been read without a fault: only now does it replace what's in memory.
        _logs.value = logs; _good.value = good; _custom.value = custom; _settings.value = settings; _people.value = people; _meds.value = meds; _doses.value = doses
        _readings.value = readings; _checkIns.value = checkIns; _flow.value = flow; _air.value = air; _visits.value = visits
    }

    private fun snapshot(): ByteArray = JSONObject().apply {
        put("version", 3)
        put("logs", JSONArray().apply { _logs.value.forEach { put(it.toJson()) } })
        put("goodDays", JSONArray().apply { _good.value.forEach { put(it.toJson()) } })
        put("custom", JSONArray().apply { _custom.value.forEach { put(it.toJson()) } })
        put("people", JSONArray().apply { _people.value.forEach { put(it.toJson()) } })
        put("meds", JSONArray().apply { _meds.value.forEach { put(it.toJson()) } })
        put("doses", JSONArray().apply { _doses.value.forEach { put(it.toJson()) } })
        put("readings", JSONArray().apply { _readings.value.forEach { put(it.toJson()) } })
        put("checkIns", JSONArray().apply { _checkIns.value.forEach { put(it.toJson()) } })
        put("flow", JSONArray().apply { _flow.value.forEach { put(it.toJson()) } })
        put("air", JSONArray().apply { _air.value.forEach { put(it.toJson()) } })
        put("visits", JSONArray().apply { _visits.value.forEach { put(it.toJson()) } })
        put("settings", _settings.value.toJson())
    }.toString().toByteArray(Charsets.UTF_8)

    /** Everything except what belongs to this phone alone: its lock, its home-screen icon and its backup key. */
    fun export(): JSONObject = JSONObject(String(snapshot(), Charsets.UTF_8)).apply { getJSONObject("settings").apply { listOf("lockEnabled", "lockBiometric", "pinHash", "pinSalt", "pinLength", "launcherIcon", "launcherName", "backup", "rough").forEach { remove(it) } } }

    /** Puts a backup in place of what's here. This phone keeps its own lock, name, icon, language and backup key. True once it's safely written. */
    fun restore(o: JSONObject): Boolean {
        val now = _settings.value
        val ok = runCatching { loadFrom(o) { it.copy(onboarded = true, lockEnabled = now.lockEnabled, lockBiometric = now.lockBiometric, pinHash = now.pinHash, pinSalt = now.pinSalt, pinLength = now.pinLength, launcherIcon = now.launcherIcon, launcherName = now.launcherName, appTitle = now.appTitle, language = now.language, backup = now.backup, rough = false) } }.isSuccess
        if (ok) { persist(); return flush() }
        return false
    }

    private fun persist() {
        // A diary that could not be opened is never written over.
        if (_openFailed.value) { lastWriteOk = false; _writeFailed.value = true; return }
        // Taken and put in line in one go: a backup or the widget can be saving on another thread, and an older copy must never be written last.
        synchronized(order) { val bytes = snapshot(); io.execute { val ok = writeNow(bytes); lastWriteOk = ok; _writeFailed.value = !ok } }
    }

    /**
     * Writes the diary. The new file is written and flushed to the disk in full first, then put in place in
     * one step; the last good file is only set aside once the new one is complete, and comes back if
     * anything fails. True when the new file is in place.
     */
    @Synchronized
    private fun writeNow(plain: ByteArray): Boolean {
        val sealer = sealer
        val out = if (sealer == null) byteArrayOf('P'.code.toByte()) + plain
        else {
            // Never fall back to writing the diary unencrypted. If sealing fails, try once more, then keep the last good file;
            // everything stays in memory and goes into the next write.
            val sealed = runCatching { sealer.seal(plain) }.recoverCatching { sealer.seal(plain) }.getOrNull() ?: return false
            byteArrayOf('E'.code.toByte()) + sealed
        }
        val tmp = File(file.parentFile, file.name + ".tmp")
        return runCatching {
            java.io.FileOutputStream(tmp).use { it.write(out); it.fd.sync() }
            if (tmp.length() != out.size.toLong()) { tmp.delete(); return false }
            if (tmp.renameTo(file)) return true
            // Rename over the old file refused: move the old one aside, put the new one in, and undo if that fails.
            val aside = File(file.parentFile, file.name + ".old")
            aside.delete()
            if (file.exists() && !file.renameTo(aside)) { tmp.delete(); return false }
            if (tmp.renameTo(file)) { aside.delete(); true }
            else { aside.renameTo(file); tmp.delete(); false }
        }.getOrElse { tmp.delete(); false }
    }

    private val draft = File(file.parentFile, file.name + ".draft")

    /** Keeps what's half-written while the app is out of sight, encrypted like the diary, in case Android closes the app. */
    fun keepDraft(text: String?) {
        runCatching {
            if (text == null || _openFailed.value) draft.delete()
            else { val b = text.toByteArray(Charsets.UTF_8); draft.writeBytes(if (sealer == null) byteArrayOf('P'.code.toByte()) + b else byteArrayOf('E'.code.toByte()) + sealer.seal(b)) }
        }.onFailure { draft.delete() }
    }

    /** What was half-written, once. */
    fun takeDraft(): String? = runCatching {
        if (!draft.exists()) null
        else { val raw = draft.readBytes(); val b = raw.copyOfRange(1, raw.size); String(if (raw[0] == 'E'.code.toByte()) sealer!!.open(b) else b, Charsets.UTF_8) }
    }.getOrNull().also { draft.delete() }

    /** Waits for pending writes. True when everything so far reached storage. */
    fun flush(): Boolean { io.submit {}.get(); return lastWriteOk && !_openFailed.value }

    private val lastId = java.util.concurrent.atomic.AtomicLong(0)

    /** A new id, never the same as one given before (two asked for in the same moment still differ). */
    fun nextId(): Long {
        val fresh = System.currentTimeMillis() * 1000 + (Math.random() * 999).toLong()
        return lastId.updateAndGet { maxOf(it + 1, fresh) }
    }

    /** Saves one or more symptoms in a single write. A day with a symptom is no longer a day without one. */
    fun save(vararg l: Log) = saveAll(l.toList())
    fun saveAll(list: List<Log>) {
        val ids = list.map { it.id }.toSet()
        val kept = list.flatMap { it.photos }.toSet()
        val dropped = _logs.value.filter { it.id in ids }.flatMap { it.photos }.filter { it !in kept }
        _logs.update { old -> (old.filterNot { it.id in ids } + list).sortedByDescending { it.time } }
        val days = list.map { epochDay(it.time) to it.person }.toSet()
        _good.update { g -> g.filterNot { (it.day to it.person) in days } }
        persist()
        // Pictures go only after the entry without them is safely written.
        if (dropped.isNotEmpty()) io.execute { if (lastWriteOk) dropped.forEach { photos.delete(it) } }
    }

    /** Rates a symptom that is still going. */
    fun rate(id: Long, level: Int, now: Long) = change(id) { it.copy(updates = it.updates + Rating(now, level)) }
    /** Marks a symptom as over. It can't end before it began. */
    fun finish(id: Long, at: Long) = change(id) { it.copy(ongoing = false, end = maxOf(at, it.time)) }
    private fun change(id: Long, f: (Log) -> Log) { _logs.update { l -> l.map { if (it.id == id) f(it) else it } }; persist() }

    fun delete(id: Long): Log? {
        val gone = _logs.value.firstOrNull { it.id == id }
        _logs.update { l -> l.filterNot { it.id == id } }
        persist()
        if (gone != null && gone.photos.isNotEmpty()) io.execute { if (lastWriteOk) gone.photos.forEach { photos.delete(it) } }
        return gone
    }

    fun setGoodDay(day: Long, on: Boolean, person: Long = 1) {
        _good.update { g -> g.filterNot { it.day == day && it.person == person } + (if (on) listOf(GoodDay(day, person)) else emptyList()) }
        persist()
    }

    /** Adds the person's own symptom, or returns the one they already have by that name. */
    fun addCustom(name: String, kind: String, parts: List<String>): Custom {
        val clean = name.trim()
        _custom.value.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.let { return it }
        val c = Custom("own_" + nextId(), clean, kind, parts.ifEmpty { listOf("whole") })
        _custom.update { it + c }
        persist()
        return c
    }

    /** Removes the person's own symptom from the list. Entries already made with it stay. */
    fun deleteCustom(id: String) {
        _custom.update { l -> l.filterNot { it.id == id } }
        _people.update { l -> l.map { it.copy(favourites = it.favourites - id) } }
        persist()
    }

    /* ---- People ---- */

    fun updateMe(f: (Person) -> Person) { val id = me.id; _people.update { l -> l.map { if (it.id == id) f(it).copy(id = id) else it } }; persist() }
    fun savePerson(p: Person) { _people.update { l -> if (l.any { it.id == p.id }) l.map { if (it.id == p.id) p else it } else l + p }; persist() }
    /** Removes someone and everything kept for them. The owner can't be removed. */
    fun deletePerson(id: Long) {
        if (id == 1L) return
        val pics = _logs.value.filter { it.person == id }.flatMap { it.photos }
        _people.update { l -> l.filterNot { it.id == id } }
        _logs.update { l -> l.filterNot { it.person == id } }; _good.update { l -> l.filterNot { it.person == id } }; _meds.update { l -> l.filterNot { it.person == id } }; _doses.update { l -> l.filterNot { it.person == id } }
        _readings.update { l -> l.filterNot { it.person == id } }; _checkIns.update { l -> l.filterNot { it.person == id } }; _flow.update { l -> l.filterNot { it.person == id } }; _visits.update { l -> l.filterNot { it.person == id } }
        _settings.update { if (it.active == id) it.copy(active = 1) else it }
        persist()
        if (pics.isNotEmpty()) io.execute { if (lastWriteOk) pics.forEach { photos.delete(it) } }
    }

    /* ---- Medicines, readings, days ---- */

    /** Adds a medicine, or brings back the one of that name this person had before. */
    fun addMed(name: String, usual: String): Med {
        val who = me.id; val clean = name.trim()
        val old = _meds.value.firstOrNull { it.person == who && it.name.equals(clean, ignoreCase = true) }
        val m = old?.copy(gone = false, usual = usual.trim().ifBlank { old.usual }) ?: Med(nextId(), clean, usual.trim(), who)
        saveMed(m); return m
    }
    fun saveMed(m: Med) { _meds.update { l -> if (l.any { it.id == m.id }) l.map { if (it.id == m.id) m else it } else l + m }; persist() }
    fun saveDose(d: Dose) { _doses.update { l -> (l.filterNot { it.id == d.id } + d).sortedWith(compareByDescending<Dose> { it.time }.thenByDescending { it.id }) }; persist() }
    fun deleteDose(id: Long) { _doses.update { l -> l.filterNot { it.id == id } }; persist() }
    fun saveReading(r: Reading) { _readings.update { l -> (l.filterNot { it.id == r.id } + r).sortedWith(compareByDescending<Reading> { it.time }.thenByDescending { it.id }) }; persist() }
    fun deleteReading(id: Long) { _readings.update { l -> l.filterNot { it.id == id } }; persist() }
    /** One check-in a day. Clearing everything in it removes it. */
    fun saveCheckIn(c: CheckIn) {
        val blank = c.overall == 0 && c.factors.isEmpty() && c.note.isBlank()
        _checkIns.update { l -> l.filterNot { it.day == c.day && it.person == c.person } + (if (blank) emptyList() else listOf(c)) }; persist()
    }
    fun setFlow(day: Long, amount: Int) { val who = me.id; _flow.update { l -> l.filterNot { it.day == day && it.person == who } + (if (amount == 0) emptyList() else listOf(Flow(day, amount, who))) }; persist() }

    fun saveVisit(v: Visit) { _visits.update { l -> l.filterNot { it.id == v.id } + v }; persist() }
    fun deleteVisit(id: Long) { _visits.update { l -> l.filterNot { it.id == id } }; persist() }

    /** Keeps an air pressure reading, at most one every half hour. Impossible values are ignored. */
    fun addAir(time: Long, hpa: Float) {
        if (hpa !in 300f..1100f || !_settings.value.onboarded) return
        if (_air.value.lastOrNull()?.let { time - it.time in 0 until 30 * 60_000L } == true) return
        _air.update { l -> (l + Air(time, hpa)).sortedBy { it.time }.takeLast(6000) }; persist()
    }

    fun updateSettings(f: (Settings) -> Settings) { _settings.update(f); persist() }

    /** Deletes every entry, picture, medicine, reading, appointment, day and own symptom. Lock, name, icon and preferences stay as they are. */
    fun clearAll() {
        empty()
        // Other people go too; the owner keeps their name and quick list.
        _people.update { l -> l.filter { it.id == 1L }.map { p -> p.copy(favourites = p.favourites.filterNot { it.startsWith("own_") }) } }
        _settings.update { it.copy(active = 1, urgentSeen = emptyList(), ownTriggers = emptyList(), ownTried = emptyList()) }
        persist(); draft.delete()
        io.execute { photos.deleteAll() }
        // Copies kept from a diary that couldn't be opened hold entries too.
        runCatching { file.parentFile?.listFiles()?.filter { it.name.startsWith(file.name + ".unreadable-") || it.name == file.name + ".old" }?.forEach { it.delete() } }
    }

    companion object {
        fun open(context: Context, sealer: Sealer? = KeystoreSealer()): Store = Store(File(context.filesDir, "symptomdiary.dat"), sealer)
    }
}

/** Pictures, each in its own encrypted file in the app's private folder. They never reach the phone's gallery. */
class PhotoFiles(private val dir: File, private val sealer: Sealer?) {
    private fun at(id: Long) = File(dir, "$id.pic")
    /** True once the picture is safely on the phone. */
    fun save(id: Long, jpeg: ByteArray): Boolean = runCatching {
        dir.mkdirs(); val out = sealer?.seal(jpeg) ?: jpeg; val tmp = File(dir, "$id.tmp")
        java.io.FileOutputStream(tmp).use { it.write(out); it.fd.sync() }
        tmp.length() == out.size.toLong() && tmp.renameTo(at(id))
    }.getOrDefault(false)
    fun open(id: Long): ByteArray? = runCatching { at(id).readBytes().let { sealer?.open(it) ?: it } }.getOrNull()
    fun delete(id: Long) { runCatching { at(id).delete() } }
    fun deleteAll() { runCatching { dir.listFiles()?.forEach { it.delete() } } }
    fun ids(): Set<Long> = dir.listFiles()?.mapNotNull { it.name.removeSuffix(".pic").toLongOrNull() }?.toSet() ?: emptySet()
    /** Clears pictures taken for an entry that was never saved. */
    fun tidy(used: Set<Long>) { (ids() - used).forEach { delete(it) } }
}
