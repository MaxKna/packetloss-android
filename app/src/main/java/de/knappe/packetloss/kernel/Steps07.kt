package de.knappe.packetloss.kernel

// Schritttypen aus 0.7 (spec-schritttypen-0.7): fill, bugline, stepper, gitgraph, sequence, estimate.
// Hier Gültigkeit und Rechnungen ohne Zustand; der Ablauf steht in SessionModel. Die strenge Prüfung (Textlängen,
// Sprachliste, Toleranzfenster ≤ ⅓ usw.) macht tools/validate-content.js; die App verlangt nur, was Darstellung
// und Lösung brauchen. Ein Schritt, der das nicht erfüllt, wird übersprungen wie ein unbekannter Typ.

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/** Code in Zeilen (Tabs als vier Leerzeichen, ein abschließender Zeilenumbruch zählt nicht als Zeile) */
object CodeText {
    val LANGS = setOf("pseudo", "py", "js", "java", "ts", "go", "cs", "sql", "bash", "text", "yaml", "http", "hl7", "ps", "cmd")

    fun lines(code: String): List<String> = code.replace("\r\n", "\n").replace("\t", "    ").removeSuffix("\n").split('\n')
}

/** Stück einer Codezeile bei `fill`: Text oder Lücke */
sealed interface FillSeg {
    data class Text(val s: String) : FillSeg
    data class Blank(val id: String) : FillSeg
}

object FillCode {
    private val RE = Regex("""\{\{([a-z0-9]+)\}\}""")

    /** Lücken-IDs in der Reihenfolge im Code */
    fun ids(code: String): List<String> = RE.findAll(code).map { it.groupValues[1] }.toList()

    /** Zeilen als Folge von Text und Lücken */
    fun parse(code: String): List<List<FillSeg>> = CodeText.lines(code).map { line ->
        val out = mutableListOf<FillSeg>()
        var at = 0
        for (m in RE.findAll(line)) {
            if (m.range.first > at) out += FillSeg.Text(line.substring(at, m.range.first))
            out += FillSeg.Blank(m.groupValues[1])
            at = m.range.last + 1
        }
        if (at < line.length) out += FillSeg.Text(line.substring(at))
        out
    }
}

/** Darstellungshilfen für Git-Graphen */
object GitLayout {
    /** Spuren von oben nach unten in Reihenfolge des ersten Auftretens */
    fun lanes(g: GitGraph): List<String> = g.commits.map { it.lane }.distinct()

    /** Branch von HEAD, oder null bei detached HEAD */
    fun headBranch(g: GitGraph): String? = g.head?.takeIf { it in g.refs }

    /** Etiketten je Commit-ID: (Text, ist HEAD). Branch von HEAD als „HEAD → name“, detached als eigenes „HEAD“. */
    fun labels(g: GitGraph): Map<String, List<Pair<String, Boolean>>> {
        val out = linkedMapOf<String, MutableList<Pair<String, Boolean>>>()
        val hb = headBranch(g)
        for ((name, id) in g.refs) out.getOrPut(id) { mutableListOf() } += (if (name == hb) "HEAD → $name" else name) to (name == hb)
        if (hb == null && g.head != null) out.getOrPut(g.head) { mutableListOf() } += "HEAD" to true
        return out
    }

    /** Kurzbeschreibung für Bildschirmleser */
    fun describe(g: GitGraph): String {
        val commits = g.commits.joinToString("; ") { c ->
            "Commit ${c.id} auf ${c.lane}" + (if (c.parents.isEmpty()) "" else ", Eltern ${c.parents.joinToString(" und ")}") + (c.msg?.let { ", $it" } ?: "")
        }
        val refs = g.refs.entries.joinToString("; ") { (n, id) -> "$n zeigt auf $id" }
        val head = GitLayout.headBranch(g)?.let { "HEAD auf $it" } ?: g.head?.let { "HEAD direkt auf $it" } ?: ""
        return listOf(commits, refs, head).filter { it.isNotEmpty() }.joinToString(". ")
    }
}

