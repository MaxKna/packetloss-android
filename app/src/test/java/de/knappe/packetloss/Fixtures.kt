package de.knappe.packetloss

import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.MemoryStore
import de.knappe.packetloss.kernel.ReadText
import de.knappe.packetloss.kernel.readCandidates
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// Testbausteine wie test/fixtures.ts im Web-Port. JSON als veränderbare Maps/Listen, damit Testfälle sie umbauen können.

typealias Obj = MutableMap<String, Any?>

@Suppress("UNCHECKED_CAST")
fun Any?.obj(): Obj = this as Obj

@Suppress("UNCHECKED_CAST")
fun Any?.list(): MutableList<Any?> = this as MutableList<Any?>

fun obj(vararg p: Pair<String, Any?>): Obj = linkedMapOf(*p)
fun arr(vararg x: Any?): MutableList<Any?> = mutableListOf(*x)

fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k as String to toJson(x) })
    is List<*> -> JsonArray(v.map(::toJson))
    else -> error("kein JSON: $v")
}

/** Quellen im Speicher: { "<id>/<datei>": json } */
fun memReader(files: Map<String, Any?>): ReadText = { p ->
    if (p !in files) throw IllegalStateException("fehlt: $p")
    toJson(files[p]).toString()
}

/** Liest Quellen aus einem Ordner (wie assets/content) */
fun fsReader(root: File): ReadText = { p -> File(root, p).readText() }

fun q(id: String, correct: Int = 0, n: Int = 2): Obj = obj(
    "id" to id, "kind" to "recall", "type" to "choice", "prompt" to "Frage $id",
    "options" to (0 until n).map { i -> obj("id" to "o$i", "text" to "Antwort $i").also { if (i == correct) it["correct"] = true } }.toMutableList(),
    "explain" to "weil",
)

fun atomJson(id: String, variants: Int = 2): Obj = obj(
    "id" to id, "rev" to 1, "status" to "reviewed", "source" to "human", "concept" to "Ein Konzept mit genug Text.",
    "title" to "Titel $id", "requires" to arr(), "variants" to (0 until variants).map { q(('a' + it).toString()) }.toMutableList(),
)

data class PathSpec(val id: String, val sections: List<String>, val color: String = "algo")
/** Standard „Fortgeschritten“: dort ist „Entdecken überspringen“ erlaubt (in Basic nicht) */
data class SecSpec(val id: String, val lessons: Int = 2, val prereq: List<String> = emptyList(), val level: String = "Fortgeschritten")
data class AddonSpec(val id: String, val path: String, val sections: List<Pair<String, String?>>)

data class SrcSpec(
    val id: String,
    var version: Int = 1,
    var sample: Boolean = false,
    var minApp: String? = null,
    var paths: List<PathSpec>? = null,
    var sections: List<SecSpec>,
    /** Abschnitt → Atome; Lektion i fragt atoms[i] ab */
    var atoms: Map<String, List<String>> = emptyMap(),
    var addons: List<AddonSpec>? = null,
    var code: Map<String, Map<String, String>>? = null,
    var placement: Map<String, List<Int>>? = null,
    var checkFirst: List<String> = emptyList(),
)

