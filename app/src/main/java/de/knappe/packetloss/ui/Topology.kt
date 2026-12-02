package de.knappe.packetloss.ui

// Schritt „topology“: Netzplan zum Antippen (TopologyView.swift / Topology.tsx). Erst erkunden, dann optional eine Frage.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import de.knappe.packetloss.kernel.TopoNode
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.StepAsk
import kotlin.math.min
import kotlin.math.roundToInt

private const val HEIGHT = 340f
private const val PADX = 36f
private const val PADY = 30f

@Composable
fun TopologyView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    val p = pal
    val nodes = step.nodes ?: emptyList()
    fun node(id: String?) = nodes.firstOrNull { it.id == id }
    val asking = step.ask != null && S.askStarted
    val withInfo = nodes.filter { it.info != null }
    val need = min(step.minTaps ?: withInfo.size, withInfo.size)
    val seenN = withInfo.count { it.id in S.tapped }
    val answered = S.askPick != null
    val focus = node(S.focusNode)

    Tag2("Entdecken · Netzplan", color)
    step.title?.let { H2(it) }
    step.lead?.let { Lead(it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (asking) "Frage" else "Tippe die Geräte an", style = ui(TS.FOOTNOTE, color = p.muted), modifier = Modifier.weight(1f))
        Text("$seenN/$need erkundet", style = code(TS.FOOTNOTE, color = p.muted))
    }
    NetPlan(step, color, enabled = { !answered }, onTap = { S.tapNode(it, step) }) { n ->
        val isFocus = S.focusNode == n.id
        val seen = n.id in S.tapped
        val isAnswer = answered && step.ask?.answer == n.id
        val wrongPick = answered && S.askPick == n.id && !isAnswer
        NodeLook(
            ring = when {
                isAnswer -> p.ok
                wrongPick -> p.bad
                isFocus -> color
                seen -> p.line2
                n.info != null -> color.copy(alpha = 0.5f)
                else -> p.line
            },
            thick = isFocus || isAnswer || wrongPick,
            bg = if (isAnswer) p.okSoft else if (wrongPick) p.badSoft else p.bg,
            selected = isFocus,
            state = when { isAnswer -> "richtige Antwort"; wrongPick -> "deine Antwort, falsch"; seen -> "erkundet"; else -> "" },
        )
    }
    if (step.ask != null && asking) AskPanel(S, step.ask, { id -> node(id)?.label ?: id }, color)
    else if (focus?.info != null) {
        InfoPanel {
            DeviceGlyph(focus.kind, Modifier.size(54.dp, 36.dp), accent = color)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(focus.label, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
                Text(inline(focus.info), style = ui(TS.BODY, color = p.ink2))
            }
        }
    }
}

/** Aussehen eines Knotens im Netzplan */
data class NodeLook(val ring: Color, val thick: Boolean, val bg: Color, val selected: Boolean = false, val state: String = "")

/**
 * Netzplan wie bei `topology`: Verbindungen, Geräte zum Antippen. Gemeinsam für `topology` und `trace`.
 * [highlight] hebt eine Verbindung hervor, [packetAt] zeigt das Paket als Punkt an einem Knoten (springt animiert mit).
 */
