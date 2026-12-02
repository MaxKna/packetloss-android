package de.knappe.packetloss.ui

// Interaktive Schritte aus 0.8: buckets, terminal, packet, sim (spec-schritttypen-0.8). Werden nicht bewertet.

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.PacketLayout
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.SimFmt
import kotlin.math.roundToInt

/** Titel der Erklärung: selbst gelöst oder Lösung eingesetzt */
private fun SessionModel.explainTitle08() = if (revealed) "Lösung gezeigt" else "✓ Richtig"

// Terminal: immer dunkel, auch im hellen Erscheinungsbild
private val TermBg = Color(0xFF0F1115)
private val TermLine = Color(0xFF2B2F36)
private val TermInk = Color(0xFFE7E9EE)
private val TermMuted = Color(0xFF8C93A1)
private val TermPrompt = Color(0xFF4BBE7E)
private val TermBad = Color(0xFFF0676E)

// MARK: buckets

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BucketsView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val items = step.items!!.associateBy { it.id!! }
    val buckets = step.buckets!!
    Header("Entdecken · Kategorien", step, color)
    Note(when {
        S.bkDone -> "Alles richtig einsortiert."
        S.bkSel != null -> "Jetzt die passende Kategorie antippen."
        else -> "Tippe eine Kachel an, dann die passende Kategorie, oder halte sie kurz und ziehe sie hinein. Eine einsortierte Kachel antippen legt sie zurück."
    })
    val drag = rememberDrag()
    val dragged = (drag.item as? String)?.removePrefix("bk:")

    @Composable
    fun ChipFace(id: String, modifier: Modifier = Modifier) {
        val text = items[id]?.text ?: id
        val locked = id in S.bkLocked
        val wrong = id in S.bkWrong
        val sel = S.bkSel == id
        val shape = RoundedCornerShape(8.dp)
        val (bg, border) = when {
            locked -> p.okSoft to p.ok
            wrong -> p.badSoft to p.bad
            sel -> color.copy(alpha = 0.14f) to color
            else -> p.surface to p.line2
        }
        val sym = when { locked -> "✓ "; wrong -> "✗ "; else -> "" }
        Box(modifier.heightIn(min = 48.dp).background(bg, shape).border(if (sel || locked || wrong) 2.dp else 1.dp, border, shape).padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart) {
            Text(sym + text, style = ui(TS.BODY, FontWeight.Medium, when { locked -> p.ok; wrong -> p.bad; else -> p.ink }))
        }
    }

    @Composable
    fun Chip(id: String, inBucket: Boolean, modifier: Modifier = Modifier) {
        val text = items[id]?.text ?: id
        val locked = id in S.bkLocked
        val wrong = id in S.bkWrong
        val sel = S.bkSel == id
        val home = S.bkPlace[id]
        ChipFace(id, modifier
            .dragSource(drag, "bk:$id", enabled = !S.bkDone && !locked,
                accept = { t -> if (t == "bkpool") home != null else t != "bucket:$home" },
                onDrop = { t -> S.bkDrop(id, (t as String).takeIf { it != "bkpool" }?.removePrefix("bucket:")) },
                ghost = { ChipFace(id) })
            .clickable(enabled = !S.bkDone && !locked, role = Role.Button) { S.bkTapItem(id) }
            .semantics {
                contentDescription = "Kachel $text"
                selected = sel
                stateDescription = when { locked -> "richtig einsortiert"; wrong -> "falsch, gehört woanders hin"; sel -> "ausgewählt"; inBucket -> "einsortiert"; else -> "" }
            })
    }

    @Composable
    fun BucketBox(b: de.knappe.packetloss.kernel.Bucket, modifier: Modifier) {
        val shape = RoundedCornerShape(12.dp)
        val tap = S.bkSel != null && !S.bkDone
        val over = drag.hover == "bucket:${b.id}"
        val target = tap || (dragged != null && S.bkPlace[dragged] != b.id)
        val inside = S.bkIn(b.id)
        Column(
            modifier.heightIn(min = 96.dp).dropTarget(drag, "bucket:${b.id}")
                .background(if (over) color.copy(alpha = 0.14f) else p.sunk, shape)
                .border(if (target || over) 2.dp else 1.dp, if (over) color else if (target) color.copy(alpha = 0.55f) else p.line, shape)
                .clickable(enabled = tap, role = Role.Button) { S.bkTapBucket(b.id) }
                .semantics { contentDescription = "Kategorie ${b.label}, ${inside.size} einsortiert" }
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(b.label, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            for (id in inside) Chip(id, inBucket = true, modifier = Modifier.fillMaxWidth())
            if (inside.isEmpty()) Text(if (target) "Hier ablegen" else "Leer", style = ui(TS.FOOTNOTE, color = p.muted))
        }
    }

    DragHost(drag) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // zwei Spalten passen immer; drei oder vier nur, wenn jede mindestens 150 dp breit wird
                val cols = buckets.size == 2 || maxWidth >= (150 * buckets.size).dp
                if (cols) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (b in buckets) BucketBox(b, Modifier.weight(1f).fillMaxHeight())
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (b in buckets) BucketBox(b, Modifier.fillMaxWidth())
                }
            }
            val pool = S.bkPool
            // Vorrat ist auch Ablageziel; beim Ziehen aus einem Eimer erscheint er auch leer
            val fromBucket = dragged != null && dragged in S.bkPlace
            if (!S.bkDone && (pool.isNotEmpty() || fromBucket)) {
                val over = drag.hover == "bkpool"
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.fillMaxWidth().dropTarget(drag, "bkpool")
                        .then(if (fromBucket) Modifier.background(if (over) color.copy(alpha = 0.14f) else p.bg, shape)
                            .border(2.dp, if (over) color else color.copy(alpha = 0.55f), shape).padding(8.dp) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Vorrat", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
                    if (pool.isEmpty()) Text("Hier ablegen", style = ui(TS.FOOTNOTE, color = p.muted))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (id in pool) Chip(id, inBucket = false)
                    }
                }
            }
        }
    }
    when {
        S.bkDone -> {
            if (S.revealed) {
                val whys = step.items.filter { it.why != null }
                if (whys.isNotEmpty()) InfoPanel {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (it in whys) {
                            val b = buckets.firstOrNull { b -> b.id == it.bucket }?.label ?: ""
                            Text(inline("${it.text} → $b: ${it.why}"), style = ui(TS.BODY, color = p.ink2))
                        }
                    }
                }
            }
            Explain(step.explain ?: "", S.explainTitle08())
        }
        S.bkWrong.isNotEmpty() -> Hint(S.bkWrong.joinToString("\n") { id -> "✗ ${items[id]?.text}: ${items[id]?.why ?: "Gehört woanders hin."}" })
    }
    step.note?.let { Callout(it) }
}

