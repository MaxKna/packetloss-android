package de.knappe.packetloss.kernel

// Eine laufende Session: Lektion, Wiederholung oder Kurs-Einstufung. Port von SessionModel.swift bzw. session.ts (Web).
// Lektionen kommen als Schrittliste aus dem Inhaltspaket.

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class SessionKind { LESSON, REVIEW, PLACEMENT, SHOWCASE }

/** Rundgang im Demo-Modus: je Schritttyp ein Beispiel aus den echten Inhalten, ohne Bewertung */
data class ShowcaseItem(val type: String, val label: String, val section: String, val lesson: Int)

object Showcase {
    val types: List<Pair<String, String>> = listOf(
        "check" to "Einstufungsfrage", "name" to "Namenskarten", "explore.cardSearch" to "Karten suchen",
        "explore.doubling" to "Verdoppeln", "predict" to "Vorhersage", "topology" to "Netzplan", "trace" to "Paketweg",
        "sort" to "Reihenfolge", "match" to "Zuordnen", "subnet" to "Subnetz-Rechner",
        "fill" to "Code-Lücke", "bugline" to "Fehler finden", "stepper" to "Schritt für Schritt", "gitgraph" to "Git-Graph",
        "sequence" to "Ablaufdiagramm", "estimate" to "Schätzen",
        "buckets" to "Kategorien", "terminal" to "Terminal", "packet" to "Paket zerlegen", "sim" to "Simulation", "quiz" to "Abfrage",
    )

    /** Erstes Beispiel je Schritttyp, in der Reihenfolge der Lernpfade */
    fun items(C: Content): List<Pair<ShowcaseItem, Step>> {
        val order = LinkedHashSet<String>().apply { C.paths.forEach { addAll(it.sections) }; addAll(C.sections.keys) }
        val out = mutableListOf<Pair<ShowcaseItem, Step>>()
        for ((type, label) in types) {
            run found@{
                for (sid in order) {
                    val lessons = C.sections[sid]?.lessons ?: continue
                    lessons.forEachIndexed { l, lesson ->
                        for (st in lesson.steps ?: emptyList()) {
                            if (st.type != type) continue
                            val step: Step? = when (st.type) {
                                "check" -> st.question?.let { Step.Check(it) }
                                "predict" -> st.question?.let { Step.Predict(it) }
                                "explore.cardSearch" -> Step.CardSearch(st)
                                "explore.doubling" -> Step.Doubling(st)
                                "name" -> Step.Name(st)
                                "topology" -> if (!st.nodes.isNullOrEmpty()) Step.Topology(st) else null
                                "sort" -> if (StepCheck.sortOk(st)) Step.Sort(st) else null
                                "match" -> if (StepCheck.matchOk(st)) Step.Match(st) else null
                                "subnet" -> if (StepCheck.subnetOk(st)) Step.Subnet(st) else null
                                "trace" -> if (StepCheck.traceOk(st)) Step.Trace(st) else null
                                in Step.TYPES_07 -> Step.of07(st)
                                in Step.TYPES_08 -> Step.of08(st)
                                "quiz" -> st.atoms?.firstOrNull { (C.atoms[it]?.qs?.size ?: 0) > 0 }?.let { Step.Q(it, 0, review = false, retry = false) }
                                else -> null
                            }
                            if (step != null) { out += ShowcaseItem(type, label, sid, l) to step; return@found }
                        }
                    }
                }
            }
        }
        return out
    }
}

sealed interface Step {
    /** Einstufungsfrage am Anfang der Lektion */
    data class Check(val q: Question) : Step
    /** Angebot aus der Kurs-Einstufung */
    data object Offer : Step
    /** Karten suchen, gemischt oder sortiert */
    data class CardSearch(val p: LessonStep) : Step
    /** Verdopplungs-Test */
    data class Doubling(val p: LessonStep) : Step
    /** Benennen */
    data class Name(val p: LessonStep) : Step
    /** Netzplan erkunden, optional Gerät antippen */
    data class Topology(val p: LessonStep) : Step
    /** Vorhersage, wird nicht geplant */
    data class Predict(val q: Question) : Step
    /** Abfrage eines Atoms in Variante [v] */
    data class Q(val atom: String, val v: Int, val review: Boolean, val retry: Boolean) : Step
    /** Kurs-Einstufung, Frage [i] */
    data class Cp(val i: Int) : Step
    /** In die richtige Reihenfolge bringen (0.5) */
    data class Sort(val p: LessonStep) : Step
    /** Zuordnen (0.5) */
    data class Match(val p: LessonStep) : Step
    /** Subnetz-Rechner (0.5) */
    data class Subnet(val p: LessonStep) : Step
    /** Einem Paket folgen (0.5) */
    data class Trace(val p: LessonStep) : Step
    /** Code-Lücke (0.7) */
    data class Fill(val p: LessonStep) : Step
    /** Fehlerzeile finden (0.7) */
    data class Bugline(val p: LessonStep) : Step
    /** Code Schritt für Schritt (0.7) */
    data class Stepper(val p: LessonStep) : Step
    /** Git-Graph zeigen oder vorhersagen (0.7) */
    data class Git(val p: LessonStep) : Step
    /** Ablaufdiagramm ordnen (0.7) */
    data class Sequence(val p: LessonStep) : Step
    /** Schätzen mit Regler (0.7) */
    data class Estimate(val p: LessonStep) : Step
    /** In Kategorien sortieren (0.8) */
    data class Buckets(val p: LessonStep) : Step
    /** Mini-Terminal (0.8) */
    data class Terminal(val p: LessonStep) : Step
    /** Paket zerlegen (0.8) */
    data class Packet(val p: LessonStep) : Step
    /** Simulation mit Regler (0.8) */
    data class Sim(val p: LessonStep) : Step

    val isExploreOrPredict: Boolean
        get() = this is CardSearch || this is Doubling || this is Name || this is Predict || this is Topology ||
            this is Sort || this is Match || this is Subnet || this is Trace || is07 || is08

    /** Einer der 0.8-Typen (mit „Lösung zeigen“) */
    val is08: Boolean get() = this is Buckets || this is Terminal || this is Packet || this is Sim

    /** Einer der 0.7-Typen (mit „Lösung zeigen“) */
    val is07: Boolean get() = this is Fill || this is Bugline || this is Stepper || this is Git || this is Sequence || this is Estimate

    companion object {
        val TYPES_07 = setOf("fill", "bugline", "stepper", "gitgraph", "sequence", "estimate")

        /** Schritt eines 0.7-Typs, null wenn ungültig */
        fun of07(st: LessonStep): Step? {
            if (!Check07.ok(st)) return null
            return when (st.type) {
                "fill" -> Fill(st)
                "bugline" -> Bugline(st)
                "stepper" -> Stepper(st)
                "gitgraph" -> Git(st)
                "sequence" -> Sequence(st)
                "estimate" -> Estimate(st)
                else -> null
            }
        }

        val TYPES_08 = setOf("buckets", "terminal", "packet", "sim")

        /** Schritt eines 0.8-Typs, null wenn ungültig */
        fun of08(st: LessonStep): Step? {
            if (!Check08.ok(st)) return null
            return when (st.type) {
                "buckets" -> Buckets(st)
                "terminal" -> Terminal(st)
                "packet" -> Packet(st)
                "sim" -> Sim(st)
                else -> null
            }
        }
    }
    val isCheck: Boolean get() = this is Check
}

