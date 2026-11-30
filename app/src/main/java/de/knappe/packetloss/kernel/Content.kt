package de.knappe.packetloss.kernel

// Inhalte als versionierte Pakete aus einer oder mehreren Quellen (content/<quelle>):
// je Quelle eine manifest.json plus ein Paket pro Abschnitt. Port von Content.swift bzw. content.ts (Web).
// Struktur: Lernpfad → Abschnitt → Lektion (Schrittliste) → Atom (ein Konzept mit mehreren Fragevarianten).
// Atom-IDs sind stabil: Der Lernstand hängt an ihnen. Ändert sich die Bedeutung, gibt es eine neue ID.

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** Code-Snippet pro Sprache */
typealias CodeByLang = Map<String, String>

/** Antwortoption mit stabiler ID. `why` erklärt, warum eine falsche Option falsch ist. */
@Serializable
data class AnswerOption(
    val id: String,
    val text: String,
    val correct: Boolean = false,
    val why: String? = null,
)

/** Eine Frage (Format 2): Variante eines Atoms, Einstufungs-, Vorhersage- oder Kurs-Einstufungsfrage. */
@Serializable
data class Question(
    val id: String? = null,
    @SerialName("kind") val rawKind: String? = null,
    /** "choice" oder "fill" */
    val type: String,
    val prompt: String,
    @SerialName("options") val choices: List<AnswerOption>,
    val sentence: String? = null,
    val format: String? = null,
    @SerialName("explain") val rawExplain: String? = null,
    /** nur bei Kurs-Einstufung */
    val lesson: Int? = null,
    /** Schlüssel in manifest.code */
    @SerialName("code") val codeRef: String? = null,
    /** Geräte-Piktogramm über der Frage */
    val image: String? = null,
) {
    /** Unbekannte Art (aus neuerem Inhalt) nur als fehlende Beschriftung behandeln */
    val kind: String? get() = rawKind?.takeIf { it == "recall" || it == "transfer" }
    val mono: Boolean get() = format == "code"
    val explain: String get() = rawExplain ?: ""
    val options: List<String> get() = choices.map { it.text }
    val answerIndex: Int? get() = choices.indexOfFirst { it.correct }.takeIf { it >= 0 }
    val rightText: String get() = answerIndex?.let { choices[it].text } ?: ""

    /** Warum die gewählte Option falsch ist, falls hinterlegt */
    fun why(index: Int?): String? {
        val c = index?.let { choices.getOrNull(it) } ?: return null
        return if (!c.correct) c.why else null
    }
}

data class Atom(
    val id: String,
    val topic: String,
    val title: String,
    val concept: String,
    val rev: Int,
    val requires: List<String>,
    val qs: List<Question>,
)

/** Eintrag in `items`: bei `name` Symbol, Name und Beschreibung; bei `sort` ID und Text (in richtiger Reihenfolge);
 *  bei `buckets` ID, Text, richtiger Eimer und optional warum. */
@Serializable
data class StepItem(
    val symbol: String? = null,
    val name: String? = null,
    val desc: String? = null,
    val image: String? = null,
    val id: String? = null,
    val text: String? = null,
    val bucket: String? = null,
    val why: String? = null,
)

/** Paar bei `match`: links fest, rechts gemischt */
@Serializable
data class MatchPair(val id: String, val left: String, val right: String)

/** Station bei `trace`: Knoten-ID, Text, optional eine Frage „wohin als Nächstes?“ */
@Serializable
data class TraceHop(val at: String, val text: String, val ask: StepAsk? = null)

/** Gerät in einem Netzplan; x und y relativ (0…1) zur Zeichenfläche */
@Serializable
data class TopoNode(val id: String, val kind: String, val label: String, val x: Double, val y: Double, val info: String? = null)

/** Verbindung; `style` "wifi" zeichnet gestrichelt, "vpn" in Akzentfarbe */
@Serializable
data class TopoLink(val a: String, val b: String, val label: String? = null, val style: String? = null)

/** Frage in einem Erkunden-Schritt (wird nicht bewertet): bei `topology`/`trace` das richtige Gerät antippen (`answer`),
 *  bei `subnet` das richtige Präfix einstellen (`prefix`). Bei `sim` (0.8) steht die Frage in `q`, dazu genau eins von
 *  `options` + `answer` oder `pick` (richtige Reglerwerte). */
