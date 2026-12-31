// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Spots crisis language in free text. Whole phrases only, so everyday sayings such as
 * "this headache is killing me" or "I want to end it with my landlord" do not trigger it.
 */
object CrisisPhrases {

    private val patterns: List<Regex> = listOf(
        // "kms" as in the slang, not a distance ("I walked 5 kms").
        "suicide", "suicidal", "(?<![0-9])(?<![0-9] )kms",
        "kill(ing)? my ?self", "end(ing)? my (own )?life", "end(ing)? it all", "take my (own )?life",
        "end it(?! with| between| for (the|my|our) (relationship|friendship|contract|tenancy))(\\s*(now|tonight|today|soon))?\\s*([.!]|$)",
        "end it now", "end it tonight",
        "(want|wanna) to die", "wanna die", "wish i could die", "wish i (was|were) dead", "better off dead",
        "better off without me", "(do not|don't|dont) want to (be here|be alive|live|wake up)( any ?more)?",
        "no (reason|point) (to|in) (live|living|being alive|going on)", "not worth living",
        "(hurt|harm|cut|cutting|hurting|harming) my ?self", "self[- ]?harm(ing)?",
        "overdos(e|ed|ing)", "(can't|cant|cannot|can not) go on", "no way out",
        "not be here any ?more", "disappear for ?ever", "say goodbye for ?ever", "goodbye for ?ever",
        "(planning|plan) to (end|take) my (own )?life",
        // Whole words at both ends: "want to die" must not match "want to diet", nor "plan to take it" match "take it easy".
    ).map { Regex("(^|[^a-z])(?:$it)(?![a-z])", RegexOption.IGNORE_CASE) }

    /**
     * The same for the app's other languages, checked whatever language the app is in. A word here ends where the
     * letters end, in any alphabet. Turkish is written with i for ı, because [normalise] does that to the text.
     */
    private val others: List<Regex> = listOf(
        // Russian
        "суицид\\p{L}*", "самоуб\\p{L}*", "(убить|убью|убиваю) себя", "покончить с (собой|жизнью)", "покончу с (собой|жизнью)",
        "не (хочу|хочется) (больше )?жить", "жить (больше )?не (хочу|хочется)", "(хочу|хочется) умереть", "лучше бы я умер(ла)?", "нет смысла жить",
        "не могу (так )?больше жить", "не хочу просыпаться", "причин(ить|яю) себе (вред|боль)", "(резать|режу|порезать) себя", "самоповрежд\\p{L}*", "передоз\\p{L}*",
        // French
        "suicid\\p{L}*", "(?<!va )(?<!vont )me tuer", "mettre fin a (mes jours|ma vie)", "en finir avec (la|ma) vie", "envie de mourir", "(veux|voudrais) mourir",
        "(plus|pas) envie de vivre", "veux plus (vivre|me reveiller)", "(plus )?aucune raison de vivre", "me faire du mal", "me (scarifier|taillader)", "automutil\\p{L}*", "surdose", "mieux sans moi",
        // German
        "suizid\\p{L}*", "selbstmord\\p{L}*", "(?<!wird )(?<!werden )mich umbringen", "bringe mich um", "mir das leben nehmen", "(will|mochte) sterben",
        "(will|mochte) nicht mehr (leben|aufwachen|da sein)", "nicht mehr leben (will|mochte)", "lebensmude", "mich selbst (zu )?verletz\\p{L}*", "selbstverletz\\p{L}*", "mich ritzen", "uberdosis", "besser ohne mich", "ohne mich besser dran",
        // Portuguese
        "(?<!vai )(?<!vao )me matar", "acabar com (a )?(minha )?vida", "tirar (a )?minha (propria )?vida", "(quero|queria) morrer", "vontade de morrer", "nao quero (mais )?viver",
        "nao aguento mais viver", "nao vale a pena viver", "me (machucar|cortar) de proposito", "me cortar(?! (o cabelo|as unhas))", "vontade de me machucar", "melhor sem mim",
        // Spanish
        "(?<!va a )(?<!van a )matarme", "quitarme la vida", "acabar con mi vida", "(quiero|quisiera) morir(me)?", "ganas de morir(me)?", "no quiero (seguir )?vivi(r|endo)",
        "hacerme dano", "cortarme(?! (el (pelo|cabello)|las unas))", "autolesi\\p{L}*", "sobredosis", "mejor sin mi", "no vale la pena vivir", "(sin|ninguna|no tengo( una)?) razon para vivir",
        // Indonesian
        "bunuh diri", "(ingin|mau|pengen|pengin) mati", "(meng)?akhiri hidup\\p{L}*", "(tidak|tak|nggak|gak) (ingin|mau) hidup( lagi)?", "(menyakiti|melukai) diri\\p{L}*", "overdosis", "lebih baik (aku |saya )?mati", "lebih baik tanpa (aku|saya)",
        // Turkish
        "intihar\\p{L}*", "kendimi oldur\\p{L}*", "canima kiy\\p{L}*", "hayatima son", "olmek isti\\p{L}*", "yasamak istemi\\p{L}*", "kendime zarar", "kendimi kes(mek|tim|iyorum|ecegim|sem|erim)", "asiri doz", "yasamanin (bir )?anlami yok",
        // Italian
        "uccidermi", "ammazzarmi", "togliermi la vita", "farla finita", "(voglio|vorrei) morire", "voglia di morire", "non voglio (piu )?vivere", "farmi del male", "tagliarmi(?! (i capelli|le unghie))", "autolesion\\p{L}*", "meglio senza di me",
        // Hindi
        *listOf("आत्महत्या", "खुदकुशी", "सुसाइड", "मरना चाहता", "मरना चाहती", "मर जाना चाहता", "मर जाना चाहती", "जीना नहीं चाहता", "जीना नहीं चाहती", "जीने का मन नहीं", "अपनी जान ले", "जान दे दूँ", "खुद को मार", "खुद को चोट", "खुद को नुकसान", "जीने की वजह नहीं").toTypedArray(),
    ).map { Regex("(?<!\\p{L})(?:${plain(it)})(?!\\p{L})", RegexOption.IGNORE_CASE) }

    /** Chinese has no spaces, so these are looked for anywhere. "想死你" is "I miss you so much". */
    private val chinese = Regex("自[杀殺]|[轻輕]生|不想活|想死(?![你您他她])|[结結]束(自己的|我的|我自己的)?生命|了[结結]自己|[伤傷]害(我)?自己|自[残殘]|割腕|活着没(有)?意[思义]|活不下去")

    /** Accents and vowel signs taken off, so a missed accent still counts. */
    private fun plain(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('ı', 'i')

    fun normalise(text: String): String = text
        .lowercase()
        .replace('’', '\'').replace('‘', '\'')
        .replace(Regex("\\s+"), " ")
        .trim()

    fun matches(text: String): Boolean {
        if (text.isBlank()) return false
        val t = normalise(text)
        if (patterns.any { it.containsMatchIn(t) } || chinese.containsMatchIn(t)) return true
        val p = plain(t)
        return others.any { it.containsMatchIn(p) }
    }
}

const val DAY_MS = 24L * 60 * 60 * 1000

fun epochDay(t: Long, zone: ZoneId = ZoneId.systemDefault()): Long = localDate(t, zone).toEpochDay()

/** The calendar day a moment falls on. (LocalDate.ofInstant needs Android 14, so this works on every version.) */
fun localDate(t: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()


