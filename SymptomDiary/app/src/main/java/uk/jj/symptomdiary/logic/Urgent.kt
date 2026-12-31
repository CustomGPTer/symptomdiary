// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

/**
 * Fixed safety cards. They give the same general advice to everyone and never judge an entry.
 * The signs follow the NHS website (checked 31 December 2026), in this app's own words.
 */
data class Urgent(
    val id: String, val title: String,
    /** Signs that need an ambulance or A&E now. */
    val now: List<String>,
    /** Advice for when none of those apply. */
    val otherwise: String = "",
    /** The maternity unit is the place to ring, not 999. */
    val maternity: Boolean = false,
)

object UrgentCards {
    private val cards = listOf(
        Urgent("chest", "Chest pain can be serious", listOf("The pain started suddenly and isn't going away", "It spreads to an arm, your neck, jaw, stomach or back", "You're also sweating, sick, light-headed or breathless"), "If it comes and goes, or passes quickly but worries you, talk to your GP."),
        Urgent("stroke", "Check for signs of a stroke", listOf("One side of the face has dropped, or smiling is difficult", "One arm is weak or numb and won't stay up", "Speech is slurred or muddled", "Any of these happened in the last 24 hours, even if they've stopped")),
        Urgent("head", "A sudden, extreme headache needs checking", listOf("It came on suddenly and is extremely painful", "There's also a fit, weakness, numbness, confusion, or trouble seeing or speaking", "There's a stiff neck, a very high temperature, or a rash that doesn't fade under a glass", "It follows a head injury in the last 3 months")),
        Urgent("breath", "Struggling to breathe is an emergency", listOf("You're gasping, choking or can't get words out", "Your chest feels tight or heavy", "Lips or skin look very pale, blue or grey", "There's sudden confusion"), "If you're more breathless than usual but none of these apply, get urgent advice today."),
        Urgent("coughblood", "Coughing up blood needs checking", listOf("There's more than a few spots or streaks", "You're also breathless, your heart is racing, or your chest or upper back hurts"), "For a few small spots or streaks, get an urgent GP appointment or urgent advice today."),
        Urgent("allergy", "This could be a severe allergic reaction", listOf("Lips, mouth, tongue or throat suddenly swell", "Breathing is fast or difficult, or swallowing is hard", "Skin, lips or tongue turn blue, grey or pale", "Someone becomes very confused, drowsy or dizzy, or faints"), "If you have an adrenaline pen, use it straight away, then call."),
        Urgent("vomitblood", "Vomiting blood needs checking", listOf("You also feel unwell, confused, faint or dizzy", "Your skin is cold, clammy and pale, or breathing is fast and shallow", "You have tummy pain or black poo"), "If it has stopped and nothing else is wrong, get an urgent GP appointment or urgent advice today."),
        Urgent("stomach", "Sudden, severe stomach pain needs checking", listOf("It started suddenly and is severe", "You're vomiting blood, or your vomit is green or like ground coffee", "Your poo is black and sticky, or there's a lot of blood", "You can't pee, poo or pass wind at all"), "If you're pregnant or it suddenly gets worse, get urgent advice today."),
        Urgent("bleed", "Heavy bleeding needs help now", listOf("The bleeding won't stop", "There's a lot of blood, or large clots", "Poo is black and sticky"), "For a small amount that keeps coming back, talk to your GP."),
        Urgent("seizure", "When a seizure needs an ambulance", listOf("It's a first seizure", "It lasts longer than usual for that person, or more than 5 minutes", "They don't fully come round, or have several in a row", "They're badly hurt or have trouble breathing afterwards")),
        Urgent("sight", "Sudden loss of sight needs help now", listOf("You suddenly can't see from one or both eyes", "You suddenly have severe eye pain"), "For other changes in your sight, get urgent advice today."),
        Urgent("spine", "Numbness here can be an emergency", listOf("You're numb around your genitals or bottom", "Peeing or pooing has changed: you can't start, can't stop, or can't feel it", "Both legs are weak or numb, and it's severe or getting worse")),
        Urgent("sepsis", "This rash or stiff neck needs help now", listOf("The rash doesn't fade when you roll a glass over it", "Skin, lips or tongue look blue, grey, pale or blotchy", "There's confusion, slurred speech or very hard breathing", "A stiff neck comes with a very high temperature, or light hurts")),
        Urgent("testicle", "Sudden testicle pain is an emergency", listOf("The pain is sudden and severe", "You're also sick or your tummy hurts", "It has lasted more than an hour, or carries on when you rest")),
        Urgent("erection", "An erection that won't go needs help", listOf("It has lasted more than 3 hours", "You have sickle cell disease and it has lasted more than 1 hour")),
        Urgent("clot", "Pain and swelling in one leg needs checking", listOf("You're also short of breath", "You also have chest pain"), "Without those, get an urgent GP appointment or urgent advice today."),
        Urgent("faint", "When fainting needs an ambulance", listOf("They can't be woken within a minute, or aren't breathing", "They haven't fully recovered, or can't speak or move properly", "There's chest pain or a pounding, fluttering heartbeat", "It happened during exercise or while lying down", "They're badly hurt or shaking"), "If you've fainted and recovered, see your GP."),
        Urgent("pee", "Not being able to pee needs help today", listOf("You can't pee at all", "Your lower tummy is painful or swollen as well")),
        Urgent("child", "A floppy or very sleepy child needs help now", listOf("They're limp, floppy or not responding as usual", "Lips or skin look very pale, blue or grey", "They're struggling to breathe")),
        Urgent("baby", "Call your midwife or maternity unit now", listOf("Your baby is moving less than usual", "You can't feel your baby moving", "The usual pattern has changed"), "Don't wait until tomorrow. They're there day and night.", maternity = true),
        Urgent("pregbleed", "Call your midwife or maternity unit now", listOf("You're bleeding while pregnant", "Your waters may have broken"), "If the bleeding is heavy or you're in severe pain, call an ambulance.", maternity = true),
    ).associateBy { it.id }