@Serializable
data class StepAsk(
    val prompt: String = "",
    val answer: String? = null,
    val prefix: Int? = null,
    val explain: String? = null,
    val q: String? = null,
    val options: List<String>? = null,
    val pick: List<String>? = null,
    val why: String? = null,
)

/** Lücke bei `fill`: `{{id}}` im Code, richtige Kachel, optional ein Hinweis bei falscher Antwort */
@Serializable
data class FillBlank(val id: String, val answer: String, val hint: String? = null)

/** Frage in einem `stepper`-Frame: Wert von [variable] wählen */
@Serializable
data class FrameAsk(@SerialName("var") val variable: String, val options: List<String>, val answer: String, val why: String? = null)

/** Zustand bei `stepper`: Codezeile (1-basiert), Werte je Variable, optional Kommentar, Frage und Aufrufstapel (oberstes zuletzt) */
@Serializable
data class StepFrame(
    val line: Int? = null,
    val values: Map<String, String> = emptyMap(),
    val text: String? = null,
    val ask: FrameAsk? = null,
    val stack: List<String>? = null,
)

/** Commit in einem Git-Graphen; Eltern stehen in `commits` vorher */
@Serializable
data class GitCommit(val id: String, val lane: String, val parents: List<String> = emptyList(), val msg: String? = null)

/** Git-Graph: Commits in zeitlicher Reihenfolge, Branch → Commit, HEAD (Branch-Name oder Commit-ID) */
@Serializable
data class GitGraph(val commits: List<GitCommit> = emptyList(), val refs: Map<String, String> = emptyMap(), val head: String? = null)

/** Antwortmöglichkeit bei `gitgraph`: ein Graph nach dem Befehl */
@Serializable
data class GraphOption(val id: String, val graph: GitGraph, val why: String? = null)

@Serializable
data class SeqActor(val id: String, val label: String)

/** Nachricht bei `sequence`, in `messages` in richtiger Reihenfolge */
@Serializable
data class SeqMessage(val id: String, val from: String, val to: String, val text: String)

/** Toleranz bei `estimate`: genau eins von beiden */
@Serializable
data class Tolerance(val abs: Double? = null, val factor: Double? = null)

// Pflichtfelder der 0.8-Typen mit Standardwerten: Fehlt eins, ist nur der Schritt ungültig (Check08), nicht das ganze Paket.

/** Eimer bei `buckets` */
@Serializable
data class Bucket(val id: String, val label: String = "")

/** Befehl bei `terminal`: Ausgabe (darf leer sein), genau einer je Turn mit `ok` */
@Serializable
data class TermOption(val cmd: String, val out: String = "", val ok: Boolean = false, val why: String? = null)

/** Ein Schritt im Mini-Terminal: Aufgabe, Befehle zur Wahl, optional Kommentar nach dem richtigen */
@Serializable
data class TermTurn(val task: String = "", val options: List<TermOption> = emptyList(), val after: String? = null)

/** Feld bei `packet`: `span` Spalten des Rasters */
@Serializable
data class PacketField(val id: String, val label: String = "", val span: Int = 0, val value: String? = null, val note: String? = null)

/** Frage bei `packet`: `answer` ist eine Feld-ID */
@Serializable
data class PacketAsk(val q: String = "", val answer: String = "", val why: String? = null)

/** Regler bei `sim`: Rasten mit Beschriftung, Startindex */
@Serializable
data class SimControl(val label: String = "", val unit: String? = null, val values: List<String> = emptyList(), val start: Int? = null)

/** Messgröße bei `sim`; mit `max` als Balken */
@Serializable
data class SimMetric(val id: String, val label: String = "", val unit: String? = null, val max: Double? = null)

/** Zustand bei `sim` je Reglerstellung: Wert je Metrik (Zahl oder Text), optional Kommentar */
@Serializable
data class SimState(val values: Map<String, JsonElement> = emptyMap(), val text: String? = null)

