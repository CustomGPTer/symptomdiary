// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.logic

/** A place on a figure. [poly] is x,y,x,y... in the view's own units. [up] is the wider area it belongs to on the whole body. */
data class BodyArea(val id: String, val english: String, val parts: List<String>, val poly: List<Float>, val up: String = "") {
    val name: String get() = t(english)
}

/** A figure that can be tapped: the whole body from the front or back, or a closer look at one part. */
data class BodyView(val id: String, val w: Float, val h: Float, val areas: List<BodyArea>)

object Body {
    private fun mir(p: List<Float>, w: Float = 200f) = p.mapIndexed { i, v -> if (i % 2 == 0) w - v else v }
    private fun one(id: String, name: String, parts: String, vararg p: Int, up: String = "") = listOf(BodyArea(id, name, parts.split(' '), p.map { it.toFloat() }, up))
    /** A pair. The points given are on the right-hand side of the picture. [leftOnRight]: facing us, a person's left is on our right. */
    private fun two(id: String, name: String, parts: String, vararg p: Int, leftOnRight: Boolean = true, up: String = ""): List<BodyArea> {
        val here = p.map { it.toFloat() }; val there = mir(here); val ps = parts.split(' ')
        val u = { s: String -> if (up.isEmpty()) "" else if (up.endsWith("_")) up + s else up }
        return listOf(
            BodyArea(id + "_l", "Left $name", ps, if (leftOnRight) here else there, u("l")),
            BodyArea(id + "_r", "Right $name", ps, if (leftOnRight) there else here, u("r")),
        )
    }
    private fun arms(front: Boolean) =
        two("shoulder", "shoulder", "shoulder", 126, 80, 162, 80, 162, 116, 134, 116, 126, 100, leftOnRight = front) +
        two("upperarm", "upper arm", "upperarm armpit", 134, 116, 168, 116, 169, 158, 140, 158, leftOnRight = front) +
        two("elbow", "elbow", "elbow", 140, 158, 172, 158, 174, 180, 145, 180, leftOnRight = front) +
        two("forearm", "forearm", "forearm", 145, 180, 176, 180, 180, 211, 151, 211, leftOnRight = front) +
        two("wrist", "wrist", "wrist", 151, 211, 182, 211, 183, 226, 152, 226, leftOnRight = front) +
        two("hand", "hand", "hand finger", 146, 226, 192, 226, 192, 268, 146, 268, leftOnRight = front)

    val front = BodyView("front", 200f, 440f,
        one("forehead", "Forehead", "forehead temple scalp", 74, 6, 126, 6, 126, 30, 74, 30) +
        one("face", "Face", "eye nose cheek mouth jaw ear", 74, 30, 126, 30, 126, 65, 74, 65) +
        one("throat", "Throat", "throat neck", 84, 65, 116, 65, 116, 84, 84, 84) + arms(true) +
        two("chest", "side of the chest", "chest", 100, 82, 126, 82, 126, 100, 134, 116, 136, 130, 100, 130) +
        one("upperbelly", "Upper stomach", "upperbelly", 80, 130, 120, 130, 120, 160, 80, 160) +
        one("belly", "Middle of the stomach", "belly", 80, 160, 120, 160, 120, 190, 80, 190) +
        one("lowerbelly", "Lower stomach", "lowerbelly", 80, 190, 120, 190, 120, 212, 80, 212) +
        two("side", "side", "side", 120, 130, 140, 130, 140, 196, 120, 196) +
        two("hip", "hip", "hip", 120, 196, 144, 196, 144, 238, 116, 238, 116, 212, 120, 212) +
        one("groin", "Groin", "groin genitals", 84, 212, 116, 212, 116, 238, 84, 238) +
        two("thigh", "thigh", "thigh", 100, 238, 144, 238, 144, 300, 100, 300) +
        two("knee", "knee", "knee", 100, 300, 136, 300, 136, 334, 100, 334) +
        two("shin", "shin", "shin", 100, 334, 136, 334, 136, 390, 100, 390) +
        two("ankle", "ankle", "ankle", 100, 390, 132, 390, 132, 410, 100, 410) +
        two("foot", "foot", "foot toe", 100, 410, 134, 410, 134, 436, 100, 436))

