package de.knappe.packetloss.kernel

// Schritttypen aus 0.8 (spec-schritttypen-0.8): buckets, terminal, packet, sim.
// Hier Gültigkeit und Rechnungen ohne Zustand; der Ablauf steht in SessionModel. Die strenge Prüfung (Textlängen,
// Warnungen usw.) macht tools/validate-content.js; die App verlangt nur, was Darstellung und Lösung brauchen.
// Ein Schritt, der das nicht erfüllt, wird übersprungen wie ein unbekannter Typ.

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** Ein Block im Paket-Raster: Feld [field] ab Zeile [row], Spalte [col], [cols] breit, [rows] hoch (mehrzeilig nur über die volle Breite) */
data class PacketCell(val field: PacketField, val row: Int, val col: Int, val cols: Int, val rows: Int)

object PacketLayout {
    /** Felder ins Raster legen; null, wenn ein Feld die Raster-Regel verletzt */
    fun cells(width: Int, fields: List<PacketField>): List<PacketCell>? {
        if (width !in 1..32) return null
        val out = mutableListOf<PacketCell>()
        var row = 0
        var col = 0
        for (f in fields) {
            if (f.span < 1) return null
            if (f.span <= width - col) {
                out += PacketCell(f, row, col, f.span, 1)
                col += f.span
                if (col == width) { row++; col = 0 }
            } else if (col == 0 && f.span % width == 0) {
                val k = f.span / width
                out += PacketCell(f, row, 0, width, k)
                row += k
            } else return null
        }
        return out
    }

    /** Zeilen des Rasters (für die Darstellung): Blöcke je Startzeile, mehrzeilige Felder als ein Block */
    fun rows(width: Int, fields: List<PacketField>): List<List<PacketCell>> =
        (cells(width, fields) ?: emptyList()).groupBy { it.row }.toSortedMap().values.toList()

    /** Kürzel bis 4 Zeichen für schmale Felder: kurze Beschriftung bleibt, sonst Anfangsbuchstaben mehrerer Wörter oder die ersten drei mit Punkt */
    fun abbr(label: String): String {
        val l = label.trim()
        if (l.length <= 4) return l
        val words = l.split(Regex("[\\s/-]+")).filter { it.isNotEmpty() }
        if (words.size in 2..4) return words.joinToString("") { it.take(1) }.uppercase()
        return l.take(3) + "."
    }

    /** Zahlen auf dem Lineal: bei bis zu 16 Spalten jede, bis 32 jede vierte bzw. achte */
    fun ticks(width: Int): List<Int> {
        val every = when { width <= 16 -> 1; width <= 24 -> 4; else -> 8 }
        return (0 until width).filter { it % every == 0 } + (width - 1).let { last -> if (last % every != 0) listOf(last) else emptyList() }
    }
}

object SimFmt {
    /** Wert einer Metrik als Zahl, null bei Text */
    fun number(p: LessonStep, state: Int, metric: String): Double? {
        val v = p.states?.getOrNull(state)?.values?.get(metric) as? JsonPrimitive ?: return null
        return if (v.isString) null else v.doubleOrNull
    }

    /** Anzeige eines Werts: Zahlen deutsch (bis 2 Nachkommastellen), Text wie er ist */
    fun text(p: LessonStep, state: Int, metric: String): String {
        val v = p.states?.getOrNull(state)?.values?.get(metric) as? JsonPrimitive ?: return ""
        if (v.isString) return v.content
        return v.doubleOrNull?.let { Fmt.num(it, 2) } ?: v.content
    }

    /** Anteil des Balkens 0…1 (gekappt), null ohne `max` oder bei Text */
    fun bar(p: LessonStep, state: Int, m: SimMetric): Double? {
        val max = m.max ?: return null
        val x = number(p, state, m.id) ?: return null
        return (x / max).coerceIn(0.0, 1.0)
    }

    /** Startraste: `start`, sonst 0 */
    fun start(p: LessonStep): Int = (p.control?.start ?: 0).coerceIn(0, (p.control?.values?.size ?: 1) - 1)
}

/** Gültigkeit der 0.8-Schritte */
object Check08 {
    private fun <T> unique(xs: List<T>) = xs.toSet().size == xs.size

    fun ok(p: LessonStep): Boolean = when (p.type) {
        "buckets" -> bucketsOk(p)
        "terminal" -> terminalOk(p)
        "packet" -> packetOk(p)
        "sim" -> simOk(p)
        else -> false
    }

    fun bucketsOk(p: LessonStep): Boolean {
        val bs = p.buckets ?: return false
        val items = p.items ?: return false
        if (bs.size !in 2..4 || !unique(bs.map { it.id }) || bs.any { it.label.isBlank() }) return false
        if (items.size !in 4..10 || items.any { it.id == null || it.text == null || it.bucket == null }) return false
        if (!unique(items.map { it.id })) return false
        val ids = bs.map { it.id }.toSet()
        if (items.any { it.bucket !in ids }) return false
        // jeder Eimer bekommt mindestens ein Element
        return ids.all { b -> items.any { it.bucket == b } }
    }

    fun terminalOk(p: LessonStep): Boolean {
        val turns = p.turns ?: return false
        if (turns.size !in 1..5) return false
        return turns.all { t ->
            t.task.isNotBlank() && t.options.size in 2..4 && unique(t.options.map { it.cmd }) &&
                t.options.all { it.cmd.isNotBlank() && '\n' !in it.cmd } && t.options.count { it.ok } == 1
        }
    }

    fun packetOk(p: LessonStep): Boolean {
        val w = p.width ?: return false
        val fs = p.fields ?: return false
        val asks = p.asks ?: return false
        if (fs.size !in 2..24 || !unique(fs.map { it.id }) || fs.any { it.label.isBlank() }) return false
        if (PacketLayout.cells(w, fs) == null) return false
        if (asks.size !in 1..6) return false
        val ids = fs.map { it.id }.toSet()
        return asks.all { it.q.isNotBlank() && it.answer in ids }
    }

    fun simOk(p: LessonStep): Boolean {
        val c = p.control ?: return false
        val ms = p.metrics ?: return false
        val st = p.states ?: return false
        if (c.label.isBlank() || c.values.size !in 2..12 || !unique(c.values)) return false
        if (c.start != null && c.start !in c.values.indices) return false
        if (ms.size !in 1..4 || !unique(ms.map { it.id }) || ms.any { it.label.isBlank() }) return false
        if (ms.any { it.max != null && it.max <= 0 }) return false
        if (st.size != c.values.size) return false
        val keys = ms.map { it.id }.toSet()
        for (s in st) {
            if (s.values.keys != keys) return false
            for (m in ms) {
                val v = s.values[m.id] as? JsonPrimitive ?: return false
                // mit `max` nur Zahlen (Balken)
                if (m.max != null && (v.isString || v.doubleOrNull == null)) return false
            }
        }
        val a = p.ask ?: return false
        val opts = a.options
        val pick = a.pick
        if ((opts == null) == (pick == null)) return false
        if (opts != null) return opts.size in 2..4 && unique(opts) && a.answer != null && a.answer in opts
        return pick!!.isNotEmpty() && unique(pick) && pick.all { it in c.values } && pick.size < c.values.size
    }
}