/** Baut Manifest und Pakete einer Quelle */
fun source(spec: SrcSpec): MutableMap<String, Any?> {
    val files = linkedMapOf<String, Any?>()
    val manifest = obj("format" to 2, "id" to spec.id, "version" to spec.version)
    if (spec.sample) manifest["sample"] = true
    spec.minApp?.let { manifest["minApp"] = it }
    spec.paths?.let { ps ->
        manifest["paths"] = ps.map { p ->
            obj("id" to p.id, "name" to "Pfad ${p.id}", "short" to p.id, "color" to p.color, "art" to "tree", "desc" to "d",
                "sections" to p.sections.toMutableList<Any?>())
        }.toMutableList()
    }
    manifest["sections"] = spec.sections.map { s ->
        obj("id" to s.id, "name" to "Abschnitt ${s.id}", "sub" to "sub", "level" to s.level, "prereq" to s.prereq.toMutableList<Any?>(),
            "art" to "row", "desc" to "d",
            "lessons" to (0 until s.lessons).map { i -> obj("t" to "Lektion ${i + 1}", "k" to "entdecken", "min" to 5) }.toMutableList())
    }.toMutableList()
    manifest["packs"] = spec.sections.map { obj("section" to it.id, "file" to "${it.id}.json", "version" to 1) }.toMutableList()
    spec.addons?.let { ads ->
        manifest["addons"] = ads.map { a ->
            obj("id" to a.id, "path" to a.path, "name" to "Add-on ${a.id}", "publisher" to "Firma", "desc" to "d",
                "sections" to a.sections.map { (id, after) -> obj("id" to id).also { o -> after?.let { o["after"] = it } } }.toMutableList())
        }.toMutableList()
    }
    spec.code?.let { manifest["code"] = it }
    files["${spec.id}/manifest.json"] = manifest
    for (s in spec.sections) {
        val ids = spec.atoms[s.id] ?: emptyList()
        val pack = obj(
            "section" to s.id, "version" to 1,
            "atoms" to ids.map { atomJson(it) }.toMutableList(),
            "lessons" to (0 until s.lessons).map { i ->
                val steps = arr()
                if (s.id in spec.checkFirst && i == 0) {
                    steps += obj("type" to "check", "question" to obj("type" to "choice", "prompt" to "schon?",
                        "options" to arr(obj("id" to "a", "text" to "ja", "correct" to true), obj("id" to "b", "text" to "nein"))))
                }
                steps += obj("type" to "explore.cardSearch", "count" to 8, "target" to 37)
                ids.getOrNull(i)?.let { steps += obj("type" to "quiz", "atoms" to arr(it)) }
                obj("index" to i, "steps" to steps)
            }.toMutableList(),
        )
        spec.placement?.get(s.id)?.let { pl ->
            pack["placement"] = pl.mapIndexed { i, lesson -> q("p$i").also { it["lesson"] = lesson } }.toMutableList()
        }
        files["${spec.id}/${s.id}.json"] = pack
    }
    return files
}

fun compose(vararg srcs: Map<String, Any?>, appVersion: String = "0.5.0"): Content {
    val files = linkedMapOf<String, Any?>()
    srcs.forEach { files.putAll(it) }
    val ids = files.keys.map { it.substringBefore('/') }.distinct()
    return Content(readCandidates(memReader(files), ids, appVersion))
}

/** Einfacher Kurs: Pfad algo mit Abschnitten a (2 Lektionen, Atome a1,a2) und b (Atom b1) */
fun basic() = SrcSpec(
    id = "core",
    paths = listOf(PathSpec("algo", listOf("a", "b"))),
    sections = listOf(SecSpec("a"), SecSpec("b", lessons = 1)),
    atoms = mapOf("a" to listOf("a1", "a2"), "b" to listOf("b1")),
)

val ZONE: ZoneId = ZoneId.of("Europe/Berlin")

fun local(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0): Instant = LocalDateTime.of(y, mo, d, h, mi).atZone(ZONE).toInstant()

/** Engine mit einstellbarer Uhr */
class TestEngine(content: Content, start: Instant = local(2026, 11, 2, 9, 0)) {
    var now: Instant = start
    val store = MemoryStore()
    val E = Engine(content, store, { now }, { ZONE })
}

/** Wurzel des Repos (vom Gradle-Test gesetzt) */
val repoRoot: File = File(System.getProperty("packetloss.root") ?: "..")

