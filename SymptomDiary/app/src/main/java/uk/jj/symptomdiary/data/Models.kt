// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.data

import org.json.JSONArray
import org.json.JSONObject

/** How bad a symptom was at one moment, 0 to 10. */
data class Rating(val time: Long, val level: Int)

/** One symptom, once. Symptoms logged together share a [group]. */
data class Log(
    val id: Long,
    val symptom: String,
    /** The name when it was logged, so an entry still reads properly if the symptom is later removed. */
    val name: String = "",
    val time: Long,
    val level: Int,
    val end: Long? = null,
    /** True while it hasn't finished: it stays on Today with a running time. */
    val ongoing: Boolean = false,
    /** Later ratings of the same symptom while it went on. */
    val updates: List<Rating> = emptyList(),
    val areas: List<String> = emptyList(),
    /** Answers to the questions that fit this kind of symptom: question id to the choices picked. */
    val answers: Map<String, List<String>> = emptyMap(),
    val note: String = "",
    val person: Long = 1,
    val group: Long = 0,
    /** What may have set it off, and what was tried with how much it helped: 1 no, 2 a little, 3 a lot, 0 not said. */
    val triggers: List<String> = emptyList(),
    val tried: Map<String, Int> = emptyMap(),
    /** Pictures kept, encrypted, in the app's own folder. */
    val photos: List<Long> = emptyList(),
) {
    val peak: Int get() = maxOf(level, updates.maxOfOrNull { it.level } ?: 0)
    val latest: Int get() = updates.maxByOrNull { it.time }?.level ?: level
    val finish: Long? get() = end

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("symptom", symptom); put("name", name); put("time", time); put("level", level)
        end?.let { put("end", it) }
        if (ongoing) put("ongoing", true)
        if (updates.isNotEmpty()) put("updates", JSONArray().apply { updates.forEach { put(JSONObject().put("t", it.time).put("l", it.level)) } })
        if (areas.isNotEmpty()) put("areas", JSONArray(areas))
        if (answers.isNotEmpty()) put("answers", JSONObject().apply { answers.forEach { (k, v) -> put(k, JSONArray(v)) } })
        if (note.isNotBlank()) put("note", note)
        put("person", person); put("group", group)
        if (triggers.isNotEmpty()) put("triggers", JSONArray(triggers))
        if (tried.isNotEmpty()) put("tried", JSONObject().apply { tried.forEach { (k, v) -> put(k, v) } })
        if (photos.isNotEmpty()) put("photos", JSONArray().apply { photos.forEach { put(it) } })
    }

    companion object {
        fun fromJson(o: JSONObject) = Log(
            id = o.getLong("id"), symptom = o.getString("symptom"), name = o.optString("name"), time = o.getLong("time"), level = o.getInt("level"),
            end = if (o.has("end")) o.getLong("end") else null, ongoing = o.optBoolean("ongoing"),
            updates = o.optJSONArray("updates").objects().map { Rating(it.getLong("t"), it.getInt("l")) },
            areas = o.optJSONArray("areas").strings(),
            answers = o.optJSONObject("answers")?.let { a -> a.keys().asSequence().associateWith { k -> a.optJSONArray(k).strings() } } ?: emptyMap(),
            note = o.optString("note"), person = o.optLong("person", 1), group = o.optLong("group", 0),
            triggers = o.optJSONArray("triggers").strings(), tried = o.optJSONObject("tried").ints(), photos = o.optJSONArray("photos").longs(),
        )
    }
}

/** A day the person said they had no symptoms. The id is the day itself (days since 1970). */
data class GoodDay(val day: Long, val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().put("day", day).put("person", person)
    companion object { fun fromJson(o: JSONObject) = GoodDay(o.getLong("day"), o.optLong("person", 1)) }
}

