package de.knappe.packetloss.kernel

// Lernstand: Event-Log, an das nur angehängt wird, plus AppState. Port von Store.swift bzw. store.ts (Web).
// Der Lernstand pro Atom wird beim Start aus den Ereignissen berechnet.

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

enum class EventKind(val key: String) {
    GRADE("grade"), KNOWN("known"), SEED("seed"), LESSON("lesson");

    companion object {
        fun of(s: String?): EventKind? = entries.firstOrNull { it.key == s }
    }
}

/** Ein Ereignis im Lernverlauf (entspricht ReviewEvent, Schema 2). */
data class ReviewEvent(
    val id: String,
    /** Zeitpunkt (ISO 8601, UTC) */
    val at: String,
    /** Simulierter Tag (Tage seit [AppState.startDate] plus Vorspulen) */
    val day: Int,
    val kind: EventKind,
    val atomId: String,
    val ok: Boolean = false,
    val variant: Int = 0,
    /** Stabile Varianten-ID aus dem Inhalt (Format 2) */
    val variantId: String = "",
    /** Neu gelernt nach „Entdecken überspringen“: Start bei S = 5 */
    val boost: Boolean = false,
    /** Abfrage war eine fällige Wiederholung (für den Git-Graphen) */
    val review: Boolean = false,
    /** Bei `lesson`: Abschnitt und Lektion */
    val section: String = "",
    val lesson: Int = 0,
    /** Bei `seed`: Startwerte (die App legt keine an, liest sie aber) */
    val seedS: Double = 0.0,
    val seedReps: Int = 0,
    val seedLapses: Int = 0,
) {
    val atMillis: Long get() = parseInstant(at)?.toEpochMilli() ?: 0
}

/** Einstellungen und Tageszähler. Anders als iOS ohne Beispielwerte: alles startet bei 0. */
data class AppState(
    /** Beginn des ersten Tages (lokale Mitternacht, ISO 8601) */
    var startDate: String,
    /** Debug: „Tag vorspulen“ addiert hier einen Tag */
    var dayOffset: Int = 0,
    var xp: Int = 0,
    var streak: Int = 0,
    var lastStreakDay: Int = -1,
    /** Tage, an denen der Streak gezählt hat */
    var streakHistory: MutableList<Int> = mutableListOf(),
    var langs: MutableList<String> = mutableListOf("py"),
    var codeTab: String = "py",
    var path: String = "algo",
    var xpDayDay: Int = -999,
    var xpDayValue: Int = 0,
    /** Abschnitt → "active" | "done" */
    var courses: MutableMap<String, String> = linkedMapOf(),
    var watch: MutableList<String> = mutableListOf(),
    /** Ergebnis der Kurs-Einstufung pro Lektion: known | partial | new */
    var place: MutableList<String>? = null,
) {
    fun deepCopy() = copy(
        streakHistory = streakHistory.toMutableList(), langs = langs.toMutableList(),
        courses = LinkedHashMap(courses), watch = watch.toMutableList(), place = place?.toMutableList(),
    )
}

// MARK: Zeit

private val ISO_MILLIS: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** Wie `Date.toISOString()` im Browser: UTC mit Millisekunden */
fun isoString(i: Instant): String = ISO_MILLIS.format(i)

fun parseInstant(s: String): Instant? = try {
    Instant.parse(s)
} catch (_: Exception) {
    try { OffsetDateTime.parse(s).toInstant() } catch (_: Exception) { null }
}

fun startOfDay(i: Instant, zone: ZoneId): Instant = i.atZone(zone).toLocalDate().atStartOfDay(zone).toInstant()

/** Ganze Kalendertage zwischen zwei Zeitpunkten (lokal, sommerzeitfest) */
fun daysBetween(a: Instant, b: Instant, zone: ZoneId): Int {
    val x: LocalDate = a.atZone(zone).toLocalDate()
    val y: LocalDate = b.atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(x, y).toInt()
}

fun freshState(now: Instant, zone: ZoneId): AppState = AppState(startDate = isoString(startOfDay(now, zone)))

fun newEvent(kind: EventKind, day: Int, atomId: String = "", at: Instant = Instant.now()): ReviewEvent =
    ReviewEvent(id = UUID.randomUUID().toString(), at = isoString(at), day = day, kind = kind, atomId = atomId)

// MARK: JSON (tolerant beim Lesen: fehlende Felder bekommen Standardwerte wie in SwiftData)

val storeJson = Json { prettyPrint = false }

