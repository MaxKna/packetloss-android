package de.knappe.packetloss.ui

// Interaktive Schritte aus 0.5: sort, match, subnet, trace (spec-schritttypen-0.5). Werden nicht bewertet.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.StepCheck
import de.knappe.packetloss.kernel.Subnet
import kotlin.math.roundToInt

@Composable
internal fun Header(tag: String, step: LessonStep, color: Color) {
    Tag2(tag, color)
    step.title?.let { H2(it) }
    step.lead?.let { Lead(it) }
}

/** Erklärung nach dem Lösen; [title] „Lösung gezeigt“, wenn sie per „Lösung zeigen“ eingesetzt wurde */
@Composable
internal fun Explain(text: String?, title: String = "✓ Richtig") {
    val p = pal
    if (text.isNullOrEmpty()) return
    Column(Modifier.fillMaxWidth().background(p.okSoft, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title.sentenceCased(), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
        Text(inline(text), style = ui(TS.BODY, color = p.ink2))
    }
}

@Composable
internal fun Hint(text: String) {
    val p = pal
    Text(text, style = ui(TS.BODY, color = p.bad), modifier = Modifier.fillMaxWidth().background(p.badSoft, RoundedCornerShape(12.dp)).padding(16.dp))
}

@Composable
internal fun SmallBtn(label: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    val p = pal
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(48.dp).background(p.surface, shape).border(1.dp, if (enabled) p.line2 else p.line, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) { Text(label, style = code(TS.BODY, FontWeight.Medium, if (enabled) p.ink else p.muted)) }
}

// MARK: sort

@Composable
fun SortView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val texts = step.items!!.associate { it.id!! to it.text!! }
    Header("Entdecken · Reihenfolge", step, color)
    Note(if (S.sortDone) "Alles in der richtigen Reihenfolge." else "Tippe einen Eintrag an und verschiebe ihn mit den Pfeilen, oder halte ihn kurz und ziehe ihn an die richtige Stelle.")
    val drag = rememberDrag()
    val from = (drag.item as? String)?.removePrefix("sort:")?.toIntOrNull()

    @Composable
    fun RowFace(i: Int, id: String, modifier: Modifier, buttons: Boolean) {
        val sel = S.sortSel == i
        val wrong = S.sortWrong?.contains(i) == true
        val right = S.sortDone || (S.sortWrong != null && !wrong)
        val over = drag.hover == "sortpos:$i" && from != i
        val (bg, border) = when {
            over -> color.copy(alpha = 0.14f) to color
            right -> p.okSoft to p.ok
            wrong -> p.badSoft to p.bad
            sel -> p.surface to color
            else -> p.surface to p.line2
        }
        val shape = RoundedCornerShape(12.dp)
        Row(
            modifier.fillMaxWidth().heightIn(min = 56.dp).background(bg, shape).border(if (sel || right || wrong || over) 2.dp else 1.dp, border, shape)
                .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("${i + 1}", style = code(TS.FOOTNOTE, color = p.muted), modifier = Modifier.width(18.dp))
            Text(inline(texts[id] ?: ""), style = ui(TS.BODY, color = p.ink), modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            if (buttons && sel && !S.sortDone) {
                SmallBtn("↑", "nach oben", i > 0) { S.sortMove(i, -1) }
                SmallBtn("↓", "nach unten", i < S.sortOrder.size - 1) { S.sortMove(i, 1) }
            }
        }
    }

    DragHost(drag) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            S.sortOrder.forEachIndexed { i, id ->
                val sel = S.sortSel == i
                val wrong = S.sortWrong?.contains(i) == true
                val right = S.sortDone || (S.sortWrong != null && !wrong)
                RowFace(i, id, Modifier
                    .dropTarget(drag, "sortpos:$i")
                    .dragSource(drag, "sort:$i", enabled = !S.sortDone,
                        accept = { it != "sortpos:$i" },
                        onDrop = { t -> S.sortDrop(i, (t as String).removePrefix("sortpos:").toInt()) },
                        ghost = { RowFace(i, id, Modifier, buttons = false) })
                    .clickable(enabled = !S.sortDone, role = Role.Button) { S.sortSelect(i) }
                    .semantics { selected = sel; stateDescription = if (right) "richtig" else if (wrong) "falsch" else "" },
                    buttons = true)
            }
        }
    }
    val w = S.sortWrong
    if (S.sortDone) Explain(step.explain ?: "")
    else if (w != null && w.isNotEmpty()) Hint("${w.size} von ${S.sortOrder.size} stehen noch nicht an der richtigen Stelle.")
    step.note?.let { Callout(it) }
}

