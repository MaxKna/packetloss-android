package de.knappe.packetloss.ui

// Tab „Gedächtnis“: drei Kennzahlen, Aktivitätsraster, Konzepte je Abschnitt (eingeklappt), Erklärung hinter „Wie funktioniert das?“ (MemoryView.swift / Memory.tsx)

import androidx.compose.foundation.Canvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import de.knappe.packetloss.kernel.Fmt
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
    val p = pal
    val groups = E.C.sectionOrder.filter { E.state.courses[it] != null && E.C.atomsOf(it).isNotEmpty() }
    val due = E.dueAtoms().size
    val safe = E.mem.values.count { Engine.stage(it) >= 5 }
    var how by remember { mutableStateOf(false) }
    TabPage("memory") {
        H1("Gedächtnis")
        // Bei großer Schrift untereinander, damit „Wiederholung“ nicht mitten im Wort umbricht
        val stacked = LocalDensity.current.fontScale > 1.3f
        @Composable fun stats(m: Modifier) {
            Stat(due, "Fällig heute", m, if (due > 0) p.bad else p.ink)
            Stat(E.mem.size, "In Wiederholung", m)
            Stat(safe, "Sicher gelernt", m, if (safe > 0) p.ok else p.ink)
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { stats(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            stats(Modifier.weight(1f).fillMaxHeight())
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Label2("Aktivität", Modifier.weight(1f))
                Text("Letzte 12 Wochen", style = ui(TS.FOOTNOTE, color = p.muted))
            }
            Heatmap()
        }
        if (groups.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label2("Konzepte")
                for (sid in groups) SectionAtoms(sid)
            }
        }
        Column {
            Disclosure("Wie funktioniert das?", how, { how = !how }) {
                Text("Wie funktioniert das?", style = ui(TS.BODY, FontWeight.Medium, p.ink))
            }
            if (how) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ForgettingCurve()
                Legend()
                Text("Der Balken zeigt, wie sicher du ein Konzept gerade noch weißt. Fällt das unter 90 %, kommt es wieder dran. " +
                    "Jede richtige Antwort verlängert den Abstand etwa um das 2,5-Fache, von einem Tag bis zu sechs Monaten. " +
                    "Ab drei Wochen Abstand gilt ein Konzept als sicher gelernt.", style = ui(TS.CALLOUT, color = p.ink2))
            }
        }
        Note("Dein Fortschritt wird nur auf diesem Gerät gespeichert. Sichern kannst du ihn in den Einstellungen als Datei.")
    }
}

/** Zeile zum Auf- und Zuklappen, mindestens 48 dp hoch */
@Composable
fun Disclosure(label: String, open: Boolean, onToggle: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable RowScope.() -> Unit) {
    val p = pal
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClickLabel = if (open) "Zuklappen" else "Aufklappen", onClick = onToggle)
            .semantics(mergeDescendants = true) { stateDescription = if (open) "Aufgeklappt" else "Zugeklappt" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = content)
        trailing()
        LineIcon(if (open) Icons.chevronDown else Icons.chevron, p.muted, Modifier.size(20.dp), 2f)
    }
}

/** Große Zahl mit Beschriftung */
@Composable
private fun Stat(value: Int, label: String, modifier: Modifier, color: androidx.compose.ui.graphics.Color = pal.ink) {
    val p = pal
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.background(p.surface, shape).border(1.dp, p.line, shape).padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("$value", style = ui(TS.LARGE, FontWeight.SemiBold, color, lh = 1.2f))
        Text(label, style = ui(TS.FOOTNOTE, color = p.muted))
    }
}