enum class Flip { HIGHER, LOWER, HIT }

/** Gültigkeit der neuen Schritte (unvollständige werden übersprungen wie unbekannte Typen) */
object StepCheck {
    fun sortOk(p: LessonStep): Boolean {
        val it = p.items ?: return false
        return it.size >= 2 && it.all { x -> x.id != null && x.text != null } && it.map { x -> x.id }.toSet().size == it.size
    }
    fun matchOk(p: LessonStep): Boolean {
        val ps = p.pairs ?: return false
        return ps.size >= 2 && ps.map { it.id }.toSet().size == ps.size && ps.map { it.right }.toSet().size == ps.size
    }
    fun subnetOk(p: LessonStep): Boolean = p.address?.let { Subnet.parse(it) } != null
    fun traceOk(p: LessonStep): Boolean {
        val ids = (p.nodes ?: return false).map { it.id }.toSet()
        val hops = p.hops ?: return false
        return ids.isNotEmpty() && hops.isNotEmpty() && hops.all { it.at in ids }
    }
    /** Reglerbereich beim Subnetz: Standard 8…30, höchstens 30 */
    fun subnetRange(p: LessonStep): IntRange {
        val lo = (p.min?.toInt() ?: 8).coerceIn(1, 30)
        val hi = (p.max?.toInt() ?: 30).coerceIn(lo, 30)
        return lo..hi
    }
    /** Frage beim Subnetz nur, wenn ihr Präfix einstellbar ist */
    fun subnetAsk(p: LessonStep): StepAsk? = p.ask?.takeIf { it.prefix != null && it.prefix in subnetRange(p) }
    /** Frage an einem Hop nur, wenn der Knoten existiert */
    fun hopAsk(p: LessonStep, h: TraceHop): StepAsk? = h.ask?.takeIf { a -> p.nodes?.any { it.id == a.answer } == true }
}

