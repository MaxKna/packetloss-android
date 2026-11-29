package de.knappe.packetloss.kernel

// Eine laufende Session: Lektion, Wiederholung oder Kurs-Einstufung. Port von SessionModel.swift bzw. session.ts (Web).
// Lektionen kommen als Schrittliste aus dem Inhaltspaket.

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

enum class SessionKind { LESSON, REVIEW, PLACEMENT }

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

    val isExploreOrPredict: Boolean get() = this is CardSearch || this is Doubling || this is Name || this is Predict || this is Topology
    val isCheck: Boolean get() = this is Check
}

enum class Flip { HIGHER, LOWER, HIT }

class SessionModel(
    val engine: Engine,
    val kind: SessionKind,
    topic: String?,
    pathId: String?,
    val lessonIndex: Int = 0,
    private val rng: () -> Double = { Math.random() },
) {
    /** Abschnitt und Lektion (bei LESSON), Abschnitt der Einstufung (bei PLACEMENT) */
    val section: String = topic ?: "bigo"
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
    val canSkip: Boolean = !content.section(section).level.trim().equals("Basic", ignoreCase = true)

    init {
        val C = content
        when (kind) {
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

    private fun randInt(lo: Int, hi: Int): Int = lo + floor(rng() * (hi - lo + 1)).toInt()

    fun initStep() {
        sel = null; checked = false; ok = null; lastGraded = null
        val st = current ?: return
        val q = question(st)
        if (q != null) {
            // Einstufungsfrage in fester Reihenfolge, sonst gemischt
            val idx = q.choices.indices.toList()
            perm = if (st.isCheck) idx else shuffled(idx)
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
            is Step.Doubling -> { dn = (st.p.start ?: 15).toLong(); presses = 0; lastOpDouble = false }
            is Step.Topology -> { tapped.clear(); focusNode = null; askPick = null; askStarted = false }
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
        if (st is Step.Q) {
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

    val exploreReady: Boolean
        get() = when (val c = current) {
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
