package de.knappe.packetloss.ui

// Interaktive Schritte aus 0.7: fill, bugline, stepper, gitgraph, sequence, estimate (spec-schritttypen-0.7). Werden nicht bewertet.

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.CodeText
import de.knappe.packetloss.kernel.Estimator
import de.knappe.packetloss.kernel.FillCode
import de.knappe.packetloss.kernel.FillSeg
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.GitGraph
import de.knappe.packetloss.kernel.GitLayout
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.pathTint
import kotlin.math.abs
import kotlin.math.max

/** Titel der Erklärung: selbst gelöst oder Lösung eingesetzt */
private fun SessionModel.explainTitle() = if (revealed) "Lösung gezeigt" else "✓ Richtig"

// MARK: Code-Darstellung

/** Code-Block mit Zeilennummern, waagerecht scrollbar, optional Sprach-Etikett oben rechts.
 *  [row] liefert je Zeile (0-basiert) Hintergrund und Bedienung, [line] den Inhalt. */
@Composable
private fun CodeLines(
    lang: String?,
    count: Int,
    row: @Composable (Int) -> Modifier = { Modifier },
    line: @Composable RowScope.(Int) -> Unit,
) {
    LocalTick.current // Zeilen lesen den Sitzungszustand
    val p = pal
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().background(p.codeBg, shape).border(1.dp, p.line, shape)) {
        if (!lang.isNullOrEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp)) {
                Box(Modifier.weight(1f))
                Text(lang, style = code(TS.FOOTNOTE, color = p.muted), modifier = Modifier.semantics { contentDescription = "Sprache $lang" })
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val minW = maxWidth
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                Column(Modifier.widthIn(min = minW).width(IntrinsicSize.Max).padding(vertical = if (lang.isNullOrEmpty()) 10.dp else 2.dp)
                    .padding(bottom = if (lang.isNullOrEmpty()) 0.dp else 8.dp)) {
                    for (i in 0 until count) {
                        Row(row(i).fillMaxWidth().heightIn(min = 30.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", style = code(TS.FOOTNOTE, color = p.muted), textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
                            Box(Modifier.width(12.dp))
                            line(i)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeText(s: String, color: Color = pal.ink, w: FontWeight = FontWeight.Normal) =
    Text(s, style = code(TS.CALLOUT, w, color, lh = 1.5f), softWrap = false, maxLines = 1)

/** Knopf „Lösung zeigen“ im Fuß, links neben dem Hauptknopf */
@Composable
internal fun RevealRow(S: SessionModel, main: @Composable RowScope.() -> Unit) {
    LocalTick.current
    if (S.canReveal) BtnRow {
        Btn("Lösung zeigen", { S.reveal() }, Modifier.weight(1f), s = BtnStyle.Outline)
        main()
    } else Row(Modifier.fillMaxWidth()) { main() }
}

// MARK: fill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FillView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val lines = FillCode.parse(step.code!!)
    val order = FillCode.ids(step.code)
    Header("Entdecken · Code-Lücke", step, color)
    Note(if (S.fillDone) "Alle Lücken stimmen." else "Tippe eine Kachel an, sie füllt die markierte Lücke, oder halte sie kurz und ziehe sie in eine Lücke. Gefüllte Lücke antippen wählt sie aus, nochmal antippen leert sie.")
    val drag = rememberDrag()

    @Composable
    fun TileFace(t: String, can: Boolean, modifier: Modifier = Modifier) {
        val shape = RoundedCornerShape(10.dp)
        Box(modifier.heightIn(min = 48.dp).background(p.surface, shape).border(1.dp, if (can) p.line2 else p.line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center) {
            Text(t, style = code(TS.BODY, FontWeight.Medium, if (can) p.ink else p.muted), softWrap = false)
        }
    }

    DragHost(drag) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CodeLines(step.lang, lines.size) { i ->
                for (seg in lines[i]) when (seg) {
                    is FillSeg.Text -> CodeText(seg.s)
                    is FillSeg.Blank -> BlankBox(S, seg.id, order.indexOf(seg.id) + 1, color, drag)
                }
            }
            if (!S.fillDone) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in step.tiles!!) {
                        val can = S.fillSel != null || !S.fillComplete
                        // Ziehen geht immer (überschreibt die Lücke), Tippen nur mit Ziel
                        TileFace(t, can || drag.item == "ft:$t", Modifier
                            .dragSource(drag, "ft:$t", enabled = true,
                                accept = { k -> (k as String).startsWith("fb:") },
                                onDrop = { k -> S.fillDrop(t, (k as String).removePrefix("fb:")) },
                                ghost = { TileFace(t, true) })
                            .clickable(enabled = can, role = Role.Button) { S.fillTile(t) }
                            .semantics { contentDescription = "Kachel $t" })
                    }
                }
            }
        }
    }
    val hints = step.blanks!!.filter { S.fillMarks[it.id] == false }
    if (S.fillDone) Explain(step.explain ?: "", S.explainTitle())
    else if (hints.isNotEmpty()) {
        val n = hints.size
        Hint((if (n == 1) "Eine Lücke stimmte nicht und wurde geleert." else "$n Lücken stimmten nicht und wurden geleert.") +
            hints.mapNotNull { b -> b.hint?.let { "\nLücke ${order.indexOf(b.id) + 1}: $it" } }.joinToString(""))
    }
    step.note?.let { Callout(it) }
}