// MARK: terminal

@Composable
private fun TermText(s: String, color: Color = TermInk, w: FontWeight = FontWeight.Normal) =
    Text(s, style = code(TS.CALLOUT, w, color, lh = 1.45f), softWrap = false)

/** Dunkles Feld mit Monospace-Zeilen, waagerecht scrollbar */
@Composable
private fun TermPanel(lang: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.fillMaxWidth().background(TermBg, shape).border(1.dp, TermLine, shape)) {
        if (!lang.isNullOrEmpty()) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 10.dp)) {
                Box(Modifier.weight(1f))
                Text(lang, style = code(TS.FOOTNOTE, color = TermMuted), modifier = Modifier.semantics { contentDescription = "Sprache $lang" })
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val minW = maxWidth
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                Column(Modifier.widthIn(min = minW).width(IntrinsicSize.Max).padding(horizontal = 12.dp, vertical = 10.dp)) { content() }
            }
        }
    }
}

private fun outLines(out: String): List<String> = out.replace("\r\n", "\n").removeSuffix("\n").let { if (it.isEmpty()) emptyList() else it.split('\n') }

@Composable
fun TerminalView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val prompt = step.prompt ?: "$"
    val turns = step.turns!!
    Header("Entdecken · Terminal", step, color)
    step.intro?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
    TermPanel(step.lang) {
        for (k in 0 until S.termHistory) {
            val t = turns[k]
            val o = t.options.first { it.ok }
            Row {
                TermText("$prompt ", TermPrompt, FontWeight.Medium)
                TermText(o.cmd, TermInk, FontWeight.Medium)
            }
            for (l in outLines(o.out)) TermText(l, TermInk)
            if (k in S.termRevealed) TermText("# Lösung eingesetzt", TermMuted)
            t.after?.let { a -> for (l in a.split('\n')) TermText("# $l", TermMuted) }
        }
        if (!S.termDone) Row {
            TermText("$prompt ", TermPrompt, FontWeight.Medium)
            TermText("▍", TermMuted)
        }
    }
    val t = S.termCurrent(step)
    if (t != null) {
        Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(10.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aufgabe", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color), modifier = Modifier.weight(1f))
                if (turns.size > 1) Text("${S.termTurn + 1}/${turns.size}", style = code(TS.FOOTNOTE, color = p.muted))
            }
            Text(inline(t.task), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            for (cmd in S.termOrder) {
                val wrong = cmd in S.termWrong
                val shape = RoundedCornerShape(8.dp)
                Box(
                    Modifier.fillMaxWidth().background(if (wrong) p.badSoft else p.surface, shape)
                        .border(1.dp, if (wrong) p.bad else p.line2, shape)
                        .clickable(enabled = !wrong, role = Role.Button) { S.termRun(cmd) }
                        .semantics { contentDescription = "Befehl $cmd"; if (wrong) stateDescription = "falsch, schon ausprobiert" }
                        .horizontalScroll(rememberScrollState())
                        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Text((if (wrong) "✗ " else "$ ") + cmd, style = code(TS.BODY, FontWeight.Medium, if (wrong) p.muted else p.ink), softWrap = false)
                }
            }
        }
        S.termLast?.let { cmd ->
            val o = t.options.first { it.cmd == cmd }
            Column(
                Modifier.fillMaxWidth().background(p.badSoft, RoundedCornerShape(10.dp)).border(1.dp, p.bad, RoundedCornerShape(10.dp)).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("✗ Nicht der gesuchte Befehl", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.bad))
                TermPanel(null) {
                    Row { TermText("$prompt ", TermPrompt, FontWeight.Medium); TermText(cmd, TermInk, FontWeight.Medium) }
                    val lines = outLines(o.out)
                    if (lines.isEmpty()) TermText("(keine Ausgabe)", TermMuted)
                    for (l in lines) TermText(l, TermInk)
                }
                Text(inline(o.why ?: "Hilft hier nicht weiter."), style = ui(TS.BODY, color = p.ink2))
            }
        }
    }
    if (S.termDone) Explain(step.explain ?: "", S.explainTitle08())
    step.note?.let { Callout(it) }
}