    private val bySymptom: Map<String, String> = mapOf(
        "chest" to "chest_pain chest_tightness chest_pain_with_exercise chest_pain_when_breathing_in breastbone_pain",
        "stroke" to "drooping_on_one_side_of_the_face sudden_weakness_on_one_side weakness_in_one_arm numbness_on_one_side_of_the_body sudden_trouble_speaking slurred_speech sudden_confusion paralysis",
        "head" to "sudden_severe_headache",
        "breath" to "severe_difficulty_breathing shortness_of_breath air_hunger blue_or_grey_lips blue_or_grey_skin asthma_flare copd_flare",
        "coughblood" to "coughing_up_blood",
        "allergy" to "severe_allergic_reaction swollen_tongue swollen_lips swollen_throat allergic_reaction",
        "vomitblood" to "vomiting_blood",
        "stomach" to "severe_stomach_pain",
        "bleed" to "heavy_bleeding_that_wont_stop black_or_tarry_poo bleeding_from_the_bottom",
        "seizure" to "seizure",
        "sight" to "sudden_loss_of_vision",
        "spine" to "numbness_around_the_genitals_or_bottom back_pain_with_leg_weakness",
        "sepsis" to "rash_that_doesnt_fade_under_a_glass stiff_neck_with_fever",
        "testicle" to "sudden_severe_testicle_pain",
        "erection" to "painful_erection",
        "clot" to "swelling_and_pain_in_one_leg",
        "faint" to "fainting",
        "pee" to "cant_pee",
        "child" to "unusually_sleepy_child",
        "baby" to "baby_moving_less_than_usual",
        "pregbleed" to "bleeding_in_pregnancy waters_leaking",
    ).flatMap { (card, s) -> s.split(' ').map { it to card } }.toMap()

    val all: List<Urgent> get() = cards.values.toList()
    fun forSymptom(id: String): Urgent? = bySymptom[id]?.let { cards[it] }
    internal val linked: Set<String> get() = bySymptom.keys

    /** Symptoms that open the support card straight away. */
    val support = setOf("thoughts_of_suicide", "urge_to_hurt_myself")
}

/** A country whose numbers have been checked against its health service or government, or the helpline itself (31 December 2026). */
data class Place(val code: String, val emergency: String, val advice: Emergency.Dial? = null, val lines: List<Help.Line> = emptyList())

/** Who to ring. Where a country isn't listed, the person is pointed to their own local services instead of being given a guess. */
object Emergency {
    /** [number] is what's dialled and [shown] is how it's written. */
    data class Dial(val number: String, val shown: String = number)
    data class Numbers(val emergency: String, val advice: Dial?)