/** Ein Schritt einer Lektion. Unbekannte Typen überspringt die App. */
@Serializable
data class LessonStep(
    val type: String,
    val question: Question? = null,
    val atoms: List<String>? = null,
    val title: String? = null,
    val lead: String? = null,
    val note: String? = null,
    val count: Int? = null,
    val sorted: Boolean? = null,
    val target: Int? = null,
    /** explore.doubling: Startwert; estimate: Startwert des Reglers */
    val start: Double? = null,
    val items: List<StepItem>? = null,
    val nodes: List<TopoNode>? = null,
    val links: List<TopoLink>? = null,
    val ask: StepAsk? = null,
    val minTaps: Int? = null,
    /** Erklärung nach dem Lösen (sort, match, trace) */
    val explain: String? = null,
    val pairs: List<MatchPair>? = null,
    /** subnet: IPv4-Adresse, Startpräfix und Bereich des Reglers */
    val address: String? = null,
    val prefix: Int? = null,
    /** subnet: Präfixbereich; estimate: Reglerbereich (auch mit Nachkommastellen) */
    val min: Double? = null,
    val max: Double? = null,
    val hops: List<TraceHop>? = null,
    // 0.7: fill, bugline, stepper (Code), gitgraph, sequence, estimate
    /** Sprache des Codes, nur als Etikett */
    val lang: String? = null,
    val code: String? = null,
    val blanks: List<FillBlank>? = null,
    val tiles: List<String>? = null,
    /** bugline: Zeilennummer; gitgraph: Options-ID; estimate: Zahl */
    val answer: JsonElement? = null,
    /** bugline: Hinweis je Zeilennummer (Schlüssel als Text) */
    val notes: Map<String, String>? = null,
    /** bugline: korrigierte Zeile */
    val fix: String? = null,
    val vars: List<String>? = null,
    val frames: List<StepFrame>? = null,
    val before: GitGraph? = null,
    val after: GitGraph? = null,
    val commands: List<String>? = null,
    val options: List<GraphOption>? = null,
    val actors: List<SeqActor>? = null,
    val messages: List<SeqMessage>? = null,
    val fixed: List<String>? = null,
    val prompt: String? = null,
    /** estimate: "lin" (Standard) oder "log" */
    val scale: String? = null,
    val unit: String? = null,
    val tolerance: Tolerance? = null,
    val step: Double? = null,
    val decimals: Int? = null,
    // 0.8: buckets, terminal, packet, sim
    val buckets: List<Bucket>? = null,
    /** terminal: Text über dem Terminal */
    val intro: String? = null,
    val turns: List<TermTurn>? = null,
    /** packet: Überschrift des Rasters */
    val name: String? = null,
    /** packet: Spalten je Zeile */
    val width: Int? = null,
    val fields: List<PacketField>? = null,
    val asks: List<PacketAsk>? = null,
    /** packet: Beschriftungen erst nach richtiger Antwort zeigen */
    val hide: Boolean? = null,
    val control: SimControl? = null,
    val metrics: List<SimMetric>? = null,
    val states: List<SimState>? = null,
) {
    private val answerPrim: JsonPrimitive? get() = answer as? JsonPrimitive
    /** bugline: Zeilennummer (1-basiert) */
    val answerLine: Int? get() = answerPrim?.takeIf { !it.isString }?.intOrNull
    /** gitgraph: ID der richtigen Option */
    val answerId: String? get() = answerPrim?.takeIf { it.isString }?.content
    /** estimate: richtiger Wert */
    val answerNum: Double? get() = answerPrim?.takeIf { !it.isString }?.doubleOrNull
}

val knownStepTypes = setOf("check", "explore.cardSearch", "explore.doubling", "predict", "name", "quiz", "topology", "sort", "match", "subnet", "trace",
    "fill", "bugline", "stepper", "gitgraph", "sequence", "estimate", "buckets", "terminal", "packet", "sim")

@Serializable
data class Lesson(
    val t: String? = null,
    val k: String,
    val min: Int,
    /** Aus dem Paket, nur bei spielbaren Lektionen */
    val steps: List<LessonStep>? = null,
)

@Serializable
data class Section(
    val id: String,
    val name: String,
    val sub: String,
    val level: String,
    val prereq: List<String>,
    val art: String,
    val soon: Boolean = false,
    val desc: String,
    val learn: List<String>? = null,
    val lessons: List<Lesson>,
) {
    val minutes: Int get() = lessons.sumOf { it.min }
    val allReal: Boolean get() = lessons.all { it.t != null }
    val firstPlayable: Int? get() = lessons.indexOfFirst { it.steps != null }.takeIf { it >= 0 }
    fun isPlayable(i: Int): Boolean = lessons.getOrNull(i)?.steps != null

    companion object {
        /** Platzhalter für einen Abschnitt, den es nicht (mehr) gibt */
        fun missing(id: String) = Section(id, "", "", "", emptyList(), "", false, "", null, emptyList())
    }
}