@Composable
fun NetPlan(
    step: LessonStep,
    color: Color,
    enabled: (TopoNode) -> Boolean,
    onTap: (String) -> Unit,
    highlight: Pair<String, String>? = null,
    packetAt: String? = null,
    look: (TopoNode) -> NodeLook,
) {
    val p = pal
    val nodes = step.nodes ?: emptyList()
    fun node(id: String?) = nodes.firstOrNull { it.id == id }
    val tm = rememberTextMeasurer()
    // Beschriftungen im Plan haben feste Geometrie und wachsen nicht mit der Schriftgröße
    val linkLabel = diagram(10f, color = p.muted)
    val nodeLabel = diagram(10.5f, FontWeight.Medium, p.ink2)
    val shape = RoundedCornerShape(12.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().height(HEIGHT.dp).clip(shape).background(p.surface).border(1.dp, p.line, shape)) {
        val w = maxWidth.value
        fun pt(x: Double, y: Double) = Offset(PADX + x.toFloat() * (w - 2 * PADX), PADY + y.toFloat() * (HEIGHT - 2 * PADY))
        Canvas(Modifier.fillMaxSize()) {
            val u = density
            for (l in step.links ?: emptyList()) {
                val a = node(l.a) ?: continue
                val b = node(l.b) ?: continue
                val pa = pt(a.x, a.y) * u
                val pb = pt(b.x, b.y) * u
                val vpn = l.style == "vpn"
                val hot = highlight != null && setOf(l.a, l.b) == setOf(highlight.first, highlight.second)
                drawLine(if (vpn || hot) color else p.line2, pa, pb, (if (hot) 3.5f else if (vpn) 2.5f else 1.6f) * u, StrokeCap.Round,
                    if (l.style == "wifi") PathEffect.dashPathEffect(floatArrayOf(4 * u, 4 * u)) else null)
                l.label?.let { label ->
                    val mid = Offset((pa.x + pb.x) / 2, (pa.y + pb.y) / 2)
                    val t = tm.measure(label, linkLabel)
                    val tw = t.size.width + 6 * u
                    drawRoundRect(p.surface, Offset(mid.x - tw / 2, mid.y - 7.5f * u), Size(tw, 15 * u), CornerRadius(3 * u))
                    drawText(t, topLeft = Offset(mid.x - t.size.width / 2f, mid.y - t.size.height / 2f))
                }
            }
        }
        Layout(content = {
            for (n in nodes) {
                val lk = look(n)
                val gShape = RoundedCornerShape(8.dp)
                Column(
                    Modifier.clickable(enabled = enabled(n), role = Role.Button) { onTap(n.id) }
                        .semantics {
                            contentDescription = n.label
                            selected = lk.selected
                            stateDescription = lk.state
                        },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    DeviceGlyph(n.kind, Modifier.size(54.dp, 38.dp)
                        .background(lk.bg, gShape)
                        .border(if (lk.thick) 2.dp else 1.dp, lk.ring, gShape).padding(4.dp), accent = color)
                    Text(n.label, style = nodeLabel, maxLines = 1,
                        modifier = Modifier.background(p.surface, RoundedCornerShape(3.dp)).padding(horizontal = 3.dp))
                }
            }
        }) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val placeables = measurables.map { it.measure(loose) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeables.forEachIndexed { i, pl ->
                    val c = pt(nodes[i].x, nodes[i].y)
                    // Knoten mittig auf den Punkt, wie translate(-50%, -50%) im Web
                    pl.place((c.x.dp.toPx() - pl.width / 2f).roundToInt(), (c.y.dp.toPx() - pl.height / 2f).roundToInt())
                }
            }
        }
        node(packetAt)?.let { n ->
            // Paket-Punkt rechts oben am Gerät
            val target = pt(n.x, n.y) + Offset(27f, -19f)
            val pos by animateOffsetAsState(target, tween(450), label = "paket")
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(((pos.x - 7) * density).roundToInt(), ((pos.y - 7) * density).roundToInt()) }.size(14.dp).background(color, RoundedCornerShape(50))
                .border(2.dp, p.surface, RoundedCornerShape(50)).semantics { contentDescription = "Paket bei ${n.label}" })
        }
    }
}

@Composable
fun InfoPanel(bg: Color = pal.sunk, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun AskPanel(S: SessionModel, ask: StepAsk, label: (String) -> String, color: Color) {
    LocalTick.current
    val p = pal
    val pick = S.askPick
    if (pick != null) {
        val ok = pick == ask.answer
        InfoPanel(if (ok) p.okSoft else p.badSoft) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (ok) "✓ Richtig" else "✗ Nicht ganz · gemeint ist ${label(ask.answer ?: "")}", style = ui(TS.HEADLINE, FontWeight.SemiBold, if (ok) p.ok else p.bad))
                ask.explain?.let { Text(inline(it), style = ui(TS.BODY, color = p.ink2)) }
            }
        }
        return
    }
    InfoPanel {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Frage", style = ui(TS.FOOTNOTE, FontWeight.SemiBold, color))
            Text(ask.prompt, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
            Text("Tippe das Gerät im Plan an.", style = ui(TS.CALLOUT, color = p.muted))
        }
    }
}