    /** The countries where 112 is the emergency number to ring and nothing more has been checked. */
    private val eu = "BE BG HR CY CZ DK EE FI GR HU LV LT LU MT NL PL RO SK SI SE".split(' ')
    private const val ANY = "Free, any time, day or night."
    private const val OPEN = "Any time, day or night."
    private fun call(name: String, number: String, detail: String = ANY, shown: String = number) = Help.Line(name, detail, "call", number, shown)
    private fun sms(name: String, number: String, word: String = "", detail: String = "Free support by text, any time.") = Help.Line(name, detail, "text", number, number, word)

    val places: List<Place> = listOf(
        Place("GB", "999", Dial("111"), listOf(call("Samaritans", "116123", "Free, any time, day or night. You can talk about anything.", "116 123"), call("NHS 111, option 2", "111", "Urgent mental health help, 24 hours a day."), sms("Shout", "85258", "SHOUT", "Free 24/7 text support. Text SHOUT."))),
        Place("IE", "112", null, listOf(call("Samaritans", "116123", shown = "116 123"), sms("Text About It", "50808", "HELLO"))),
        Place("US", "911", null, listOf(call("988 Suicide & Crisis Lifeline", "988"), sms("988 Suicide & Crisis Lifeline", "988"))),
        Place("CA", "911", null, listOf(call("9-8-8 Suicide Crisis Helpline", "988"), sms("9-8-8 Suicide Crisis Helpline", "988"))),
        Place("AU", "000", Dial("1800022222", "1800 022 222"), listOf(call("Lifeline", "131114", OPEN, "13 11 14"))),
        Place("NZ", "111", Dial("0800611116", "0800 611 116"), listOf(call("1737 Need to talk?", "1737"), sms("1737 Need to talk?", "1737"))),
        Place("IN", "112", null, listOf(call("Tele MANAS", "14416"))),
        Place("ZA", "112", null, listOf(call("SADAG Suicide Crisis Helpline", "0800567567", shown = "0800 567 567"))),
        Place("DE", "112", Dial("116117", "116 117"), listOf(call("TelefonSeelsorge", "116123", shown = "116 123"))),
        Place("AT", "112", null, listOf(call("TelefonSeelsorge", "142", OPEN))),
        Place("FR", "15", null, listOf(call("3114", "3114"))),
        Place("ES", "112", null, listOf(call("Línea 024", "024"))),
        Place("PT", "112", Dial("808242424", "808 24 24 24"), listOf(call("Linha 1411", "1411"))),
        Place("IT", "112", null, listOf(call("Telefono Amico Italia", "0223272327", "Every day, 9 in the morning until midnight.", "02 2327 2327"))),
        Place("BR", "192", null, listOf(call("CVV", "188"))),
        Place("MX", "911", null, listOf(call("Línea de la Vida", "8009112000", shown = "800 911 2000"))),
        Place("RU", "112", null, listOf(call("Кризисная линия доверия", "88003334434", "A free crisis line.", "8 800 333-44-34"))),
        Place("TR", "112"),
        Place("ID", "119", null, listOf(call("Healing119", "119", "Free, any time. Call 119, then choose 8.", "119 ext. 8"))),
        Place("CN", "120", null, listOf(call("12356", "12356", "The national support line. Hours vary by area."))),
    ) + eu.map { Place(it, "112") }

    private fun code(country: String) = when (val c = country.uppercase()) { "UK", "JE", "GG", "IM" -> "GB"; else -> c }
    fun place(country: String): Place? = code(country).let { c -> places.firstOrNull { it.code == c } }
    fun forCountry(country: String): Numbers? = place(country)?.let { Numbers(it.emergency, it.advice) }
    fun inUk(country: String) = code(country) == "GB"
}

object Help {
    /** [word] is what to text, when there is one. */
    data class Line(val name: String, val detail: String, val action: String, val number: String, val shown: String = number, val word: String = "")
    /** The helplines for a country, then its emergency number. Empty where none have been checked. */
    fun lines(country: String): List<Line> = Emergency.place(country)?.let { it.lines + Line(it.emergency, "If you or someone else is in immediate danger.", "call", it.emergency) } ?: emptyList()
}