@Composable
private fun BlankBox(S: SessionModel, id: String, n: Int, color: Color, drag: DragState) {
    LocalTick.current
    val p = pal
    val v = S.fillVals[id]
    val mark = S.fillMarks[id]
    val sel = S.fillSel == id && !S.fillDone
    val open = !S.fillDone && mark != true
    val over = open && drag.hover == "fb:$id"
    val target = open && drag.active
    val shape = RoundedCornerShape(5.dp)
    val (bg, border) = when {
        over -> color.copy(alpha = 0.22f) to color
        mark == true -> p.okSoft to p.ok
        mark == false -> p.badSoft to p.bad
        sel -> color.copy(alpha = 0.14f) to color
        target -> p.surface to color.copy(alpha = 0.55f)
        else -> p.surface to p.line2
    }
    val sym = when (mark) { true -> " ✓"; false -> " ✗"; null -> "" }
    Box(
        Modifier.padding(horizontal = 2.dp).widthIn(min = 40.dp)
            .then(if (open) Modifier.dropTarget(drag, "fb:$id") else Modifier)
            .background(bg, shape).border(if (sel || mark != null || target) 2.dp else 1.dp, border, shape)
            .clickable(enabled = open, role = Role.Button) { S.fillTapBlank(id) }
            .semantics {
                contentDescription = "Lücke $n: ${v ?: "leer"}"
                selected = sel
                stateDescription = when (mark) { true -> "richtig"; false -> "falsch"; null -> if (sel) "ausgewählt" else "" }
            }
            .padding(horizontal = 6.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        CodeText((v ?: "") + sym, when (mark) { true -> p.ok; false -> p.bad; null -> p.ink }, FontWeight.Medium)
    }
}

// MARK: bugline

@Composable
fun BuglineView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val lines = CodeText.lines(step.code!!)
    val answer = step.answerLine!!
    Header("Entdecken · Fehler finden", step, color)
    Note(if (S.bugDone) "Gefunden." else "Tippe die fehlerhafte Zeile an und prüfe.")
    CodeLines(step.lang, lines.size, row = { i ->
        val n = i + 1
        val right = S.bugDone && n == answer
        val wrong = n in S.bugWrong
        val sel = S.bugSel == n && !S.bugDone
        val bg = when { right -> p.okSoft; wrong -> p.badSoft; sel -> color.copy(alpha = 0.14f); else -> Color.Transparent }
        Modifier.background(bg).clickable(enabled = !S.bugDone, role = Role.Button) { S.bugTap(n) }
            .semantics {
                contentDescription = "Zeile $n: ${lines[i].trim()}"
                selected = sel
                stateDescription = when { right -> "fehlerhafte Zeile, gefunden"; wrong -> "in Ordnung"; sel -> "ausgewählt"; else -> "" }
            }
    }) { i ->
        val n = i + 1
        val right = S.bugDone && n == answer
        val wrong = n in S.bugWrong
        CodeText(lines[i], when { right -> p.ok; wrong -> p.bad; else -> p.ink })
        if (right) CodeText("  ✓", p.ok, FontWeight.SemiBold)
        else if (wrong) CodeText("  ✗", p.bad, FontWeight.SemiBold)
        else if (S.bugSel == n) CodeText("  ◀", color)
    }
    if (S.bugDone) {
        step.fix?.let { fix ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("So stimmt es:", style = ui(TS.CALLOUT, FontWeight.SemiBold, p.ink2))
                CodeLines(null, 1) { CodeText(fix) }
            }
        }
        Explain(step.explain ?: "", S.explainTitle())
    } else S.bugHint(step)?.let { Hint("Zeile ${S.bugLast}: $it") }
    step.note?.let { Callout(it) }
}