/** Rechnungen für `estimate`: Rasten, Regler, Toleranz */
object Estimator {
    fun isLog(p: LessonStep) = p.scale == "log"
    fun decimals(p: LessonStep) = (p.decimals ?: 0).coerceIn(0, 2)
    private fun lo(p: LessonStep) = p.min!!
    private fun hi(p: LessonStep) = p.max!!

    private fun roundTo(v: Double, d: Int): Double = BigDecimal.valueOf(v).setScale(d, RoundingMode.HALF_UP).toDouble()

    /** Auf 2 gültige Ziffern (1 234 → 1 200) */
    fun sig2(v: Double): Double = if (v == 0.0) 0.0 else BigDecimal.valueOf(v).round(MathContext(2, RoundingMode.HALF_UP)).toDouble()

    /** Auf die nächste Raste: `lin` auf `step` ab `min`, `log` auf 2 gültige Ziffern; nie außerhalb min/max */
    fun snap(p: LessonStep, v: Double): Double {
        val d = decimals(p)
        var x = v.coerceIn(lo(p), hi(p))
        x = if (isLog(p)) sig2(x) else {
            val s = p.step ?: 1.0
            // halbe Rasten aufrunden (round() in Kotlin rundet auf gerade)
            lo(p) + floor((x - lo(p)) / s + 0.5) * s
        }
        return roundTo(x, d).coerceIn(lo(p), hi(p))
    }

    /** Reglerweg 0…1 → Wert (ungerastet) */
    fun raw(p: LessonStep, t: Double): Double {
        val u = t.coerceIn(0.0, 1.0)
        return if (isLog(p)) exp(ln(lo(p)) + u * (ln(hi(p)) - ln(lo(p)))) else lo(p) + u * (hi(p) - lo(p))
    }

    fun fromT(p: LessonStep, t: Double): Double = snap(p, raw(p, t))

    /** Wert → Reglerweg 0…1 */
    fun toT(p: LessonStep, v: Double): Double {
        val x = v.coerceIn(lo(p), hi(p))
        val t = if (isLog(p)) (ln(x) - ln(lo(p))) / (ln(hi(p)) - ln(lo(p))) else (x - lo(p)) / (hi(p) - lo(p))
        return t.coerceIn(0.0, 1.0)
    }

    /** Startwert: `start` oder Mitte des Reglerwegs, gerastet */
    fun start(p: LessonStep): Double = snap(p, p.start ?: raw(p, 0.5))

    /** Ein Rastschritt nach oben (+1) oder unten (−1) */
    fun nudge(p: LessonStep, v: Double, dir: Int): Double {
        if (!isLog(p)) return snap(p, v + dir * (p.step ?: 1.0))
        val minStep = 10.0.pow(-decimals(p))
        if (v <= 0) return snap(p, v + dir * minStep)
        val m = 10.0.pow(floor(log10(v)) - 1)
        // 100 → 99: unterhalb einer Zehnerpotenz ist die Raste zehnmal feiner
        val down = if (v / m <= 10.0 + 1e-9) m / 10 else m
        val s = max(if (dir > 0) m else down, minStep)
        var next = snap(p, v + dir * s)
        // Zwei gültige Ziffern runden manchmal auf den alten Wert zurück: dann eine Raste weiter
        if (next == v && v != (if (dir > 0) hi(p) else lo(p))) next = snap(p, v + dir * 2 * s)
        return next
    }

    /** 0 im Toleranzfenster, 1 zu hoch, −1 zu niedrig */
    fun verdict(p: LessonStep, v: Double): Int {
        val a = p.answerNum!!
        val t = p.tolerance!!
        val eps = 1e-9 * max(1.0, abs(a))
        val (lo, hi) = if (t.abs != null) (a - t.abs) to (a + t.abs) else (a / t.factor!!) to (a * t.factor)
        return when {
            v > hi + eps -> 1
            v < lo - eps -> -1
            else -> 0
        }
    }
}

/** Gültigkeit der 0.7-Schritte */
object Check07 {
    private fun <T> unique(xs: List<T>) = xs.toSet().size == xs.size

    fun ok(p: LessonStep): Boolean = when (p.type) {
        "fill" -> fillOk(p)
        "bugline" -> buglineOk(p)
        "stepper" -> stepperOk(p)
        "gitgraph" -> gitgraphOk(p)
        "sequence" -> sequenceOk(p)
        "estimate" -> estimateOk(p)
        else -> false
    }