// MARK: packet

@Composable
fun PacketView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val width = step.width!!
    val fields = step.fields!!
    val asks = step.asks!!
    val byId = fields.associateBy { it.id }
    Header("Entdecken · Paket zerlegen", step, color)
    val a = S.pktCurrent(step)
    S.pktLast?.let { k ->
        val last = asks[k]
        InfoPanel(p.okSoft) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text((if (k in S.pktRevealed) "Lösung: " else "✓ Richtig: ") + (byId[last.answer]?.label ?: ""), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
                last.why?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
            }
        }
    }
    if (a != null) {
        Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(10.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text("Frage", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color), modifier = Modifier.weight(1f))
                if (asks.size > 1) Text("${S.pktAsk + 1}/${asks.size}", style = code(TS.FOOTNOTE, color = p.muted))
            }
            Text(inline(a.q), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
        }
    }
    step.name?.let { Text(it, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink2)) }
    val rows = PacketLayout.rows(width, fields)
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val colW = maxWidth / width
        Column {
            step.unit?.let { unit ->
                Box(Modifier.fillMaxWidth().heightIn(min = 20.dp).semantics { contentDescription = "Skala 0 bis ${width - 1} $unit" }) {
                    for (t in PacketLayout.ticks(width)) {
                        Text("$t", style = code(TS.FOOTNOTE, color = p.muted), textAlign = TextAlign.Center, softWrap = false,
                            modifier = Modifier.offset(x = colW * t + colW / 2 - 14.dp).width(28.dp))
                    }
                }
            }
            for (row in rows) {
                val rowsHigh = row.maxOf { it.rows }
                // Zeilenhöhe wächst mit der Schriftgröße, damit Kürzel und Wert nicht abgeschnitten werden
                Row(Modifier.fillMaxWidth().height(58.dp * rowsHigh * maxOf(1f, scale * 0.85f))) {
                    for (c in row) {
                        val f = c.field
                        val shown = S.pktLabelShown(step, f.id)
                        val right = f.id in S.pktRight
                        val wrong = S.pktWrong == f.id
                        val focus = S.pktFocus == f.id
                        val (bg, border) = when {
                            wrong -> p.badSoft to p.bad
                            right -> p.okSoft to p.ok
                            focus -> color.copy(alpha = 0.14f) to color
                            else -> p.surface to p.line2
                        }
                        val cellW = colW * c.cols
                        // bei 13 sp passen etwa 8 dp je Zeichen (mal Schriftgröße); zu schmal für das Kürzel: nur die ersten Zeichen
                        val fit = ((cellW.value - 6f) / (8f * scale)).toInt().coerceAtLeast(1)
                        val label = if (!shown) "" else if (f.label.length <= fit) f.label else PacketLayout.abbr(f.label).take(fit)
                        val sym = if (wrong) "✗ " else if (right) "✓ " else ""
                        val unitTxt = step.unit?.let { ", ${f.span} $it" } ?: ""
                        Column(
                            Modifier.weight(c.cols.toFloat()).fillMaxHeight().background(bg).border(if (wrong || right || focus) 1.5.dp else 0.5.dp, border)
                                .clickable(role = Role.Button) { S.pktTap(f.id) }
                                .semantics {
                                    contentDescription = (if (shown) "Feld ${f.label}" else "Feld ${fields.indexOf(f) + 1}") +
                                        (f.value?.let { ", Wert $it" } ?: "") + unitTxt
                                    stateDescription = when { wrong -> "falsch"; right -> "richtig"; focus -> "ausgewählt"; else -> "" }
                                }
                                .padding(horizontal = 3.dp, vertical = 3.dp),
                            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            if (sym.isNotEmpty() || label.isNotEmpty()) Text(sym + label, style = ui(TS.FOOTNOTE, FontWeight.Medium, when { wrong -> p.bad; right -> p.ok; else -> p.ink2 }, lh = 1.2f),
                                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, textAlign = TextAlign.Center)
                            f.value?.let { Text(it, style = code(TS.FOOTNOTE, FontWeight.SemiBold, p.ink, lh = 1.2f), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) }
                        }
                    }
                    val used = row.sumOf { it.cols }
                    if (used < width) Box(Modifier.weight((width - used).toFloat()))
                }
            }
        }
    }
    S.pktWrong?.let { id ->
        val f = byId.getValue(id)
        Hint("✗ Das ist ${f.label}." + (f.note?.let { " $it" } ?: ""))
    }
    if (S.pktDone) {
        S.pktFocus?.let { id ->
            val f = byId.getValue(id)
            InfoPanel {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(f.label + (step.unit?.let { " · ${f.span} $it" } ?: ""), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
                    f.value?.let { Text("Wert: $it", style = code(TS.BODY, color = p.ink2)) }
                    f.note?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
                }
            }
        } ?: Note("Tippe ein Feld an, um mehr darüber zu lesen.")
        Explain(step.explain ?: "", S.explainTitle08())
    }
    step.note?.let { Callout(it) }
}