// MARK: stepper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StepperView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val frames = step.frames!!
    val f = S.stepFrame
    val frame = frames[f]
    val ask = frame.ask
    Header("Entdecken · Schritt für Schritt", step, color)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ask != null && f !in S.stepAnswered) "Frage" else "Geh den Code durch", style = ui(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
        Text("Schritt ${f + 1}/${frames.size}", style = ui(TS.FOOTNOTE, color = p.muted))
    }
    step.code?.let { code ->
        val lines = CodeText.lines(code)
        CodeLines(step.lang, lines.size, row = { i ->
            val cur = frame.line == i + 1
            Modifier.background(if (cur) color.copy(alpha = 0.16f) else Color.Transparent)
                .semantics { if (cur) stateDescription = "aktuelle Zeile" }
        }) { i ->
            val cur = frame.line == i + 1
            CodeText(lines[i], if (cur) p.ink else p.ink2, if (cur) FontWeight.SemiBold else FontWeight.Normal)
            if (cur) CodeText("  ◀", color)
        }
    }
    val hasStack = frames.any { it.stack != null }
    val shape = RoundedCornerShape(12.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f).background(p.surface, shape).border(1.dp, p.line, shape).padding(horizontal = 14.dp, vertical = 4.dp)) {
            step.vars!!.forEachIndexed { k, v ->
                val shown = S.stepValue(step, f, v)
                val prev = frames.getOrNull(f - 1)?.values?.get(v)
                val changed = f > 0 && prev != frame.values[v] && shown != "?"
                val asked = shown == "?"
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {
                    stateDescription = if (asked) "gesucht" else if (changed) "geändert" else ""
                }, verticalAlignment = Alignment.CenterVertically) {
                    Text(v, style = code(TS.CALLOUT, color = p.muted), modifier = Modifier.weight(1f))
                    val bg = when { asked -> color.copy(alpha = 0.14f); changed -> p.warnSoft; else -> Color.Transparent }
                    Text((if (changed) "● " else "") + shown, style = code(TS.BODY, if (changed || asked) FontWeight.SemiBold else FontWeight.Medium,
                        if (asked) color else if (changed) p.warn else p.ink),
                        modifier = Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                if (k < step.vars.size - 1) Hairline()
            }
        }
        if (hasStack) {
            Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 96.dp).background(p.sunk, shape).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Stapel", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
                val st = frame.stack.orEmpty()
                if (st.isEmpty()) Text("leer", style = ui(TS.FOOTNOTE, color = p.muted))
                st.asReversed().forEachIndexed { k, s ->
                    Text(s, style = code(TS.FOOTNOTE, if (k == 0) FontWeight.SemiBold else FontWeight.Normal, p.ink), softWrap = false,
                        modifier = Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(5.dp))
                            .border(1.dp, if (k == 0) color else p.line, RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 4.dp)
                            .semantics { if (k == 0) stateDescription = "oben" })
                }
            }
        }
    }
    frame.text?.let { InfoPanel { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) } }
    if (ask != null) {
        val answered = f in S.stepAnswered
        Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Welchen Wert hat ${ask.variable} jetzt?", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in ask.options) {
                    val wrong = o in S.stepWrong
                    val right = answered && o == ask.answer
                    val pill = RoundedCornerShape(99.dp)
                    val (bg, border) = when { right -> p.okSoft to p.ok; wrong -> p.badSoft to p.bad; else -> p.surface to p.line2 }
                    Box(
                        Modifier.heightIn(min = 48.dp).background(bg, pill).border(if (right || wrong) 2.dp else 1.dp, border, pill)
                            .clickable(enabled = !answered && !wrong, role = Role.Button) { S.stepPick(o) }
                            .semantics { contentDescription = "${ask.variable} = $o"; stateDescription = if (right) "richtig" else if (wrong) "falsch" else "" }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(o + (if (right) " ✓" else if (wrong) " ✗" else ""), style = code(TS.BODY, FontWeight.Medium, if (right) p.ok else if (wrong) p.bad else p.ink))
                    }
                }
            }
            when {
                answered -> {
                    Text(if (f in S.stepRevealed) "Lösung: ${ask.variable} = ${ask.answer}" else "✓ Richtig", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
                    ask.why?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
                }
                S.stepWrong.isNotEmpty() -> Text("Noch nicht – rechne die Zeile nach.", style = ui(TS.BODY, color = p.bad))
            }
            if (S.canReveal) Btn("Lösung zeigen", { S.reveal() }, s = BtnStyle.Outline, small = true, full = false)
        }
    }
    if (S.stepDone(step)) Explain(step.explain ?: "")
    step.note?.let { Callout(it) }
}

