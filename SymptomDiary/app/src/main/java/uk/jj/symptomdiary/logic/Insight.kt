// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import uk.jj.symptomdiary.data.Air
import uk.jj.symptomdiary.data.CheckIn
import uk.jj.symptomdiary.data.Flow
import uk.jj.symptomdiary.data.GoodDay
import uk.jj.symptomdiary.data.Log
import java.time.LocalDate
import kotlin.math.abs
import kotlin.random.Random

/**
 * Sets days beside each other. Two groups of days are only compared with five or more in each, and a gap is only
 * called clear when it's at least one point and shuffling the same days at random rarely gives one as big.
 * It shows what happened together, never what caused it.
 *
 * Triggers are left out on purpose: they're only written down on days with a symptom, so there's nothing to compare them with.
 */
object Insight {
    const val ENOUGH = 5
    private const val SHUFFLES = 2000

    data class Side(val label: String, val days: Int, val average: Double)
    data class Link(val about: String, val a: Side, val b: Side, val chance: Double) {
        val enough get() = a.days >= ENOUGH && b.days >= ENOUGH
        val gap get() = abs(a.average - b.average)
        val clear get() = enough && gap >= 1.0 && chance <= 0.02
    }

    /** The worst rating a day, for everything or one symptom. A day with something else logged counts as a day without this one. */
    fun outcome(logs: List<Log>, good: List<GoodDay>, symptom: String?, now: Long): Map<Long, Int> {
        val all = Stats.peaks(logs, good, now); if (symptom == null) return all
        val one = Stats.peaks(logs.filter { it.symptom == symptom }, emptyList(), now); return all.mapValues { (d, _) -> one[d] ?: 0 }
    }

    /** How often shuffling the days gives a gap at least this big. The same days always give the same answer. */
    fun chance(a: List<Int>, b: List<Int>): Double {
        if (a.isEmpty() || b.isEmpty()) return 1.0
        val gap = abs(a.average() - b.average()); val all = (a + b).toIntArray(); val sum = all.sum(); val r = Random(7); var hits = 0
        repeat(SHUFFLES) {
            var s = 0
            for (i in a.indices) { val j = i + r.nextInt(all.size - i); val x = all[j]; all[j] = all[i]; all[i] = x; s += x }
            if (abs(s.toDouble() / a.size - (sum - s).toDouble() / b.size) >= gap - 1e-9) hits++
        }
        return hits / SHUFFLES.toDouble()
    }

    private fun link(about: String, a: Pair<String, List<Int>>, b: Pair<String, List<Int>>): Link {
        fun side(x: Pair<String, List<Int>>) = Side(x.first, x.second.size, if (x.second.isEmpty()) 0.0 else x.second.average())
        return Link(about, side(a), side(b), if (a.second.size >= ENOUGH && b.second.size >= ENOUGH) chance(a.second, b.second) else 1.0)
    }

    /** Everything that can be compared for these days, the clear ones first. */
    fun links(days: Map<Long, Int>, checkIns: List<CheckIn>, flow: List<Flow>, air: List<Air>): List<Link> {
        val out = mutableListOf<Link>()
        Factors.all.forEach { f ->
            val by = checkIns.filter { f.id in it.factors && it.day in days }.groupBy({ it.factors.getValue(f.id) }, { days.getValue(it.day) })
            if (by.isNotEmpty()) out += link(t(f.ask), t(f.answers[0]) to (by[1] ?: emptyList()), t(f.answers[2]) to (by[3] ?: emptyList()))
        }
        val starts = Cycle.starts(flow)
        if (starts.isNotEmpty()) {
            val on = flow.filter { it.amount >= 2 }.map { it.day }.toSet(); val soon = starts.flatMap { s -> (s - 5) until s }.toSet() - on; val since = starts.last() - 5; val here = days.filterKeys { it >= since }
            val rest = here.filterKeys { it !in on && it !in soon }.values.toList()
            out += link(t("Period"), t("Period days") to here.filterKeys { it in on }.values.toList(), t("Other days") to rest)
            out += link(t("Before a period"), t("5 days before") to here.filterKeys { it in soon }.values.toList(), t("Other days") to rest)
        }
        val hpa = air.groupBy { epochDay(it.time) }.mapValues { (_, l) -> l.map { it.hpa.toDouble() }.average() }; val both = days.filterKeys { it in hpa && it - 1 in hpa }
        if (both.isNotEmpty()) { val (fell, steady) = both.entries.partition { hpa.getValue(it.key) - hpa.getValue(it.key - 1) <= -6 }; out += link(t("Air pressure"), t("Fell 6 or more") to fell.map { it.value }, t("Steadier days") to steady.map { it.value }) }
        if (days.isNotEmpty()) { val (end, week) = days.entries.partition { LocalDate.ofEpochDay(it.key).dayOfWeek.value >= 6 }; out += link(t("Weekends"), t("Weekends") to end.map { it.value }, t("Weekdays") to week.map { it.value }) }
        return out.sortedWith(compareByDescending<Link> { it.clear }.thenByDescending { if (it.clear) it.gap else 0.0 })
    }

    /** Three days or more in a row at or above a rating. [good] days or milder ones end it; one day nobody logged doesn't. */
    data class Flare(val from: Long, val to: Long, val worst: Int) { val days get() = (to - from + 1).toInt() }

    fun flares(days: Map<Long, Int>, line: Int): List<Flare> {
        val out = mutableListOf<Flare>(); var run = mutableListOf<Long>()
        fun close() { if (run.size >= 3) out += Flare(run.first(), run.last(), run.maxOf { days.getValue(it) }); run = mutableListOf() }
        days.filterValues { it >= line }.keys.sorted().forEach { d -> val last = run.lastOrNull(); if (last != null && !(d - last == 1L || d - last == 2L && d - 1 !in days)) close(); run += d }
        close(); return out.reversed()
    }

    /** What was noted just before a flare-up began: triggers from two days before, and check-in answers given on two or more of the three days before. */
    fun before(f: Flare, logs: List<Log>, checkIns: List<CheckIn>): List<String> {
        val set = logs.filter { epochDay(it.time) in f.from - 2..f.from }.flatMap { it.triggers }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }.map { t(it.first) }
        val said = checkIns.filter { it.day in f.from - 3 until f.from }.flatMap { c -> c.factors.toList() }.groupingBy { it }.eachCount().filterValues { it >= 2 }
        return set + said.mapNotNull { (k, n) -> Factors.find(k.first)?.let { t("%s: %s", t(it.ask), t(it.answers[(k.second - 1).coerceIn(0, 2)]).small()) + " " + t("(%d days)", n) } }
    }

    /** What to call them in a list: every symptom that was there during a flare-up, the most logged first. */
    fun during(f: Flare, logs: List<Log>, now: Long): List<Log> = logs.filter { epochDay(it.time) <= f.to && Stats.lastDay(it, now) >= f.from }.groupBy { it.symptom }.values.sortedByDescending { it.size }.map { it.first() }
}
