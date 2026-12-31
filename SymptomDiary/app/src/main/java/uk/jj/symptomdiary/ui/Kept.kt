// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap
import org.json.JSONArray
import org.json.JSONObject
import uk.jj.symptomdiary.data.Dose
import uk.jj.symptomdiary.logic.t

/**
 * What's been started on one screen and not saved. It outlasts the screen being drawn, so a change of text size loses
 * nothing, and it can be put into words in case Android closes the app.
 */
class Kept(private val before: JSONObject? = null, var unsaved: Boolean = false) {
    private val held = LinkedHashMap<String, Any>(); private val gone = HashSet<String>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(field: String, initial: () -> T): T = held.getOrPut(field) {
        initial().also { fresh -> if (gone.none { field.startsWith(it) }) before?.optJSONObject(field)?.let { runCatching { Words.back(fresh, it) } } }
    } as? T ?: initial()

    fun clear() { held.clear(); unsaved = false }

    /** Lets go of a form inside the screen, once it has been closed or saved. */
    fun forget(prefix: String) { gone += prefix; held.keys.removeAll { it.startsWith(prefix) } }

    fun pack(): JSONObject = JSONObject().apply {
        before?.keys()?.forEach { k -> if (gone.none { k.startsWith(it) }) put(k, before.get(k)) }
        held.forEach { (k, v) -> val w = Words.of(v); if (w != null) put(k, w) else remove(k) }
    }
}

/** Puts what a screen holds into words, and reads it back. Anything that can't be is left out. */
internal object Words {
    private class CannotSay : Exception()

    private fun word(kind: String, v: Any? = null) = JSONObject().put("k", kind).apply { if (v != null) put("v", v) }

    fun say(v: Any?): JSONObject = when (v) {
        null -> word("none")
        is String -> word("text", v)
        is Boolean -> word("yes", v)
        is Int -> word("int", v)
        is Long -> word("long", v)
        is Dose -> word("dose", v.toJson())
        is List<*> -> word("list", JSONArray().apply { v.forEach { put(say(it)) } })
        is Map<*, *> -> word("map", JSONArray().apply { v.forEach { (a, b) -> put(say(a)); put(say(b)) } })
        else -> throw CannotSay()
    }

    fun hear(o: JSONObject): Any? = when (o.getString("k")) {
        "none" -> null
        "text" -> o.getString("v")
        "yes" -> o.getBoolean("v")
        "int" -> o.getInt("v")
        "long" -> o.getLong("v")
        "dose" -> Dose.fromJson(o.getJSONObject("v"))
        "list" -> o.getJSONArray("v").let { a -> (0 until a.length()).map { hear(a.getJSONObject(it)) } }
        "map" -> o.getJSONArray("v").let { a -> (0 until a.length() step 2).associate { hear(a.getJSONObject(it)) to hear(a.getJSONObject(it + 1)) } }
        else -> throw CannotSay()
    }

    fun of(held: Any): JSONObject? = runCatching {
        when (held) {
            is MutableIntState -> say(held.intValue)
            is MutableLongState -> say(held.longValue)
            is SnapshotStateList<*> -> say(held.toList())
            is SnapshotStateMap<*, *> -> say(held.toMap())
            is MutableState<*> -> say(held.value)
            is Draft -> held.words()
            else -> null
        }
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    fun back(held: Any, o: JSONObject) {
        val v = hear(o)
        when (held) {
            is MutableIntState -> held.intValue = v as Int
            is MutableLongState -> held.longValue = v as Long
            is SnapshotStateList<*> -> (held as SnapshotStateList<Any?>).let { it.clear(); it.addAll(v as List<Any?>) }
            is SnapshotStateMap<*, *> -> (held as SnapshotStateMap<Any?, Any?>).let { it.clear(); it.putAll(v as Map<Any?, Any?>) }
            is MutableState<*> -> (held as MutableState<Any?>).value = v
            is Draft -> held.read(v as Map<String, Any?>)
        }
    }
}

val LocalDraft = staticCompositionLocalOf<Kept?> { null }

/** Like remember, for something typed or chosen: it's still there after a change of text size, or Android closing the app. */
@Composable
internal fun <T : Any> rememberDraft(field: String, initial: () -> T): T {
    val draft = LocalDraft.current
    return remember(draft, field) { draft?.get(field, initial) ?: initial() }
}

/** Says whether this screen holds something that hasn't been saved, so a reminder or the widget leaves it alone. */
@Composable
internal fun Unsaved(yes: Boolean) { val kept = LocalDraft.current; SideEffect { kept?.unsaved = yes } }

/** Leaving a form that may hold something unsaved: closing it, or the phone's own Back, asks first. Returns what the close button should do. */
@Composable
internal fun leaving(unsaved: Boolean, leave: () -> Unit): () -> Unit {
    var ask by remember { mutableStateOf(false) }
    val close: () -> Unit = { if (unsaved) ask = true else leave() }
    OnBack { close() }
    if (ask) Ask(t("Leave without saving?"), t("What you've filled in here will be lost."), t("Leave"), t("Keep editing"), danger = true, onNo = { ask = false }) { ask = false; leave() }
    return close
}

/**
 * "Now" on a form. It follows the clock until something is filled in or a time is chosen, so what's saved has the time it was
 * written and not the time the page was opened.
 */
internal class Moment(private val openedAt: MutableLongState, private val timeAt: MutableLongState, private val fixedAt: MutableState<Boolean>, private val chosenAt: MutableState<Boolean>) {
    /** When "now" is, for the choices such as an hour ago. */
    val opened get() = openedAt.longValue
    val at get() = timeAt.longValue
    /** True once a time has been picked by hand. */
    val chosen get() = chosenAt.value
    val fixed get() = fixedAt.value
    fun choose(t: Long) { timeAt.longValue = t; fixedAt.value = true; chosenAt.value = true }
    fun toNow(now: Long) { openedAt.longValue = now; timeAt.longValue = now }
    fun fix(now: Long) { toNow(now); fixedAt.value = true }
    /** The time to save. */
    fun last(now: Long): Long { if (!fixed) fix(now); return at }
    fun again(now: Long) { toNow(now); fixedAt.value = false; chosenAt.value = false }
}

/** [at] is the time already on what's being changed, or null for something new. [begun]: something has been filled in. */
@Composable
internal fun rememberMoment(platform: Platform, prefix: String, at: Long?): Moment {
    val opened = rememberDraft(prefix + "opened") { mutableLongStateOf(platform.now()) }
    val time = rememberDraft(prefix + "at") { mutableLongStateOf(at ?: opened.longValue) }
    val fixed = rememberDraft(prefix + "fixed") { mutableStateOf(at != null) }; val chosen = rememberDraft(prefix + "chosen") { mutableStateOf(false) }
    return remember(opened, time, fixed, chosen) { Moment(opened, time, fixed, chosen) }
}

@Composable
internal fun Moment.Follow(platform: Platform, begun: Boolean) {
    if (begun && !fixed) SideEffect { if (!fixed) fix(platform.now()) }
    LaunchedEffect(this, fixed) { while (!fixed) { kotlinx.coroutines.delay(20_000); if (!fixed) toNow(platform.now()) } }
}

/** The time now, looked at again whenever the app comes back, so a page left open overnight never shows yesterday as today. */
@Composable
internal fun seenNow(platform: Platform): Long {
    var seen by remember { mutableLongStateOf(platform.now()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(platform) { seen = platform.now(); onPauseOrDispose {} }
    return maxOf(seen, platform.now())
}
