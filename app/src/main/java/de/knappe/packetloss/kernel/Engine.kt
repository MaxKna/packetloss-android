package de.knappe.packetloss.kernel

// Scheduler, Regeln und Navigation. Port von Engine.swift bzw. engine.ts (Web).
// Hält AppState und das Event-Log; der Lernstand pro Atom (`mem`) wird aus den Ereignissen berechnet.

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.pow

enum class Tab { TODAY, COURSES, MEMORY, SETTINGS }

sealed interface Route {
    val id: String
    data class Path(override val id: String) : Route
    data class Sec(override val id: String) : Route
}

enum class NodeState { DONE, KNOWN, CURRENT, LOCKED }

/** Lernstand eines Atoms, berechnet aus den Ereignissen. R = 0.9^(t/S). */
data class MemState(var s: Double, var last: Int, var reps: Int, var lapses: Int)

/** Erledigte Aufgabe des Tages, speist den Git-Graphen. */
data class LogItem(val review: Boolean, val atom: String? = null, val ok: Boolean? = null, val sec: String? = null, val i: Int? = null)

data class TodayTask(
    val review: Boolean,
    val atom: String? = null,
    val sec: String? = null,
    val i: Int? = null,
    val ok: Boolean? = null,
    val done: Boolean = false,
    val locked: Boolean = false,
    val note: String? = null,
)

data class TodayBranch(val path: LearningPath, val tasks: List<TodayTask>, val open: Int, val done: Boolean)

enum class StreakResult { PENDING, ALREADY, COUNTED }

/** Hinweis „Für heute hast du genug Neues“ vor einer Lektion: [newToday] heute neu gelernt, [due] Wiederholungen fällig. */
data class BudgetHint(val sid: String, val i: Int, val newToday: Int, val due: Int)

