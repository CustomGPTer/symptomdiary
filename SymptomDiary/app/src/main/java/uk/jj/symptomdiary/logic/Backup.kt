// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import org.json.JSONObject
import uk.jj.symptomdiary.data.Store
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The lock on a backup. The password and a random salt make the key (PBKDF2, 600,000 rounds), and the file is sealed in
 * pieces with AES-256-GCM, so one with many photos never has to fit in memory. Each piece is numbered and the last is
 * marked: a file that was cut short, changed or put out of order won't open.
 *
 * Layout: "SYMDIARY", version, rounds (4 bytes), salt (16), nonce start (7), then pieces of length (4 bytes) and sealed bytes.
 */
object Vault {
    private val MAGIC = "SYMDIARY".toByteArray(Charsets.US_ASCII)
    const val ROUNDS = 600_000
    const val MIN_PASSWORD = 8
    private const val PIECE = 1 shl 18

    class WrongPassword : Exception()
    class NotABackup : Exception()
    class Damaged : Exception()

    fun salt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    fun key(password: String, salt: ByteArray, rounds: Int = ROUNDS): ByteArray { val s = PBEKeySpec(password.toCharArray(), salt, rounds, 256); return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(s).encoded.also { s.clearPassword() } }
    fun text(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun bytes(s: String): ByteArray = Base64.getDecoder().decode(s)

    private fun cipher(mode: Int, key: ByteArray, head: ByteArray, n: Int, last: Boolean): Cipher {
        val nonce = ByteBuffer.allocate(12).put(head, head.size - 7, 7).putInt(n).put(if (last) 1 else 0).array()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)); updateAAD(head) }
    }

    /** Seals whatever is written to it. The file is only whole once this is closed. */
    class Sealer(private val out: OutputStream, private val key: ByteArray, salt: ByteArray, rounds: Int = ROUNDS) : OutputStream() {
        private val head = ByteBuffer.allocate(36).put(MAGIC).put(1).putInt(rounds).put(salt).put(ByteArray(7).also { SecureRandom().nextBytes(it) }).array()
        private val buf = ByteArray(PIECE); private var used = 0; private var n = 0; private var shut = false
        init { out.write(head) }
        private fun piece(last: Boolean) { val c = cipher(Cipher.ENCRYPT_MODE, key, head, n++, last).doFinal(buf, 0, used); out.write(ByteBuffer.allocate(4).putInt(c.size).array()); out.write(c); used = 0 }
        override fun write(b: Int) { if (used == PIECE) piece(false); buf[used++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) { var o = off; var left = len; while (left > 0) { if (used == PIECE) piece(false); val k = minOf(left, PIECE - used); System.arraycopy(b, o, buf, used, k); used += k; o += k; left -= k } }
        override fun close() { if (!shut) { shut = true; piece(true); out.flush(); out.close() } }
    }

    class Head(val raw: ByteArray) { val rounds: Int = ByteBuffer.wrap(raw, 9, 4).int; val salt: ByteArray = raw.copyOfRange(13, 29) }

    fun head(i: InputStream): Head {
        val b = ByteArray(36); try { DataInputStream(i).readFully(b) } catch (_: EOFException) { throw NotABackup() }
        if (!b.copyOfRange(0, 8).contentEquals(MAGIC) || b[8].toInt() != 1) throw NotABackup()
        return Head(b).also { if (it.rounds !in 1..5_000_000) throw NotABackup() }
    }

    /** Reads a sealed file back. Call [head] on the stream first. */
    class Opener(i: InputStream, private val key: ByteArray, private val head: Head) : InputStream() {
        private val src = DataInputStream(i.buffered()); private var plain = ByteArray(0); private var at = 0; private var n = 0; private var next = length(); private var done = false
        private fun length(): Int = try { src.readInt().also { if (it !in 16..PIECE + 16) throw Damaged() } } catch (_: EOFException) { -1 }
        private fun more(): Boolean {
            if (done) return false
            if (next < 0) throw Damaged()
            val c = ByteArray(next); try { src.readFully(c) } catch (_: EOFException) { throw Damaged() }
            next = length(); val last = next < 0
            plain = try { cipher(Cipher.DECRYPT_MODE, key, head.raw, n, last).doFinal(c) } catch (_: java.security.GeneralSecurityException) {
                // A first piece that opens as "not the last" means the password was right and the file was cut short.
                if (n == 0 && !(last && runCatching { cipher(Cipher.DECRYPT_MODE, key, head.raw, 0, false).doFinal(c) }.isSuccess)) throw WrongPassword() else throw Damaged()
            }
            n++; at = 0; done = last; return true
        }
        override fun read(): Int { while (at >= plain.size) if (!more()) return -1; return plain[at++].toInt() and 0xff }
        override fun read(b: ByteArray, off: Int, len: Int): Int { if (len == 0) return 0; while (at >= plain.size) if (!more()) return -1; val k = minOf(len, plain.size - at); System.arraycopy(plain, at, b, off, k); at += k; return k }
        override fun close() = src.close()
    }
}

