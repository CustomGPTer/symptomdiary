// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

/** A short question that suits one kind of symptom. All are optional. */
data class Question(val id: String, val ask: String, val options: List<String>, val many: Boolean = true)

object Questions {
    private fun q(id: String, ask: String, vararg o: String, many: Boolean = true) = Question(id, ask, o.toList(), many)

    private val feelPain = q("feel", "What does it feel like?", "Dull ache", "Sharp", "Throbbing", "Burning", "Stabbing", "Cramping", "Shooting", "Pressure", "Sore to touch")
    private val spread = q("spread", "Does it spread?", "Stays in one place", "Spreads", "Moves around", many = false)
    private val pattern = q("pattern", "How does it come?", "Constant", "Comes and goes", "Only when I move", "In waves", many = false)
    private val amount = q("amount", "How much blood?", "Spots", "A little", "A lot", many = false)

    /** Asked for every symptom: how much it got in the way tells a doctor more than a number alone. */
    val impact = q("impact", "How much did it get in the way?", "Not at all", "A little", "A lot", "It stopped me", many = false)

    private val byKind: Map<String, List<Question>> = mapOf(
        "pain" to listOf(feelPain, pattern, spread),
        "head" to listOf(q("feel", "What does it feel like?", "Throbbing", "Pressing", "Stabbing", "Tight band", "Heavy feeling", "Burning"), q("with", "Anything with it?", "Feeling sick", "Light hurts", "Sound hurts", "Smells hurt", "Zigzag lines", "Dizzy", "Neck pain"), pattern),
        "eye" to listOf(q("side", "Which eye?", "Left", "Right", "Both", many = false), q("with", "Anything with it?", "Redness", "Watering", "Discharge", "Blurred sight", "Light hurts", "Itching")),
        "ear" to listOf(q("side", "Which ear?", "Left", "Right", "Both", many = false), q("with", "Anything with it?", "Hearing less", "Dizzy", "Ringing", "Discharge", "Full feeling")),
        "nose" to listOf(q("mucus", "What is the mucus like?", "None", "Clear", "White", "Yellow or green", "Bloody", many = false), q("with", "Anything with it?", "Itchy eyes", "Sneezing", "Face pressure", "Sore throat")),
        "throat" to listOf(q("feel", "What does it feel like?", "Dry", "Scratchy", "Burning", "Tight", "Swollen", "Something stuck"), q("with", "Anything with it?", "Hard to swallow", "Hoarse voice", "Cough", "Swollen glands")),
        "mouth" to listOf(q("feel", "What does it feel like?", "Sore", "Burning", "Dry", "Numb", "Tingling", "Swollen"), q("worse", "What makes it worse?", "Hot food", "Cold food", "Sweet food", "Chewing", "Brushing", "Nothing obvious")),
        "cough" to listOf(q("type", "Dry or chesty?", "Dry", "Chesty", "Both", many = false), q("phlegm", "What colour is the phlegm?", "None", "Clear", "White", "Yellow or green", "Brown", "Pink or red", many = false), q("worse", "When is it worse?", "At night", "In the morning", "After eating", "With exercise", "In cold air", "All the time")),
        "breath" to listOf(q("when", "When does it happen?", "Resting", "Walking", "On stairs", "Lying down", "At night", "With exercise"), q("talk", "How well can you talk?", "Normally", "In short sentences", "A few words at a time", many = false)),
        "heart" to listOf(q("feel", "What does it feel like?", "Racing", "Pounding", "Fluttering", "Skipping beats", "Slow"), q("with", "Anything with it?", "Light-headed", "Breathless", "Sweating", "Chest pain", "Feeling sick"), q("when", "What were you doing?", "Resting", "Standing up", "Moving about", "Exercising", "Feeling stressed", "After caffeine")),
        "stomach" to listOf(q("when", "When does it happen?", "Before eating", "While eating", "After eating", "At night", "All the time"), q("with", "Anything with it?", "Bloating", "Feeling sick", "Burping", "Wind", "Heartburn", "No appetite"), pattern),
        "bowel" to listOf(q("type", "What was it like?", "Hard lumps", "Hard", "Normal", "Soft", "Loose", "Watery", many = false), q("times", "How many times today?", "None", "Once", "2 to 3", "4 to 6", "7 or more", many = false), q("with", "Anything with it?", "Cramps", "Urgency", "Wind", "Mucus", "Blood", "Straining")),
        "urine" to listOf(q("with", "Anything with it?", "Burning", "Urgency", "Cloudy", "Strong smell", "Blood", "Back pain", "Fever"), q("times", "How often today?", "Less than usual", "As usual", "More than usual", many = false)),
        "nerve" to listOf(q("feel", "What does it feel like?", "Tingling", "Numb", "Burning", "Electric shocks", "Crawling", "Cold"), pattern, spread),
        "weak" to listOf(q("start", "How did it start?", "Suddenly", "Over hours", "Over days or longer", many = false), q("affects", "What is it affecting?", "Walking", "Stairs", "Gripping", "Lifting", "Standing up")),
        "swell" to listOf(q("feel", "What does it feel like?", "Soft", "Hard", "Hot", "Sore", "Itchy", "Tight"), q("change", "Is it changing?", "Staying the same", "Getting bigger", "Getting smaller", many = false)),
        "move" to listOf(q("affects", "What is it affecting?", "Walking", "Hands", "Balance", "Writing", "Eating", "Sitting still"), pattern),
        "skin" to listOf(q("look", "What does it look like?", "Flat", "Raised", "Blistered", "Scaly", "Weeping", "Cracked", "Patchy"), q("feel", "What does it feel like?", "Itchy", "Sore", "Burning", "Hot", "Numb", "Nothing"), q("change", "Is it changing?", "Staying the same", "Spreading", "Fading", many = false)),
        "energy" to listOf(q("after", "What came before it?", "Activity", "Thinking hard", "Being with people", "Poor sleep", "Eating", "Stress", "Nothing obvious"), q("rest", "Does rest help?", "Yes", "A little", "No", many = false)),
        "temp" to listOf(q("when", "When does it happen?", "In the day", "At night", "After eating", "All the time"), q("with", "Anything with it?", "Shivering", "Sweating", "Aching", "Flushed skin", "Headache")),
        "sleep" to listOf(q("hours", "How long did you sleep?", "Under 3 hours", "3 to 5 hours", "5 to 7 hours", "7 to 9 hours", "Over 9 hours", many = false), q("why", "What kept you awake?", "Pain", "Worry", "Needing the toilet", "Noise", "Too hot or cold", "Not sure")),
        "mood" to listOf(q("with", "Anything with it?", "Tearful", "Can't settle", "Racing thoughts", "Not eating", "Eating more", "Poor sleep", "Tense body"), q("long", "How much of the day?", "A short while", "Some of the day", "Most of the day", many = false)),
        "think" to listOf(q("affects", "What is it affecting?", "Work", "Reading", "Talking", "Remembering", "Planning", "Driving"), q("long", "How much of the day?", "A short while", "Some of the day", "Most of the day", many = false)),
        "period" to listOf(q("flow", "How heavy is the bleeding?", "None", "Spotting", "Light", "Medium", "Heavy", "Flooding", many = false), q("with", "Anything with it?", "Cramps", "Back pain", "Headache", "Low mood", "Bloating", "Tiredness")),
        "sexual" to listOf(q("feel", "What does it feel like?", "Sore", "Burning", "Itchy", "Aching", "Sharp", "Dry"), pattern),
        "preg" to listOf(pattern, q("with", "Anything with it?", "Pain", "Tightening", "Back pain", "Feeling sick", "Tiredness")),
        "bleed" to listOf(amount, q("colour", "What colour is it?", "Bright red", "Dark red", "Brown", "Black", "Pink", many = false)),
        "dizzy" to listOf(q("feel", "What does it feel like?", "Spinning", "Light-headed", "Unsteady", "About to faint", "Floating"), q("set", "What set it off?", "Standing up", "Turning my head", "Rolling over", "Not eating", "Heat", "Nothing obvious")),
        "general" to listOf(pattern),
    )