// MARK: match

@Composable
fun MatchView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val pairs = step.pairs!!
    val num = pairs.withIndex().associate { (i, x) -> x.id to i + 1 }
    Header("Entdecken · Zuordnen", step, color)
    Note(if (S.matchDone) "Alle Paare stimmen." else "Tippe links einen Begriff an, dann rechts den passenden, oder ziehe den rechten auf den linken (kurz halten). Nochmal antippen löst ein Paar.")
    val drag = rememberDrag()
    DragHost(drag) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (x in pairs) {
                    val linked = x.id in S.matchLinks
                    MatchCell(x.left, if (linked) num[x.id] else null, S.matchSel == x.id, S.matchDone, color,
                        target = drag.active, over = drag.hover == "ml:${x.id}",
                        modifier = Modifier.dropTarget(drag, "ml:${x.id}")) { S.matchTapLeft(x.id) }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (pid in S.matchRight) {
                    val owner = S.matchLinks.entries.firstOrNull { it.value == pid }?.key
                    val text = pairs.first { it.id == pid }.right
                    MatchCell(text, owner?.let { num[it] }, false, S.matchDone, color,
                        modifier = Modifier.dragSource(drag, "mr:$pid", enabled = !S.matchDone,
                            accept = { it != "ml:$owner" },
                            onDrop = { t -> S.matchDrop((t as String).removePrefix("ml:"), pid) },
                            ghost = { MatchFace(text, owner?.let { num[it] }, false, false, color) })) { S.matchTapRight(pid) }
                }
            }
        }
    }
    val w = S.matchWrong
    if (S.matchDone) Explain(step.explain ?: "")
    else if (w != null && w > 0) Hint(if (w == 1) "Ein Paar stimmte nicht und wurde gelöst." else "$w Paare stimmten nicht und wurden gelöst.")
    step.note?.let { Callout(it) }
}

@Composable
private fun MatchCell(
    text: String, n: Int?, sel: Boolean, done: Boolean, color: Color,
    target: Boolean = false, over: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    MatchFace(text, n, sel, done, color, target, over,
        modifier.clickable(enabled = !done, role = Role.Button, onClick = onClick)
            .semantics { selected = sel; stateDescription = if (n != null) "Paar $n" else "" })
}

/** Aussehen einer Zuordnungs-Zelle; [target]/[over]: mögliches bzw. Ziel unter dem Finger beim Ziehen */
@Composable
private fun MatchFace(
    text: String, n: Int?, sel: Boolean, done: Boolean, color: Color,
    target: Boolean = false, over: Boolean = false, modifier: Modifier = Modifier,
) {
    val p = pal
    val shape = RoundedCornerShape(12.dp)
    val border = when { done -> p.ok; over || sel -> color; target -> color.copy(alpha = 0.55f); n != null -> color.copy(alpha = 0.6f); else -> p.line2 }
    val bg = when { done -> p.okSoft; over -> color.copy(alpha = 0.14f); else -> p.surface }
    Row(
        modifier.fillMaxWidth().background(bg, shape).border(if (sel || done || over || target) 2.dp else 1.dp, border, shape)
            .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, style = ui(TS.BODY, color = p.ink), modifier = Modifier.weight(1f))
        if (n != null) Box(Modifier.size(24.dp).background(if (done) p.ok else color, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Text("$n", style = mono(13f, FontWeight.SemiBold, p.surface, lh = 1f))
        }
    }
}

// MARK: subnet