/** Löst einen der 0.5-, 0.7- oder 0.8-Schritte über die Session-Aktionen (für Durchspiel-Tests) */
fun solve05(S: de.knappe.packetloss.kernel.SessionModel) {
    when (val st = S.current) {
        is de.knappe.packetloss.kernel.Step.Sort -> {
            val right = st.p.items!!.map { it.id!! }
            for (target in right.indices) {
                var i = S.sortOrder.indexOf(right[target])
                while (i > target) { S.sortMove(i, -1); i-- }
            }
            S.sortCheck()
        }
        is de.knappe.packetloss.kernel.Step.Match -> {
            for (x in st.p.pairs!!) { S.matchTapLeft(x.id); S.matchTapRight(x.id) }
            S.matchCheck()
        }
        is de.knappe.packetloss.kernel.Step.Subnet -> {
            val ask = de.knappe.packetloss.kernel.StepCheck.subnetAsk(st.p)
            val r = de.knappe.packetloss.kernel.StepCheck.subnetRange(st.p)
            if (ask != null) { S.setPrefix(ask.prefix!!); S.subnetCheck() }
            else S.setPrefix(if (S.subnetPrefix < r.last) S.subnetPrefix + 1 else S.subnetPrefix - 1)
        }
        is de.knappe.packetloss.kernel.Step.Trace -> {
            while (true) {
                val hop = st.p.hops!![S.traceHop]
                de.knappe.packetloss.kernel.StepCheck.hopAsk(st.p, hop)?.let { S.traceTap(it.answer!!, st.p) }
                if (S.traceDone(st.p)) break
                S.traceNext(st.p)
            }
        }
        else -> solve07(S)
    }
}

/** Löst einen der 0.7-Schritte über die Session-Aktionen, ohne „Lösung zeigen“ */
fun solve07(S: de.knappe.packetloss.kernel.SessionModel) {
    when (val st = S.current) {
        is de.knappe.packetloss.kernel.Step.Fill -> {
            for (b in st.p.blanks!!) {
                if (S.fillSel != b.id) S.fillTapBlank(b.id)
                S.fillTile(b.answer)
            }
            S.fillCheck()
        }
        is de.knappe.packetloss.kernel.Step.Bugline -> { S.bugTap(st.p.answerLine!!); S.bugCheck() }
        is de.knappe.packetloss.kernel.Step.Stepper -> while (true) {
            S.stepAsk(st.p)?.let { S.stepPick(it.answer) }
            if (S.stepDone(st.p)) break
            S.stepNext()
        }
        is de.knappe.packetloss.kernel.Step.Git -> if (st.p.options == null) S.gitRun() else { S.gitSelect(st.p.answerId!!); S.gitCheck() }
        is de.knappe.packetloss.kernel.Step.Sequence -> {
            val fixed = st.p.fixed.orEmpty().toSet()
            st.p.messages!!.filter { it.id !in fixed }.forEach { S.seqPlace(it.id) }
            S.seqCheck()
        }
        is de.knappe.packetloss.kernel.Step.Estimate -> { S.estSet(st.p.answerNum!!); S.estCheck() }
        else -> solve08(S)
    }
}

/** Löst einen der 0.8-Schritte über die Session-Aktionen, ohne „Lösung zeigen“ */
fun solve08(S: de.knappe.packetloss.kernel.SessionModel) {
    when (val st = S.current) {
        is de.knappe.packetloss.kernel.Step.Buckets -> {
            for (it in st.p.items!!) { S.bkTapItem(it.id!!); S.bkTapBucket(it.bucket!!) }
            S.bkCheck()
        }
        is de.knappe.packetloss.kernel.Step.Terminal -> for (t in st.p.turns!!) S.termRun(t.options.first { it.ok }.cmd)
        is de.knappe.packetloss.kernel.Step.Packet -> for (a in st.p.asks!!) S.pktTap(a.answer)
        is de.knappe.packetloss.kernel.Step.Sim -> {
            val a = st.p.ask!!
            if (a.pick != null) S.simSet(st.p.control!!.values.indexOf(a.pick!!.first())) else S.simSelect(a.answer!!)
            S.simCheck()
        }
        else -> Unit
    }
}

