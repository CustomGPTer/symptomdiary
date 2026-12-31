// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import kotlin.math.PI
import kotlin.math.cos

/** A way of breathing: seconds in, held, out and resting. */
data class Breath(val id: String, val name: String, val about: String, val inhale: Int, val hold: Int, val exhale: Int, val rest: Int) { val length get() = inhale + hold + exhale + rest }

enum class BreathStep(val word: String) { IN("Breathe in"), HOLD("Hold"), OUT("Breathe out"), REST("Rest‖breath") }

object Breathing {
    val all = listOf(
        Breath("long", "Long out-breath", "In for 4, out for 6. A gentle one to start with.", 4, 0, 6, 0),
        Breath("even", "Slow and even", "In for 5, out for 5. Steady, like a slow tide.", 5, 0, 5, 0),
        Breath("box", "Box", "In, hold, out and rest for 4 each.", 4, 4, 4, 4),
    )
    data class Now(val step: BreathStep, /** Whole seconds left in this step. */ val left: Int, /** How full, 0 to 1. */ val full: Float, val round: Int)

    /** Where the breath is after some seconds. */
    fun at(b: Breath, seconds: Float): Now {
        val round = (seconds / b.length).toInt(); var s = seconds - round * b.length
        val steps = listOf(BreathStep.IN to b.inhale, BreathStep.HOLD to b.hold, BreathStep.OUT to b.exhale, BreathStep.REST to b.rest).filter { it.second > 0 }
        for ((k, n) in steps) { if (s < n) { val e = ((1 - cos(PI * s / n)) / 2).toFloat(); return Now(k, kotlin.math.ceil((n - s).toDouble()).toInt().coerceIn(1, n), when (k) { BreathStep.IN -> e; BreathStep.HOLD -> 1f; BreathStep.OUT -> 1f - e; BreathStep.REST -> 0f }, round) }; s -= n }
        return Now(BreathStep.IN, b.inhale, 0f, round + 1)
    }
    /** A session always ends at the end of a breath. */
    fun seconds(b: Breath, minutes: Int): Int = Math.round(minutes * 60f / b.length).coerceAtLeast(1) * b.length
}