// MARK: gitgraph

/** Farbe je Spur: erste in der Pfadfarbe, weitere aus den übrigen Pfadfarben */
@Composable
private fun laneColor(i: Int, color: Color): Color {
    if (i == 0) return color
    val rest = listOf("web", "db", "sys", "tools", "arch", "net")
    return pal.tint(pathTint(rest[(i - 1) % rest.size]))
}

/** Git-Graph auf Canvas: x = Position in commits, y = Spur; Branch-Etiketten als Pillen über dem Commit */
@Composable
fun GitGraphCanvas(g: GitGraph, color: Color, small: Boolean = false) {
    val p = pal
    val tm = rememberTextMeasurer()
    val d = LocalDensity.current
    val k = if (small) 0.78f else 1f
    val lanes = GitLayout.lanes(g)
    val laneCols = lanes.indices.map { laneColor(it, color) }
    val labels = GitLayout.labels(g)
    // Feste Geometrie: Beschriftungen wachsen nicht mit der Schriftgröße
    val laneLabelStyle = diagram(11f * k, color = p.muted)
    val idStyle = diagram(12f * k, FontWeight.SemiBold, p.ink)
    val msgStyle = diagram(10f * k, color = p.muted)
    val pillStyle = diagram(10.5f * k, FontWeight.Medium, p.ink)
    val headPillStyle = diagram(10.5f * k, FontWeight.SemiBold, p.surface)
    with(d) {
        val labelW = lanes.maxOf { tm.measure(it, laneLabelStyle).size.width }.toFloat() + 14.dp.toPx()
        val colW = 54.dp.toPx() * k
        val r = 12.dp.toPx() * k
        val pillH = 17.dp.toPx() * k
        val pillGap = 3.dp.toPx()
        val msgH = 14.dp.toPx() * k
        val pad = 8.dp.toPx()
        val refRows = lanes.map { l -> g.commits.filter { it.lane == l }.maxOf { labels[it.id]?.size ?: 0 } }
        val hasMsg = lanes.map { l -> g.commits.any { it.lane == l && it.msg != null } }
        val laneH = lanes.indices.map { pad + refRows[it] * (pillH + pillGap) + 2 * r + (if (hasMsg[it]) msgH else 0f) + pad }
        val laneTop = laneH.runningFold(0f) { a, b -> a + b }
        // Pillen können breiter als eine Spalte sein: rechts Platz lassen
        val lastPill = g.commits.lastOrNull()?.let { c -> labels[c.id]?.maxOf { tm.measure(it.first, pillStyle).size.width.toFloat() } } ?: 0f
        val w = labelW + g.commits.size * colW + max(0f, lastPill / 2 + 8.dp.toPx() - colW / 2)
        val h = laneTop.last()
        val cx = g.commits.withIndex().associate { (i, c) -> c.id to labelW + colW * (i + 0.5f) }
        val cy = g.commits.associate { c -> val li = lanes.indexOf(c.lane); c.id to laneTop[li] + pad + refRows[li] * (pillH + pillGap) + r }
        val headCommit = GitLayout.headBranch(g)?.let { g.refs[it] } ?: g.head
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Canvas(Modifier.size(w.toDp(), h.toDp()).semantics { contentDescription = GitLayout.describe(g) }) {
                lanes.forEachIndexed { li, l ->
                    if (li > 0) drawLine(p.line, Offset(0f, laneTop[li]), Offset(size.width, laneTop[li]), 1.dp.toPx())
                    val t = tm.measure(l, laneLabelStyle)
                    val y = laneTop[li] + pad + refRows[li] * (pillH + pillGap) + r - t.size.height / 2f
                    drawText(t, topLeft = Offset(0f, y))
                }
                // Kanten zum Elter, zwischen Spuren als Kurve
                for (c in g.commits) for (par in c.parents) {
                    val a = Offset(cx[par]!!, cy[par]!!)
                    val b = Offset(cx[c.id]!!, cy[c.id]!!)
                    // Abzweig in der Farbe der neuen Spur, Merge-Kante in der Farbe der hereinkommenden
                    val lane = if (c.parents.size == 2 && par == c.parents[1]) g.commits.first { it.id == par }.lane else c.lane
                    val col = laneCols[lanes.indexOf(lane)]
                    if (a.y == b.y) drawLine(col, a, b, 2.dp.toPx())
                    else {
                        val mid = (a.x + b.x) / 2
                        val path = Path().apply { moveTo(a.x, a.y); cubicTo(mid, a.y, mid, b.y, b.x, b.y) }
                        drawPath(path, col, style = Stroke(2.dp.toPx()))
                    }
                }
                for (c in g.commits) {
                    val o = Offset(cx[c.id]!!, cy[c.id]!!)
                    val col = laneCols[lanes.indexOf(c.lane)]
                    drawCircle(p.surface, r, o)
                    drawCircle(col, r, o, style = Stroke(if (c.id == headCommit) 3.dp.toPx() else 2.dp.toPx()))
                    val t = tm.measure(c.id, idStyle)
                    drawText(t, topLeft = Offset(o.x - t.size.width / 2f, o.y - t.size.height / 2f))
                    c.msg?.let { m ->
                        val mt = tm.measure(m, msgStyle)
                        drawText(mt, topLeft = Offset(o.x - mt.size.width / 2f, o.y + r + 2.dp.toPx()))
                    }
                    labels[c.id]?.forEachIndexed { j, (text, head) ->
                        val pt = tm.measure(text, if (head) headPillStyle else pillStyle)
                        val pw = pt.size.width + 10.dp.toPx()
                        val top = o.y - r - (j + 1) * (pillH + pillGap)
                        val left = (o.x - pw / 2).coerceAtLeast(labelW - 6.dp.toPx())
                        if (head) drawRoundRect(color, Offset(left, top), Size(pw, pillH), CornerRadius(pillH / 2))
                        else {
                            drawRoundRect(p.surface, Offset(left, top), Size(pw, pillH), CornerRadius(pillH / 2))
                            drawRoundRect(col, Offset(left, top), Size(pw, pillH), CornerRadius(pillH / 2), style = Stroke(1.dp.toPx()))
                        }
                        drawText(pt, topLeft = Offset(left + 5.dp.toPx(), top + (pillH - pt.size.height) / 2))
                    }
                }
            }
        }
    }
}