    fun forKind(kind: String): List<Question> = (byKind[kind] ?: byKind.getValue("general")) + impact
    val kinds: Set<String> get() = byKind.keys
    fun find(kind: String, id: String): Question? = forKind(kind).firstOrNull { it.id == id }
}

/** Starter lists: symptoms people often track with a condition. A starting point to edit, not a checklist of what they should have. */
data class Pack(val id: String, val name: String, val symptoms: List<String>)

object Packs {
    private fun p(id: String, name: String, s: String) = Pack(id, name, s.trim().split(' '))
    val all = listOf(
        p("general", "Not diagnosed yet", "fatigue muscle_aches headache nausea dizziness brain_fog joint_pain trouble_falling_asleep"),
        p("migraine", "Migraine and headaches", "migraine headache migraine_aura nausea sensitivity_to_light sensitivity_to_sound migraine_hangover neck_pain"),
        p("ibs", "IBS", "stomach_cramps bloating diarrhoea constipation trapped_wind bowel_urgency nausea fatigue"),
        p("ibd", "Crohn's and colitis", "diarrhoea blood_in_poo stomach_cramps bowel_urgency fatigue joint_pain loss_of_appetite mouth_ulcers"),
        p("reflux", "Acid reflux", "heartburn acid_coming_up indigestion difficulty_swallowing cough_at_night burping sore_throat hoarse_voice"),
        p("asthma", "Asthma", "wheezing shortness_of_breath chest_tightness cough_at_night dry_cough breathless_with_activity"),
        p("copd", "COPD", "shortness_of_breath breathless_with_activity chesty_cough coughing_up_phlegm wheezing fatigue swollen_ankles"),
        p("arthritis", "Arthritis", "joint_pain morning_stiffness swollen_joints joint_feels_hot fatigue weak_grip pain_worse_at_night"),
        p("back", "Back and neck pain", "lower_back_pain neck_pain back_stiffness back_spasm sharp_pain_down_the_leg pain_when_sitting muscle_tension"),
        p("fibro", "Fibromyalgia", "widespread_pain fatigue brain_fog unrefreshing_sleep morning_stiffness skin_sensitive_to_touch headache low_mood"),
        p("mecfs", "ME/CFS", "crash_after_activity fatigue unrefreshing_sleep brain_fog muscle_aches dizzy_when_standing_up sore_throat sensitivity_to_sound"),
        p("covid", "Long COVID", "fatigue crash_after_activity brain_fog shortness_of_breath palpitations loss_of_smell dizziness headache"),
        p("pots", "POTS", "heart_racing_when_standing_up dizzy_when_standing_up feeling_faint fainting fatigue brain_fog palpitations blood_pooling_in_the_legs"),
        p("ms", "Multiple sclerosis", "fatigue numbness pins_and_needles weak_legs muscle_stiffness_or_spasticity blurred_vision unsteady_on_your_feet bladder_urgency"),
        p("parkinsons", "Parkinson's", "tremor slow_movements muscle_stiffness_or_spasticity freezing_when_walking medicine_wearing_off_early constipation trouble_falling_asleep unsteady_on_your_feet"),
        p("epilepsy", "Epilepsy", "seizure absence_seizure aura_before_a_seizure recovery_after_a_seizure jerking_movements tiredness mood_swings"),
        p("diabetes", "Diabetes", "low_blood_sugar_symptoms high_blood_sugar_symptoms excessive_thirst needing_to_pee_often fatigue blurred_vision neuropathy_pain slow_healing_cuts"),
        p("heart", "Heart and blood pressure", "palpitations chest_tightness breathless_with_activity swollen_ankles dizziness fatigue irregular_heartbeat"),
        p("skin", "Eczema and psoriasis", "itching eczema_flare psoriasis_flare dry_skin cracked_skin weeping_or_oozing_skin itchy_scalp"),
        p("allergy", "Allergies and hay fever", "hay_fever sneezing itchy_eyes runny_nose blocked_nose hives allergic_reaction food_intolerance_reaction"),
        p("period", "Periods and endometriosis", "period_pain heavy_periods pelvic_pain endometriosis_flare bleeding_between_periods painful_bowel_movements bloating premenstrual_mood_changes"),
        p("menopause", "Menopause", "hot_flushes night_sweats trouble_falling_asleep anxiety brain_fog low_mood vaginal_dryness joint_pain"),
        p("pregnancy", "Pregnancy", "morning_sickness heartburn_in_pregnancy tiredness_in_pregnancy pelvic_girdle_pain braxton_hicks swelling_in_pregnancy leg_cramps_in_pregnancy headache"),
        p("mood", "Anxiety and low mood", "anxiety low_mood panic_attack worry irritability trouble_falling_asleep loss_of_interest trouble_concentrating"),
        p("adhd", "ADHD and autism", "sensory_overload overwhelm trouble_concentrating trouble_starting_tasks restlessness shutdown masking_exhaustion emotional_outbursts"),
        p("sleep", "Sleep problems", "trouble_falling_asleep waking_in_the_night waking_too_early unrefreshing_sleep daytime_sleepiness restless_legs snoring mind_racing_at_bedtime"),
        p("bladder", "Bladder problems", "needing_to_pee_often needing_to_pee_at_night bladder_urgency burning_when_peeing leaking_pee bladder_pain bladder_not_emptying"),
        p("treatment", "Cancer treatment", "fatigue_from_treatment sickness_from_treatment mouth_sores_from_treatment tingling_from_treatment taste_changes_from_treatment low_mood fever loss_of_appetite"),
        p("cold", "Cold or flu", "fever sore_throat blocked_nose runny_nose dry_cough headache muscle_aches chills"),
    )
    fun symptomsFor(ids: List<String>, limit: Int = 12): List<String> {
        val chosen = all.filter { it.id in ids }
        // Taken in turn from each list, so every condition picked is represented.
        val out = LinkedHashSet<String>(); var i = 0
        while (out.size < limit && chosen.any { i < it.symptoms.size }) { chosen.forEach { if (i < it.symptoms.size && out.size < limit) out += it.symptoms[i] }; i++ }
        return out.toList()
    }
}