    val back = BodyView("back", 200f, 440f,
        one("scalp", "Back of the head", "scalp", 74, 6, 126, 6, 126, 62, 74, 62) +
        one("neck", "Back of the neck", "neck", 84, 62, 116, 62, 116, 84, 84, 84) + arms(false) +
        two("upperback", "upper back", "upperback", 100, 82, 126, 82, 126, 100, 134, 116, 136, 130, 100, 130, leftOnRight = false) +
        one("midback", "Middle of the back", "midback upperback", 62, 130, 138, 130, 138, 160, 62, 160) +
        one("lowerback", "Lower back", "lowerback side", 60, 160, 140, 160, 142, 200, 58, 200) +
        two("buttock", "buttock", "buttock", 100, 200, 144, 200, 144, 240, 100, 240, leftOnRight = false) +
        two("hamstring", "back of the thigh", "thigh", 100, 240, 144, 240, 144, 302, 100, 302, leftOnRight = false) +
        two("backknee", "back of the knee", "knee", 100, 302, 136, 302, 136, 334, 100, 334, leftOnRight = false) +
        two("calf", "calf", "calf", 100, 334, 136, 334, 136, 392, 100, 392, leftOnRight = false) +
        two("heel", "heel", "heel ankle", 100, 392, 134, 392, 134, 436, 100, 436, leftOnRight = false))

    val head = BodyView("head", 200f, 240f,
        one("head_top", "Top of the head", "scalp", 40, 0, 160, 0, 160, 44, 40, 44, up = "forehead") +
        one("head_brow", "Forehead", "forehead", 66, 44, 134, 44, 134, 78, 66, 78, up = "forehead") +
        two("head_temple", "temple", "temple", 134, 44, 158, 44, 158, 88, 142, 88, 134, 78, up = "forehead") +
        two("head_eye", "eye", "eye", 102, 78, 142, 78, 142, 108, 112, 108, 102, 92, up = "face") +
        two("head_ear", "ear", "ear", 146, 88, 176, 88, 176, 136, 146, 136, up = "face") +
        one("head_nose", "Nose", "nose", 88, 92, 112, 92, 116, 134, 84, 134, up = "face") +
        two("head_cheek", "cheek", "cheek", 112, 108, 146, 108, 146, 146, 124, 146, 116, 134, up = "face") +
        one("head_mouth", "Mouth", "mouth", 76, 134, 124, 134, 124, 164, 76, 164, up = "face") +
        two("head_jaw", "side of the jaw", "jaw mouth", 100, 164, 124, 164, 124, 146, 150, 146, 150, 192, 100, 192, up = "face") +
        one("head_throat", "Throat", "throat neck", 60, 192, 140, 192, 140, 240, 60, 240, up = "throat"))

    val belly = BodyView("belly", 200f, 220f,
        two("belly_ribs", "upper stomach, under the ribs", "upperbelly side", 122, 20, 190, 20, 190, 82, 122, 82, up = "upperbelly") +
        one("belly_top", "Upper middle of the stomach", "upperbelly", 78, 20, 122, 20, 122, 82, 78, 82, up = "upperbelly") +
        two("belly_side", "side of the stomach", "belly side", 122, 82, 190, 82, 190, 142, 122, 142, up = "belly") +
        one("belly_navel", "Around the belly button", "belly", 78, 82, 122, 82, 122, 142, 78, 142, up = "belly") +
        two("belly_low", "lower stomach", "lowerbelly", 122, 142, 190, 142, 190, 214, 122, 214, up = "lowerbelly") +
        one("belly_pelvis", "Lower middle of the stomach", "lowerbelly", 78, 142, 122, 142, 122, 214, 78, 214, up = "lowerbelly"))