class Engine(
    content: Content,
    private val store: LearningStore,
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    var C: Content = content
        private set
    lateinit var state: AppState
        private set
    var events: List<ReviewEvent> = emptyList()
        private set
    var mem: Map<String, MemState> = emptyMap()
        private set
    var enabledAddons: Set<String> = emptySet()
        private set

    /** Tagesbudget und Demo-Modus, pro Gerät */
    var device: DeviceSettings = DeviceSettings()
        private set

    /** Offener Budget-Hinweis vor einer Lektion */
    var prompt: BudgetHint? = null
        private set

    /** „Jetzt“ – wird beim Zurückkehren in die App aktualisiert */
    var now: Instant = clock()
        private set

    // Navigation
    var tab: Tab = Tab.TODAY
        private set
    var coursesPath: List<Route> = emptyList()
        private set
    var session: SessionModel? = null
        private set

    private val listeners = mutableListOf<() -> Unit>()
    private var pathsCache: Pair<String, List<LearningPath>>? = null

    init { reload() }

    // MARK: Beobachten

    fun subscribe(fn: () -> Unit): () -> Unit {
        listeners += fn
        return { listeners -= fn }
    }

    /** Ansichten neu zeichnen */
    fun emit() { listeners.toList().forEach { it() } }

    // MARK: Laden und Speichern

    /** Lädt Zustand und Ereignisse neu. */
    fun reload() {
        val s = store.load(now, zone())
        if (s.state != null) state = s.state
        else { state = freshState(now, zone()); store.saveState(state) }
        events = s.events
        enabledAddons = s.addons.toSet()
        device = s.device
        pathsCache = null
        replay()
    }

    /** App wieder im Vordergrund: Uhr nachziehen (der Tag kann gewechselt haben) */
    fun activate() {
        now = clock()
        emit()
    }

    fun save() { store.saveState(state); emit() }

    /** Spielt alle Ereignisse in Reihenfolge ab und berechnet daraus den Lernstand. */
    fun replay() {
        val m = linkedMapOf<String, MemState>()
        val sorted = events.withIndex().sortedWith(
            compareBy<IndexedValue<ReviewEvent>> { it.value.day }.thenBy { it.value.atMillis }.thenBy { it.index },
        )
        for ((_, e) in sorted) {
            if (C.atoms[e.atomId] == null) continue
            val x = m[e.atomId]
            when (e.kind) {
                EventKind.SEED -> m[e.atomId] = MemState(e.seedS, e.day, e.seedReps, e.seedLapses)
                EventKind.KNOWN -> if (x == null) m[e.atomId] = MemState(7.0, e.day, 1, 0)
                EventKind.GRADE -> if (x != null) {
                    x.s = if (e.ok) x.s * 2.5 else max(1.0, x.s * 0.3)
                    x.last = e.day
                    x.reps += 1
                    if (!e.ok) x.lapses += 1
                } else {
                    m[e.atomId] = MemState(if (e.ok) (if (e.boost) 5.0 else 2.0) else 1.0, e.day, 1, if (e.ok) 0 else 1)
                }
                EventKind.LESSON -> Unit
            }
        }
        mem = m
    }

    private fun append(e: ReviewEvent) {
        events = events + e
        store.appendEvent(e)
        replay()
        emit()
    }

    // MARK: Add-ons (pro Gerät eingeschaltet)

    fun setAddon(id: String, on: Boolean) {
        enabledAddons = if (on) enabledAddons + id else enabledAddons - id
        store.saveAddons(enabledAddons.toList())
        pathsCache = null
        emit()
    }

    /** Lernpfade, wie der Nutzer sie sieht: mit den Abschnitten eingeschalteter Add-ons */
    val paths: List<LearningPath>
        get() {
            val key = enabledAddons.sorted().joinToString(",")
            val c = pathsCache
            if (c != null && c.first == key) return c.second
            val v = C.pathsWithAddons(enabledAddons)
            pathsCache = key to v
            return v
        }

    fun path(id: String): LearningPath? = paths.firstOrNull { it.id == id }

    /** Farbe eines Abschnitts: Marke des Add-ons, sonst Farbe des Lernpfads */
    fun colorOf(sid: String, path: LearningPath? = null): Tint {
        C.addonOf(sid)?.brand?.let { return brandTint(it) }
        return pathTint((path ?: homePathFor(sid)).color)
    }

    /** Farbe einer Session: Lektionen tragen die Farbe ihres Abschnitts, Wiederholungen die Pfadfarbe ihres ersten Atoms. */
    fun colorOfSession(S: SessionModel): Tint {
        val first = S.steps.firstOrNull()
        if (S.kind == SessionKind.REVIEW && first is Step.Q) {
            C.atoms[first.atom]?.topic?.let { return pathTint(homePathFor(it).color) }
        }
        return colorOf(S.section)
    }

    fun pathsOf(sid: String): List<LearningPath> = C.pathsOf(sid).mapNotNull { path(it.id) }

    // MARK: Tag

    val day: Int get() = daysBetween(parseInstant(state.startDate) ?: now, now, zone()) + state.dayOffset

    fun advanceDay() { state.dayOffset += 1; save() }

    fun reset() {
        session = null
        prompt = null
        store.clearProgress()
        coursesPath = emptyList()
        now = clock()
        reload()
        emit()
    }

    // MARK: Scheduler  R = 0.9^(t/S), fällig ab t ≥ round(S)

    fun R(id: String): Double? {
        val m = mem[id] ?: return null
        return 0.9.pow(max(0, day - m.last) / m.s)
    }

    fun isDue(id: String): Boolean {
        val m = mem[id] ?: return false
        return day - m.last >= ivl(m)
    }

    fun dueAtoms(): List<String> = C.atomOrder.filter(::isDue).withIndex()
        .sortedWith(compareBy<IndexedValue<String>> { R(it.value) ?: 0.0 }.thenBy { it.index }).map { it.value }

    fun dueIn(id: String): Int {
        val m = mem[id] ?: return 0
        return m.last + ivl(m) - day
    }

    /** Bewertet den ersten Versuch. Gibt das neue Intervall in Tagen zurück. */
    fun grade(id: String, ok: Boolean, boost: Boolean, variant: Int, review: Boolean): Int {
        val e = newEvent(EventKind.GRADE, day, id, clock()).copy(
            ok = ok, boost = boost, variant = variant, review = review,
            variantId = C.atoms[id]?.qs?.getOrNull(variant)?.id ?: "",
        )
        append(e)
        return mem[id]?.let(::ivl) ?: 1
    }

    fun variantFor(id: String): Int {
        val m = mem[id] ?: return 0
        val a = C.atoms[id] ?: return 0
        if (a.qs.isEmpty()) return 0
        return m.reps % a.qs.size
    }

    /** Einstufung „bekannt“: Atome steigen auf Stufe 3 ein (fällig in einer Woche). */
    fun enterKnown(id: String) {
        if (mem[id] != null) return
        append(newEvent(EventKind.KNOWN, day, id, clock()))
    }

    fun completeLesson(section: String, index: Int) {
        append(newEvent(EventKind.LESSON, day, "", clock()).copy(section = section, lesson = index))
    }

    // MARK: Streak, XP, Log

    val shownStreak: Int get() = if (state.lastStreakDay >= day - 1) state.streak else 0

    /** Der Streak zählt nur, wenn alle fälligen Wiederholungen erledigt sind. */
    fun countStreak(): StreakResult {
        if (dueAtoms().isNotEmpty()) return StreakResult.PENDING
        val d = day
        if (state.lastStreakDay == d) return StreakResult.ALREADY
        state.streak = if (state.lastStreakDay == d - 1) state.streak + 1 else 1
        state.lastStreakDay = d
        if (d !in state.streakHistory) state.streakHistory += d
        save()
        return StreakResult.COUNTED
    }

    val xpToday: Int get() = if (state.xpDayDay == day) state.xpDayValue else 0

    fun addXP(n: Int) {
        state.xp += n
        state.xpDayValue = xpToday + n
        state.xpDayDay = day
        save()
    }

    /** Was heute erledigt wurde, abgeleitet aus dem Event-Log. */
    val todayLog: List<LogItem>
        get() {
            val d = day
            return events.withIndex().filter { it.value.day == d }
                .sortedWith(compareBy<IndexedValue<ReviewEvent>> { it.value.atMillis }.thenBy { it.index })
                .mapNotNull { (_, e) ->
                    when {
                        e.kind == EventKind.GRADE && e.review && C.atoms[e.atomId] != null -> LogItem(true, atom = e.atomId, ok = e.ok)
                        e.kind == EventKind.LESSON && e.lesson >= 0 && C.sections[e.section]?.lessons?.getOrNull(e.lesson) != null ->
                            LogItem(false, sec = e.section, i = e.lesson)
                        else -> null
                    }
                }
        }

    // MARK: Abschnitte

    fun placeCount(k: String): Int = state.place?.count { it == k } ?: 0

    fun topicR(topic: String): Double? {
        val rs = C.atomsOf(topic).mapNotNull(::R)
        return if (rs.isEmpty()) null else rs.sum() / rs.size
    }

    /** Atome, die eine Lektion abfragt (aus ihren quiz-Schritten). */
    fun lessonAtoms(sid: String, i: Int): List<String> =
        (C.sections[sid]?.lessons?.getOrNull(i)?.steps ?: emptyList()).filter { it.type == "quiz" }.flatMap { it.atoms ?: emptyList() }

    /** Erledigt, wenn sie abgeschlossen wurde oder alle ihre Atome schon im Gedächtnis sind. */
    fun lessonLearned(sid: String, i: Int): Boolean {
        if (events.any { it.kind == EventKind.LESSON && it.section == sid && it.lesson == i }) return true
        val a = lessonAtoms(sid, i)
        return a.isNotEmpty() && a.all { mem[it] != null }
    }

    /** Einstufung gilt für den Abschnitt mit Kurs-Einstufung. */
    fun placeResult(sid: String, i: Int): String? = if (C.placement[sid] != null) state.place?.getOrNull(i) else null

    // MARK: Tagesbudget für neue Atome (statt „eine Lektion pro Abschnitt und Tag“)

    fun setBudget(n: Int) { if (n > 0) { device = device.copy(budget = n); store.saveDevice(device); emit() } }
    fun setDemo(on: Boolean) { device = device.copy(demo = on); store.saveDevice(device); emit() }

    /** Verschiedene Atome, deren allererstes Ereignis (grade, known oder seed; nach Tag, dann Zeit) ein `grade` von heute ist.
     *  Per Einstufung (`known`) oder `seed` eingetragene Atome zählen also auch bei ihrer ersten Bewertung nicht als neu. */
    val newToday: Int
        get() {
            val first = HashMap<String, ReviewEvent>()
            events.withIndex().filter { it.value.kind != EventKind.LESSON }
                .sortedWith(compareBy<IndexedValue<ReviewEvent>> { it.value.day }.thenBy { it.value.atMillis }.thenBy { it.index })
                .forEach { (_, e) -> first.putIfAbsent(e.atomId, e) }
            val d = day
            return first.values.count { it.kind == EventKind.GRADE && it.day == d }
        }

    /** Atome der quiz-Schritte einer Lektion, die noch keinen Lernstand haben */
    fun newAtomsOf(sid: String, i: Int): List<String> = lessonAtoms(sid, i).distinct().filter { mem[it] == null }

    /** Hinweis statt Sperre: nur bei noch nicht gelernten Lektionen, nie im Demo-Modus, nie bei der ersten neuen Lektion des Tages. */
    fun budgetHint(sid: String, i: Int): BudgetHint? {
        if (device.demo || lessonLearned(sid, i)) return null
        val n = newToday
        if (n == 0 || n + newAtomsOf(sid, i).size <= device.budget) return null
        return BudgetHint(sid, i, n, dueAtoms().size)
    }

    /** Lektion starten, vorher das Tagesbudget prüfen. Überschreitet sie es, kommt der Hinweis ([prompt]). */
    fun tryStartLesson(sid: String, lesson: Int? = null) {
        val s = C.sections[sid]
        val idx = lessonIndexFor(sid, lesson)
        val h = if (s != null && s.isPlayable(idx)) budgetHint(sid, idx) else null
        if (h != null) { prompt = h; emit() } else startSection(SessionKind.LESSON, sid, idx)
    }

    /** „Trotzdem weiter“ */
    fun confirmPrompt() { val h = prompt ?: return; prompt = null; startSection(SessionKind.LESSON, h.sid, h.i) }
    /** „Wiederholen“ */
    fun reviewFromPrompt() { prompt = null; startSession(SessionKind.REVIEW) }
    /** „Später“ */
    fun dismissPrompt() { prompt = null; emit() }

    /** Nächste offene Lektion eines Abschnitts. */
    fun nextLesson(sid: String): Int? {
        val s = C.sections[sid] ?: return null
        return s.lessons.indices.firstOrNull { j -> !lessonLearned(sid, j) && placeResult(sid, j) != "known" }
    }

    /** Zustand der Lektionen eines Abschnitts. */
    fun nodeStates(id: String): List<NodeState> {
        val s = C.section(id)
        val n = s.lessons.size
        if (state.courses[id] == "done") return List(n) { NodeState.DONE }
        if (state.courses[id] == null && s.lessons.all { it.steps == null }) return List(n) { NodeState.LOCKED }
        val next = nextLesson(id)
        return s.lessons.indices.map { i ->
            when {
                lessonLearned(id, i) -> NodeState.DONE
                placeResult(id, i) == "known" -> NodeState.KNOWN
                i == next -> NodeState.CURRENT
                else -> NodeState.LOCKED
            }
        }
    }

    fun homePathFor(sid: String): LearningPath {
        val P = path(state.path) ?: paths.first()
        if (sid in P.sections) return P
        val first = C.pathsOf(sid).firstOrNull()
        return first?.let { path(it.id) } ?: P
    }

    /** Laufende Abschnitte (für die Links auf „Heute“). */
    val activeSections: List<String> get() = C.sectionOrder.filter { state.courses[it] == "active" }

    fun toggleWatch(id: String) {
        if (id in state.watch) state.watch.remove(id) else state.watch += id
        save()
    }

    fun setHomePath(id: String) { state.path = id; save() }

    fun toggleLang(id: String): Boolean {
        val has = id in state.langs
        if (has && state.langs.size == 1) return false
        if (has) state.langs.remove(id)
        else {
            state.langs = C.langs.map { it.id }.filter { it == id || it in state.langs }.toMutableList()
            state.codeTab = id
        }
        save()
        return true
    }

    fun setCodeTab(id: String) { state.codeTab = id; save() }

    // MARK: Heute als Git-Graph: ein Branch pro Lernpfad

    fun todayPlan(): List<TodayBranch> {
        val log = todayLog
        val due = dueAtoms()
        val branches = mutableListOf<TodayBranch>()
        for (P in paths) {
            val done = mutableListOf<TodayTask>()
            val open = mutableListOf<TodayTask>()
            val locked = mutableListOf<TodayTask>()
            for (x in log) {
                if (x.review && x.atom != null && C.pathOfAtom(x.atom) == P.id) {
                    done += TodayTask(true, atom = x.atom, ok = x.ok, done = true)
                }
                if (!x.review && x.sec != null && C.pathsOf(x.sec).firstOrNull()?.id == P.id) {
                    done += TodayTask(false, sec = x.sec, i = x.i, ok = true, done = true)
                }
            }
            for (a in due) if (C.pathOfAtom(a) == P.id) open += TodayTask(true, atom = a)
            // nächste Lektion aktiver Abschnitte; immer startbar, beim Budget mit Notiz (Hinweis beim Start)
            for (sid in P.sections) {
                if (state.courses[sid] != "active" || C.pathsOf(sid).firstOrNull()?.id != P.id) continue
                val i = nextLesson(sid) ?: continue
                when {
                    C.section(sid).isPlayable(i) ->
                        open += TodayTask(false, sec = sid, i = i, note = if (budgetHint(sid, i) != null) "Tagesbudget erreicht" else null)
                    else -> locked += TodayTask(false, sec = sid, i = i, locked = true, note = "im prototyp noch nicht gebaut")
                }
            }
            if (done.isNotEmpty() || open.isNotEmpty()) {
                branches += TodayBranch(P, done + open + locked, open.size, open.isEmpty())
            }
        }
        return branches
    }

    val nextDueIn: Int? get() = mem.keys.map(::dueIn).minOrNull()

    // MARK: Sessions

    fun startSection(kind: SessionKind, section: String = "bigo", lesson: Int? = null) {
        if (state.courses[section] == null) { state.courses[section] = "active"; store.saveState(state) }
        startSession(kind, topic = section, lesson = lesson)
    }

    /** Lektion zu einem Abschnitt: [lesson], sonst die nächste spielbare, sonst die erste spielbare zum Üben. */
    fun lessonIndexFor(sid: String, lesson: Int?): Int {
        val s = C.sections[sid]
        val next = nextLesson(sid)
        val nextPlayable = if (next != null && s != null && s.isPlayable(next)) next else null
        return lesson ?: nextPlayable ?: s?.firstPlayable ?: 0
    }

    /** Startet ohne Budget-Prüfung (dafür [tryStartLesson]). Lektionen ohne Inhalt starten nicht. */
    fun startSession(kind: SessionKind, topic: String? = null, pathId: String? = null, lesson: Int? = null, rng: () -> Double = { Math.random() }) {
        var lessonIndex = 0
        prompt = null
        if (kind == SessionKind.LESSON) {
            val sid = topic ?: "bigo"
            val s = C.sections[sid]
            lessonIndex = lessonIndexFor(sid, lesson)
            if (s == null || !s.isPlayable(lessonIndex)) { emit(); return }
        }
        session = SessionModel(this, kind, if (kind == SessionKind.LESSON) (topic ?: "bigo") else topic, pathId, lessonIndex, rng)
        emit()
    }

    /** Demo-Modus: Rundgang durch die Schritttypen (`type` = ein Typ, sonst alle) */
    fun startShowcase(type: String? = null, rng: () -> Double = { Math.random() }) {
        prompt = null
        session = SessionModel(this, SessionKind.SHOWCASE, type, null, 0, rng)
        emit()
    }

    fun endSession() { session = null; emit() }

    // MARK: Navigation

    fun setTab(t: Tab) { tab = t; emit() }
    fun setCoursesPath(p: List<Route>) { coursesPath = p; emit() }

    // MARK: Sicherung

    fun backupJson(app: String): String = backupToJson(state, events, enabledAddons.toList(), app, clock())

    fun parseBackupText(text: String): Backup = parseBackup(text, clock(), zone())

    /** Ersetzt den Lernstand durch eine Sicherung. */
    fun restore(b: Backup) {
        session = null
        prompt = null
        coursesPath = emptyList()
        store.replaceAll(b.state, b.events, b.addons)
        now = clock()
        reload()
        emit()
    }

    companion object {
        const val GOAL = 30

        /** Swift `rounded()`: kaufmännisch, .5 weg von null */
        fun ivl(m: MemState): Int = max(1L, Math.round(m.s)).toInt()

        /** Sechs sichtbare Stufen: 1 T, 3 T, 1 Wo, 3 Wo, 2 Mon, 6 Mon */
        fun stage(m: MemState): Int {
            val d = ivl(m)
            return when {
                d <= 1 -> 1
                d <= 3 -> 2
                d <= 7 -> 3
                d <= 21 -> 4
                d <= 60 -> 5
                else -> 6
            }
        }
    }
}
