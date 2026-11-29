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
import androidx.compose.ui.unit.sp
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

fun sans(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.4f, ls: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = Sans, fontSize = size.sp, fontWeight = w, color = color, lineHeight = (size * lh).sp, letterSpacing = ls)

fun mono(size: Float, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, lh: Float = 1.4f, ls: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = Mono, fontSize = size.sp, fontWeight = w, color = color, lineHeight = (size * lh).sp, letterSpacing = ls)
