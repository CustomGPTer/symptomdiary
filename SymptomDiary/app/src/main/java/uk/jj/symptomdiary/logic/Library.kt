// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import android.content.Context
import uk.jj.symptomdiary.data.Custom

/** One thing a person can feel or notice. [words] are other ways people say it, used only for searching. */
data class Symptom(val id: String, val category: Int, val kind: String, val english: String, val words: String, val parts: List<String>, val own: Boolean = false) {
    val name: String get() = if (own) english else t(english)
}

/** The built-in symptom list (assets/symptoms.tsv, made by tools/build_library.py) plus the person's own. */
object Library {
    var all: List<Symptom> = emptyList(); private set
    var categories: List<String> = emptyList(); private set
    private var byId: Map<String, Symptom> = emptyMap()

    fun load(context: Context) {
        if (all.isNotEmpty()) return
        categories = context.assets.open("categories.txt").bufferedReader().readLines().filter { it.isNotBlank() }
        all = context.assets.open("symptoms.tsv").bufferedReader().readLines().mapNotNull { row ->
            val c = row.split('\t'); if (c.size < 6) null else Symptom(c[0], c[1].toInt(), c[2], c[3], c[4], c[5].split(' '))
        }
        byId = all.associateBy { it.id }
    }

    fun own(c: Custom) = Symptom(c.id, -1, c.kind, c.name, "", c.parts, own = true)

    /** A symptom by id. One that no longer exists still shows, by the name saved with it. */
    fun get(id: String, custom: List<Custom>, savedName: String = ""): Symptom =
        byId[id] ?: custom.firstOrNull { it.id == id }?.let { own(it) } ?: Symptom(id, -1, "general", savedName.ifBlank { t("Removed symptom") }, "", listOf("whole"), own = true)

    fun has(id: String) = id in byId

    private fun norm(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('ı', 'i').replace('ё', 'е').replace('疼', '痛').replace("ß", "ss").replace('’', '\'').replace(Regex("[^\\p{L}\\p{N}' ]"), " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Finds symptoms from everyday words, best match first: the name itself, then the start of a word in the name,
     * then the everyday words, then every typed word found somewhere.
     */
    fun search(q: String, custom: List<Custom>, limit: Int = 60): List<Symptom> {
        val n = norm(q); if (n.isEmpty()) return emptyList()
        val typed = n.split(' ').filter { it.length > 1 || n.length == 1 }.ifEmpty { listOf(n) }
        return (custom.map { own(it) } + all).mapNotNull { s ->
            val name = norm(s.name); val eng = norm(s.english); val words = s.words.split(',').map { norm(it) }
            val hay = "$name $eng ${words.joinToString(" ")}"
            val score = when {
                name == n || eng == n -> 0
                name.startsWith(n) || eng.startsWith(n) -> 1
                words.any { it == n } -> 2
                name.split(' ').any { it.startsWith(n) } || eng.split(' ').any { it.startsWith(n) } -> 3
                words.any { it.startsWith(n) } -> 4
                typed.all { w -> hay.split(' ').any { it.startsWith(w) } } -> 5
                (n.length > 3 || n.any { it in '\u3400'..'\u9fff' }) && hay.contains(n) -> 6
                else -> return@mapNotNull null
            }
            Triple(score, name.length, s)
        }.sortedWith(compareBy({ it.first }, { it.second })).map { it.third }.take(limit)
    }

    /** Symptoms felt in a body area, the most specific ones first. */
    fun forParts(parts: List<String>, custom: List<Custom>): List<Symptom> =
        (custom.map { own(it) } + all).filter { s -> s.parts.any { it in parts } }.sortedWith(compareBy({ it.parts.size * 10 + it.parts.indexOfFirst { p -> p in parts } }, { it.english.length }))
}
