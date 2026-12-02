package de.knappe.packetloss.ui

// Tab „Heute“: Titel, Überblick, „Als Nächstes“ und der Tag als verzweigter Git-Graph (TodayView.swift / Today.tsx)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import de.knappe.packetloss.kernel.Engine
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.Route
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.Tab
import de.knappe.packetloss.kernel.TodayBranch
import de.knappe.packetloss.kernel.TodayTask
import de.knappe.packetloss.kernel.pathTint

@Composable
fun TodayView() {
    val E = useE()
    val p = pal
    val B = E.todayPlan()
    val open = B.flatMap { b -> b.tasks.filter { !it.done && !it.locked }.map { b to it } }
    TabPage("today") {
        Header(B, open.map { it.second })
        open.firstOrNull()?.let { (b, t) -> NextUp(b, t) }
        if (B.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Label2("Dein Tag")
                GitGraph(B)
                Text(if (E.device.demo) "Neu heute: ${E.newToday} · Demo-Modus" else "Neu heute: ${E.newToday} von ${E.device.budget}",
                    style = ui(TS.FOOTNOTE, color = p.muted))
            }
        }
        Running()
        if (E.device.demo) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Demo · simulierter Tag ${E.day + 1}", style = ui(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
                MonoLink("Tag vorspulen →", { E.advanceDay() })
            }
        }
    }
}

/** Titel und eine Zeile Überblick */
@Composable
private fun Header(B: List<TodayBranch>, open: List<TodayTask>) {
    val E = useE()
    val reviews = open.count { it.review }
    val lessons = open.size - reviews
    val parts = buildList {
        if (reviews > 0) add(if (reviews == 1) "1 Wiederholung" else "$reviews Wiederholungen")
        if (lessons > 0) add(if (lessons == 1) "1 Lektion" else "$lessons Lektionen")
    }
    val line = when {
        B.isNotEmpty() && open.isEmpty() -> "Alles erledigt. Bis morgen!"
        parts.isNotEmpty() -> parts.joinToString(" und ") + " offen"
        else -> E.nextDueIn?.let { "Nichts fällig. Nächste Wiederholung in ${Fmt.days(it)}." } ?: "Starte einen Abschnitt im Tab Kurse."
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        H1("Heute")
        Text(line, style = ui(TS.BODY, color = pal.ink2))
    }
}

/** Startet eine offene Aufgabe des Tages: Lektion oder die Wiederholungen ihres Lernpfads */
private fun Engine.startToday(t: TodayTask, b: TodayBranch) {
    if (!t.review) tryStartLesson(t.sec ?: "bigo", t.i) else startSession(SessionKind.REVIEW, pathId = b.path.id)
}

/** Die eine Hauptaktion der Startseite: die nächste offene Aufgabe */
@Composable
private fun NextUp(b: TodayBranch, t: TodayTask) {
    val E = useE()
    val p = pal
    val c = p.tint(pathTint(b.path.color))
    val reviews = b.tasks.count { it.review && !it.done }
    val (title, meta, action) = if (t.review) {
        Triple(if (reviews == 1) "1 Wiederholung" else "$reviews Wiederholungen", "${b.path.name} · etwa ${maxOf(1, (reviews * 20 + 30) / 60)} min", "Wiederholen")
    } else {
        val s = E.C.section(t.sec ?: "")
        val i = t.i ?: 0
        val L = s.lessons.getOrNull(i)
        Triple(L?.t ?: s.name, "${s.name} · Lektion ${i + 1} · ${L?.min ?: 0} min", "Lektion starten")
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, c.copy(alpha = 0.35f), shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Als Nächstes", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, c))
            Text(title, style = ui(TS.TITLE, FontWeight.SemiBold, p.ink, lh = 1.25f))
            Text(meta, style = ui(TS.CALLOUT, color = p.muted))
            t.note?.let { Text(it.sentenceCased(), style = ui(TS.FOOTNOTE, color = p.muted)) }
        }
        Btn(action, { E.startToday(t, b) }, s = BtnStyle.Tinted(c))
    }
}

/** Laufende Abschnitte nur als kurze Links in den Tab „Kurse“. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Running() {
    val E = useE()
    val p = pal
    val act = E.activeSections
    if (act.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label2("Laufende Abschnitte")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (sid in act) {
                val P = E.homePathFor(sid)
                Chip({ E.setCoursesPath(listOf(Route.Path(P.id), Route.Sec(sid))); E.setTab(Tab.COURSES) }) {
                    Dot(p.tint(pathTint(P.color)), 8)
                    Text(E.C.section(sid).name, style = ui(TS.CALLOUT, FontWeight.Medium, p.ink))
                }
            }
        }
    }
}

private sealed interface GRow {
    data object Start : GRow
    data object End : GRow
    data class Task(val bi: Int, val task: TodayTask) : GRow
    data class Merge(val bi: Int) : GRow
    /** Weitere offene Wiederholungen eines Branches, zusammengefasst */
    data class More(val bi: Int, val n: Int) : GRow
}

