package de.knappe.packetloss.ui

// Tab „Heute“: nur, was heute zu tun ist, als verzweigter Git-Graph (TodayView.swift / Today.tsx)

import androidx.compose.foundation.Canvas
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
    TabPage("today") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("heute · git log --graph")
            GitGraph()
        }
        Running()
        Text(if (E.device.demo) "Neu heute ${E.newToday} · demo" else "Neu heute ${E.newToday}/${E.device.budget}", style = mono(11.5f, color = p.muted))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(buildAnnotatedString {
                withStyle(SpanStyle(color = p.faint)) { append("demo · simulierter ") }
                withStyle(SpanStyle(color = p.muted, fontWeight = FontWeight.Medium)) { append("tag ${E.day + 1}") }
            }, style = mono(11.5f), modifier = Modifier.weight(1f))
            MonoLink("tag vorspulen →", { E.advanceDay() })
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label2("laufend")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (sid in act) {
                val P = E.homePathFor(sid)
                Chip({ E.setCoursesPath(listOf(Route.Path(P.id), Route.Sec(sid))); E.setTab(Tab.COURSES) }) {
                    Dot(p.tint(pathTint(P.color)))
                    Text("${E.C.section(sid).name} →", style = mono(12.5f, color = p.ink))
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
}

private const val H = 52f
private const val LW = 18f
private const val X0 = 10f

@Composable
private fun GitGraph() {
    val E = useE()
    val p = pal
    val B = E.todayPlan()
    val rows = mutableListOf<GRow>(GRow.Start)
    B.forEachIndexed { bi, b -> b.tasks.forEach { rows += GRow.Task(bi, it) }; rows += GRow.Merge(bi) }
    rows += GRow.End
    val openTotal = B.sumOf { it.open }
    val allDone = B.isNotEmpty() && openTotal == 0
    val gw = X0 * 2 + B.size * LW + 6
    val firstOpen = rows.indexOfFirst { it is GRow.Task && !it.task.done && !it.task.locked }
    fun pc(b: TodayBranch) = p.tint(pathTint(b.path.color))

    Row {
        Canvas(Modifier.width(gw.dp).height((rows.size * H).dp)) {
            drawGraph(rows, B, allDone, firstOpen, p, ::pc)
        }
        Column(Modifier.weight(1f)) {
            rows.forEachIndexed { ri, r -> RowView(r, ri, B, openTotal, allDone, firstOpen, ::pc) }
        }
    }
}

private fun DrawScope.drawGraph(rows: List<GRow>, B: List<TodayBranch>, allDone: Boolean, firstOpen: Int, p: Pal, pc: (TodayBranch) -> Color) {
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
private fun RowView(r: GRow, ri: Int, B: List<TodayBranch>, openTotal: Int, allDone: Boolean, firstOpen: Int, pc: (TodayBranch) -> Color) {
    val E = useE()
    val p = pal
    fun ref(s: String, c: Color): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = c, background = c.copy(alpha = 0.1f), fontFamily = Mono, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)) { append(" $s ") }
    }
    @Composable
    fun line(title: AnnotatedString, meta: String, status: AnnotatedString? = null, dim: Boolean = false, faint: Boolean = false, titleMono: Boolean = false, onClick: (() -> Unit)? = null) {
        Row(
            Modifier.fillMaxWidth().height(H.dp).let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(start = 2.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = if (titleMono) mono(13f, FontWeight.Medium) else sans(14.5f, FontWeight.Medium),
                    color = if (faint) p.faint else if (dim) p.muted else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meta, style = mono(11.5f, color = p.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (status != null) Text(status, style = mono(12f))
        }
    }
    val check = AnnotatedString("✓", SpanStyle(color = p.ok))
    fun describe(t: TodayTask): Pair<String, String> {
        val C = E.C
        if (t.review && t.atom != null) {
            val atom = C.atom(t.atom)
            return atom.title to "wiederholung · ${C.section(atom.topic).name.lowercase()} · ~20 s"
        }
        val s = C.section(t.sec ?: "")
        val L = s.lessons.getOrNull(t.i ?: 0)
        return "${Fmt.pad((t.i ?: 0) + 1)} · ${L?.t ?: "In Arbeit"}" to
            (if (t.locked || t.note != null) "lektion · ${t.note ?: ""}" else "lektion · ${s.name.lowercase()} · ${L?.min ?: 0} min")
    }
    when (r) {
        GRow.Start -> line(
            buildAnnotatedString { append(ref("main", p.ink)); append(" Tag ${E.day + 1}") },
            if (B.isEmpty()) "nichts zu tun" else "${B.size} branch${if (B.size > 1) "es" else ""} · $openTotal offen",
        )
        GRow.End -> when {
            allDone -> line(AnnotatedString("Tag ${E.day + 1} abgeschlossen"),
                "alles gemerged" + (if (E.state.lastStreakDay == E.day) " · streak ${E.state.streak} d" else ""), check)
            B.isEmpty() -> {
                val n = E.nextDueIn
                line(AnnotatedString("Nichts fällig"), if (n != null) "nächste wiederholung in ${Fmt.days(n)}" else "starte einen abschnitt im tab kurse")
            }
            else -> line(AnnotatedString("HEAD"), "noch $openTotal commit${if (openTotal > 1) "s" else ""} bis zum merge", titleMono = true)
        }
        is GRow.Merge -> {
            val b = B[r.bi]
            line(buildAnnotatedString { append("merge "); append(ref(b.path.short.lowercase(), pc(b))); append(" → main") },
                if (b.done) "zusammengeführt" else "wartet auf ${b.open} commit${if (b.open > 1) "s" else ""}",
                if (b.done) check else null, dim = b.done, titleMono = true)
        }
        is GRow.Task -> {
            val b = B[r.bi]
            val c = pc(b)
            val t = r.task
            val (title, meta) = describe(t)
            if (t.done || t.locked) {
                line(AnnotatedString(title), meta,
                    if (t.done) (if (t.ok == false) AnnotatedString("✗", SpanStyle(color = p.bad)) else check) else null,
                    dim = t.done, faint = t.locked)
            } else {
                line(AnnotatedString(title), meta, AnnotatedString(if (ri == firstOpen) "weiter →" else "→", SpanStyle(color = c))) {
                    if (!t.review) E.tryStartLesson(t.sec ?: "bigo", t.i)
                    else E.startSession(SessionKind.REVIEW, pathId = b.path.id)
                }
            }
        }
    }
}