/** A symptom the person added themselves. */
data class Custom(val id: String, val name: String, val kind: String = "general", val parts: List<String> = listOf("whole")) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("kind", kind).put("parts", JSONArray(parts))
    companion object { fun fromJson(o: JSONObject) = Custom(o.getString("id"), o.getString("name"), o.optString("kind", "general"), o.optJSONArray("parts").strings().ifEmpty { listOf("whole") }) }
}

/** Someone whose symptoms are kept here. The first is the phone's owner; others are only shown once added. */
data class Person(
    val id: Long, val name: String = "", val colour: Int = 0,
    /** Symptoms shown on Today for one-tap logging, in order. */
    val favourites: List<String> = emptyList(),
    val cycle: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("colour", colour).put("favourites", JSONArray(favourites)).put("cycle", cycle)
    companion object { fun fromJson(o: JSONObject) = Person(o.getLong("id"), o.optString("name"), o.optInt("colour"), o.optJSONArray("favourites").strings(), o.optBoolean("cycle")) }
}

/** A medicine someone takes, in their own words. The app keeps the name and what was taken; it never suggests a dose. */
data class Med(val id: Long, val name: String, val usual: String = "", val person: Long = 1, val gone: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("usual", usual).put("person", person).put("gone", gone)
    companion object { fun fromJson(o: JSONObject) = Med(o.getLong("id"), o.getString("name"), o.optString("usual"), o.optLong("person", 1), o.optBoolean("gone")) }
}

/** A medicine taken once. [helped]: 0 not said, 1 no, 2 a little, 3 a lot, 4 taken for another reason. */
data class Dose(val id: Long, val med: Long, val time: Long, val amount: String = "", val helped: Int = 0, val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("med", med).put("time", time).put("amount", amount).put("helped", helped).put("person", person)
    companion object { fun fromJson(o: JSONObject) = Dose(o.getLong("id"), o.getLong("med"), o.getLong("time"), o.optString("amount"), o.optInt("helped"), o.optLong("person", 1)) }
}

/** A typed-in measurement, held in one standard unit whatever was typed. [b] is the lower blood pressure number. */
data class Reading(val id: Long, val kind: String, val time: Long, val a: Double, val b: Double? = null, val note: String = "", val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("kind", kind).put("time", time).put("a", a).apply { b?.let { put("b", it) } }.put("note", note).put("person", person)
    companion object { fun fromJson(o: JSONObject) = Reading(o.getLong("id"), o.getString("kind"), o.getLong("time"), o.getDouble("a"), if (o.has("b")) o.getDouble("b") else null, o.optString("note"), o.optLong("person", 1)) }
}

/** The end-of-day look back: how the day was overall (1 to 5, 0 not said) and what it held. One a day for each person. */
data class CheckIn(val day: Long, val overall: Int = 0, val factors: Map<String, Int> = emptyMap(), val note: String = "", val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().put("day", day).put("overall", overall).put("factors", JSONObject().apply { factors.forEach { (k, v) -> put(k, v) } }).put("note", note).put("person", person)
    companion object { fun fromJson(o: JSONObject) = CheckIn(o.getLong("day"), o.optInt("overall"), o.optJSONObject("factors").ints(), o.optString("note"), o.optLong("person", 1)) }
}

/** Bleeding on a day: 1 spotting, 2 light, 3 medium, 4 heavy. */
data class Flow(val day: Long, val amount: Int, val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().put("day", day).put("amount", amount).put("person", person)
    companion object { fun fromJson(o: JSONObject) = Flow(o.getLong("day"), o.getInt("amount"), o.optLong("person", 1)) }
}

/** Air pressure in hPa from the phone's own sensor, read while the app is open. */
data class Air(val time: Long, val hpa: Float) {
    fun toJson(): JSONObject = JSONObject().put("t", time).put("p", hpa.toDouble())
    companion object { fun fromJson(o: JSONObject) = Air(o.getLong("t"), o.getDouble("p").toFloat()) }
}