    fun fillOk(p: LessonStep): Boolean {
        val code = p.code ?: return false
        if (CodeText.lines(code).size !in 1..15) return false
        val ids = FillCode.ids(code)
        val blanks = p.blanks ?: return false
        val tiles = p.tiles ?: return false
        if (ids.size !in 1..5 || !unique(ids)) return false
        if (!unique(blanks.map { it.id }) || blanks.map { it.id }.toSet() != ids.toSet()) return false
        if (tiles.size !in 3..8 || !unique(tiles)) return false
        val answers = blanks.map { it.answer }.toSet()
        return answers.all { it in tiles } && tiles.any { it !in answers }
    }

    fun buglineOk(p: LessonStep): Boolean {
        val n = CodeText.lines(p.code ?: return false).size
        return n in 2..15 && p.answerLine?.let { it in 1..n } == true
    }

    fun stepperOk(p: LessonStep): Boolean {
        val vars = p.vars ?: return false
        val frames = p.frames ?: return false
        if (vars.size !in 1..5 || !unique(vars) || frames.size !in 2..12) return false
        val lines = p.code?.let { CodeText.lines(it).size }
        val keys = vars.toSet()
        for (f in frames) {
            if (f.values.keys != keys) return false
            if (lines != null && f.line?.let { it in 1..lines } != true) return false
            val a = f.ask ?: continue
            if (a.variable !in keys || a.options.size !in 2..4 || !unique(a.options)) return false
            if (a.answer !in a.options || f.values[a.variable] != a.answer) return false
        }
        return frames.any { it.ask != null }
    }

    fun graphOk(g: GitGraph?): Boolean {
        if (g == null || g.commits.size !in 1..10) return false
        val seen = HashSet<String>()
        for (c in g.commits) {
            if (c.id.isEmpty() || c.id.length > 4 || c.lane.isEmpty() || c.id in seen) return false
            if (c.parents.size > 2 || !unique(c.parents) || c.parents.any { it !in seen }) return false
            seen += c.id
        }
        if (g.refs.values.any { it !in seen }) return false
        val h = g.head ?: return false
        return h in g.refs || h in seen
    }

    fun gitgraphOk(p: LessonStep): Boolean {
        if (!graphOk(p.before) || p.commands.isNullOrEmpty() || p.commands.size > 4) return false
        val opts = p.options ?: return graphOk(p.after)
        return opts.size in 2..4 && unique(opts.map { it.id }) && opts.all { graphOk(it.graph) } && opts.any { it.id == p.answerId }
    }

    fun sequenceOk(p: LessonStep): Boolean {
        val actors = p.actors ?: return false
        val msgs = p.messages ?: return false
        if (actors.size !in 2..4 || !unique(actors.map { it.id })) return false
        if (msgs.size !in 3..8 || !unique(msgs.map { it.id })) return false
        val ids = actors.map { it.id }.toSet()
        if (msgs.any { it.from == it.to || it.from !in ids || it.to !in ids }) return false
        val fixed = p.fixed ?: emptyList()
        return unique(fixed) && fixed.all { f -> msgs.any { it.id == f } } && fixed.size < msgs.size
    }

    fun estimateOk(p: LessonStep): Boolean {
        val lo = p.min ?: return false
        val hi = p.max ?: return false
        val a = p.answerNum ?: return false
        if (p.scale != null && p.scale != "lin" && p.scale != "log") return false
        if (!(lo < a && a < hi)) return false
        if (p.scale == "log" && lo <= 0) return false
        val t = p.tolerance ?: return false
        if ((t.abs == null) == (t.factor == null)) return false
        if (t.abs != null && t.abs < 0) return false
        if (t.factor != null && t.factor <= 1) return false
        if (p.step != null && p.step <= 0) return false
        if (p.decimals != null && p.decimals !in 0..2) return false
        if (p.start != null && p.start !in lo..hi) return false
        // die gerastete Antwort muss einstellbar sein
        return Estimator.verdict(p, Estimator.snap(p, a)) == 0
    }
}