class SessionModel(
    val engine: Engine,
    val kind: SessionKind,
    topic: String?,
    pathId: String?,
    val lessonIndex: Int = 0,
    private val rng: () -> Double = { Math.random() },
) {
    /** Rundgang: `topic` ist ein Schritttyp oder fehlt (alle Typen nacheinander) */
    private val tour: List<Pair<ShowcaseItem, Step>> =
        if (kind == SessionKind.SHOWCASE) Showcase.items(engine.C).filter { topic == null || it.first.type == topic } else emptyList()
    /** Rundgang: Herkunft je Schritt (parallel zu `steps`) */
    val showcase: List<ShowcaseItem> = tour.map { it.first }

    /** Abschnitt und Lektion (bei LESSON), Abschnitt der Einstufung (bei PLACEMENT) */
    val section: String = if (kind == SessionKind.SHOWCASE) (tour.firstOrNull()?.first?.section ?: "bigo") else (topic ?: "bigo")
    var steps: List<Step> = emptyList()
        private set
    var i = 0
        private set

    // Bewertung: nur der erste Versuch zählt
    val first = linkedMapOf<String, Boolean>()
    val firstOrder = mutableListOf<String>()
    val firstInt = linkedMapOf<String, Int>()
    var xp = 0
        private set
    var boost = false
        private set
    val cpResults = linkedMapOf<Int, Boolean>()
    val goalBefore: Int = engine.xpToday

    // Schrittzustand
    var sel: Int? = null
        private set
    var checked = false
        private set
    var ok: Boolean? = null
        private set
    var lastGraded: Int? = null
        private set
    var perm: List<Int> = emptyList()
        private set

    // Spiele
    var cards: List<Int> = emptyList()
        private set
    val upUnsorted = mutableListOf<Int>()
    val upSorted = linkedMapOf<Int, Flip>()
    var found = false
        private set
    var target = 0
        private set
    var lo = 0
        private set
    var hi = 14
        private set
    var flips = 0
        private set
    var count = 8
        private set
    var dn = 15L
        private set

    // Netzplan
    val tapped = linkedSetOf<String>()
    var focusNode: String? = null
        private set
    var askPick: String? = null
        private set
    /** Frage zum Netzplan läuft; erst ab hier zählt ein Tipp als Antwort */
    var askStarted = false
        private set
    var presses = 0
        private set
    var lastOpDouble = false
        private set

    // sort: aktuelle Reihenfolge (IDs), gewählte Position, Ergebnis der letzten Prüfung
    var sortOrder: List<String> = emptyList()
        private set
    var sortSel: Int? = null
        private set
    /** Positionen, die bei der letzten Prüfung falsch waren; null = seit der letzten Änderung nicht geprüft */
    var sortWrong: Set<Int>? = null
        private set
    var sortDone = false
        private set

    // match: rechte Seite gemischt (Paar-IDs), gebildete Paare links-ID → rechts-Paar-ID
    var matchRight: List<String> = emptyList()
        private set
    val matchLinks = linkedMapOf<String, String>()
    var matchSel: String? = null
        private set
    /** Wie viele Paare bei der letzten Prüfung falsch waren (und gelöst wurden) */
    var matchWrong: Int? = null
        private set
    var matchDone = false
        private set

    // subnet
    var subnetPrefix = 24
        private set
    var subnetMoved = false
        private set
    /** Ergebnis der letzten Prüfung: null = noch nicht geprüft */
    var subnetOk: Boolean? = null
        private set

    // trace
    var traceHop = 0
        private set
    var traceSolved = false
        private set
    /** Zuletzt falsch angetippter Knoten bei einer Hop-Frage */
    var traceWrong: String? = null
        private set

    // 0.7: falsche Prüfungen im Schritt (bei stepper je Frame), „Lösung zeigen“ ab REVEAL_AFTER
    var fails = 0
        private set
    /** Die Lösung wurde eingesetzt, nicht selbst gefunden */
    var revealed = false
        private set

    // fill: Lücke → eingesetzte Kachel, ausgewählte Lücke, Ergebnis der letzten Prüfung je Lücke
    val fillVals = linkedMapOf<String, String>()
    var fillSel: String? = null
        private set
    /** true richtig (fest), false falsch und geleert; fehlt = nicht geprüft oder seitdem neu belegt */
    val fillMarks = linkedMapOf<String, Boolean>()
    var fillDone = false
        private set

    // bugline
    var bugSel: Int? = null
        private set
    /** Bereits falsch geprüfte Zeilen */
    val bugWrong = linkedSetOf<Int>()
    /** Zuletzt falsch geprüfte Zeile (für den Hinweis) */
    var bugLast: Int? = null
        private set
    var bugDone = false
        private set

    // stepper
    var stepFrame = 0
        private set
    /** Frames, deren Frage beantwortet (oder aufgelöst) ist */
    val stepAnswered = linkedSetOf<Int>()
    /** Falsch gewählte Optionen im aktuellen Frame */
    val stepWrong = linkedSetOf<String>()
    val stepFails = linkedMapOf<Int, Int>()
    /** Aktueller Frame löste per „Lösung zeigen“ */
    val stepRevealed = linkedSetOf<Int>()

    // gitgraph: Optionen gemischt (IDs)
    var gitOrder: List<String> = emptyList()
        private set
    var gitPick: String? = null
        private set
    val gitWrong = linkedSetOf<String>()
    var gitDone = false
        private set

    // sequence: Vorrat gemischt (IDs ohne feste), gelegte Nachrichten in Reihenfolge (ohne feste)
    var seqPool: List<String> = emptyList()
        private set
    val seqPlaced = mutableListOf<String>()
    /** Ergebnis der letzten Prüfung: so viele stimmen von oben; null = nicht geprüft oder seitdem geändert */
    var seqGood: Int? = null
        private set
    var seqDone = false
        private set

    // estimate
    var estValue = 0.0
        private set
    /** Ergebnis der letzten Prüfung: 1 zu hoch, −1 zu niedrig, 0 im Fenster; null = nicht geprüft oder seitdem verstellt */
    var estVerdict: Int? = null
        private set
    var estDone = false
        private set

    // buckets: Vorrat gemischt (IDs), Element → Eimer, Auswahl, fest einsortierte, bei der letzten Prüfung falsche
    var bkOrder: List<String> = emptyList()
        private set
    val bkPlace = linkedMapOf<String, String>()
    var bkSel: String? = null
        private set
    val bkLocked = linkedSetOf<String>()
    /** Falsch einsortiert bei der letzten Prüfung; bleibt bis zur nächsten Bewegung sichtbar */
    val bkWrong = linkedSetOf<String>()
    var bkDone = false
        private set

    // terminal: aktueller Turn, Befehle gemischt, falsch gewählte im Turn (in Reihenfolge), Turns mit eingesetzter Lösung
    var termTurn = 0
        private set
    var termOrder: List<String> = emptyList()
        private set
    val termWrong = linkedSetOf<String>()
    val termRevealed = linkedSetOf<Int>()
    var termDone = false
        private set

    // packet: aktuelle Frage, richtig markierte Felder, zuletzt falsch angetipptes Feld, Felder mit eingesetzter Lösung
    var pktAsk = 0
        private set
    val pktRight = linkedSetOf<String>()
    var pktWrong: String? = null
        private set
    /** Zuletzt richtig beantwortete Frage (Index) für ✓ und `why`, bis zum nächsten Tipp */
    var pktLast: Int? = null
        private set
    val pktRevealed = linkedSetOf<Int>()
    /** Nach dem Lösen angetipptes Feld (Beschriftung und Notiz) */
    var pktFocus: String? = null
        private set
    var pktDone = false
        private set

    // sim: Reglerstellung, gewählte Option, Ergebnis der letzten Prüfung (null = nicht geprüft oder seitdem verändert)
    var simIdx = 0
        private set
    var simPick: String? = null
        private set
    var simOk: Boolean? = null
        private set
    var simDone = false
        private set

    // Ergebnis
    var finished = false
        private set
    var streakResult: StreakResult? = null
        private set
    var placeRes: List<String>? = null
        private set

    /** Inhalt, mit dem die Session begann */
    val content: Content = engine.C

    /** „Entdecken überspringen“ gibt es erst ab Fortgeschritten; in Basic laufen immer alle Schritte. */
    val canSkip: Boolean = kind != SessionKind.SHOWCASE && !content.section(section).level.trim().equals("Basic", ignoreCase = true)

    init {
        val C = content
        when (kind) {
            SessionKind.SHOWCASE -> steps = tour.map { it.second }
            SessionKind.PLACEMENT -> steps = (C.placement[section] ?: emptyList()).indices.map { Step.Cp(it) }
            SessionKind.LESSON -> {
                val out = mutableListOf<Step>()
                val src = C.sections[section]?.lessons?.getOrNull(lessonIndex)?.steps ?: emptyList()
                src.forEachIndexed { idx, st ->
                    when (st.type) {
                        "check" -> {
                            if (idx == 0 && st.question != null) {
                                val pl = engine.placeResult(section, lessonIndex)
                                // Das Angebot besteht nur aus dem Überspringen; in Basic entfällt es
                                if (pl == null) out += Step.Check(st.question) else if (pl != "new" && canSkip) out += Step.Offer
                            }
                        }
                        "explore.cardSearch" -> out += Step.CardSearch(st)
                        "explore.doubling" -> out += Step.Doubling(st)
                        "name" -> out += Step.Name(st)
                        "topology" -> if (!st.nodes.isNullOrEmpty()) out += Step.Topology(st)
                        "sort" -> if (StepCheck.sortOk(st)) out += Step.Sort(st)
                        "match" -> if (StepCheck.matchOk(st)) out += Step.Match(st)
                        "subnet" -> if (StepCheck.subnetOk(st)) out += Step.Subnet(st)
                        "trace" -> if (StepCheck.traceOk(st)) out += Step.Trace(st)
                        in Step.TYPES_07 -> Step.of07(st)?.let { out += it }
                        in Step.TYPES_08 -> Step.of08(st)?.let { out += it }
                        "predict" -> if (st.question != null) out += Step.Predict(st.question)
                        "quiz" -> for (id in st.atoms ?: emptyList()) {
                            if ((C.atoms[id]?.qs?.size ?: 0) > 0) out += Step.Q(id, engine.variantFor(id), review = false, retry = false)
                        }
                        else -> Unit // unbekannter Typ aus neuerem Inhalt: überspringen
                    }
                }
                steps = out
            }
            SessionKind.REVIEW -> steps = engine.dueAtoms()
                .filter { a -> (topic == null || C.atom(a).topic == topic) && (pathId == null || C.pathOfAtom(a) == pathId) }
                .filter { (C.atoms[it]?.qs?.size ?: 0) > 0 }
                .map { Step.Q(it, engine.variantFor(it), review = true, retry = false) }
        }
        initStep()
        if (steps.isEmpty()) finish()
    }

    val current: Step? get() = steps.getOrNull(i)
    val atEnd: Boolean get() = i >= steps.size
    val progress: Double get() = if (steps.isEmpty() || atEnd) 1.0 else i.toDouble() / steps.size

    fun question(st: Step): Question? = when (st) {
        is Step.Q -> content.atoms[st.atom]?.qs?.getOrNull(st.v)
        is Step.Predict -> st.q
        is Step.Check -> st.q
        is Step.Cp -> content.placement[section]?.getOrNull(st.i)
        else -> null
    }

    private fun <T> shuffled(a: List<T>): List<T> {
        val r = a.toMutableList()
        for (k in r.size - 1 downTo 1) {
            val j = floor(rng() * (k + 1)).toInt()
            val t = r[k]; r[k] = r[j]; r[j] = t
        }
        return r
    }

    /** Gemischt, aber nie schon in der richtigen Reihenfolge */
    private fun <T> shuffledNotIdentity(a: List<T>): List<T> {
        if (a.size < 2) return a
        repeat(20) { val r = shuffled(a); if (r != a) return r }
        return a.drop(1) + a.first()
    }

    private fun randInt(lo: Int, hi: Int): Int = lo + floor(rng() * (hi - lo + 1)).toInt()

    fun initStep() {
        sel = null; checked = false; ok = null; lastGraded = null
        val st = current ?: return
        val q = question(st)
        if (q != null) {
            // Immer gemischt, auch Einstufungsfragen: sonst verrät die Position die Antwort
            perm = shuffled(q.choices.indices.toList())
        }
        when (st) {
            is Step.CardSearch -> {
                count = st.p.count ?: 8
                if (st.p.sorted == true) newSortedGame()
                else {
                    target = st.p.target ?: 37
                    cards = shuffled(randDistinct(count - 1, 10, 99, target) + target)
                    upUnsorted.clear(); found = false
                }
            }
            is Step.Doubling -> { dn = (st.p.start ?: 15.0).toLong(); presses = 0; lastOpDouble = false }
            is Step.Topology -> { tapped.clear(); focusNode = null; askPick = null; askStarted = false }
            is Step.Sort -> {
                val ids = st.p.items!!.map { it.id!! }
                sortOrder = shuffledNotIdentity(ids); sortSel = null; sortWrong = null; sortDone = false
            }
            is Step.Match -> {
                matchRight = shuffledNotIdentity(st.p.pairs!!.map { it.id })
                matchLinks.clear(); matchSel = null; matchWrong = null; matchDone = false
            }
            is Step.Subnet -> {
                val r = StepCheck.subnetRange(st.p)
                subnetPrefix = (st.p.prefix ?: 24).coerceIn(r.first, r.last); subnetMoved = false; subnetOk = null
            }
            is Step.Trace -> { traceHop = 0; traceSolved = false; traceWrong = null }
            else -> Unit
        }
        fails = 0; revealed = false
        when (st) {
            is Step.Fill -> { fillVals.clear(); fillMarks.clear(); fillDone = false; fillSel = FillCode.ids(st.p.code!!).firstOrNull() }
            is Step.Bugline -> { bugSel = null; bugWrong.clear(); bugLast = null; bugDone = false }
            is Step.Stepper -> { stepFrame = 0; stepAnswered.clear(); stepWrong.clear(); stepFails.clear(); stepRevealed.clear() }
            is Step.Git -> { gitOrder = shuffledNotIdentity(st.p.options.orEmpty().map { it.id }); gitPick = null; gitWrong.clear(); gitDone = false }
            is Step.Sequence -> {
                val fixed = st.p.fixed.orEmpty().toSet()
                seqPool = shuffledNotIdentity(st.p.messages!!.map { it.id }.filter { it !in fixed })
                seqPlaced.clear(); seqGood = null; seqDone = false
            }
            is Step.Estimate -> { estValue = Estimator.start(st.p); estVerdict = null; estDone = false }
            is Step.Buckets -> {
                bkOrder = shuffledNotIdentity(st.p.items!!.map { it.id!! })
                bkPlace.clear(); bkSel = null; bkLocked.clear(); bkWrong.clear(); bkDone = false
            }
            is Step.Terminal -> { termTurn = 0; termWrong.clear(); termRevealed.clear(); termDone = false; termShuffle(st.p) }
            is Step.Packet -> { pktAsk = 0; pktRight.clear(); pktWrong = null; pktLast = null; pktRevealed.clear(); pktFocus = null; pktDone = false }
            is Step.Sim -> { simIdx = SimFmt.start(st.p); simPick = null; simOk = null; simDone = false }
            else -> Unit
        }
    }

    /** Höchstzahl Versuche beim Halbieren: ⌈log2(n + 1)⌉ */
    val maxTries: Int
        get() {
            var t = 0
            while ((1L shl t) < count + 1L) t++
            return t
        }

    fun randDistinct(k: Int, lo: Int, hi: Int, exclude: Int? = null): List<Int> {
        val set = linkedSetOf<Int>()
        // Nicht mehr verlangen, als der Bereich hergibt
        val room = hi - lo + 1 - (if (exclude != null && exclude in lo..hi) 1 else 0)
        val want = max(0, min(k, room))
        while (set.size < want) {
            val v = randInt(lo, hi)
            if (v != exclude) set += v
        }
        return set.toList()
    }

    fun newSortedGame() {
        cards = randDistinct(count, 1, 99).sorted()
        target = cards.getOrNull(randInt(0, cards.size - 1)) ?: 0
        lo = 0; hi = cards.size - 1; upSorted.clear(); flips = 0; found = false
    }

    private fun changed() = engine.emit()

    // MARK: Aktionen

    fun select(idx: Int) {
        val st = current ?: return
        if (checked || question(st) == null) return
        sel = idx
        changed()
    }

    val canCheck: Boolean get() = sel != null

    fun check() {
        val st = current ?: return
        val q = question(st) ?: return
        val right = sel != null && sel == q.answerIndex
        checked = true; ok = right; lastGraded = null
        if (st is Step.Q && kind != SessionKind.SHOWCASE) {
            if (first[st.atom] == null) {
                first[st.atom] = right; firstOrder += st.atom
                val d = engine.grade(st.atom, right, boost, st.v, st.review)
                lastGraded = d; firstInt[st.atom] = d
                if (right) { xp += 10; engine.addXP(10) }
            }
            if (!right) {
                // falsch: kommt in dieser Session in anderer Variante wieder
                val n = max(1, engine.C.atoms[st.atom]?.qs?.size ?: 1)
                steps = steps + Step.Q(st.atom, (st.v + 1) % n, st.review, retry = true)
            }
        }
        changed()
    }

    fun unknown() { sel = -1; checked = true; ok = false; changed() }

    fun cpAnswer(skip: Boolean) {
        val st = current as? Step.Cp ?: return
        val q = question(st) ?: return
        cpResults[st.i] = if (skip) false else sel == q.answerIndex
        next()
    }

    fun next() {
        i += 1
        if (i < steps.size) initStep() else finish()
        changed()
    }

    fun skipExplore() {
        if (!canSkip) return
        boost = true
        val cur = i
        steps = steps.filterIndexed { off, s -> off <= cur || !s.isExploreOrPredict }
        next()
    }

    // Spiele
    fun flipUnsorted(idx: Int) {
        if (found || idx in upUnsorted) return
        upUnsorted += idx
        if (cards.getOrNull(idx) == target) found = true
        changed()
    }

    fun flipSorted(idx: Int) {
        if (found || upSorted[idx] != null || idx < lo || idx > hi) return
        flips += 1
        val v = cards[idx]
        when {
            v == target -> { upSorted[idx] = Flip.HIT; found = true }
            v < target -> { upSorted[idx] = Flip.HIGHER; lo = idx + 1 }
            else -> { upSorted[idx] = Flip.LOWER; hi = idx - 1 }
        }
        changed()
    }

    /** Neue Karten für das sortierte Spiel (Knopf „Nochmal“) */
    fun replaySorted() { newSortedGame(); changed() }

    // Netzplan
    fun topologyExplored(p: LessonStep): Boolean {
        val withInfo = (p.nodes ?: emptyList()).filter { it.info != null }.map { it.id }
        val need = min(p.minTaps ?: withInfo.size, withInfo.size)
        return withInfo.count { it in tapped } >= need
    }

    /** Wechselt vom Erkunden zur Frage */
    fun startAsk(p: LessonStep) {
        if (p.ask == null || !topologyExplored(p)) return
        askStarted = true; focusNode = null
        changed()
    }

    /** Phase „erkunden“: Info zeigen. Phase „fragen“: ersten Tipp als Antwort festhalten. */
    fun tapNode(id: String, p: LessonStep) {
        if (p.ask != null && askStarted) {
            if (askPick != null) return
            askPick = id
            focusNode = p.ask.answer
        } else {
            tapped += id; focusNode = id
        }
        changed()
    }

    fun doubleN() { dn = dn * 2 + 1; presses += 1; lastOpDouble = true; changed() }
    fun jumpMillion() { dn = (1L shl 20) - 1; presses += 1; lastOpDouble = false; changed() }

    // MARK: sort

    fun sortSelect(i: Int) { sortSel = if (sortSel == i) null else i; changed() }

    /** Element an Position [i] um [delta] verschieben; die Auswahl wandert mit */
    fun sortMove(i: Int, delta: Int) {
        if (sortDone) return
        val j = i + delta
        if (i !in sortOrder.indices || j !in sortOrder.indices) return
        val l = sortOrder.toMutableList()
        val t = l[i]; l[i] = l[j]; l[j] = t
        sortOrder = l; sortSel = j; sortWrong = null
        changed()
    }

    fun sortCheck() {
        val st = current as? Step.Sort ?: return
        val right = st.p.items!!.map { it.id!! }
        val wrong = sortOrder.indices.filter { sortOrder[it] != right[it] }.toSet()
        sortWrong = wrong
        if (wrong.isEmpty()) { sortDone = true; sortSel = null }
        changed()
    }

    // MARK: match

    /** Links antippen: gepaart → lösen, sonst auswählen */
    fun matchTapLeft(id: String) {
        if (matchDone) return
        if (matchLinks.remove(id) != null) matchSel = null
        else matchSel = if (matchSel == id) null else id
        matchWrong = null
        changed()
    }

    /** Rechts antippen: schon gepaart → lösen, sonst mit der Auswahl links paaren */
    fun matchTapRight(pid: String) {
        if (matchDone) return
        val owner = matchLinks.entries.firstOrNull { it.value == pid }?.key
        if (owner != null) matchLinks.remove(owner)
        else matchSel?.let { matchLinks[it] = pid; matchSel = null }
        matchWrong = null
        changed()
    }

    val matchComplete: Boolean get() = (current as? Step.Match)?.p?.pairs?.all { it.id in matchLinks } == true

    /** Prüfen: falsche Paare werden gelöst */
    fun matchCheck() {
        if (!matchComplete) return
        val wrong = matchLinks.filter { (l, r) -> l != r }.keys
        wrong.forEach { matchLinks.remove(it) }
        matchWrong = wrong.size
        if (wrong.isEmpty()) matchDone = true
        changed()
    }

    // MARK: subnet

    fun setPrefix(p: Int) {
        val st = current as? Step.Subnet ?: return
        val r = StepCheck.subnetRange(st.p)
        val v = p.coerceIn(r.first, r.last)
        if (subnetOk == true && StepCheck.subnetAsk(st.p) != null) return // gelöst: fest
        if (v != subnetPrefix) subnetMoved = true
        subnetPrefix = v; subnetOk = null
        changed()
    }

    fun subnetCheck() {
        val st = current as? Step.Subnet ?: return
        val ask = StepCheck.subnetAsk(st.p) ?: return
        subnetOk = subnetPrefix == ask.prefix
        changed()
    }

    // MARK: trace

    private fun traceAsk(p: LessonStep): StepAsk? = p.hops!!.getOrNull(traceHop)?.let { StepCheck.hopAsk(p, it) }

    /** Darf zum nächsten Hop (bzw. ist am Ende fertig)? */
    fun traceCanGo(p: LessonStep): Boolean = traceAsk(p) == null || traceSolved

    fun traceTap(id: String, p: LessonStep) {
        val a = traceAsk(p) ?: return
        if (traceSolved) return
        if (id == a.answer) { traceSolved = true; traceWrong = null } else traceWrong = id
        changed()
    }

    fun traceNext(p: LessonStep) {
        if (!traceCanGo(p) || traceHop >= p.hops!!.size - 1) return
        traceHop += 1; traceSolved = false; traceWrong = null
        changed()
    }

    fun traceDone(p: LessonStep): Boolean = traceHop == p.hops!!.size - 1 && traceCanGo(p)

    // MARK: 0.7 gemeinsam

    /** „Lösung zeigen“ ab so vielen falschen Prüfungen */
    val REVEAL_AFTER = 2

    /** Knopf „Lösung zeigen“ sichtbar? */
    val canReveal: Boolean
        get() = when (val c = current) {
            is Step.Fill -> !fillDone && fails >= REVEAL_AFTER
            is Step.Bugline -> !bugDone && fails >= REVEAL_AFTER
            is Step.Git -> c.p.options != null && !gitDone && fails >= REVEAL_AFTER
            is Step.Sequence -> !seqDone && fails >= REVEAL_AFTER
            is Step.Estimate -> !estDone && fails >= REVEAL_AFTER
            is Step.Stepper -> stepAsk(c.p) != null && stepFrame !in stepAnswered && (stepFails[stepFrame] ?: 0) >= REVEAL_AFTER
            is Step.Buckets -> !bkDone && fails >= REVEAL_AFTER
            is Step.Terminal -> !termDone && fails >= REVEAL_AFTER
            is Step.Packet -> !pktDone && fails >= REVEAL_AFTER
            is Step.Sim -> !simDone && fails >= REVEAL_AFTER
            else -> false
        }

    /** Setzt die richtige Lösung ein (bei stepper nur den Wert des aktuellen Frames) */
    fun reveal() {
        if (!canReveal) return
        when (val c = current) {
            is Step.Fill -> {
                for (b in c.p.blanks!!) { fillVals[b.id] = b.answer; fillMarks[b.id] = true }
                fillSel = null; fillDone = true; revealed = true
            }
            is Step.Bugline -> { bugSel = c.p.answerLine; bugDone = true; revealed = true }
            is Step.Git -> { gitPick = c.p.answerId; gitDone = true; revealed = true }
            is Step.Sequence -> {
                val fixed = c.p.fixed.orEmpty().toSet()
                seqPlaced.clear(); seqPlaced += c.p.messages!!.map { it.id }.filter { it !in fixed }
                seqGood = null; seqDone = true; revealed = true
            }
            is Step.Estimate -> { estValue = c.p.answerNum!!; estVerdict = 0; estDone = true; revealed = true }
            is Step.Stepper -> { stepAnswered += stepFrame; stepRevealed += stepFrame; stepWrong.clear() }
            is Step.Buckets -> {
                for (it in c.p.items!!) { bkPlace[it.id!!] = it.bucket!!; bkLocked += it.id }
                bkWrong.clear(); bkSel = null; bkDone = true; revealed = true
            }
            is Step.Terminal -> { termRevealed += termTurn; revealed = true; termAdvance(c.p) }
            is Step.Packet -> { pktRevealed += pktAsk; revealed = true; pktSolve(c.p) }
            is Step.Sim -> {
                val a = c.p.ask!!
                if (a.pick != null) simIdx = c.p.control!!.values.indexOf(a.pick.first()) else simPick = a.answer
                simOk = true; simDone = true; revealed = true
            }
            else -> return
        }
        changed()
    }

    // MARK: fill

    private fun fillIds(): List<String> = (current as? Step.Fill)?.p?.code?.let { FillCode.ids(it) } ?: emptyList()

    /** Nächste leere Lücke nach [after] (ringsum), sonst null */
    private fun fillNextEmpty(after: String?): String? {
        val ids = fillIds()
        val k = ids.indexOf(after)
        return (1..ids.size).map { ids[(k + it).mod(ids.size)] }.firstOrNull { it !in fillVals }
    }

    val fillComplete: Boolean get() = fillIds().let { ids -> ids.isNotEmpty() && ids.all { it in fillVals } }

    /** Kachel antippen: füllt die ausgewählte (sonst erste leere) Lücke, Auswahl springt zur nächsten leeren */
    fun fillTile(t: String) {
        if (fillDone || current !is Step.Fill) return
        val target = fillSel ?: fillNextEmpty(null) ?: return
        if (fillMarks[target] == true) return
        fillVals[target] = t; fillMarks.remove(target)
        fillSel = fillNextEmpty(target)
        changed()
    }

    /** Lücke antippen: auswählen; ausgewählt und gefüllt → leeren. Richtig geprüfte bleiben fest. */
    fun fillTapBlank(id: String) {
        if (fillDone || fillMarks[id] == true || id !in fillIds()) return
        if (fillSel == id && id in fillVals) fillVals.remove(id) else fillSel = id
        changed()
    }

    fun fillCheck() {
        val st = current as? Step.Fill ?: return
        if (fillDone || !fillComplete) return
        for (b in st.p.blanks!!) {
            val right = fillVals[b.id] == b.answer
            fillMarks[b.id] = right
            if (!right) fillVals.remove(b.id)
        }
        if (fillMarks.values.all { it }) { fillDone = true; fillSel = null } else { fails++; fillSel = fillNextEmpty(null) }
        changed()
    }

    // MARK: bugline

    fun bugTap(line: Int) {
        val st = current as? Step.Bugline ?: return
        if (bugDone || line !in 1..CodeText.lines(st.p.code!!).size) return
        bugSel = line
        changed()
    }

    fun bugCheck() {
        val st = current as? Step.Bugline ?: return
        val s = bugSel ?: return
        if (bugDone) return
        if (s == st.p.answerLine) bugDone = true
        else { bugWrong += s; bugLast = s; bugSel = null; fails++ }
        changed()
    }

    /** Hinweis zur zuletzt falsch geprüften Zeile */
    fun bugHint(p: LessonStep): String? = bugLast?.let { p.notes?.get(it.toString()) ?: "Diese Zeile ist in Ordnung." }

    // MARK: stepper

    fun stepAsk(p: LessonStep): FrameAsk? = p.frames!!.getOrNull(stepFrame)?.ask

    /** Darf zum nächsten Frame (bzw. ist am Ende fertig)? */
    fun stepCanGo(p: LessonStep): Boolean = stepAsk(p) == null || stepFrame in stepAnswered

    fun stepDone(p: LessonStep): Boolean = stepFrame == p.frames!!.size - 1 && stepCanGo(p)

    fun stepPick(opt: String) {
        val st = current as? Step.Stepper ?: return
        val a = stepAsk(st.p) ?: return
        if (stepFrame in stepAnswered || opt !in a.options) return
        if (opt == a.answer) { stepAnswered += stepFrame; stepWrong.clear() }
        else if (stepWrong.add(opt)) stepFails[stepFrame] = (stepFails[stepFrame] ?: 0) + 1
        changed()
    }

    fun stepNext() {
        val st = current as? Step.Stepper ?: return
        if (!stepCanGo(st.p) || stepFrame >= st.p.frames!!.size - 1) return
        stepFrame += 1; stepWrong.clear()
        changed()
    }

    fun stepBack() {
        if (current !is Step.Stepper || stepFrame == 0) return
        stepFrame -= 1; stepWrong.clear()
        changed()
    }

    /** Angezeigter Wert: „?“ solange die Frage des Frames offen ist */
    fun stepValue(p: LessonStep, frame: Int, v: String): String {
        val f = p.frames!![frame]
        return if (f.ask?.variable == v && frame !in stepAnswered) "?" else f.values[v] ?: ""
    }

    // MARK: gitgraph

    fun gitSelect(id: String) {
        val st = current as? Step.Git ?: return
        if (gitDone || id in gitWrong || st.p.options?.any { it.id == id } != true) return
        gitPick = id
        changed()
    }

    fun gitCheck() {
        val st = current as? Step.Git ?: return
        val pick = gitPick ?: return
        if (gitDone || st.p.options == null) return
        if (pick == st.p.answerId) gitDone = true else { gitWrong += pick; gitPick = null; fails++ }
        changed()
    }

    /** Ohne Optionen: Befehl ausführen, `after` ersetzt `before` */
    fun gitRun() {
        val st = current as? Step.Git ?: return
        if (st.p.options != null || gitDone) return
        gitDone = true
        changed()
    }

    // MARK: sequence

    /** Plätze von oben: feste an ihrer Stelle, sonst die gelegten der Reihe nach, null = frei */
    fun seqSlots(p: LessonStep): List<String?> {
        val fixed = p.fixed.orEmpty().toSet()
        val it = seqPlaced.iterator()
        return p.messages!!.map { m -> if (m.id in fixed) m.id else if (it.hasNext()) it.next() else null }
    }

    /** Vorrat: noch nicht gelegte Nachrichten in gemischter Reihenfolge */
    val seqRest: List<String> get() = seqPool.filter { it !in seqPlaced }

    val seqComplete: Boolean get() = seqRest.isEmpty()

    /** Kachel antippen: auf den nächsten freien Platz */
    fun seqPlace(id: String) {
        if (seqDone || id !in seqRest) return
        seqPlaced += id; seqGood = null
        changed()
    }

    /** Gelegte (nicht feste) Nachricht antippen: zurück in den Vorrat, Nachfolgende rücken auf */
    fun seqRemove(id: String) {
        if (seqDone || !seqPlaced.remove(id)) return
        seqGood = null
        changed()
    }

    fun seqCheck() {
        val st = current as? Step.Sequence ?: return
        if (seqDone || !seqComplete) return
        val right = st.p.messages!!.map { it.id }
        val slots = seqSlots(st.p)
        val k = slots.indices.firstOrNull { slots[it] != right[it] }
        if (k == null) { seqDone = true; seqGood = null }
        else {
            // ab der ersten falschen Position zurück in den Vorrat
            val fixed = st.p.fixed.orEmpty().toSet()
            val keep = slots.take(k).filterNotNull().filter { it !in fixed }
            seqPlaced.clear(); seqPlaced += keep
            seqGood = k; fails++
        }
        changed()
    }

    // MARK: estimate

    fun estSet(v: Double) {
        val st = current as? Step.Estimate ?: return
        if (estDone) return
        val x = Estimator.snap(st.p, v)
        if (x != estValue) { estValue = x; estVerdict = null }
        changed()
    }

    /** Regler 0…1 */
    fun estSlide(t: Double) {
        val st = current as? Step.Estimate ?: return
        estSet(Estimator.raw(st.p, t))
    }

    /** −/+ um einen Rastschritt */
    fun estNudge(dir: Int) {
        val st = current as? Step.Estimate ?: return
        if (estDone) return
        val x = Estimator.nudge(st.p, estValue, dir)
        if (x != estValue) { estValue = x; estVerdict = null }
        changed()
    }

    fun estCheck() {
        val st = current as? Step.Estimate ?: return
        if (estDone) return
        // erneutes Prüfen ohne Verschieben zählt nicht als Fehlversuch
        if (estVerdict != null) return
        val v = Estimator.verdict(st.p, estValue)
        estVerdict = v
        if (v == 0) estDone = true else fails++
        changed()
    }

    // MARK: buckets

    /** Vorrat: noch nicht einsortierte Elemente in gemischter Reihenfolge */
    val bkPool: List<String> get() = bkOrder.filter { it !in bkPlace }

    val bkComplete: Boolean get() = bkOrder.isNotEmpty() && bkPool.isEmpty()

    /** Elemente in Eimer [bucket], in der Reihenfolge des Einsortierens */
    fun bkIn(bucket: String): List<String> = bkPlace.filterValues { it == bucket }.keys.toList()

    /** Kachel antippen: im Vorrat auswählen (nochmal: abwählen), im Eimer zurück in den Vorrat. Feste bleiben liegen. */
    fun bkTapItem(id: String) {
        if (bkDone || current !is Step.Buckets || id !in bkOrder || id in bkLocked) return
        if (bkPlace.remove(id) != null) { bkWrong.clear(); bkSel = null }
        else bkSel = if (bkSel == id) null else id
        changed()
    }

    /** Eimer antippen: ausgewählte Kachel hineinlegen */
    fun bkTapBucket(bucket: String) {
        val st = current as? Step.Buckets ?: return
        val sel = bkSel ?: return
        if (bkDone || st.p.buckets!!.none { it.id == bucket }) return
        bkPlace[sel] = bucket; bkSel = null; bkWrong.clear()
        changed()
    }

    fun bkCheck() {
        val st = current as? Step.Buckets ?: return
        if (bkDone || !bkComplete) return
        bkWrong.clear()
        for (it in st.p.items!!) {
            val id = it.id!!
            if (bkPlace[id] == it.bucket) bkLocked += id else { bkPlace.remove(id); bkWrong += id }
        }
        bkSel = null
        if (bkWrong.isEmpty()) bkDone = true else fails++
        changed()
    }

    // MARK: terminal

    private fun termShuffle(p: LessonStep) {
        termOrder = p.turns!!.getOrNull(termTurn)?.let { t -> shuffledNotIdentity(t.options.map { it.cmd }) } ?: emptyList()
    }

    /** Aktueller Turn, null wenn fertig */
    fun termCurrent(p: LessonStep): TermTurn? = if (termDone) null else p.turns!!.getOrNull(termTurn)

    /** Bisher richtig ausgeführte Turns (für den Verlauf) */
    val termHistory: Int get() = if (termDone) (current as? Step.Terminal)?.p?.turns?.size ?: termTurn else termTurn

    /** Zuletzt falsch gewählter Befehl im aktuellen Turn */
    val termLast: String? get() = termWrong.lastOrNull()

    private fun termAdvance(p: LessonStep) {
        termWrong.clear(); fails = 0
        if (termTurn >= p.turns!!.size - 1) termDone = true
        else { termTurn++; termShuffle(p) }
    }

    /** Befehl antippen = ausführen. Falsch gewählte sind gesperrt. */
    fun termRun(cmd: String) {
        val st = current as? Step.Terminal ?: return
        val t = termCurrent(st.p) ?: return
        val o = t.options.firstOrNull { it.cmd == cmd } ?: return
        if (cmd in termWrong) return
        if (o.ok) termAdvance(st.p) else { termWrong += cmd; fails++ }
        changed()
    }

    // MARK: packet

    fun pktCurrent(p: LessonStep): PacketAsk? = if (pktDone) null else p.asks!!.getOrNull(pktAsk)

    private fun pktSolve(p: LessonStep) {
        val a = p.asks!![pktAsk]
        pktRight += a.answer; pktWrong = null; pktLast = pktAsk; fails = 0
        if (pktAsk >= p.asks.size - 1) pktDone = true else pktAsk++
    }

    /** Feld antippen: während der Fragen eine Antwort, danach Beschriftung und Notiz zeigen */
    fun pktTap(id: String) {
        val st = current as? Step.Packet ?: return
        if (st.p.fields!!.none { it.id == id }) return
        if (pktDone) { pktFocus = if (pktFocus == id) null else id; changed(); return }
        val a = pktCurrent(st.p) ?: return
        pktLast = null
        if (id == a.answer) pktSolve(st.p) else { pktWrong = id; fails++ }
        changed()
    }

    /** Darf die Beschriftung von Feld [id] gezeigt werden (`hide`: erst nach richtiger Antwort, nach dem Lösen alle) */
    fun pktLabelShown(p: LessonStep, id: String): Boolean = p.hide != true || pktDone || id in pktRight

    // MARK: sim

    fun simSet(i: Int) {
        val st = current as? Step.Sim ?: return
        val v = i.coerceIn(0, st.p.control!!.values.size - 1)
        if (v != simIdx) { simIdx = v; if (!simDone && st.p.ask!!.pick != null) simOk = null }
        changed()
    }

    fun simNudge(dir: Int) = simSet(simIdx + dir)

    fun simSelect(o: String) {
        val st = current as? Step.Sim ?: return
        val opts = st.p.ask!!.options ?: return
        if (simDone || o !in opts) return
        if (o != simPick) { simPick = o; simOk = null }
        changed()
    }

    /** Prüfen ist bei `options` erst nach einer Wahl möglich */
    val simCanCheck: Boolean get() = (current as? Step.Sim)?.p?.ask?.let { it.pick != null || simPick != null } == true

    fun simCheck() {
        val st = current as? Step.Sim ?: return
        if (simDone || !simCanCheck) return
        // erneutes Prüfen ohne Änderung zählt nicht als Fehlversuch
        if (simOk == false) return
        val a = st.p.ask!!
        val right = if (a.pick != null) st.p.control!!.values[simIdx] in a.pick else simPick == a.answer
        simOk = right
        if (right) simDone = true else fails++
        changed()
    }

    // MARK: Ziehen und Ablegen (spec-dragdrop)
    // Jede Ablage läuft über dieselben Funktionen wie das Tippen; nur sequence braucht den Tausch auf belegtem Platz.

    /** sort: Element von Position [from] auf Position [to] ziehen; die dazwischen rücken (Schritt für Schritt über [sortMove]) */
    fun sortDrop(from: Int, to: Int) {
        if (sortDone || current !is Step.Sort || from !in sortOrder.indices || to !in sortOrder.indices) return
        val d = if (to > from) 1 else -1
        var i = from
        while (i != to) { sortMove(i, d); i += d }
    }

    /** match: rechtes Element [pid] auf linkes [left] ziehen; bestehende Paare beider Seiten werden gelöst */
    fun matchDrop(left: String, pid: String) {
        val st = current as? Step.Match ?: return
        val ids = st.p.pairs!!.map { it.id }
        if (matchDone || left !in ids || pid !in ids || matchLinks[left] == pid) return
        if (pid in matchLinks.values) matchTapRight(pid)   // altes Paar rechts lösen
        if (left in matchLinks) matchTapLeft(left)          // altes Paar links lösen
        if (matchSel != left) matchTapLeft(left)
        matchTapRight(pid)
    }

    /** fill: Kachel [tile] auf Lücke [blank] ziehen (überschreibt; Kacheln bleiben nutzbar). Richtig geprüfte sind fest. */
    fun fillDrop(tile: String, blank: String) {
        val st = current as? Step.Fill ?: return
        if (fillDone || fillMarks[blank] == true || blank !in fillIds() || tile !in st.p.tiles!!) return
        if (fillSel != blank) fillTapBlank(blank)
        fillTile(tile)
    }

    /** buckets: Kachel [id] in Eimer [bucket] ziehen, null = zurück in den Vorrat. Feste bleiben liegen. */
    fun bkDrop(id: String, bucket: String?) {
        val st = current as? Step.Buckets ?: return
        if (bkDone || id !in bkOrder || id in bkLocked || bkPlace[id] == bucket) return
        if (bucket != null && st.p.buckets!!.none { it.id == bucket }) return
        if (id in bkPlace) bkTapItem(id)   // zurück in den Vorrat
        if (bucket == null) return
        if (bkSel != id) bkTapItem(id)
        bkTapBucket(bucket)
    }

    /**
     * sequence: Nachricht [id] (aus dem Vorrat oder gelegt) auf Platz [slot] (Index in [seqSlots]) ziehen, null = in den Vorrat.
     * Regel: auf einem belegten Platz tauschen die beiden die Plätze; kommt die gezogene aus dem Vorrat, geht die
     * verdrängte in den Vorrat. Auf einen freien Platz: wie Tippen ans Ende der gelegten. Feste Plätze nehmen nichts an.
     */
    fun seqDrop(id: String, slot: Int?) {
        val st = current as? Step.Sequence ?: return
        val fixed = st.p.fixed.orEmpty().toSet()
        if (seqDone || id in fixed) return
        if (slot == null) { seqRemove(id); return }
        val slots = seqSlots(st.p)
        if (slot !in slots.indices) return
        val there = slots[slot]
        val from = seqPlaced.indexOf(id)
        if (there == id || there in fixed || (from < 0 && id !in seqRest)) return
        if (there == null) {
            if (from >= 0) seqRemove(id)
            seqPlace(id)
            return
        }
        val k = seqPlaced.indexOf(there)
        if (from >= 0) seqPlaced[from] = there
        seqPlaced[k] = id
        seqGood = null
        changed()
    }

    val exploreReady: Boolean
        get() = when (val c = current) {
            is Step.Buckets -> bkDone
            is Step.Terminal -> termDone
            is Step.Packet -> pktDone
            is Step.Sim -> simDone
            is Step.Fill -> fillDone
            is Step.Bugline -> bugDone
            is Step.Stepper -> stepDone(c.p)
            is Step.Git -> gitDone
            is Step.Sequence -> seqDone
            is Step.Estimate -> estDone
            is Step.Sort -> sortDone
            is Step.Match -> matchDone
            is Step.Subnet -> if (StepCheck.subnetAsk(c.p) != null) subnetOk == true else subnetMoved
            is Step.Trace -> traceDone(c.p)
            is Step.CardSearch -> found
            is Step.Doubling -> presses > 0
            is Step.Topology -> topologyExplored(c.p) && (c.p.ask == null || askPick != null)
            else -> true
        }

    // MARK: Abschluss

    private fun finish() {
        if (finished) return
        finished = true
        val E = engine
        if (kind == SessionKind.SHOWCASE) return   // Rundgang verändert den Lernstand nicht
        if (kind == SessionKind.PLACEMENT) {
            val C = E.C
            val cp = C.placement[section] ?: emptyList()
            val res = (C.sections[section]?.lessons ?: emptyList()).indices.map { l ->
                val idx = cp.indices.filter { cp[it].lesson == l }
                val okN = idx.count { cpResults[it] == true }
                when {
                    idx.isEmpty() -> "new"
                    okN == idx.size -> "known"
                    okN > 0 -> "partial"
                    else -> "new"
                }
            }
            placeRes = res
            E.state.place = res.toMutableList()
            // bekannte Lektionen: ihre Atome steigen auf Stufe 3 ein
            res.forEachIndexed { l, r -> if (r == "known") E.lessonAtoms(section, l).forEach(E::enterKnown) }
            E.save()
            return
        }
        if (kind == SessionKind.LESSON) {
            xp += 10; E.addXP(10)
            E.completeLesson(section, lessonIndex)
        }
        streakResult = E.countStreak()
    }
}