@Serializable
data class LearningPath(
    val id: String,
    val name: String,
    val short: String,
    val color: String,
    val art: String,
    val desc: String,
    val sections: List<String>,
)

@Serializable
data class Lang(val id: String, val name: String)

@Serializable
data class Brand(
    /** Hex ohne Raute, für helles und dunkles Erscheinungsbild */
    val color: String,
    val colorDark: String,
    val wordmark: String? = null,
    val serif: Boolean? = null,
    val logo: String? = null,
)

@Serializable
data class AddonPlacement(val id: String, val after: String? = null)

/** Add-on: ergänzt einen bestehenden Lernpfad um eigene Abschnitte. */
@Serializable
data class Addon(
    val id: String,
    val name: String,
    val publisher: String,
    val desc: String,
    val path: String,
    val sections: List<AddonPlacement>,
    val brand: Brand? = null,
)

@Serializable
data class PackRef(val section: String, val file: String, val version: Int, val sha256: String? = null, val bytes: Int? = null)

@Serializable
data class Manifest(
    val format: Int,
    val id: String,
    val sample: Boolean? = null,
    val version: Int,
    val minApp: String? = null,
    val paths: List<LearningPath>? = null,
    val sections: List<Section>,
    val langs: List<Lang>? = null,
    val code: Map<String, Map<String, String>>? = null,
    val tips: Map<String, String>? = null,
    val packs: List<PackRef>,
    val addons: List<Addon>? = null,
)

@Serializable
data class PackAtom(
    val id: String,
    val rev: Int,
    val status: String,
    val concept: String,
    val title: String,
    val requires: List<String>,
    val variants: List<Question>,
)

@Serializable
data class PackLesson(val index: Int, val steps: List<LessonStep>)

@Serializable
data class Pack(
    val section: String,
    val version: Int,
    val atoms: List<PackAtom>,
    val lessons: List<PackLesson>? = null,
    val placement: List<Question>? = null,
)

// MARK: Lesen (Pflichtfelder fehlen → nicht lesbar, Zusatzfelder werden ignoriert)

val contentJson = Json {
    ignoreUnknownKeys = true
    // null bei Feldern mit Standardwert wie "fehlt" behandeln
    coerceInputValues = true
}

class DecodeError(msg: String) : Exception(msg)

private fun checkQuestion(q: Question, at: String) {
    if (q.type != "choice" && q.type != "fill") throw DecodeError("$at.type: unbekannt (${q.type})")
}

fun decodeManifest(text: String): Manifest = contentJson.decodeFromString(Manifest.serializer(), text)

fun decodePack(text: String, file: String): Pack {
    val p = contentJson.decodeFromString(Pack.serializer(), text)
    p.atoms.forEach { a -> a.variants.forEach { checkQuestion(it, "$file.${a.id}") } }
    p.lessons?.forEach { l ->
        l.steps.forEach { s ->
            s.question?.let { checkQuestion(it, "$file.lessons") }
            // Pflichtfelder, die früher das Schema erzwang
            if (s.type == "name" && s.items?.any { it.symbol == null || it.name == null || it.desc == null } == true) throw DecodeError("$file: name ohne Felder")
            if (s.type == "topology" && s.ask != null && s.ask.answer == null) throw DecodeError("$file: topology.ask ohne answer")
        }
    }
    p.placement?.forEach { checkQuestion(it, "$file.placement") }
    return p
}

// MARK: Quelle

/** Herkunft eines Stands. Diese Version kennt nur Inhalte aus der App (kein Download). */
enum class Origin { BUNDLE }

class Invalid(val reason: String) : Exception(reason)

/** Eine gelesene, in sich vollständige Paketquelle. */
data class ContentSource(val id: String, val origin: Origin, val manifest: Manifest, val packs: List<Pack>) {
    val isSample: Boolean get() = manifest.sample == true
    val hasPaths: Boolean get() = !manifest.paths.isNullOrEmpty()
}

/** Höchstes Manifest-Format, das diese App-Version lesen kann */
const val SUPPORTED_FORMAT = 2

/** Nur ein Dateiname, kein Pfad */
fun isPlainFile(f: String) = f.isNotEmpty() && !f.contains('/') && !f.startsWith(".")