@Composable
fun SubnetView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val range = StepCheck.subnetRange(step)
    val pre = S.subnetPrefix
    val ip = Subnet.parse(step.address!!)!!
    val net = Subnet.network(ip, pre)
    val ask = StepCheck.subnetAsk(step)
    val locked = ask != null && S.subnetOk == true
    Header("Entdecken · Subnetz", step, color)
    Text("${Subnet.format(net)}/$pre", style = mono(24f, FontWeight.Medium, p.ink, lh = 1.2f),
        modifier = Modifier.semantics { contentDescription = "Netz ${Subnet.format(net)} Schrägstrich $pre" })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallBtn("−", "Präfix kleiner", !locked && pre > range.first) { S.setPrefix(pre - 1) }
        Slider(
            value = pre.toFloat(), onValueChange = { S.setPrefix(it.roundToInt()) }, enabled = !locked,
            valueRange = range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first - 1).coerceAtLeast(0),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Präfix" },
            colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = p.line2,
                activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
        SmallBtn("+", "Präfix größer", !locked && pre < range.last) { S.setPrefix(pre + 1) }
    }
    // 32 Bits: Netzteil farbig, Geräteteil grau
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (o in 0 until 4) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                for (b in 0 until 8) {
                    val bit = o * 8 + b
                    Box(Modifier.weight(1f).height(14.dp).background(if (bit < pre) color else p.line2, RoundedCornerShape(1.dp)))
                }
            }
        }
        Row {
            Text("Netzteil · $pre Bit", style = ui(TS.FOOTNOTE, FontWeight.Medium, color), modifier = Modifier.weight(1f))
            Text("Geräteteil · ${32 - pre} Bit", style = ui(TS.FOOTNOTE, color = p.muted))
        }
    }
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line, shape).padding(horizontal = 16.dp, vertical = 6.dp)) {
        @Composable fun row(l: String, v: String, last: Boolean = false) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(l, style = ui(TS.CALLOUT, color = p.muted), modifier = Modifier.weight(1f))
                Text(v, style = code(TS.CALLOUT, FontWeight.Medium, p.ink))
            }
            if (!last) Hairline()
        }
        row("Subnetzmaske", Subnet.format(Subnet.mask(pre)))
        row("Netzadresse", Subnet.format(net))
        row("Broadcast", Subnet.format(Subnet.broadcast(ip, pre)))
        row("Erste Adresse", Subnet.format(Subnet.firstHost(ip, pre)))
        row("Letzte Adresse", Subnet.format(Subnet.lastHost(ip, pre)))
        row("Nutzbare Adressen", Fmt.int(Subnet.usable(pre)), last = true)
    }
    if (ask != null) {
        if (S.subnetOk == true) Explain(ask.explain ?: "")
        else {
            Column(Modifier.fillMaxWidth().background(p.sunk, RoundedCornerShape(12.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Frage", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color))
                Text(ask.prompt, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            }
            if (S.subnetOk == false) Hint("Noch nicht: ${Fmt.int(Subnet.usable(pre))} nutzbare Adressen.")
        }
    }
    step.note?.let { Callout(it) }
}

// MARK: trace

@Composable
fun TraceView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current
    val p = pal
    val hops = step.hops!!
    val h = S.traceHop
    val hop = hops[h]
    val prev = hops.getOrNull(h - 1)
    val ask = StepCheck.hopAsk(step, hop)
    val asking = ask != null && !S.traceSolved
    val visited = hops.take(h).map { it.at }.toSet()
    fun label(id: String) = step.nodes!!.firstOrNull { it.id == id }?.label ?: id
    Header("Entdecken · Paketweg", step, color)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (asking) "Frage" else "Folge dem Paket", style = ui(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
        Text("Station ${h + 1}/${hops.size}", style = ui(TS.FOOTNOTE, color = p.muted))
    }
    NetPlan(step, color, enabled = { asking }, onTap = { S.traceTap(it, step) },
        highlight = prev?.let { it.at to hop.at }, packetAt = hop.at) { n ->
        val cur = n.id == hop.at
        val wrong = S.traceWrong == n.id
        val solvedHere = S.traceSolved && ask?.answer == n.id
        NodeLook(
            ring = when { solvedHere -> p.ok; wrong -> p.bad; cur -> color; n.id in visited -> color.copy(alpha = 0.5f); else -> p.line },
            thick = cur || wrong || solvedHere,
            bg = if (solvedHere) p.okSoft else if (wrong) p.badSoft else p.bg,
            selected = cur,
            state = when { cur -> "Paket ist hier"; solvedHere -> "richtige Antwort"; wrong -> "falsch"; n.id in visited -> "schon passiert"; else -> "" },
        )
    }
    InfoPanel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label(hop.at), style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            Text(inline(hop.text), style = ui(TS.BODY, color = p.ink2))
            if (ask != null) {
                Spacer(Modifier.height(2.dp))
                when {
                    S.traceSolved -> {
                        Text("✓ Richtig", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
                        ask.explain?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
                    }
                    else -> {
                        Text(ask.prompt, style = ui(TS.HEADLINE, FontWeight.SemiBold, color))
                        Text(if (S.traceWrong != null) "Nicht ganz: ${label(S.traceWrong!!)} ist es nicht. Versuch es noch einmal." else "Tippe das Gerät im Plan an.",
                            style = ui(TS.CALLOUT, color = if (S.traceWrong != null) p.bad else p.muted))
                    }
                }
            }
        }
    }
    if (S.traceDone(step)) step.explain?.let { Explain(it) }
    step.note?.let { Callout(it) }
}