@Composable
private fun Commands(cmds: List<String>) {
    val p = pal
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.fillMaxWidth().background(p.codeBg, shape).border(1.dp, p.line, shape).horizontalScroll(rememberScrollState())) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            for (c in cmds) Text("$ $c", style = code(TS.CALLOUT, FontWeight.Medium, p.ink, lh = 1.6f), softWrap = false)
        }
    }
}

@Composable
fun GitView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    Header("Entdecken · Git-Graph", step, color)
    val opts = step.options
    if (opts == null) {
        Text(if (S.gitDone) "Nachher" else "Vorher", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
        Crossfade(S.gitDone, animationSpec = tween(350), label = "gitgraph") { done ->
            GitGraphCanvas(if (done) step.after!! else step.before!!, color)
        }
        Commands(step.commands!!)
        if (S.gitDone) Explain(step.explain ?: "", "✓ Ausgeführt")
        else Note("Tippe auf „Ausführen“ und sieh, was der Befehl am Graphen ändert.")
        step.note?.let { Callout(it) }
        return
    }
    Text("Vorher", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
    GitGraphCanvas(step.before!!, color)
    Commands(step.commands!!)
    Note(if (S.gitDone) "Richtig vorhergesagt." else "Wie sieht der Graph danach aus? Wähle eine Karte.")
    S.gitOrder.mapNotNull { id -> opts.firstOrNull { it.id == id } }.forEachIndexed { i, o ->
        val sel = S.gitPick == o.id
        val wrong = o.id in S.gitWrong
        val right = S.gitDone && o.id == step.answerId
        val shape = RoundedCornerShape(12.dp)
        val (bg, border) = when { right -> p.okSoft to p.ok; wrong -> p.badSoft to p.bad; sel -> p.surface to color; else -> p.surface to p.line2 }
        Column(
            Modifier.fillMaxWidth().background(bg, shape).border(if (sel || right || wrong) 2.dp else 1.dp, border, shape)
                .clickable(enabled = !S.gitDone && !wrong, role = Role.Button) { S.gitSelect(o.id) }
                .semantics {
                    selected = sel
                    stateDescription = when { right -> "richtig"; wrong -> "falsch"; sel -> "ausgewählt"; else -> "" }
                }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Option ${i + 1}" + (if (right) " ✓" else if (wrong) " ✗" else ""),
                style = ui(TS.FOOTNOTE, FontWeight.SemiBold, if (right) p.ok else if (wrong) p.bad else if (sel) color else p.muted))
            GitGraphCanvas(o.graph, color, small = true)
            if (wrong) o.why?.let { Text(inline(it), style = ui(TS.BODY, color = p.bad)) }
        }
    }
    if (S.gitDone) Explain(step.explain ?: "", S.explainTitle())
    step.note?.let { Callout(it) }
}

