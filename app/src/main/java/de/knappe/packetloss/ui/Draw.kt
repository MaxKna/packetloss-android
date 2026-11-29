package de.knappe.packetloss.ui

// Kleine Zeichen-DSL für die Piktogramme: dieselben SVG-Pfade wie im Web-Port, gezeichnet auf einem Compose-Canvas.

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.min

sealed interface Op {
    data class StrokeP(val d: String, val color: Color, val width: Float, val dash: FloatArray? = null, val round: Boolean = true) : Op
    data class FillP(val d: String, val color: Color) : Op
    data class Txt(val t: String, val x: Float, val y: Float, val size: Float, val color: Color, val weight: FontWeight = FontWeight.Medium) : Op
}

private val pathCache = HashMap<String, Path>()

/** SVG-Pfaddaten → Compose-Pfad (zwischengespeichert, die Pfade sind fest) */
fun svgPath(d: String): Path = synchronized(pathCache) { pathCache.getOrPut(d) { PathParser().parsePathString(d).toPath() } }

fun f(x: Float): String = if (x == x.toInt().toFloat()) x.toInt().toString() else x.toString()

fun circleD(cx: Float, cy: Float, r: Float) = "M${f(cx - r)} ${f(cy)} a${f(r)} ${f(r)} 0 1 0 ${f(2 * r)} 0 a${f(r)} ${f(r)} 0 1 0 ${f(-2 * r)} 0 Z"

fun ellipseD(x: Float, y: Float, w: Float, h: Float): String {
    val rx = w / 2; val ry = h / 2; val cy = y + ry
    return "M${f(x)} ${f(cy)} a${f(rx)} ${f(ry)} 0 1 0 ${f(w)} 0 a${f(rx)} ${f(ry)} 0 1 0 ${f(-w)} 0 Z"
}

fun rectD(x: Float, y: Float, w: Float, h: Float, r: Float = 0f): String {
    if (r <= 0f) return "M${f(x)} ${f(y)} h${f(w)} v${f(h)} h${f(-w)} Z"
    val rr = min(r, min(w, h) / 2)
    return "M${f(x + rr)} ${f(y)} H${f(x + w - rr)} A${f(rr)} ${f(rr)} 0 0 1 ${f(x + w)} ${f(y + rr)} V${f(y + h - rr)} " +
        "A${f(rr)} ${f(rr)} 0 0 1 ${f(x + w - rr)} ${f(y + h)} H${f(x + rr)} A${f(rr)} ${f(rr)} 0 0 1 ${f(x)} ${f(y + h - rr)} " +
        "V${f(y + rr)} A${f(rr)} ${f(rr)} 0 0 1 ${f(x + rr)} ${f(y)} Z"
}

fun lineD(pts: List<Pair<Float, Float>>) = "M" + pts.joinToString(" L") { "${f(it.first)} ${f(it.second)}" }

/** Zeichnet Ops in einer Viewbox vw×vh, gleichmäßig skaliert und zentriert (preserveAspectRatio meet) */
fun DrawScope.drawOps(ops: List<Op>, vw: Float, vh: Float, tm: TextMeasurer?) {
    val s = min(size.width / vw, size.height / vh)
    val dx = (size.width - vw * s) / 2
    val dy = (size.height - vh * s) / 2
    withTransform({ translate(dx, dy); scale(s, s, Offset.Zero) }) {
        for (op in ops) when (op) {
            is Op.StrokeP -> drawPath(
                svgPath(op.d), op.color,
                style = Stroke(
                    width = op.width,
                    cap = if (op.round) StrokeCap.Round else StrokeCap.Butt,
                    join = StrokeJoin.Round,
                    pathEffect = op.dash?.let { PathEffect.dashPathEffect(it) },
                ),
            )
            is Op.FillP -> drawPath(svgPath(op.d), op.color)
            is Op.Txt -> if (tm != null) {
                // Text in Pixeln messen und zurückskaliert zeichnen, damit er scharf bleibt
                val px = op.size * s
                val layout = tm.measure(op.t, mono(px / density / fontScale, op.weight, op.color, lh = 1f))
                withTransform({ scale(1 / s, 1 / s, Offset.Zero) }) {
                    drawText(layout, topLeft = Offset(op.x * s - layout.size.width / 2f, op.y * s - layout.size.height / 2f))
                }
            }
        }
    }
}

@Composable
fun OpsCanvas(ops: List<Op>, vw: Float, vh: Float, modifier: Modifier) {
    val tm = if (ops.any { it is Op.Txt }) rememberTextMeasurer() else null
    Canvas(modifier) { drawOps(ops, vw, vh, tm) }
}

/** Linien-Symbol in einer 24er-Viewbox wie die SVG-Symbole im Web */
@Composable
fun LineIcon(paths: List<String>, color: Color, modifier: Modifier, stroke: Float = 1.7f) {
    val ops = remember(paths, color) { paths.map { Op.StrokeP(it, color, stroke) } }
    Canvas(modifier) { drawOps(ops, 24f, 24f, null) }
}
