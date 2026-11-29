package de.knappe.packetloss.ui

// Tab „Gedächtnis“: Aktivitätsraster, Vergessenskurve, R/Stufe/Fälligkeit pro Atom (MemoryView.swift / Memory.tsx)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.Engine
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun MemoryView() {
    val E = useE()
    val groups = E.C.sectionOrder.filter { E.state.courses[it] != null && E.C.atomsOf(it).isNotEmpty() }
    TabPage("memory") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("${E.mem.size} konzepte in der wiederholung")
            H1("Gedächtnis")
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("aktivität · 12 wochen")
            Heatmap()
        }
        Panel {
            ForgettingCurve()
            Legend()
            Note("R ist die geschätzte Chance, dass du ein Konzept gerade noch weißt. Fällt R auf 90 %, kommt es wieder dran. Jede richtige Antwort verlängert den Abstand etwa um den Faktor 2,5. Die Stufen 1 bis 6 stehen für 1 Tag bis 6 Monate. Wer Stufe 6 besteht, hat das Konzept im Langzeitgedächtnis.")
        }
        for (sid in groups) {
            Column {
                Label2(E.C.section(sid).name.lowercase() + (if (sid == "bigo") " · lektion 01" else ""))
                for (aid in E.C.atomsOf(sid)) { AtomRow(aid); Hairline() }
            }
        }
        Note("Dein Fortschritt wird nur auf diesem Gerät gespeichert. Sichern kannst du ihn in den Einstellungen als Datei.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() {
    val p = pal
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun item(label: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Canvas(Modifier.width(14.dp).height(8.dp), onDraw = draw)
                Text(label, style = mono(11.5f, color = p.muted))
            }
        }
        item("mit wiederholung") { drawLine(p.accent, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx()) }
        item("ohne") { drawLine(p.bad, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx()) }
        item("schwelle 90%") {
            drawLine(p.line2, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
        }
    }
}

@Composable
private fun AtomRow(aid: String) {
    val E = useE()
    val p = pal
    val a = E.C.atom(aid)
    val m = E.mem[aid]
    if (m == null) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(a.title, style = sans(14.5f, FontWeight.Medium, p.muted), modifier = Modifier.weight(1f))
            Text("ungelernt", style = mono(12f, color = p.muted))
        }
        return
    }
    val r = E.R(aid) ?: 0.0
    val dn = E.dueIn(aid)
    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(a.title, style = sans(14.5f, FontWeight.Medium, p.ink), modifier = Modifier.weight(1f))
            Text(if (dn <= 0) "fällig" else "in $dn d", style = mono(12f, color = if (dn <= 0) p.bad else p.muted), maxLines = 1)
        }
        RBar(r)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val st = mono(11.5f, color = p.faint)
            Text("R ${(r * 100).roundToInt()}%", style = st)
            Text("stufe ${Engine.stage(m)}/6", style = st)
            Text("${m.reps}× geübt", style = st)
        }
    }
}

/** 12 Wochen × 7 Tage, Spalten = Wochen */
@Composable
private fun Heatmap() {
    val E = useE()
    val p = pal
    val on = E.state.streakHistory.toSet()
    val today = E.day
    Column(
        Modifier.fillMaxWidth().semantics { contentDescription = "Lerntage der letzten 12 Wochen: ${on.count { it > today - 84 }}" },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        for (row in 0 until 7) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (col in 0 until 12) {
                val d = today - 83 + col * 7 + row
                val hit = d in on
                val shape = RoundedCornerShape(2.dp)
                Box(
                    Modifier.weight(1f).aspectRatio(1f)
                        .let { if (d == today) it.border(1.dp, p.ink, RoundedCornerShape(3.dp)).padding(2.dp) else it }
                        .background(if (hit) p.ok else p.sunk, shape).border(1.dp, if (hit) p.ok else p.line, shape),
                )
            }
        }
    }
}

/** Vergessenskurve mit und ohne Wiederholung über 30 Tage */
@Composable
private fun ForgettingCurve() {
    val p = pal
    val tm = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().aspectRatio(320f / 150f).semantics { contentDescription = "Vergessenskurve mit und ohne Wiederholung über 30 Tage" }) {
        val W = 320f; val H = 150f; val L = 34f; val B = 18f; val T = 6f; val R = 6f
        val s = size.width / W
        fun px(d: Double) = (L + (d / 30).toFloat() * (W - L - R)) * s
        fun py(r: Double) = (T + (1 - r).toFloat() * (H - T - B)) * s
        val label = mono(10f, color = p.faint, lh = 1f)
        for (v in listOf(0.0, 0.5, 0.9, 1.0)) {
            drawLine(p.line, Offset(L * s, py(v)), Offset((W - R) * s, py(v)), 1f * s)
            val t = tm.measure("${(v * 100).roundToInt()}%", label)
            drawText(t, topLeft = Offset((L - 6) * s - t.size.width, py(v) - t.size.height / 2f))
        }
        for (v in listOf(0, 10, 20, 30)) {
            val t = tm.measure(if (v == 30) "30 d" else "$v", label)
            val x = px(v.toDouble())
            drawText(t, topLeft = Offset(if (v == 30) x - t.size.width else x - t.size.width / 2f, (H - 4) * s - t.size.height * 0.8f))
        }
        drawLine(p.line2, Offset(L * s, py(0.9)), Offset((W - R) * s, py(0.9)), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * s, 3 * s)))
        fun curve(a: Double, b: Double, sv: Double, off: Double): Path {
            val path = Path()
            var x = a
            var first = true
            while (x <= b + 1e-9) {
                val X = px(x); val Y = py(0.9.pow((x - off) / sv))
                if (first) path.moveTo(X, Y) else path.lineTo(X, Y)
                first = false
                x += 0.25
            }
            return path
        }
        drawPath(curve(0.0, 30.0, 2.0, 0.0), p.bad.copy(alpha = 0.7f), style = Stroke(1.5f * s))
        val rev = listOf(0.0, 2.0, 7.0, 18.0)
        val sv = listOf(2.0, 5.0, 12.5, 31.0)
        for (i in rev.indices) {
            val a = rev[i]
            val b = rev.getOrNull(i + 1) ?: 30.0
            drawPath(curve(a, b, sv[i], a), p.accent, style = Stroke(2f * s, join = StrokeJoin.Round))
        }
        for (d in listOf(2.0, 7.0, 18.0)) drawCircle(p.accent, 2.5f * s, Offset(px(d), py(1.0)))
    }
}