// MARK: sequence

/** Waagerechter Pfeil von [x1] nach [x2] mit Spitze */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.arrow(x1: Float, x2: Float, y: Float, col: Color) {
    val head = 7.dp.toPx()
    val dir = if (x2 > x1) 1f else -1f
    drawLine(col, Offset(x1, y), Offset(x2 - dir * 2.dp.toPx(), y), 2.dp.toPx())
    val path = Path().apply {
        moveTo(x2, y); lineTo(x2 - dir * head, y - head * 0.6f); lineTo(x2 - dir * head, y + head * 0.6f); close()
    }
    drawPath(path, col)
}

@Composable
fun SequenceView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val actors = step.actors!!
    val msgs = step.messages!!.associateBy { it.id }
    val fixed = step.fixed.orEmpty().toSet()
    val idx = actors.withIndex().associate { (i, a) -> a.id to i }
    fun label(id: String) = actors.firstOrNull { it.id == id }?.label ?: id
    Header("Entdecken · Ablaufdiagramm", step, color)
    Note(if (S.seqDone) "Die Reihenfolge stimmt." else "Tippe die Nachrichten der Reihe nach an, oder halte eine kurz und ziehe sie auf einen Platz. Eine gelegte Nachricht antippen nimmt sie zurück.")
    val slots = S.seqSlots(step)
    val shape = RoundedCornerShape(12.dp)
    val drag = rememberDrag()
    val dragged = (drag.item as? String)?.substringAfter(':')
    val fromDiagram = (drag.item as? String)?.startsWith("ss:") == true

    @Composable
    fun MsgCard(id: String, modifier: Modifier = Modifier) {
        val m = msgs[id]!!
        val sh = RoundedCornerShape(10.dp)
        Column(
            modifier.fillMaxWidth().heightIn(min = 48.dp).background(p.surface, sh).border(1.dp, p.line2, sh).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(m.text, style = ui(TS.BODY, color = p.ink))
            Text("${label(m.from)} → ${label(m.to)}", style = ui(TS.FOOTNOTE, color = p.muted))
        }
    }

    /** Ziele, die eine gezogene Nachricht annimmt: freie oder belegte, nicht feste Plätze außer dem eigenen, Vorrat nur für gelegte */
    fun accepts(id: String, k: Any): Boolean {
        val key = k as String
        if (key == "seqpool") return id in S.seqPlaced
        val i = key.removePrefix("slot:").toIntOrNull() ?: return false
        val there = slots.getOrNull(i)
        return there != id && there !in fixed
    }

    DragHost(drag) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line, shape).padding(vertical = 10.dp)) {
                val wDp = maxWidth
                val n = actors.size
                fun xDp(i: Int): Dp = wDp * ((i + 0.5f) / n)
                Column {
                    Row(Modifier.fillMaxWidth()) {
                        for (a in actors) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(a.label, style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.ink), textAlign = TextAlign.Center, maxLines = 2,
                                modifier = Modifier.padding(horizontal = 4.dp).background(p.sunk, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }
                    slots.forEachIndexed { i, id ->
                        val m = id?.let { msgs[it] }
                        val isFixed = id != null && id in fixed
                        val col = when { S.seqDone -> p.ok; isFixed -> p.muted; else -> color }
                        val removable = m != null && !isFixed && !S.seqDone
                        val open = !isFixed && !S.seqDone
                        val over = drag.hover == "slot:$i"
                        val target = open && dragged != null && dragged != id
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp)
                                .then(if (open) Modifier.dropTarget(drag, "slot:$i") else Modifier)
                                .background(if (over) color.copy(alpha = 0.16f) else if (target) color.copy(alpha = 0.06f) else Color.Transparent)
                                .dragSource(drag, "ss:${id ?: ""}", enabled = removable,
                                    accept = { k -> accepts(id!!, k) },
                                    onDrop = { k -> S.seqDrop(id!!, (k as String).removePrefix("slot:").toIntOrNull()) },
                                    ghost = { MsgCard(id!!) })
                                .clickable(enabled = removable, role = Role.Button) { S.seqRemove(id!!) }
                                .semantics(mergeDescendants = true) {
                                    contentDescription = if (m == null) "Platz ${i + 1}: frei"
                                    else "Nachricht ${i + 1}: ${m.text}, ${label(m.from)} an ${label(m.to)}" + if (isFixed) ", fest" else ""
                                    if (S.seqDone) stateDescription = "richtig"
                                },
                        ) {
                            Canvas(Modifier.matchParentSize()) {
                                val xs = (0 until n).map { (it + 0.5f) / n * size.width }
                                for (x in xs) drawLine(p.line2, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                                val y = size.height - 10.dp.toPx()
                                if (m == null) {
                                    drawLine(if (over) color else p.line2, Offset(xs.first(), y), Offset(xs.last(), y), 1.5.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                                } else arrow(xs[idx[m.from]!!], xs[idx[m.to]!!], y, col)
                            }
                            Text(if (S.seqDone) "✓" else "${i + 1}", style = code(TS.FOOTNOTE, FontWeight.SemiBold, if (S.seqDone) p.ok else p.muted),
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                            if (m != null) {
                                val a = xDp(idx[m.from]!!)
                                val b = xDp(idx[m.to]!!)
                                val span = max(abs((a - b).value), 170f).dp.coerceAtMost(wDp - 24.dp)
                                val left = (((a + b) / 2) - span / 2).coerceIn(20.dp, max(20f, (wDp - span).value).dp)
                                Text(m.text, style = ui(TS.FOOTNOTE, FontWeight.Medium, if (isFixed) p.muted else p.ink, lh = 1.25f), textAlign = TextAlign.Center,
                                    modifier = Modifier.offset(x = left).width(span).padding(top = 4.dp, bottom = 16.dp))
                            }
                        }
                    }
                }
            }
            // Vorrat ist auch Ablageziel; beim Ziehen aus dem Diagramm erscheint er auch leer
            if (!S.seqDone && (S.seqRest.isNotEmpty() || fromDiagram)) {
                val over = drag.hover == "seqpool"
                val sh = RoundedCornerShape(12.dp)
                Column(
                    Modifier.fillMaxWidth().dropTarget(drag, "seqpool")
                        .then(if (fromDiagram) Modifier.background(if (over) color.copy(alpha = 0.14f) else p.bg, sh)
                            .border(2.dp, if (over) color else color.copy(alpha = 0.55f), sh).padding(8.dp) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Vorrat", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
                    if (S.seqRest.isEmpty()) Text("Hier ablegen", style = ui(TS.FOOTNOTE, color = p.muted))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (id in S.seqRest) {
                            val m = msgs[id]!!
                            MsgCard(id, Modifier
                                .dragSource(drag, "sp:$id", enabled = true,
                                    accept = { k -> accepts(id, k) },
                                    onDrop = { k -> S.seqDrop(id, (k as String).removePrefix("slot:").toIntOrNull()) },
                                    ghost = { MsgCard(id) })
                                .clickable(role = Role.Button) { S.seqPlace(id) }
                                .semantics(mergeDescendants = true) { contentDescription = "${m.text}, ${label(m.from)} an ${label(m.to)}" })
                        }
                    }
                }
            }
        }
    }
    val good = S.seqGood
    if (S.seqDone) Explain(step.explain ?: "", S.explainTitle())
    else if (good != null) Hint(if (good == 0) "Schon die erste stimmt nicht." else "Bis Nachricht $good stimmt es.")
    step.note?.let { Callout(it) }
}