private val ID_RE = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")
fun isValidId(id: String) = ID_RE.matches(id)

/** Liest eine Datei als Text (Pfad relativ zum Inhaltsordner). Wirft, wenn sie fehlt. */
typealias ReadText = (path: String) -> String

/** Liest Manifest und alle Pakete einer Quelle (wie `ContentSource.init(dir:)`). */
fun readSource(read: ReadText, id: String, appVersion: String, origin: Origin = Origin.BUNDLE): ContentSource {
    val m = decodeManifest(read("$id/manifest.json"))
    if (m.format != SUPPORTED_FORMAT) throw Invalid("Format ${m.format} nicht unterstützt")
    if (m.id != id) throw Invalid("Kennung ${m.id} passt nicht zum Ordner $id")
    if (m.minApp != null && isOlder(appVersion, m.minApp)) throw Invalid("braucht App ${m.minApp}")
    val packs = m.packs.map { ref ->
        if (!isPlainFile(ref.file)) throw Invalid("Dateiname ${ref.file} ungültig")
        val p = decodePack(read("$id/${ref.file}"), ref.file)
        if (p.section != ref.section || p.version != ref.version) throw Invalid("${ref.file} passt nicht zum Manifest")
        p
    }
    return ContentSource(id, origin, m, packs)
}

data class Unreadable(val id: String, val origin: Origin, val reason: String)

/** Gelesene Stände und, für unlesbare, der Grund */
data class Candidates(val sources: List<ContentSource>, val unreadable: List<Unreadable>)

/** Alle Quellen aus der Liste lesen; Fehler einer Quelle betreffen nur sie. */
fun readCandidates(read: ReadText, ids: List<String>, appVersion: String): Candidates {
    val sources = mutableListOf<ContentSource>()
    val unreadable = mutableListOf<Unreadable>()
    for (id in ids.filter(::isValidId).distinct().sorted()) {
        try {
            sources += readSource(read, id, appVersion)
        } catch (e: Invalid) {
            unreadable += Unreadable(id, Origin.BUNDLE, e.reason)
        } catch (e: Exception) {
            unreadable += Unreadable(id, Origin.BUNDLE, "nicht lesbar")
        }
    }
    return Candidates(sources, unreadable)
}

data class SourceInfo(val id: String, val version: Int, val origin: Origin, val isSample: Boolean, val packs: Int)

class NoContent : Exception("Kein lesbarer Inhalt, auch kein Beispielinhalt")

/** Globaler Inhalt, zusammengesetzt aus allen Paketquellen. Eine Quelle, die nicht zu den übrigen passt,
 *  fällt als Ganzes weg. Wirft [NoContent], wenn danach keine Lernpfade da sind.
 *
 *  Reihenfolge: erst Quellen mit Lernpfaden, dann reine Add-ons, jeweils nach Kennung.
 *  Passt der neueste Stand einer Quelle nicht, kommt der nächstältere zum Zug. Beispiele nur ersatzweise. */
class Content(candidates: Candidates) {
    val sources = mutableListOf<SourceInfo>()

    /** Abgelehnte Stände mit Grund */
    val skipped = linkedMapOf<String, MutableMap<Origin, String>>()
    val atoms = linkedMapOf<String, Atom>()
    val atomOrder = mutableListOf<String>()
    val langs = mutableListOf<Lang>()
    val code = linkedMapOf<String, CodeByLang>()
    val tips = linkedMapOf<String, String>()
    val sections = linkedMapOf<String, Section>()
    val sectionOrder = mutableListOf<String>()
    val paths = mutableListOf<LearningPath>()

    /** Kurs-Einstufung pro Abschnitt */
    val placement = linkedMapOf<String, List<Question>>()
    val addons = mutableListOf<Addon>()

    init {
        for (u in candidates.unreadable) skipped.getOrPut(u.id) { linkedMapOf() }[u.origin] = u.reason
        add(candidates.sources.filter { !it.isSample })
        if (paths.isEmpty()) add(candidates.sources.filter { it.isSample })
        if (paths.isEmpty()) throw NoContent()
    }

