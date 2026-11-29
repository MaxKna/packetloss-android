package de.knappe.packetloss.kernel

/** IPv4-Subnetz-Rechnung für den Schritt `subnet`. Adressen als Long (0 … 2^32−1). */
object Subnet {
    private const val ALL = 0xFFFFFFFFL

    /** "192.168.10.0" → Long; null, wenn keine gültige IPv4-Adresse */
    fun parse(s: String): Long? {
        val parts = s.trim().split('.')
        if (parts.size != 4) return null
        var v = 0L
        for (p in parts) {
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
            val n = p.toInt()
            if (n > 255) return null
            v = (v shl 8) or n.toLong()
        }
        return v
    }

    fun format(v: Long): String = listOf(24, 16, 8, 0).joinToString(".") { ((v shr it) and 0xFF).toString() }

    fun mask(p: Int): Long = if (p <= 0) 0L else (ALL shl (32 - p)) and ALL
    fun network(ip: Long, p: Int): Long = ip and mask(p)
    fun broadcast(ip: Long, p: Int): Long = network(ip, p) or (mask(p) xor ALL)
    fun firstHost(ip: Long, p: Int): Long = network(ip, p) + 1
    fun lastHost(ip: Long, p: Int): Long = broadcast(ip, p) - 1

    /** Nutzbare Adressen: 2^(32−p) − 2 (nur für p ≤ 30 gedacht) */
    fun usable(p: Int): Long = (1L shl (32 - p)) - 2

    /** Die 32 Bits der Adresse, höchstes zuerst */
    fun bits(v: Long): List<Boolean> = (31 downTo 0).map { (v shr it) and 1L == 1L }
}
