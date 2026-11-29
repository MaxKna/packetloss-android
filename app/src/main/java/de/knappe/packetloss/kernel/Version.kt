package de.knappe.packetloss.kernel

/** Vergleicht SemVer-Versionen numerisch (0.10.0 > 0.9.0): ist [version] älter als [other]? */
fun isOlder(version: String, other: String): Boolean {
    // wie Int("x") ?? 0 in Swift: nur ganze Zahlen zählen
    fun part(x: String): Long = if (Regex("^[+-]?\\d+$").matches(x)) x.toLongOrNull() ?: 0 else 0
    val a = version.split('.').filter { it.isNotEmpty() }.map(::part)
    val b = other.split('.').filter { it.isNotEmpty() }.map(::part)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x < y
    }
    return false
}
