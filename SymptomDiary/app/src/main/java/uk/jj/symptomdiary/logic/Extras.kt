// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import uk.jj.symptomdiary.data.Flow
import uk.jj.symptomdiary.data.Reading
import uk.jj.symptomdiary.data.Settings
import java.util.Locale

/** Everyday things that can come before a symptom, and things people do about one. Offered as chips; people can add their own. */
object Choices {
    val triggers: List<Pair<String, List<String>>> = listOf(
        "Body" to listOf("Poor sleep", "Skipped a meal", "Not enough water", "Overdid it", "Sitting too long", "Exercise", "Illness", "Injury", "Period", "Missed medicine", "New medicine"),
        "Food and drink" to listOf("Alcohol", "Caffeine", "Dairy", "Wheat or gluten", "Sugar", "Spicy food", "Fatty food", "Chocolate", "Cheese", "Big meal"),
        "Mind" to listOf("Stress", "Worry", "An argument", "Busy day", "Too much noise", "Screens"),
        "Around me" to listOf("Heat", "Cold", "Weather change", "Bright light", "Strong smells", "Smoke", "Dust", "Pollen", "Pets", "Travel"),
    )
    val tried = listOf("Rest", "Sleep", "Dark, quiet room", "Heat", "Cold pack", "Water", "Food", "Gentle movement", "Stretching", "Massage", "Slow breathing", "Fresh air", "Bath or shower", "Cream or lotion", "Distraction", "Talking to someone", "Medicine")
    /** How much something helped, in order from 1. */
    val helped = listOf("No", "A little", "A lot")
}

/** What the evening check-in can ask. Each answer is 1, 2 or 3 in the order given. */
data class Factor(val id: String, val ask: String, val answers: List<String>)

object Factors {
    val all = listOf(
        Factor("sleep", "Last night's sleep", listOf("Poor", "OK", "Good")), Factor("stress", "Stress", listOf("Low", "Some", "High")), Factor("activity", "Activity", listOf("Rested", "Light", "Active")),
        Factor("meals", "Meals", listOf("Missed some", "Irregular", "Regular")), Factor("water", "Water", listOf("Little", "Some", "Plenty")), Factor("caffeine", "Caffeine", listOf("None", "Some", "A lot")),
        Factor("alcohol", "Alcohol", listOf("None", "Some", "A lot")), Factor("screens", "Screen time", listOf("Little", "Some", "A lot")), Factor("outside", "Time outside", listOf("None", "Some", "A lot")),
        Factor("people", "Time with people", listOf("None", "Some", "A lot")), Factor("work", "Work or chores", listOf("None", "Some", "A lot")),
    )
    fun find(id: String) = all.firstOrNull { it.id == id }
    /** How the day was, 1 to 5. */
    val days = listOf("Very hard", "Hard", "Up and down", "Good‖day", "Very good")
}

/**
 * The readings that can be typed in. [low] to [high] only catches slips of the finger, such as 380 for 38.0:
 * the app never says whether a reading is healthy.
 */
data class ReadingKind(val id: String, val english: String, val low: Double, val high: Double, val decimals: Int, val unit: String)

object Readings {
    val all = listOf(
        ReadingKind("temp", "Temperature", 30.0, 45.0, 1, "°C"), ReadingKind("bp", "Blood pressure", 20.0, 300.0, 0, "mmHg"), ReadingKind("pulse", "Pulse", 20.0, 260.0, 0, "bpm"),
        ReadingKind("oxygen", "Oxygen level", 50.0, 100.0, 0, "%"), ReadingKind("glucose", "Blood glucose", 0.5, 45.0, 1, "mmol/L"), ReadingKind("peakflow", "Peak flow", 30.0, 900.0, 0, "L/min"),
        ReadingKind("weight", "Weight", 1.0, 400.0, 1, "kg"), ReadingKind("resp", "Breaths a minute", 4.0, 80.0, 0, "/min"),
    )
    fun find(id: String) = all.first { it.id == id }
    const val LB = 0.45359237

    fun unit(k: ReadingKind, s: Settings) = when { k.id == "temp" && s.fahrenheit -> "°F"; k.id == "glucose" && s.mgdl -> "mg/dL"; k.id == "weight" && s.stones -> "st lb"; else -> k.unit }
    /** From the kept unit to the one on screen, and back. Weight in stones is handled in pounds. */
    fun show(k: ReadingKind, v: Double, s: Settings) = when { k.id == "temp" && s.fahrenheit -> v * 9 / 5 + 32; k.id == "glucose" && s.mgdl -> v * 18.0182; k.id == "weight" && s.stones -> v / LB; else -> v }
    fun keep(k: ReadingKind, v: Double, s: Settings) = when { k.id == "temp" && s.fahrenheit -> (v - 32) * 5 / 9; k.id == "glucose" && s.mgdl -> v / 18.0182; k.id == "weight" && s.stones -> v * LB; else -> v }

    private fun num(v: Double, d: Int) = String.format(I18n.locale, "%.${d}f", v)
    /** A value already in the unit on screen, for the side of a chart. */
    fun label(k: ReadingKind, v: Double, s: Settings) = if (k.id == "weight" && s.stones) Math.round(v).let { t("%d st %d", it / 14, it % 14) } else num(v, if (k.id == "glucose" && s.mgdl) 0 else k.decimals)
    /** The number as people write it, with its unit. */
    fun text(r: Reading, s: Settings): String {
        val k = find(r.kind); val v = show(k, r.a, s)
        return when {
            k.id == "bp" -> "${num(r.a, 0)}/${num(r.b ?: 0.0, 0)} ${k.unit}"
            k.id == "weight" && s.stones -> { val lb = Math.round(v).toInt(); t("%d st %d lb", lb / 14, lb % 14) }
            k.id == "oxygen" -> num(v, 0) + "%"
            else -> num(v, if (k.id == "glucose" && s.mgdl) 0 else k.decimals) + " " + unit(k, s)
        }
    }

    /** A typed number, with a comma or a dot, in the digits of any keyboard. Null when it isn't one. */
    fun number(typed: String): Double? = typed.trim().map { c -> Character.digit(c, 10).let { if (it >= 0) '0' + it else c } }.joinToString("").replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
    /** True when a typed value could be real for this kind of reading. */
    fun plausible(k: ReadingKind, kept: Double) = kept in k.low..k.high
}

/** Counting cycles from the days with bleeding. It looks back only: it never predicts fertile days or the next period. */
object Cycle {
    /** The first day of each period, newest first. A break of up to two days is still the same period; spotting alone doesn't start one. */
    fun starts(flow: List<Flow>): List<Long> {
        val days = flow.filter { it.amount >= 2 }.map { it.day }.distinct().sorted(); val out = mutableListOf<Long>(); var last = Long.MIN_VALUE / 2
        days.forEach { d -> if (d - last > 3) out += d; last = d }
        return out.reversed()
    }
    /** Which day of the cycle this is, counting the first day of the last period as 1. Null before any period, or after 90 days without one. */
    fun day(flow: List<Flow>, today: Long): Int? = starts(flow).firstOrNull { it <= today }?.let { (today - it + 1).toInt() }?.takeIf { it <= 90 }
    /** Lengths of finished cycles, newest first, leaving out gaps too long to be one cycle. */
    fun lengths(flow: List<Flow>): List<Int> = starts(flow).zipWithNext { a, b -> (a - b).toInt() }.filter { it in 10..90 }
    /** The usual length, once there are three finished cycles to go on. */
    fun usual(flow: List<Flow>): Int? = lengths(flow).take(12).sorted().let { if (it.size < 3) null else it[it.size / 2] }
}