private fun JsonElement?.num(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
private fun JsonElement?.n(d: Double): Double = num() ?: d
private fun JsonElement?.i(d: Int): Int = num()?.toLong()?.toInt() ?: d
private fun JsonElement?.s(d: String): String = (this as? JsonPrimitive)?.takeIf { it.isString }?.content ?: d
private fun JsonElement?.b(): Boolean = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true
private fun JsonElement?.strs(d: List<String>): List<String> {
    val a = this as? JsonArray ?: return d
    if (!a.all { it is JsonPrimitive && it.isString }) return d
    return a.map { (it as JsonPrimitive).content }
}

fun parseEvent(v: JsonElement): ReviewEvent? {
    val o = v as? JsonObject ?: return null
    val kind = EventKind.of(o["kind"].s("")) ?: EventKind.GRADE
    val at = o["at"].s("")
    if (at.isEmpty() || parseInstant(at) == null || o["day"].num() == null) return null
    return ReviewEvent(
        id = o["id"].s(UUID.randomUUID().toString()), at = at, day = o["day"].i(0), kind = kind,
        atomId = o["atomId"].s(""), ok = o["ok"].b(), variant = o["variant"].i(0), variantId = o["variantId"].s(""),
        boost = o["boost"].b(), review = o["review"].b(), section = o["section"].s(""), lesson = o["lesson"].i(0),
        seedS = o["seedS"].n(0.0), seedReps = o["seedReps"].i(0), seedLapses = o["seedLapses"].i(0),
    )
}

fun parseState(v: JsonElement?, now: Instant, zone: ZoneId): AppState {
    val d = freshState(now, zone)
    val o = v as? JsonObject ?: return d
    val courses = linkedMapOf<String, String>()
    (o["courses"] as? JsonObject)?.forEach { (k, x) -> if (x is JsonPrimitive && x.isString) courses[k] = x.content }
    val sd = o["startDate"].s("")
    return AppState(
        startDate = if (sd.isNotEmpty() && parseInstant(sd) != null) sd else d.startDate,
        dayOffset = o["dayOffset"].i(0),
        xp = o["xp"].i(0),
        streak = o["streak"].i(0),
        lastStreakDay = o["lastStreakDay"].i(-1),
        streakHistory = ((o["streakHistory"] as? JsonArray)?.mapNotNull { it.num()?.toInt() } ?: emptyList()).toMutableList(),
        langs = o["langs"].strs(d.langs).toMutableList(),
        codeTab = o["codeTab"].s(d.codeTab),
        path = o["path"].s(d.path),
        xpDayDay = o["xpDayDay"].i(-999),
        xpDayValue = o["xpDayValue"].i(0),
        courses = courses,
        watch = o["watch"].strs(emptyList()).toMutableList(),
        place = if (o["place"] is JsonArray) o["place"].strs(emptyList()).toMutableList() else null,
    )
}

private fun numJson(x: Double): JsonPrimitive = if (x == Math.floor(x) && kotlin.math.abs(x) < 1e15) JsonPrimitive(x.toLong()) else JsonPrimitive(x)

fun eventToJson(e: ReviewEvent): JsonObject = buildJsonObject {
    put("id", e.id); put("at", e.at); put("day", e.day); put("kind", e.kind.key); put("atomId", e.atomId)
    put("ok", e.ok); put("variant", e.variant); put("variantId", e.variantId); put("boost", e.boost)
    put("review", e.review); put("section", e.section); put("lesson", e.lesson)
    put("seedS", numJson(e.seedS)); put("seedReps", e.seedReps); put("seedLapses", e.seedLapses)
}

fun stateToJson(s: AppState): JsonObject = buildJsonObject {
    put("startDate", s.startDate); put("dayOffset", s.dayOffset); put("xp", s.xp); put("streak", s.streak)
    put("lastStreakDay", s.lastStreakDay)
    put("streakHistory", buildJsonArray { s.streakHistory.forEach { add(JsonPrimitive(it)) } })
    put("langs", buildJsonArray { s.langs.forEach { add(JsonPrimitive(it)) } })
    put("codeTab", s.codeTab); put("path", s.path); put("xpDayDay", s.xpDayDay); put("xpDayValue", s.xpDayValue)
    put("courses", buildJsonObject { s.courses.forEach { (k, v) -> put(k, v) } })
    put("watch", buildJsonArray { s.watch.forEach { add(JsonPrimitive(it)) } })
    s.place?.let { p -> put("place", buildJsonArray { p.forEach { add(JsonPrimitive(it)) } }) }
}

private fun strArray(l: List<String>) = buildJsonArray { l.forEach { add(JsonPrimitive(it)) } }

// MARK: Speicher

/** Einstellungen pro Gerät (wie die Add-on-Auswahl): nicht im AppState und nicht in der Sicherung. */
data class DeviceSettings(
    /** Tagesbudget für neue Atome */
    val budget: Int = DEFAULT_BUDGET,
    /** Demo-Modus: kein Tagesbudget */
    val demo: Boolean = false,
) {
    companion object {
        const val DEFAULT_BUDGET = 12
        val BUDGETS = listOf(6, 12, 20, 30)
    }
}

private fun parseDevice(v: JsonElement?): DeviceSettings {
    val o = v as? JsonObject ?: return DeviceSettings()
    return DeviceSettings(o["budget"].i(DeviceSettings.DEFAULT_BUDGET).takeIf { it > 0 } ?: DeviceSettings.DEFAULT_BUDGET, o["demo"].b())
}

private fun deviceToJson(d: DeviceSettings) = buildJsonObject { put("budget", d.budget); put("demo", d.demo) }

/** Gelesener Stand. `state` fehlt beim allerersten Start und nach dem Zurücksetzen. */
data class Stored(val state: AppState?, val events: List<ReviewEvent>, val addons: List<String>, val device: DeviceSettings = DeviceSettings())

/** Ablage des Lernstands (für Tests austauschbar). */
interface LearningStore {
    fun load(now: Instant, zone: ZoneId): Stored
    fun saveState(state: AppState)
    /** Hängt ein Ereignis an; bestehende werden nie geändert. */
    fun appendEvent(e: ReviewEvent)
    /** Pro Gerät eingeschaltete Add-ons */
    fun saveAddons(addons: List<String>)
    /** Einstellungen dieses Geräts (Tagesbudget, Demo-Modus) */
    fun saveDevice(d: DeviceSettings)
    /** Zurücksetzen: Ereignisse und Zustand weg, Add-ons und Geräte-Einstellungen bleiben */
    fun clearProgress()
    /** Ersetzt alles durch eine Sicherung */
    fun replaceAll(state: AppState, events: List<ReviewEvent>, addons: List<String>)
}

/** Im Speicher, für Tests. Hält die Daten wie die Datei als JSON, damit Rundreisen mitgetestet werden. */
class MemoryStore : LearningStore {
    var stateJson: String? = null
    val eventLines = mutableListOf<String>()
    var addonsJson: String? = null
    var deviceJson: String? = null

    override fun load(now: Instant, zone: ZoneId) = Stored(
        state = stateJson?.let { parseState(storeJson.parseToJsonElement(it), now, zone) },
        events = eventLines.mapNotNull { runCatching { parseEvent(storeJson.parseToJsonElement(it)) }.getOrNull() },
        addons = addonsJson?.let { storeJson.parseToJsonElement(it).strs(emptyList()) } ?: emptyList(),
        device = parseDevice(deviceJson?.let { storeJson.parseToJsonElement(it) }),
    )
    override fun saveDevice(d: DeviceSettings) { deviceJson = deviceToJson(d).toString() }
    override fun saveState(state: AppState) { stateJson = stateToJson(state).toString() }
    override fun appendEvent(e: ReviewEvent) { eventLines += eventToJson(e).toString() }
    override fun saveAddons(addons: List<String>) { addonsJson = strArray(addons).toString() }
    override fun clearProgress() { stateJson = null; eventLines.clear() }
    override fun replaceAll(state: AppState, events: List<ReviewEvent>, addons: List<String>) {
        saveState(state); eventLines.clear(); events.forEach(::appendEvent); saveAddons(addons)
    }
}

/**
 * Lernstand als Dateien im App-Speicher:
 * - `events.jsonl`: ein Ereignis pro Zeile, wird nur angehängt (und mit fsync geschrieben).
 *   Eine abgebrochene letzte Zeile wird beim Lesen übersprungen.
 * - `state.json`: `{"schema":1,"state":{…},"addons":[…],"device":{"budget":12,"demo":false}}`,
 *   atomar über eine temporäre Datei und rename. `addons` und `device` gelten nur für dieses Gerät.
 */
class FileStore(private val dir: File) : LearningStore {
    private val stateFile = File(dir, "state.json")
    private val eventsFile = File(dir, "events.jsonl")

    private var addons: List<String> = emptyList()
    private var device = DeviceSettings()
    private var state: AppState? = null

    init { dir.mkdirs() }

    override fun load(now: Instant, zone: ZoneId): Stored {
        val root = try {
            if (stateFile.exists()) storeJson.parseToJsonElement(stateFile.readText()) as? JsonObject else null
        } catch (_: Exception) {
            null
        }
        state = root?.get("state")?.takeIf { it !is JsonNull }?.let { parseState(it, now, zone) }
        addons = root?.get("addons").strs(emptyList())
        device = parseDevice(root?.get("device"))
        val events = if (eventsFile.exists()) {
            eventsFile.readLines().mapNotNull { line ->
                if (line.isBlank()) null else runCatching { parseEvent(storeJson.parseToJsonElement(line)) }.getOrNull()
            }
        } else emptyList()
        return Stored(state?.deepCopy(), events, addons, device)
    }

    private fun writeRoot() {
        val root = buildJsonObject {
            put("schema", SCHEMA)
            state?.let { put("state", stateToJson(it)) }
            put("addons", strArray(addons))
            put("device", deviceToJson(device))
        }
        atomicWrite(stateFile, root.toString())
    }

    override fun saveState(state: AppState) { this.state = state.deepCopy(); writeRoot() }

    override fun appendEvent(e: ReviewEvent) {
        val line = eventToJson(e).toString()
        // Endet die Datei nicht auf einen Zeilenumbruch (Absturz beim Schreiben), erst einen ergänzen
        val needsBreak = eventsFile.exists() && eventsFile.length() > 0 && RandomAccessFile(eventsFile, "r").use {
            it.seek(it.length() - 1); it.read() != '\n'.code
        }
        FileOutputStream(eventsFile, true).use { out ->
            out.write(((if (needsBreak) "\n" else "") + line + "\n").toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
    }

    override fun saveAddons(addons: List<String>) { this.addons = addons.toList(); writeRoot() }

    override fun saveDevice(d: DeviceSettings) { device = d; writeRoot() }

    override fun clearProgress() {
        state = null
        writeRoot()
        atomicWrite(eventsFile, "")
    }

    override fun replaceAll(state: AppState, events: List<ReviewEvent>, addons: List<String>) {
        atomicWrite(eventsFile, events.joinToString("") { eventToJson(it).toString() + "\n" })
        this.state = state.deepCopy()
        this.addons = addons.toList()
        writeRoot()
    }

    private fun atomicWrite(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        if (!tmp.renameTo(f)) {
            f.delete()
            if (!tmp.renameTo(f)) throw java.io.IOException("${f.name} konnte nicht geschrieben werden")
        }
    }

    companion object {
        /** Version des Ablageformats */
        const val SCHEMA = 1
    }
}

// MARK: Sicherung (Export/Import als JSON-Datei, kompatibel zur Webversion)

const val BACKUP_FORMAT = "packetloss-backup"

class BackupError(msg: String) : Exception(msg)

data class Backup(val state: AppState, val events: List<ReviewEvent>, val addons: List<String>)

fun backupToJson(state: AppState, events: List<ReviewEvent>, addons: List<String>, app: String, now: Instant): String {
    val o = buildJsonObject {
        put("format", BACKUP_FORMAT)
        put("version", 1)
        put("app", app)
        put("exportedAt", isoString(now))
        put("state", stateToJson(state))
        put("events", JsonArray(events.map(::eventToJson)))
        put("addons", strArray(addons))
    }
    return prettyJson.encodeToString(JsonObject.serializer(), o)
}

private val prettyJson = Json { prettyPrint = true; prettyPrintIndent = " " }

/** Prüft eine Sicherung. Wirft [BackupError] mit lesbarer Meldung, wenn sie nicht passt. */
fun parseBackup(text: String, now: Instant, zone: ZoneId): Backup {
    val v = try { storeJson.parseToJsonElement(text) } catch (_: Exception) { null }
    // kotlinx liest ein nacktes Wort als Literal; echtes JSON ist das nicht
    val bare = v is JsonPrimitive && !v.isString && v.content !in setOf("true", "false", "null") && v.doubleOrNull == null
    if (v == null || bare) throw BackupError("Die Datei ist kein JSON.")
    if (v !is JsonObject || v["format"].s("") != BACKUP_FORMAT) throw BackupError("Die Datei ist keine Packet-Loss-Sicherung.")
    if (v["version"].num() != 1.0) throw BackupError("Sicherungsformat ${v["version"] ?: "undefined"} wird nicht unterstützt.")
    val st = v["state"] as? JsonObject
    val ev = v["events"] as? JsonArray
    if (st == null || ev == null) throw BackupError("Die Sicherung ist unvollständig.")
    val events = ev.map(::parseEvent)
    if (events.any { it == null }) throw BackupError("Die Sicherung enthält ungültige Ereignisse.")
    return Backup(parseState(st, now, zone), events.filterNotNull(), v["addons"].strs(emptyList()))
}