/** What's in a backup: the diary and its pictures, zipped inside [Vault]'s lock. */
object Backup {
    /** What a backup turned out to hold, once every byte of it has been read and checked. */
    class Found(val diary: JSONObject, val photos: Int) { val entries: Int get() = diary.optJSONArray("logs")?.length() ?: 0; val made: Long get() = diary.optLong("backedUp") }

    fun write(store: Store, to: OutputStream, key: ByteArray, salt: ByteArray, now: Long, rounds: Int = Vault.ROUNDS) {
        val diary = store.export().put("backedUp", now)
        ZipOutputStream(Vault.Sealer(to, key, salt, rounds)).use { z ->
            z.putNextEntry(ZipEntry("diary.json")); z.write(diary.toString().toByteArray(Charsets.UTF_8)); z.closeEntry()
            // One level all the way through: changing it part-way spoils the file on Android 11, 12 and 13.
            pictures(diary).forEach { id -> store.photos.open(id)?.let { z.putNextEntry(ZipEntry("photos/$id.jpg")); z.write(it); z.closeEntry() } }
        }
    }

    /** Makes a backup in [dir] first and opens it again, so what's handed to [to] is known to work. Fails without writing anything if it doesn't. */
    fun proved(store: Store, dir: File, to: () -> OutputStream, key: ByteArray, salt: ByteArray, now: Long, rounds: Int = Vault.ROUNDS) {
        dir.mkdirs(); val f = File.createTempFile("backup", ".tmp", dir)
        try {
            write(store, f.outputStream(), key, salt, now, rounds); val x = read(f.inputStream(), key)
            check(x.made == now && x.photos == pictures(x.diary).count { store.photos.open(it) != null })
            to().use { out -> f.inputStream().use { it.copyTo(out) }; out.flush() }
        } finally { f.delete() }
    }

    private fun pictures(o: JSONObject): List<Long> { val l = o.optJSONArray("logs") ?: return emptyList(); return (0 until l.length()).flatMap { i -> val p = l.getJSONObject(i).optJSONArray("photos"); if (p == null) emptyList() else (0 until p.length()).map { p.getLong(it) } } }

    /** The key for a file from its password. This is slow on purpose. */
    fun keyFor(i: InputStream, password: String): ByteArray = i.use { val h = Vault.head(it); Vault.key(password, h.salt, h.rounds) }

    /** Reads the whole file, giving each picture to [photo], and fails unless all of it is there and unchanged. */
    fun read(i: InputStream, key: ByteArray, photo: (Long, ByteArray) -> Unit = { _, _ -> }): Found = i.use { raw ->
        val open = Vault.Opener(raw, key, Vault.head(raw)); var diary: JSONObject? = null; var n = 0
        val z = ZipInputStream(open)
        while (true) {
            val e = z.nextEntry ?: break
            val b = ByteArrayOutputStream().also { z.copyTo(it) }.toByteArray()
            if (e.name == "diary.json") diary = JSONObject(String(b, Charsets.UTF_8)) else Regex("photos/(\\d{1,19})\\.jpg").matchEntire(e.name)?.let { photo(it.groupValues[1].toLong(), b); n++ }
        }
        val rest = ByteArray(8192); while (open.read(rest) >= 0) { /* to the very end, so a missing last piece is noticed */ }
        Found(diary ?: throw Vault.NotABackup(), n)
    }

    /**
     * Puts a backup in place. It's read right through first, then the pictures are kept, and only then does the diary change.
     * If anything fails before that, what was on the phone stays exactly as it was.
     */
    fun restore(store: Store, open: () -> InputStream, key: ByteArray): Boolean {
        read(open(), key)
        val before = store.photos.ids(); var good = true
        val found = read(open(), key) { id, b -> if (id !in before) good = store.photos.save(id, b) && good }
        if (!good || !store.restore(found.diary)) { store.photos.tidy(before); return false }
        store.photos.tidy(store.logs.value.flatMap { it.photos }.toSet()); return true
    }

    /** A mark that changes when the diary does. Air pressure is left out: it changes every time the app opens. */
    fun mark(store: Store): String = MessageDigest.getInstance("SHA-256").digest(store.export().apply { remove("air") }.toString().toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(24)

    /** The file's name follows the name the person gave the app, so it stays discreet. */
    fun fileName(title: String, day: java.time.LocalDate) = title.replace(Regex("[^\\p{L}\\p{N} ]"), "").trim().replace(' ', '-').ifBlank { "Diary" } + "-backup-" + day + ".dat"

    /** Which files made by this phone can go, keeping the newest from each of the last seven days there was one. */
    fun old(made: List<String>, keep: Int = 7): List<String> { val stay = made.asReversed().distinctBy { it.substringBefore('\t') }.take(keep).toSet(); return made.filter { it !in stay } }
}