/** Something to ask at an appointment. */
data class ToAsk(val text: String, val done: Boolean = false)

/** An appointment: who with, when, what to get across, what to ask and what was said. */
data class Visit(val id: Long, val who: String = "", val time: Long? = null, val concern: String = "", val questions: List<ToAsk> = emptyList(), val notes: String = "", val person: Long = 1) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("who", who); time?.let { put("time", it) }; if (concern.isNotBlank()) put("concern", concern); if (notes.isNotBlank()) put("notes", notes); put("person", person)
        if (questions.isNotEmpty()) put("questions", JSONArray().apply { questions.forEach { put(JSONObject().put("q", it.text).put("d", it.done)) } })
    }
    companion object {
        fun fromJson(o: JSONObject) = Visit(o.getLong("id"), o.optString("who"), if (o.has("time")) o.getLong("time") else null, o.optString("concern"), o.optJSONArray("questions").objects().map { ToAsk(it.optString("q"), it.optBoolean("d")) }, o.optString("notes"), o.optLong("person", 1))
    }
}

/** How backups are made. The key comes from the person's password; the password itself is never kept. */
data class BackupPlan(val key: String = "", val salt: String = "", val auto: Boolean = false, val folder: String = "", val lastAt: Long = 0, val lastHash: String = "", val problem: Boolean = false, /** Files made by this phone: day, tab, address. Only these are ever cleared away. */ val made: List<String> = emptyList()) {
    val ready get() = key.isNotEmpty()
    fun toJson(): JSONObject = JSONObject().put("key", key).put("salt", salt).put("auto", auto).put("folder", folder).put("lastAt", lastAt).put("lastHash", lastHash).put("problem", problem).put("made", JSONArray(made))
    companion object { fun fromJson(o: JSONObject?) = if (o == null) BackupPlan() else BackupPlan(o.optString("key"), o.optString("salt"), o.optBoolean("auto"), o.optString("folder"), o.optLong("lastAt"), o.optString("lastHash"), o.optBoolean("problem"), o.optJSONArray("made").strings()) }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val onboarded: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: Int = 0,
    val reduceMotion: Boolean = false,
    val name: String = "",
    val appTitle: String = "Symptom Diary",
    val launcherIcon: String = "dusk",
    val launcherName: String = "symptomdiary",
    val lockEnabled: Boolean = false,
    val lockBiometric: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinLength: Int = 4,
    val screenPrivacy: Boolean = true,
    /** Mild, moderate, severe instead of 0 to 10. */
    val simpleScale: Boolean = false,
    /** The quick list as Stage 1 kept it. Each person now has their own; this is only read once, to carry it over. */
    val favourites: List<String> = emptyList(),
    val packs: List<String> = emptyList(),
    /** Urgent cards already read once. They show smaller after that, never not at all. */
    val urgentSeen: List<String> = emptyList(),
    /** Whose diary is on screen. */
    val active: Long = 1,
    /** Rough-day mode stays on until it's turned off. */
    val rough: Boolean = false,
    val checkIn: Boolean = true,
    /** What the check-in asks about, and which readings are offered. Weight is left out until someone adds it. */
    val factors: List<String> = listOf("sleep", "stress", "activity", "meals", "caffeine"),
    val readings: List<String> = listOf("temp", "bp", "pulse", "oxygen", "glucose", "peakflow"),
    val fahrenheit: Boolean = false,
    val mgdl: Boolean = false,
    val stones: Boolean = false,
    val air: Boolean = true,
    /** The person's own triggers and things to try. */
    val ownTriggers: List<String> = emptyList(),
    val ownTried: List<String> = emptyList(),
    /** The rating that counts as a flare-up when it lasts three days or more. */
    val flareLevel: Int = 6,
    /** The app's language, or blank to follow the phone. */
    val language: String = "",
    /** Whose numbers to show on the help cards, or blank to follow the phone. */
    val country: String = "",
    val remind: Boolean = false,
    /** Minutes after midnight. */
    val remindAt: Int = 20 * 60,
    val remindVisits: Boolean = false,
    val backup: BackupPlan = BackupPlan(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("onboarded", onboarded); put("theme", theme.name); put("accent", accent); put("reduceMotion", reduceMotion); put("name", name); put("appTitle", appTitle)
        put("launcherIcon", launcherIcon); put("launcherName", launcherName); put("lockEnabled", lockEnabled); put("lockBiometric", lockBiometric)
        put("pinHash", pinHash); put("pinSalt", pinSalt); put("pinLength", pinLength); put("screenPrivacy", screenPrivacy); put("simpleScale", simpleScale)
        put("favourites", JSONArray(favourites)); put("packs", JSONArray(packs)); put("urgentSeen", JSONArray(urgentSeen))
        put("active", active); put("rough", rough); put("checkIn", checkIn); put("factors", JSONArray(factors)); put("readings", JSONArray(readings)); put("fahrenheit", fahrenheit); put("mgdl", mgdl)
        put("stones", stones); put("air", air); put("ownTriggers", JSONArray(ownTriggers)); put("ownTried", JSONArray(ownTried)); put("flareLevel", flareLevel)
        put("language", language); put("country", country); put("remind", remind); put("remindAt", remindAt); put("remindVisits", remindVisits); put("backup", backup.toJson())
    }

