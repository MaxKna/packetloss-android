package de.knappe.packetloss.kernel

// Design-Tokens aus Theme.swift (Prototyp v9): je Farbe ein Wert für hell und dunkel, als 0xRRGGBB.

data class Tint(val light: Long, val dark: Long) {
    fun pick(dark: Boolean): Long = if (dark) this.dark else light
}

object K {
    val bg = Tint(0xF6F7F9, 0x0C0E12)
    val surface = Tint(0xFFFFFF, 0x14171D)
    val sunk = Tint(0xEEF0F3, 0x101318)
    val ink = Tint(0x0F1115, 0xE7E9EE)
    val ink2 = Tint(0x2B2F36, 0xC9CDD5)
    val muted = Tint(0x646B78, 0x8C93A1)
    val faint = Tint(0x9AA0AB, 0x5D6370)
    val line = Tint(0xE3E6EB, 0x21252D)
    val line2 = Tint(0xCDD2DA, 0x323843)
    val ok = Tint(0x1F7A4D, 0x4BBE7E)
    val okSoft = Tint(0xE3F2E9, 0x13261B)
    val bad = Tint(0xB4323A, 0xF0676E)
    val badSoft = Tint(0xFBE7E8, 0x2C1518)
    val warn = Tint(0x9A6208, 0xE0A445)
    val warnSoft = Tint(0xFAF0DC, 0x2A2113)
    val accent = Tint(0x4F5BD5, 0x8B95F2)
    val codeBg = Tint(0xF1F3F6, 0x101318)
    val kw = Tint(0x4F5BD5, 0x8B95F2)
    val num = Tint(0xA0560B, 0xE8A050)
}

private val PATHS = mapOf(
    "algo" to Tint(0x4F5BD5, 0x8B95F2),
    "web" to Tint(0x0E8579, 0x3CC1B2),
    "db" to Tint(0xB83A68, 0xE27AA1),
    "sys" to Tint(0xB0600A, 0xE8A050),
    "tools" to Tint(0x7448D0, 0xA98BF0),
    "arch" to Tint(0x3B7F4B, 0x6FC283),
    "net" to Tint(0x1D6FB8, 0x6CB2F0),
)

fun pathTint(c: String): Tint = PATHS[c] ?: K.accent

private val HEX6 = Regex("^[0-9a-fA-F]{6}$")

/** Markenfarbe eines Add-ons, mit eigener Variante für dunkel */
fun brandTint(b: Brand): Tint = Tint(
    if (HEX6.matches(b.color)) b.color.toLong(16) else 0x4F5BD5,
    if (HEX6.matches(b.colorDark)) b.colorDark.toLong(16) else 0x8B95F2,
)