/** So viele offene Wiederholungen je Branch zeigt der Graph einzeln */
private const val MAX_REVIEWS = 3
private const val LW = 20f
private const val X0 = 10f

@Composable
private fun GitGraph(B: List<TodayBranch>) {
    val p = pal
    // Zeilenhöhe wächst mit der Schriftgröße
    val H = 62f * LocalDensity.current.fontScale
    val rows = mutableListOf<GRow>(GRow.Start)
    B.forEachIndexed { bi, b ->
        // Erledigtes und Lektionen einzeln, offene Wiederholungen nur die ersten paar
        val hidden = maxOf(0, b.tasks.count { it.review && !it.done } - MAX_REVIEWS)
        var shown = 0
        for (t in b.tasks) {
            if (t.review && !t.done) {
                shown++
                if (shown > MAX_REVIEWS) continue
                rows += GRow.Task(bi, t)
                if (shown == MAX_REVIEWS && hidden > 0) rows += GRow.More(bi, hidden)
            } else rows += GRow.Task(bi, t)
        }
        rows += GRow.Merge(bi)
    }
    rows += GRow.End
    val openTotal = B.sumOf { it.open }
    val allDone = B.isNotEmpty() && openTotal == 0
    val gw = X0 * 2 + B.size * LW + 6
    val firstOpen = rows.indexOfFirst { it is GRow.Task && !it.task.done && !it.task.locked }
    fun pc(b: TodayBranch) = p.tint(pathTint(b.path.color))

    Row {
        Canvas(Modifier.width(gw.dp).height((rows.size * H).dp)) {
            drawGraph(rows, B, allDone, firstOpen, p, H, ::pc)
        }
        Column(Modifier.weight(1f)) {
            rows.forEachIndexed { ri, r -> RowView(r, ri, B, openTotal, allDone, firstOpen, H, ::pc) }
        }
    }
}

private fun DrawScope.drawGraph(rows: List<GRow>, B: List<TodayBranch>, allDone: Boolean, firstOpen: Int, p: Pal, H: Float, pc: (TodayBranch) -> Color) {
    val u = density
    fun x(l: Int) = (X0 + l * LW) * u
    fun y(r: Int) = (r * H + H / 2) * u
    val sw = 2 * u
    fun dot(cx: Float, cy: Float, c: Color, fill: Boolean, r: Float = 4.5f, dash: Boolean = false) {
        drawCircle(if (fill) c else p.bg, r * u, Offset(cx, cy))
        drawCircle(c, r * u, Offset(cx, cy), style = Stroke(sw, pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(2 * u, 2 * u)) else null))
    }
    drawLine(p.line2, Offset(x(0), y(0)), Offset(x(0), y(rows.size - 1)), sw)
    B.forEachIndexed { bi, b ->
        val xb = x(bi + 1)
        val y0 = y(0)
        val ym = y(rows.indexOfFirst { it is GRow.Merge && it.bi == bi })
        val h = H * u
        val path = Path().apply {
            moveTo(x(0), y0)
            cubicTo(x(0), y0 + h * 0.45f, xb, y0 + h * 0.15f, xb, y0 + h * 0.6f)
            lineTo(xb, ym - h * 0.6f)
            cubicTo(xb, ym - h * 0.15f, x(0), ym - h * 0.45f, x(0), ym)
        }
        drawPath(path, pc(b).copy(alpha = if (b.done) 1f else 0.55f), style = Stroke(sw))
    }
    rows.forEachIndexed { ri, r ->
        val cy = y(ri)
        when (r) {
            GRow.Start -> dot(x(0), cy, p.ink, true, 5f)
            GRow.End -> dot(x(0), cy, p.ink, allDone, 5f, !allDone && B.isNotEmpty())
            is GRow.Merge -> if (B[r.bi].done) {
                dot(x(0), cy, p.ink, false, 6f); drawCircle(p.ink, 2.5f * u, Offset(x(0), cy))
            } else dot(x(0), cy, p.faint, false, 6f, true)
            is GRow.More -> {
                val c = pc(B[r.bi])
                for (k in -1..1) drawCircle(c, 1.5f * u, Offset(x(r.bi + 1), cy + k * 6 * u))
            }
            is GRow.Task -> {
                val c = pc(B[r.bi])
                val cx = x(r.bi + 1)
                if (ri == firstOpen) drawCircle(c.copy(alpha = 0.18f), 9 * u, Offset(cx, cy))
                if (r.task.locked) dot(cx, cy, p.faint, false, 4.5f, true) else dot(cx, cy, c, r.task.done)
            }
        }
    }
}

