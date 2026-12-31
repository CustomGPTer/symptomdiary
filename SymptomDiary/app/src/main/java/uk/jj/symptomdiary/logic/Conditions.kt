// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import android.content.Context
import java.text.Collator

/**
 * A condition in the A to Z. Each of [items] is one symptom it can include; when one name stands for a symptom in many
 * places (such as joint pain), the item holds all of them and is shown by the first.
 */
data class Condition(val page: String, val english: String, val what: String, val items: List<List<String>>) {
    val name: String get() = t(english)
    val url: String get() = if (page.startsWith("mh:")) "https://www.nhs.uk/mental-health/conditions/${page.drop(3)}/" else "https://www.nhs.uk/conditions/$page/"
}

/**
 * A reference list (assets/conditions.tsv, made by tools/build_conditions.py). It is looked up, not worked out: every
 * condition that can include a symptom is listed, always from A to Z. Nothing is ranked, scored, hidden or advised.
 */
object Conditions {
    var all: List<Condition> = emptyList(); private set

    fun load(context: Context) {
        if (all.isNotEmpty()) return
        all = context.assets.open("conditions.tsv").bufferedReader().readLines().mapNotNull { row -> val c = row.split('\t'); if (c.size < 4) null else Condition(c[0], c[1], c[2], c[3].split(' ').map { it.split('+') }) }
    }

    fun find(page: String) = all.firstOrNull { it.page == page }
    fun sorted(): List<Condition> { val c = Collator.getInstance(I18n.locale).apply { strength = Collator.PRIMARY }; return all.sortedWith { a, b -> c.compare(a.name, b.name) } }

    /**
     * Every condition that can include any of these symptoms, from A to Z, each with what it includes. A particular kind
     * is matched by its general name and said that way: knee pain finds conditions with joint pain, and the row says "joint pain".
     */
    fun including(symptoms: Collection<String>): List<Pair<Condition, List<String>>> = sorted().mapNotNull { c -> c.items.filter { l -> l.any { it in symptoms } }.map { it[0] }.takeIf { it.isNotEmpty() }?.let { c to it } }
    fun knows(symptom: String) = all.any { c -> c.items.any { symptom in it } }
}