/** Die vier 0.8-Schritte aus dem Beispielpaket (Lektion 4, ohne Abfrage) */
fun steps08(): MutableList<Any?> {
    val pack = fromJson(kotlinx.serialization.json.Json.parseToJsonElement(File(repoRoot, "app/src/main/assets/content/sample/demo.json").readText()))
    return pack.obj()["lessons"].list().map { it.obj() }.first { it["index"] == 3 }["steps"].list().filter { it.obj()["type"] != "quiz" }.toMutableList()
}

/** JSON → veränderbare Maps/Listen (wie [obj]/[arr]) */
fun fromJson(e: JsonElement): Any? = when (e) {
    is JsonNull -> null
    is JsonObject -> e.entries.associateTo(linkedMapOf<String, Any?>()) { (k, v) -> k to fromJson(v) }
    is JsonArray -> e.map(::fromJson).toMutableList()
    is JsonPrimitive -> if (e.isString) e.content else e.content.toBooleanStrictOrNull() ?: e.content.toLongOrNull()?.let { if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it } ?: e.content.toDouble()
}

/** Die sechs 0.7-Schritte aus dem Beispielpaket (Lektion 3, ohne Abfrage) */
fun steps07(): MutableList<Any?> {
    val pack = fromJson(kotlinx.serialization.json.Json.parseToJsonElement(File(repoRoot, "app/src/main/assets/content/sample/demo.json").readText()))
    return pack.obj()["lessons"].list().map { it.obj() }.first { it["index"] == 2 }["steps"].list().filter { it.obj()["type"] != "quiz" }.toMutableList()
}

/** Lektion mit allen vier 0.5-Schritten als JSON-Schritte */
fun steps05(): MutableList<Any?> = arr(
    obj("type" to "sort", "title" to "Der Verbindungsaufbau", "lead" to "Bring die Schritte in die richtige Reihenfolge.",
        "items" to arr(obj("id" to "s1", "text" to "SYN"), obj("id" to "s2", "text" to "SYN-ACK"), obj("id" to "s3", "text" to "ACK")),
        "explain" to "Erst danach fließen Daten."),
    obj("type" to "match", "title" to "Welcher Dienst, welcher Port?",
        "pairs" to arr(obj("id" to "p1", "left" to "https", "right" to "443"), obj("id" to "p2", "left" to "DNS", "right" to "53"),
            obj("id" to "p3", "left" to "ssh", "right" to "22")),
        "explain" to "Ports sagen, welches Programm gemeint ist."),
    obj("type" to "subnet", "title" to "Die Maske verschieben", "address" to "192.168.10.0", "prefix" to 24, "min" to 16, "max" to 30,
        "ask" to obj("prompt" to "Genau 62 Geräte?", "prefix" to 26, "explain" to "/26 hat 64 Adressen.")),
    obj("type" to "trace", "title" to "Ein Paket ins Internet",
        "nodes" to arr(
            obj("id" to "pc", "kind" to "pc", "label" to "PC", "x" to 0.1, "y" to 0.8),
            obj("id" to "switch", "kind" to "switch", "label" to "Switch", "x" to 0.4, "y" to 0.6),
            obj("id" to "router", "kind" to "router", "label" to "Router", "x" to 0.6, "y" to 0.4),
            obj("id" to "inet", "kind" to "internet", "label" to "Internet", "x" to 0.9, "y" to 0.1)),
        "links" to arr(obj("a" to "pc", "b" to "switch"), obj("a" to "switch", "b" to "router"), obj("a" to "router", "b" to "inet")),
        "hops" to arr(
            obj("at" to "pc", "text" to "Der PC schickt das Paket an sein Gateway."),
            obj("at" to "switch", "text" to "Der Switch leitet es weiter."),
            obj("at" to "router", "text" to "Der Router tauscht die Absenderadresse (NAT).",
                "ask" to obj("prompt" to "Wohin als Nächstes?", "answer" to "inet")),
            obj("at" to "inet", "text" to "Angekommen.")),
        "explain" to "Auf dem Rückweg dieselbe Strecke."),
)