    companion object {
        fun fromJson(o: JSONObject) = Settings(
            onboarded = o.optBoolean("onboarded"), theme = runCatching { ThemeMode.valueOf(o.optString("theme")) }.getOrDefault(ThemeMode.SYSTEM), accent = o.optInt("accent"),
            reduceMotion = o.optBoolean("reduceMotion"), name = o.optString("name"), appTitle = o.optString("appTitle").ifBlank { "Symptom Diary" },
            launcherIcon = o.optString("launcherIcon", "dusk"), launcherName = o.optString("launcherName", "symptomdiary"), lockEnabled = o.optBoolean("lockEnabled"),
            lockBiometric = o.optBoolean("lockBiometric"), pinHash = o.optString("pinHash"), pinSalt = o.optString("pinSalt"), pinLength = o.optInt("pinLength", 4),
            screenPrivacy = o.optBoolean("screenPrivacy", true), simpleScale = o.optBoolean("simpleScale"), favourites = o.optJSONArray("favourites").strings(),
            packs = o.optJSONArray("packs").strings(), urgentSeen = o.optJSONArray("urgentSeen").strings(),
            active = o.optLong("active", 1), rough = o.optBoolean("rough"), checkIn = o.optBoolean("checkIn", true),
            // Missing in a Stage 1 diary: use the starting set. An empty list is someone's choice and stays empty.
            factors = if (o.has("factors")) o.optJSONArray("factors").strings() else Settings().factors, readings = if (o.has("readings")) o.optJSONArray("readings").strings() else Settings().readings,
            fahrenheit = o.optBoolean("fahrenheit"), mgdl = o.optBoolean("mgdl"), stones = o.optBoolean("stones"), air = o.optBoolean("air", true),
            ownTriggers = o.optJSONArray("ownTriggers").strings(), ownTried = o.optJSONArray("ownTried").strings(), flareLevel = o.optInt("flareLevel", 6),
            language = o.optString("language"), country = o.optString("country"), remind = o.optBoolean("remind"), remindAt = o.optInt("remindAt", 20 * 60), remindVisits = o.optBoolean("remindVisits"), backup = BackupPlan.fromJson(o.optJSONObject("backup")),
        )
    }
}

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotEmpty() } }
fun JSONArray?.longs(): List<Long> = if (this == null) emptyList() else (0 until length()).map { optLong(it) }.filter { it != 0L }
fun JSONObject?.ints(): Map<String, Int> = if (this == null) emptyMap() else keys().asSequence().associateWith { optInt(it) }
