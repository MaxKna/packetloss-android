package de.knappe.packetloss.ui

// Design-Tokens aus Theme.swift (Prototyp v9): eigene Farben hell/dunkel, IBM Plex Sans und Mono.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import de.knappe.packetloss.R
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.K
import de.knappe.packetloss.kernel.Tint

fun hex(v: Long): Color = Color(0xFF000000 or v)

/** Alle Tokens für das aktuelle Erscheinungsbild */
class Pal(val dark: Boolean) {
    private fun c(t: Tint) = hex(t.pick(dark))
    val bg = c(K.bg)
    val surface = c(K.surface)
    val sunk = c(K.sunk)
    val ink = c(K.ink)
    val ink2 = c(K.ink2)
    val muted = c(K.muted)
    /** Nur für Dekoration (Linien, Punkte, deaktiviert), nie für lesbaren Text: zu wenig Kontrast */
    val faint = c(K.faint)
    val line = c(K.line)
    val line2 = c(K.line2)
    val ok = c(K.ok)
    val okSoft = c(K.okSoft)
    val bad = c(K.bad)
    val badSoft = c(K.badSoft)
    val warn = c(K.warn)
    val warnSoft = c(K.warnSoft)
    val accent = c(K.accent)
    val codeBg = c(K.codeBg)
    val kw = c(K.kw)
    val num = c(K.num)
    fun tint(t: Tint) = c(t)
}

val LocalPal = staticCompositionLocalOf { Pal(false) }
val LocalEngine = staticCompositionLocalOf<Engine> { error("Engine fehlt") }

/** Zählt bei jeder Änderung der Engine hoch; wer es liest, zeichnet neu */
val LocalTick = compositionLocalOf { 0 }

/** Engine lesen und bei Änderungen neu zeichnen */
@Composable
@ReadOnlyComposable
fun useE(): Engine {
    LocalTick.current
    return LocalEngine.current
}

val pal: Pal
    @Composable @ReadOnlyComposable get() = LocalPal.current

val Sans = FontFamily(
    Font(R.font.ibm_plex_sans_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_bold, FontWeight.Bold),
)

val Mono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_mono_bold, FontWeight.Bold),
)

/**
 * Semantische Schriftstufen wie `TypeStyle` in Theme.swift (30/22/17/17/15/13). Alles in sp, wächst also mit der
 * System-Schriftgröße. Mono läuft breiter und ist je Stufe etwas kleiner. Nichts Lesbares liegt unter 13 sp.
 */
enum class TS(val sans: Float, val mono: Float) {
    /** Seitentitel */
    LARGE(30f, 28f),
    /** Überschriften in Lektionen und Abschnitten */
    TITLE(22f, 22f),
    /** Hervorgehobener Fließtext, Zeilentitel (meist halbfett) */
    HEADLINE(17f, 16f),
    /** Fließtext, Antwortoptionen, Knöpfe */
    BODY(17f, 16f),
    /** Zweitrangiger Text, Erklärungen unter Überschriften */
    CALLOUT(15f, 14f),
    /** Metadaten, Zähler, kleine Hinweise */
    FOOTNOTE(13f, 13f),
}

/** Kleinste Schrift für lesbaren Text */
const val MIN_TEXT = 13f

/** Text in IBM Plex Sans auf einer Stufe der Skala */
fun ui(s: TS, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.35f) =
    sans(s.sans, w, color, lh, if (s == TS.LARGE) (-0.5).sp else if (s == TS.TITLE) (-0.3).sp else TextUnit.Unspecified)

/** Code, Zahlen und Kennungen in IBM Plex Mono auf einer Stufe der Skala */
fun code(s: TS, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.4f) = mono(s.mono, w, color, lh)

/**
 * Beschriftung in Zeichnungen mit fester Geometrie (Netzplan, Git-Graph, Achsen): wächst nicht mit der
 * Schriftgröße, darf darum kleiner als [MIN_TEXT] sein.
 */
@Composable
@ReadOnlyComposable
fun diagram(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, monoFont: Boolean = true): TextStyle {
    val d = LocalDensity.current
    val sz = with(d) { size.dp.toSp() }
    return TextStyle(fontFamily = if (monoFont) Mono else Sans, fontSize = sz, fontWeight = w, color = color, lineHeight = sz * 1.2f)
}

/** Mono ohne Untergrenze, nur für Text, der in Zeichnungen auf feste Geometrie skaliert wird */
fun monoRaw(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, fontWeight = w, color = color, lineHeight = size.sp)

/** Freie Größe für Grafik (große Zahlen); für Text die Stufen [ui]/[code] nehmen. Nie unter [MIN_TEXT]. */
fun sans(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.4f, ls: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = Sans, fontSize = size.coerceAtLeast(MIN_TEXT).sp, fontWeight = w, color = color, lineHeight = (size.coerceAtLeast(MIN_TEXT) * lh).sp, letterSpacing = ls)

fun mono(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.4f, ls: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = Mono, fontSize = size.coerceAtLeast(MIN_TEXT).sp, fontWeight = w, color = color, lineHeight = (size.coerceAtLeast(MIN_TEXT) * lh).sp, letterSpacing = ls)

/** Großschreibung am Satzanfang (erster Buchstabe; Zeichen wie „✓ “ davor bleiben) */
fun String.sentenceCased(): String {
    val i = indexOfFirst { it.isLetter() }
    if (i < 0) return this
    return substring(0, i) + this[i].uppercase() + substring(i + 1)
}