@Composable
private fun DueBadge(text: String) {
    val p = pal
    Text(text, style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.bad), maxLines = 1,
        modifier = Modifier.background(p.badSoft, RoundedCornerShape(99.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
}

/** Konzepte eines Abschnitts, eingeklappt mit Anzahl und fälligen */
@Composable
private fun SectionAtoms(sid: String) {
    val E = useE()
    val p = pal
    var open by remember(sid) { mutableStateOf(false) }
    val atoms = E.C.atomsOf(sid)
    val due = atoms.count(E::isDue)
    val name = E.C.section(sid).name
    Column {
        Disclosure(name, open, { open = !open }, trailing = { if (due > 0) DueBadge("$due fällig") }) {
            Column(Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = ui(TS.BODY, FontWeight.Medium, p.ink))
                Text(if (atoms.size == 1) "1 Konzept" else "${atoms.size} Konzepte", style = ui(TS.FOOTNOTE, color = p.muted))
            }
        }
        if (open) Column(Modifier.padding(bottom = 4.dp)) { for (aid in atoms) AtomRow(aid) }
        Hairline()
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
                Text(label, style = ui(TS.FOOTNOTE, color = p.muted))
            }
        }
        item("Mit Wiederholung") { drawLine(p.accent, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx()) }
        item("Ohne") { drawLine(p.bad, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx()) }
        item("Schwelle 90 %") {
            drawLine(p.line2, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
        }
    }
}

/** Ein Konzept: Titel, Fälligkeit, Erinnerungsbalken. Antippen zeigt Stufe und Übungen. */
@Composable
private fun AtomRow(aid: String) {
    val E = useE()
    val p = pal
    val a = E.C.atom(aid)
    val m = E.mem[aid]
    if (m == null) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(a.title, style = ui(TS.BODY, color = p.muted), modifier = Modifier.weight(1f))
            Text("Noch nicht gelernt", style = ui(TS.FOOTNOTE, color = p.muted))
        }
        return
    }
    var details by remember(aid) { mutableStateOf(false) }
    val r = E.R(aid) ?: 0.0
    val dn = E.dueIn(aid)
    val pct = (r * 100).roundToInt()
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { details = !details }.padding(vertical = 12.dp)
            .clearAndSetSemantics {
                contentDescription = "${a.title}, ${if (dn <= 0) "fällig" else "fällig in ${Fmt.days(dn)}"}, Erinnerung $pct Prozent, " +
                    "Stufe ${Engine.stage(m)} von 6, ${m.reps} mal geübt"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(a.title, style = ui(TS.BODY, color = p.ink), modifier = Modifier.weight(1f))
            if (dn <= 0) DueBadge("Fällig") else Text(if (dn == 1) "in 1 Tag" else "in $dn Tagen", style = ui(TS.FOOTNOTE, color = p.muted), maxLines = 1)
        }
        RBar(r)
        if (details) Text("Erinnerung $pct % · Stufe ${Engine.stage(m)} von 6 · ${m.reps}× geübt", style = ui(TS.FOOTNOTE, color = p.muted))
    }
}

/** 12 Wochen × 7 Tage, Spalten = Wochen */
@Composable
private fun Heatmap() {
    val E = useE()
    val p = pal
    val on = E.state.streakHistory.toSet()
    val today = E.day
    // Kleine Kästchen statt seitenbreiter Fläche
    Column(
        Modifier.widthIn(max = (12 * 20 + 11 * 3).dp).fillMaxWidth().semantics { contentDescription = "Lerntage der letzten 12 Wochen: ${on.count { it > today - 84 }}" },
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
    val axis = diagram(11f, color = p.muted)
    Canvas(Modifier.fillMaxWidth().aspectRatio(320f / 150f).semantics { contentDescription = "Vergessenskurve mit und ohne Wiederholung über 30 Tage" }) {
        val W = 320f; val H = 150f; val L = 34f; val B = 18f; val T = 6f; val R = 6f
        val s = size.width / W
        fun px(d: Double) = (L + (d / 30).toFloat() * (W - L - R)) * s
        fun py(r: Double) = (T + (1 - r).toFloat() * (H - T - B)) * s
        val label = axis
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