    private fun add(list: List<ContentSource>) {
        val byId = linkedMapOf<String, MutableList<ContentSource>>()
        for (s in list) byId.getOrPut(s.id) { mutableListOf() } += s
        val order = byId.keys.sortedWith(compareBy<String> { id -> if (byId[id]!!.any { it.hasPaths }) 0 else 1 }.thenBy { it })
        for (id in order) {
            // Bei gleicher Version gewinnt der Stand aus der App
            val versions = byId[id]!!.sortedByDescending { it.manifest.version }
            for (s in versions) {
                val reason = problem(s)
                if (reason != null) {
                    skipped.getOrPut(id) { linkedMapOf() }[s.origin] = reason
                    continue
                }
                merge(s)
                break
            }
        }
    }

    /** Quellen, von denen kein Stand geladen wurde, mit Grund */
    val rejected: Map<String, String>
        get() = skipped.filter { (id, _) -> source(id) == null }
            .mapNotNull { (id, r) -> r[Origin.BUNDLE]?.let { id to it } }.toMap()

    /** Warum eine Quelle nicht zu den bereits geladenen passt; null, wenn alles stimmt */
    fun problem(s: ContentSource): String? {
        fun duplicate(ids: List<String>): String? {
            val seen = HashSet<String>()
            return ids.firstOrNull { !seen.add(it) }
        }
        val m = s.manifest
        val newPaths = m.paths ?: emptyList()
        val newAddons = m.addons ?: emptyList()
        val secIds = m.sections.map { it.id }
        val atomIds = s.packs.flatMap { p -> p.atoms.map { it.id } }
        duplicate(paths.map { it.id } + newPaths.map { it.id })?.let { return "Lernpfad $it doppelt" }
        duplicate(sectionOrder + secIds)?.let { return "Abschnitt $it doppelt" }
        duplicate(atomOrder + atomIds)?.let { return "Atom $it doppelt" }
        duplicate(addons.map { it.id } + newAddons.map { it.id })?.let { return "Add-on $it doppelt" }
        (m.code ?: emptyMap()).entries.firstOrNull { (k, v) -> code[k] != null && code[k] != v }
            ?.let { return "Code-Beispiel ${it.key} doppelt" }
        val own = secIds.toSet()
        val pathIds = (paths.map { it.id } + newPaths.map { it.id }).toSet()
        newPaths.flatMap { it.sections }.firstOrNull { it !in own }?.let { return "Abschnitt $it fehlt" }
        newAddons.firstOrNull { it.path !in pathIds }?.let { return "Lernpfad ${it.path} fehlt" }
        newAddons.flatMap { it.sections }.firstOrNull { it.id !in own }?.let { return "Abschnitt ${it.id} fehlt" }
        s.packs.firstOrNull { it.section !in own }?.let { return "Abschnitt ${it.section} fehlt" }
        // Jeder Abschnitt braucht einen Lernpfad, sonst hätten seine Wiederholungen keinen Platz
        val homed = (newPaths.flatMap { it.sections } + newAddons.flatMap { a -> a.sections.map { it.id } }).toSet()
        secIds.firstOrNull { it !in homed }?.let { return "Abschnitt $it gehört zu keinem Lernpfad" }
        // Lektionen dürfen nur vorhandene Atome abfragen
        val known = (atomOrder + atomIds).toSet()
        for (step in s.packs.flatMap { it.lessons ?: emptyList() }.flatMap { it.steps }) {
            (step.atoms ?: emptyList()).firstOrNull { it !in known }?.let { return "Atom $it fehlt" }
        }
        return null
    }

    private fun merge(s: ContentSource) {
        val m = s.manifest
        for (raw in m.sections) {
            // Voraussetzungen aus einer nicht geladenen Quelle entfallen
            val prereq = raw.prereq.filter { p -> sections[p] != null || m.sections.any { it.id == p } }
            sections[raw.id] = raw.copy(prereq = prereq, lessons = raw.lessons.map { it.copy() })
            sectionOrder += raw.id
        }
        for (p in s.packs) {
            for (a in p.atoms) {
                atoms[a.id] = Atom(a.id, p.section, a.title, a.concept, a.rev, a.requires, a.variants)
                atomOrder += a.id
            }
            for (l in p.lessons ?: emptyList()) {
                val sec = sections[p.section] ?: continue
                if (l.index < 0 || l.index >= sec.lessons.size) continue
                val lessons = sec.lessons.toMutableList()
                lessons[l.index] = lessons[l.index].copy(steps = l.steps)
                sections[p.section] = sec.copy(lessons = lessons)
            }
            p.placement?.let { placement[p.section] = it }
        }
        paths += m.paths ?: emptyList()
        addons += m.addons ?: emptyList()
        for (l in m.langs ?: emptyList()) if (langs.none { it.id == l.id }) langs += l
        for ((k, v) in m.code ?: emptyMap()) if (code[k] == null) code[k] = v
        for ((k, v) in m.tips ?: emptyMap()) if (tips[k] == null) tips[k] = v
        sources += SourceInfo(s.id, m.version, s.origin, s.isSample, s.packs.size)
    }