    private fun sided(id: String, l: Boolean, w: Float, h: Float, items: List<Triple<String, Pair<String, String>, List<Int>>>, up: String): BodyView {
        val s = if (l) "l" else "r"; val side = if (l) "Left" else "Right"
        return BodyView("${id}_$s", w, h, items.map { (k, np, p) ->
            val poly = p.map { it.toFloat() }
            BodyArea("${id}_${k}_$s", "$side ${np.first}", np.second.split(' '), if (l) mir(poly) else poly, "${up}_$s")
        })
    }
    private val handItems = listOf(
        Triple("little", "little finger" to "finger hand", listOf(120, 48, 150, 48, 142, 116, 119, 110)), Triple("ring", "ring finger" to "finger hand", listOf(101, 24, 124, 24, 119, 110, 101, 106)),
        Triple("middle", "middle finger" to "finger hand", listOf(78, 14, 101, 14, 101, 106, 82, 106)), Triple("index", "index finger" to "finger hand", listOf(50, 28, 78, 28, 82, 106, 62, 112)),
        Triple("thumb", "thumb" to "finger hand", listOf(16, 96, 50, 96, 66, 140, 62, 178, 34, 168)), Triple("palm", "palm or back of the hand" to "hand", listOf(62, 110, 144, 110, 140, 188, 62, 188)),
        Triple("wrist", "wrist" to "wrist hand", listOf(56, 188, 144, 188, 144, 240, 56, 240)))
    private val footItems = listOf(
        Triple("big", "big toe" to "toe foot", listOf(58, 16, 94, 16, 94, 62, 58, 62)), Triple("toes", "other toes" to "toe foot", listOf(94, 16, 168, 40, 166, 80, 94, 62)),
        Triple("ball", "ball of the foot" to "foot", listOf(54, 62, 94, 62, 166, 80, 160, 118, 62, 118)), Triple("arch", "arch of the foot" to "foot", listOf(60, 118, 160, 118, 144, 182, 66, 182)),
        Triple("under", "under the heel" to "heel foot", listOf(62, 182, 144, 182, 144, 240, 62, 240)))
    val hands = listOf(true, false).associateWith { sided("hand", it, 200f, 240f, handItems, "hand") }
    val feet = listOf(true, false).associateWith { sided("foot", it, 200f, 240f, footItems, "foot") }

    val views: List<BodyView> = listOf(front, back, head, belly) + hands.values + feet.values
    private val byId = views.flatMap { it.areas }.associateBy { it.id }
    fun area(id: String): BodyArea? = byId[id]
    fun name(id: String): String = byId[id]?.name ?: id
    fun parts(ids: Collection<String>): List<String> = ids.flatMap { byId[it]?.parts ?: emptyList() }.distinct()

    /** The closer look that goes with an area on the whole body, if there is one. */
    fun closeUp(area: String): BodyView? = when (area) {
        "forehead", "face", "throat" -> head
        "upperbelly", "belly", "lowerbelly" -> belly
        "hand_l" -> hands[true]; "hand_r" -> hands[false]
        "foot_l" -> feet[true]; "foot_r" -> feet[false]
        else -> null
    }

    /** How often each area comes up, 0 to 1 against the most logged. Close-up places also count for the area they belong to. */
    fun heat(areas: List<String>): Map<String, Float> {
        val n = HashMap<String, Int>()
        areas.forEach { a -> n[a] = (n[a] ?: 0) + 1; byId[a]?.up?.takeIf { it.isNotEmpty() }?.let { u -> n[u] = (n[u] ?: 0) + 1 } }
        val top = n.values.maxOrNull() ?: return emptyMap()
        return n.mapValues { it.value.toFloat() / top }
    }

    /** The area under a point, or the nearest one within a small distance. */
    fun hit(v: BodyView, x: Float, y: Float): BodyArea? =
        v.areas.firstOrNull { inside(it.poly, x, y) } ?: v.areas.minByOrNull { dist(it.poly, x, y) }?.takeIf { dist(it.poly, x, y) < v.w * 0.07f }

    private fun inside(p: List<Float>, x: Float, y: Float): Boolean {
        var c = false; val n = p.size / 2; var j = n - 1
        for (i in 0 until n) {
            val xi = p[2 * i]; val yi = p[2 * i + 1]; val xj = p[2 * j]; val yj = p[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) c = !c
            j = i
        }
        return c
    }
    private fun dist(p: List<Float>, x: Float, y: Float): Float {
        var best = Float.MAX_VALUE; val n = p.size / 2
        for (i in 0 until n) {
            val ax = p[2 * i]; val ay = p[2 * i + 1]; val k = (i + 1) % n; val dx = p[2 * k] - ax; val dy = p[2 * k + 1] - ay
            val l = dx * dx + dy * dy; val u = if (l == 0f) 0f else (((x - ax) * dx + (y - ay) * dy) / l).coerceIn(0f, 1f)
            best = minOf(best, kotlin.math.hypot(x - (ax + u * dx), y - (ay + u * dy)))
        }
        return best
    }
}
