// SPDX-License-Identifier: GPL-3.0-only
// Symptom Diary – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.symptomdiary.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import uk.jj.symptomdiary.logic.I18n
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uk.jj.symptomdiary.R
import uk.jj.symptomdiary.data.ThemeMode

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color, val surface: Color, val inset: Color, val line: Color,
    val ink: Color, val inkSoft: Color, val inkFaint: Color, val onInk: Color,
    val low: Color, val mid: Color, val high: Color,
    val accent: Color, val accentSoft: Color, val danger: Color,
) {
    /**
     * Severity, 0 to 10. One run from pale to strong rather than green to red, so it reads the same with
     * any kind of colour vision, and a bad day never looks like a warning light.
     */
    fun level(level: Float): Color = if (level <= 5f) lerp(low, mid, (level / 5f).coerceIn(0f, 1f)) else lerp(mid, high, ((level - 5f) / 5f).coerceIn(0f, 1f))
    fun level(level: Int) = level(level.toFloat())
    fun heat(share: Float): Color = level(2f + share * 7f).copy(alpha = 0.35f + 0.5f * share)
}

/** Black-ish or white text, whichever reads more clearly on a colour. */
fun readableOn(c: Color): Color = if (c.luminance() > 0.21f) Color(0xFF2A1B2B) else Color(0xFFFFFBF9)

data class AccentChoice(val name: String, val light: Color, val dark: Color)

val Accents = listOf(
    AccentChoice("Plum", Color(0xFF8A4470), Color(0xFFE3A3C8)),
    AccentChoice("Rose", Color(0xFFB04D68), Color(0xFFF0A0B2)),
    AccentChoice("Apricot", Color(0xFFB05F2C), Color(0xFFF2B486)),
    AccentChoice("Sage", Color(0xFF4F7A5F), Color(0xFF9BCBA9)),
    AccentChoice("Slate", Color(0xFF4C6A92), Color(0xFFA5C0E6)),
)

fun palette(dark: Boolean, accent: Int): Palette {
    val a = Accents[accent.coerceIn(0, Accents.lastIndex)]
    return if (!dark) Palette(
        dark = false,
        bg = Color(0xFFF8F1EE), surface = Color(0xFFFFFCFA), inset = Color(0xFFF0E5E3), line = Color(0xFFE9DAD8),
        ink = Color(0xFF2A1B2B), inkSoft = Color(0xFF6B5A69), inkFaint = Color(0xFF8E7D8B), onInk = Color(0xFFFFFCFA),
        low = Color(0xFFF6CFA8), mid = Color(0xFFCF6B80), high = Color(0xFF55204A),
        accent = a.light, accentSoft = a.light.copy(alpha = 0.12f), danger = Color(0xFFB03A3A),
    ) else Palette(
        dark = true,
        bg = Color(0xFF1A121C), surface = Color(0xFF261B28), inset = Color(0xFF322534), line = Color(0xFF403142),
        ink = Color(0xFFF7EEF3), inkSoft = Color(0xFFC6B5C2), inkFaint = Color(0xFF9A8897), onInk = Color(0xFF20161F),
        low = Color(0xFF6E4A68), mid = Color(0xFFD9748A), high = Color(0xFFFFD2A6),
        accent = a.dark, accentSoft = a.dark.copy(alpha = 0.16f), danger = Color(0xFFF08C82),
    )
}

val LocalPalette = staticCompositionLocalOf { palette(false, 0) }
val LocalReduceMotion = staticCompositionLocalOf { false }

val Serif = FontFamily(
    Font(R.font.newsreader_text, FontWeight.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_semibold, FontWeight.SemiBold),
)
val Sans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
)

/** The text styles, made for the language in use, so long words are hyphenated the way that language does it. */
object Type {
    private class Styles(l: java.util.Locale) {
        private val base = TextStyle(localeList = LocaleList(l.toLanguageTag()), hyphens = if (l.language in setOf("en", "zh")) Hyphens.None else Hyphens.Auto)
        val display = base.merge(TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em))
        val title = base.merge(TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp))
        val heading = base.merge(TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp))
        val bar = base.merge(TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp))
        val body = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp))
        val bodyMedium = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp))
        val small = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp))
        val smallMedium = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp))
        val label = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = when (l.language) { "hi" -> 0f; "zh" -> 0.06f; else -> 0.14f }.em))
        val button = base.merge(TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp))
        val bigNumber = base.merge(TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 96.sp, lineHeight = 100.sp))
    }
    private var made: Pair<java.util.Locale, Styles>? = null
    private val now: Styles get() { val l = I18n.locale; made?.let { if (it.first == l) return it.second }; return Styles(l).also { made = l to it } }
    val display get() = now.display
    val title get() = now.title
    val heading get() = now.heading
    val bar get() = now.bar
    val body get() = now.body
    val bodyMedium get() = now.bodyMedium
    val small get() = now.small
    val smallMedium get() = now.smallMedium
    val label get() = now.label
    val button get() = now.button
    val bigNumber get() = now.bigNumber
}

@Composable
fun SDTheme(mode: ThemeMode, accent: Int, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val p = palette(dark, accent)
    val scheme = if (dark) darkColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    )
    CompositionLocalProvider(LocalPalette provides p, LocalReduceMotion provides reduceMotion) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