    fun source(id: String): SourceInfo? = sources.firstOrNull { it.id == id }

    val sample: CodeByLang get() = code["SAMPLE"] ?: emptyMap()

    // Nie hart zugreifen: fehlende IDs liefern Platzhalter
    fun section(id: String): Section = sections[id] ?: Section.missing(id)
    fun atom(id: String): Atom = atoms[id] ?: Atom(id, "", "", "", 0, emptyList(), emptyList())
    fun path(id: String): LearningPath? = paths.firstOrNull { it.id == id }

    /** Pfade, zu denen ein Abschnitt gehört. Add-on-Abschnitte gehören immer zum ergänzten Pfad,
     *  auch wenn das Add-on gerade nicht eingeschaltet ist. */
    fun pathsOf(sid: String): List<LearningPath> {
        val core = paths.filter { sid in it.sections }
        if (core.isNotEmpty()) return core
        val p = addonOf(sid)?.let { path(it.path) }
        return listOfNotNull(p)
    }

    fun addonOf(sid: String): Addon? = addons.firstOrNull { a -> a.sections.any { it.id == sid } }

    /** Lernpfade mit eingefügten Abschnitten der eingeschalteten Add-ons */
    fun pathsWithAddons(enabled: Set<String>): List<LearningPath> = paths.map { base ->
        val secs = base.sections.toMutableList()
        for (a in addons) {
            if (a.id !in enabled || a.path != base.id) continue
            for (pl in a.sections) {
                if (sections[pl.id] == null || pl.id in secs) continue
                val i = if (pl.after != null) secs.indexOf(pl.after) else -1
                if (i >= 0) {
                    // hinter dem Ziel und hinter bereits eingefügten Add-on-Abschnitten desselben Ziels
                    var j = i + 1
                    while (j < secs.size && addonOf(secs[j]) != null) j++
                    secs.add(j, pl.id)
                } else {
                    secs += pl.id
                }
            }
        }
        base.copy(sections = secs)
    }

    fun atomsOf(topic: String): List<String> = atomOrder.filter { atoms[it]?.topic == topic }
    fun pathOfAtom(a: String): String? = atoms[a]?.let { pathsOf(it.topic).firstOrNull()?.id }
    fun codeFor(ref: String?): CodeByLang? = ref?.let { code[it] }
    fun langName(id: String): String = langs.firstOrNull { it.id == id }?.name ?: id

    companion object {
        /** Liest alle Quellen, deren Ordner [ids] nennt, und setzt sie zusammen. */
        fun load(read: ReadText, ids: List<String>, appVersion: String): Content =
            Content(readCandidates(read, ids, appVersion))
    }
}

// Formatierung wie im Prototyp (deutsche Zahlen)
object Fmt {
    private fun de(x: Double, digits: Int = 0): String {
        val f = NumberFormat.getNumberInstance(Locale.GERMANY)
        f.maximumFractionDigits = digits
        f.minimumFractionDigits = 0
        f.roundingMode = RoundingMode.HALF_UP
        return f.format(x)
    }

    fun pad(n: Int) = if (n < 10) "0$n" else "$n"
    fun dur(m: Int): String {
        if (m < 90) return "$m min"
        val h = Math.round(m / 30.0) / 2.0
        return "${de(h, 1)} h"
    }
    fun days(n: Int) = if (n == 1) "1 Tag" else "$n Tagen"
    fun num(x: Double, digits: Int = 0) = de(x, digits)
    fun int(x: Long) = de(x.toDouble())
    fun int(x: Int) = de(x.toDouble())
    fun time(ms: Double): String = when {
        ms < 1000 -> de(ms, 0) + " ms"
        ms < 60000 -> de(ms / 1000, 1) + " s"
        ms < 3.6e6 -> de(ms / 60000, 1) + " min"
        ms < 8.64e7 -> de(ms / 3.6e6, 1) + " h"
        else -> de(ms / 8.64e7, 1) + " Tage"
    }
}