@Composable
private fun RowView(r: GRow, ri: Int, B: List<TodayBranch>, openTotal: Int, allDone: Boolean, firstOpen: Int, H: Float, pc: (TodayBranch) -> Color) {
    val E = useE()
    val p = pal
    fun ref(s: String, c: Color): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = c, background = c.copy(alpha = 0.1f), fontFamily = Mono, fontSize = TS.FOOTNOTE.mono.sp, fontWeight = FontWeight.SemiBold)) { append(" $s ") }
    }
    @Composable
    fun line(title: AnnotatedString, meta: String, status: (@Composable () -> Unit)? = null, dim: Boolean = false, titleMono: Boolean = false, onClick: (() -> Unit)? = null) {
        Row(
            Modifier.fillMaxWidth().height(H.dp).let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = if (titleMono) code(TS.CALLOUT, FontWeight.Medium) else ui(TS.BODY, FontWeight.Medium, lh = 1.25f),
                    color = if (dim) p.muted else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meta, style = ui(TS.FOOTNOTE, color = p.muted, lh = 1.25f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            status?.invoke()
        }
    }
    val check: @Composable () -> Unit = { Text("✓", style = ui(TS.CALLOUT, FontWeight.SemiBold, p.ok)) }
    fun chevron(c: Color): @Composable () -> Unit = { LineIcon(Icons.chevron, c, Modifier.size(20.dp), 2f) }
    fun describe(t: TodayTask): Pair<String, String> {
        val C = E.C
        if (t.review && t.atom != null) {
            val atom = C.atom(t.atom)
            return atom.title to "Wiederholung · ${C.section(atom.topic).name}"
        }
        val s = C.section(t.sec ?: "")
        val i = t.i ?: 0
        val L = s.lessons.getOrNull(i)
        val note = t.note?.sentenceCased()
        return (L?.t ?: "In Arbeit") to
            (if (t.locked) "Lektion ${i + 1} · ${note ?: ""}" else "Lektion ${i + 1} · ${s.name} · " + (note ?: "${L?.min ?: 0} min"))
    }
    when (r) {
        GRow.Start -> line(
            buildAnnotatedString { append(ref("main", p.ink)); append(" Tag ${E.day + 1}") },
            if (B.isEmpty()) "Nichts zu tun" else "${B.size} ${if (B.size > 1) "Branches" else "Branch"} · $openTotal offen",
        )
        GRow.End -> when {
            allDone -> line(AnnotatedString("Tag ${E.day + 1} abgeschlossen"),
                "Alles gemerged" + (if (E.state.lastStreakDay == E.day) " · Streak ${E.state.streak} Tage" else ""), check)
            B.isEmpty() -> {
                val n = E.nextDueIn
                line(AnnotatedString("Nichts fällig"), if (n != null) "Nächste Wiederholung in ${Fmt.days(n)}" else "Starte einen Abschnitt im Tab Kurse")
            }
            else -> line(AnnotatedString("HEAD"), "Noch $openTotal ${if (openTotal > 1) "Commits" else "Commit"} bis zum Merge", titleMono = true)
        }
        is GRow.Merge -> {
            val b = B[r.bi]
            line(buildAnnotatedString { append("merge "); append(ref(b.path.short.lowercase(), pc(b))); append(" → main") },
                if (b.done) "Zusammengeführt" else "Wartet auf ${b.open} ${if (b.open > 1) "Commits" else "Commit"}",
                if (b.done) check else null, dim = b.done, titleMono = true)
        }
        is GRow.More -> {
            val b = B[r.bi]
            line(AnnotatedString(if (r.n == 1) "1 weitere Wiederholung" else "${r.n} weitere Wiederholungen"),
                "Kommen alle mit „Wiederholen“ dran", chevron(p.muted), dim = true) {
                E.startSession(SessionKind.REVIEW, pathId = b.path.id)
            }
        }
        is GRow.Task -> {
            val b = B[r.bi]
            val c = pc(b)
            val t = r.task
            val (title, meta) = describe(t)
            if (t.done || t.locked) {
                line(AnnotatedString(title), meta,
                    if (t.done) (if (t.ok == false) ({ Text("✗", style = ui(TS.CALLOUT, FontWeight.SemiBold, p.bad)) }) else check) else null,
                    dim = true)
            } else {
                line(AnnotatedString(title), meta, chevron(if (ri == firstOpen) c else p.muted)) { E.startToday(t, b) }
            }
        }
    }
}