// MARK: estimate

@Composable
fun EstimateView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val dec = Estimator.decimals(step)
    fun fmt(v: Double) = Fmt.num(v, dec) + (step.unit?.let { " $it" } ?: "")
    Header("Entdecken · Schätzen", step, color)
    step.prompt?.let {
        Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Frage", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color))
            Text(it, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
        }
    }
    val v = S.estValue
    Text(fmt(v), style = mono(30f, FontWeight.Medium, if (S.estDone) p.ok else p.ink, lh = 1.2f),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Schätzung ${fmt(v)}" }, textAlign = TextAlign.Center)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallBtn("−", "kleiner", !S.estDone && v > step.min!!) { S.estNudge(-1) }
        Slider(
            value = Estimator.toT(step, v).toFloat(), onValueChange = { S.estSlide(it.toDouble()) }, enabled = !S.estDone,
            modifier = Modifier.weight(1f).semantics { contentDescription = "Schätzwert" },
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = p.line2),
        )
        SmallBtn("+", "größer", !S.estDone && v < step.max!!) { S.estNudge(1) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 56.dp)) {
        Text(Fmt.num(step.min!!, dec), style = code(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
        Text((if (Estimator.isLog(step)) "log · " else "") + Fmt.num(step.max!!, dec), style = code(TS.FOOTNOTE, color = p.muted))
    }
    when {
        S.estDone -> {
            Text("Genau: ${fmt(step.answerNum!!)}", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
            Explain(step.explain ?: "", S.explainTitle())
        }
        S.estVerdict == 1 -> Hint("↓ Zu hoch")
        S.estVerdict == -1 -> Hint("↑ Zu niedrig")
    }
    step.note?.let { Callout(it) }
}
