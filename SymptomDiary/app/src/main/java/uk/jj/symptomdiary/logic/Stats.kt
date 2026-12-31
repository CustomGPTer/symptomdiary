// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import uk.jj.symptomdiary.data.GoodDay
import uk.jj.symptomdiary.data.Log
import java.time.Instant
import java.time.ZoneId

/** Counts drawn from the diary. Nothing here guesses: a day with nothing logged is never treated as a good day. */
object Stats {
    /** How long a symptom that's still going keeps counting after it was last rated. Longer than that, nobody has said. */
    private const val STILL = 3 * DAY_MS

    /** The last day an entry covers: the day it ended, or three days after its last rating if it's still going. */
    fun lastDay(l: Log, now: Long = System.currentTimeMillis()): Long {
        val first = epochDay(l.time); val rated = l.updates.maxOfOrNull { it.time } ?: l.time
        val end = when { l.ongoing -> epochDay(minOf(maxOf(now, rated), rated + STILL)); l.end != null && l.end > l.time -> epochDay(l.end - 1).coerceAtMost(first + 90); else -> first }
        return maxOf(first, end, epochDay(rated))
    }

    /**
     * The worst rating for every day something was recorded: 0 for a day said to be clear, and no entry at all for
     * a day nobody logged. A symptom that lasted several days counts on each of them, at the rating it had then.
     */
    fun peaks(logs: List<Log>, good: List<GoodDay>, now: Long = System.currentTimeMillis()): Map<Long, Int> {
        val out = HashMap<Long, Int>(); good.forEach { out[it.day] = 0 }
        logs.forEach { l ->
            val first = epochDay(l.time); val last = lastDay(l, now)
            if (l.updates.isEmpty() && last == first) { out[first] = maxOf(out[first] ?: 0, l.level); return@forEach }
            val later = l.updates.sortedBy { it.time }.groupBy { epochDay(it.time) }; var level = l.level
            for (d in first..last) {
                var worst = level   // what it was when the day began, or when it started
                later[d]?.forEach { worst = maxOf(worst, it.level); level = it.level }
                out[d] = maxOf(out[d] ?: 0, worst)
            }
        }
        return out
    }

    /** The worst rating on a day; 0 when the person said it was clear; null when nothing was logged. */
    fun dayPeak(logs: List<Log>, good: List<GoodDay>, day: Long): Int? = peaks(logs, good)[day]

    data class Days(val symptom: Int, val clear: Int, val unlogged: Int)

    /** How the days from [from] to [to] (both counted) were spent. */
    fun days(logs: List<Log>, good: List<GoodDay>, from: Long, to: Long, now: Long = System.currentTimeMillis()): Days {
        val n = peaks(logs, good, now).filterKeys { it in from..to }.values
        return Days(n.count { it > 0 }, n.count { it == 0 }, ((to - from + 1).toInt() - n.size).coerceAtLeast(0))
    }

    data class Top(val symptom: String, val name: String, val times: Int, val days: Int, val average: Float, val worst: Int)

    fun top(logs: List<Log>): List<Top> = logs.groupBy { it.symptom }.map { (id, l) -> Top(id, l.first().name, l.size, l.map { epochDay(it.time) }.distinct().size, l.map { it.peak }.average().toFloat(), l.maxOf { it.peak }) }
        .sortedWith(compareByDescending<Top> { it.times }.thenByDescending { it.average })

    /** How many entries began at night (0-5), in the morning (6-11), afternoon (12-17) and evening (18-23). */
    fun parts(logs: List<Log>, zone: ZoneId = ZoneId.systemDefault()): List<Int> { val n = IntArray(4); logs.forEach { n[Instant.ofEpochMilli(it.time).atZone(zone).hour / 6]++ }; return n.toList() }

    /** The typical length of entries that have an end, or null with fewer than three of them. */
    fun typicalLength(logs: List<Log>): Long? { val l = logs.mapNotNull { e -> e.end?.let { it - e.time } }.filter { it > 0 }.sorted(); return if (l.size < 3) null else l[l.size / 2] }

    /** What came before symptoms, most often first. Several symptoms logged together count once. */
    fun triggers(logs: List<Log>): List<Pair<String, Int>> = logs.groupBy { if (it.group == 0L) "s${it.id}" else "g${it.group}" }.values.flatMap { g -> g.flatMap { it.triggers }.distinct() }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    data class Helped(val name: String, val lot: Int, val little: Int, val none: Int) { val times get() = lot + little + none }

    /** How often each thing helped, counting only the times someone said. Medicines are counted from their own log. */
    fun helped(logs: List<Log>, doses: List<uk.jj.symptomdiary.data.Dose>, medName: (Long) -> String?): List<Helped> =
        (logs.flatMap { it.tried.toList() } + doses.mapNotNull { d -> medName(d.med)?.let { it to d.helped } }).filter { it.second in 1..3 }.groupBy({ it.first }, { it.second })
            .map { (n, v) -> Helped(n, v.count { it == 3 }, v.count { it == 2 }, v.count { it == 1 }) }.sortedByDescending { it.times }
}