// MARK: sim

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val c = step.control!!
    val values = c.values
    val n = values.size
    val ask = step.ask!!
    val i = S.simIdx
    fun withUnit(v: String) = v + (c.unit?.let { " $it" } ?: "")
    Header("Entdecken · Simulation", step, color)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(c.label, style = ui(TS.BODY, FontWeight.Medium, p.ink2), modifier = Modifier.weight(1f))
        Text(withUnit(values[i]), style = mono(26f, FontWeight.Medium, p.ink, lh = 1.2f),
            modifier = Modifier.semantics { contentDescription = "${c.label}: ${withUnit(values[i])}" })
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallBtn("−", "${c.label} kleiner", i > 0) { S.simNudge(-1) }
        Slider(
            value = i.toFloat(), onValueChange = { S.simSet(it.roundToInt()) }, valueRange = 0f..(n - 1).toFloat(), steps = (n - 2).coerceAtLeast(0),
            modifier = Modifier.weight(1f).semantics { contentDescription = c.label; stateDescription = withUnit(values[i]) },
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = p.line2,
                activeTickColor = p.surface, inactiveTickColor = p.muted),
        )
        SmallBtn("+", "${c.label} größer", i < n - 1) { S.simNudge(1) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 56.dp)) {
        if (n <= 6) values.forEachIndexed { k, v ->
            Text(v, style = code(TS.FOOTNOTE, if (k == i) FontWeight.SemiBold else FontWeight.Normal, if (k == i) p.ink else p.muted),
                textAlign = when (k) { 0 -> TextAlign.Start; n - 1 -> TextAlign.End; else -> TextAlign.Center }, modifier = Modifier.weight(1f))
        } else {
            Text(values.first(), style = code(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
            Text(values.last(), style = code(TS.FOOTNOTE, color = p.muted))
        }
    }
    val reduce = reduceMotion()
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line, shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (m in step.metrics!!) {
            val txt = SimFmt.text(step, i, m.id) + (m.unit?.let { " $it" } ?: "")
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "${m.label}: $txt" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(m.label, style = ui(TS.BODY, color = p.ink2), modifier = Modifier.weight(1f))
                    Text(txt, style = code(TS.BODY, FontWeight.SemiBold, p.ink))
                }
                SimFmt.bar(step, i, m)?.let { frac ->
                    val anim by animateFloatAsState(frac.toFloat(), if (reduce) snap() else tween(300), label = "bar-${m.id}")
                    Box(Modifier.fillMaxWidth().height(10.dp).background(p.sunk, RoundedCornerShape(5.dp))) {
                        Box(Modifier.fillMaxWidth(anim).height(10.dp).background(color, RoundedCornerShape(5.dp)))
                    }
                }
            }
        }
    }
    step.states!![i].text?.let { InfoPanel { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) } }
    Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Frage", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color))
        Text(inline(ask.q ?: ""), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
        val opts = ask.options
        if (opts != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in opts) {
                    val sel = S.simPick == o
                    val right = S.simDone && o == ask.answer
                    val wrong = sel && S.simOk == false
                    val pill = RoundedCornerShape(99.dp)
                    val (bg, border) = when { right -> p.okSoft to p.ok; wrong -> p.badSoft to p.bad; sel -> color.copy(alpha = 0.14f) to color; else -> p.surface to p.line2 }
                    Box(
                        Modifier.heightIn(min = 48.dp).background(bg, pill).border(if (sel || right) 2.dp else 1.dp, border, pill)
                            .clickable(enabled = !S.simDone, role = Role.Button) { S.simSelect(o) }
                            .semantics {
                                contentDescription = "Antwort $o"; selected = sel
                                stateDescription = when { right -> "richtig"; wrong -> "falsch"; sel -> "ausgewählt"; else -> "" }
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(o + (if (right) " ✓" else if (wrong) " ✗" else ""), style = ui(TS.BODY, FontWeight.Medium, when { right -> p.ok; wrong -> p.bad; else -> p.ink }))
                    }
                }
            }
        } else if (!S.simDone) Text("Stell den Regler auf die richtige Stelle und tipp „Prüfen“.", style = ui(TS.CALLOUT, color = p.muted))
        when {
            S.simDone -> {
                Text(if (S.revealed) "Lösung: " + (ask.answer ?: withUnit(ask.pick!!.first())) else "✓ Richtig", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
                ask.why?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
            }
            S.simOk == false -> Text("✗ Noch nicht – probier den Regler aus.", style = ui(TS.BODY, color = p.bad))
        }
    }
    if (S.simDone) Explain(step.explain ?: "", S.explainTitle08())
    step.note?.let { Callout(it) }
}
