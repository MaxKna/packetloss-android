package de.knappe.packetloss.ui

// Linien-Illustrationen in der Pfadfarbe (Illo.swift / Illo.tsx), Viewbox 120×80

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

fun illoOps(kind: String, color: Color, surface: Color): List<Op> {
    val els = mutableListOf<Op>()
    fun P(d: String, o: Float = 1f) { els += Op.StrokeP(d, color.copy(alpha = color.alpha * o), 3.5f) }
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float, mode: String = "none") {
        val d = rectD(x, y, w, h, r)
        if (mode == "fill") els += Op.FillP(d, color)
        if (mode == "bg") els += Op.FillP(d, surface)
        els += Op.StrokeP(d, color, 3.5f)
    }
    fun dot(x: Float, y: Float, fill: Boolean) {
        val d = circleD(x, y, 7f)
        els += Op.FillP(d, if (fill) color else surface)
        els += Op.StrokeP(d, color, 3.5f)
    }
    fun line(vararg pts: Pair<Number, Number>, o: Float = 1f) = P(lineD(pts.map { it.first.toFloat() to it.second.toFloat() }), o)
    fun disc(x: Float, y: Float, w: Float) { els += Op.FillP(circleD(x + w / 2, y + w / 2, w / 2), color) }

    when (kind) {
        "curve" -> {
            line(12 to 70, 110 to 70, o = 0.45f); line(12 to 70, 12 to 8, o = 0.45f)
            P("M14 66 C50 64 80 46 106 10")
            P("M14 66 C50 63 80 60 106 54", 0.55f)
            disc(101f, 5f, 10f)
        }
        "row" -> for (i in 0 until 5) rect(7f + i * 22, 24f, 18f, 30f, 3f, if (i == 2) "fill" else "none")
        "buckets" -> {
            for (i in 0 until 4) rect(10f + i * 26, 46f, 20f, 24f, 3f)
            rect(62f, 12f, 20f, 16f, 3f, "fill"); line(72 to 28, 72 to 40)
        }
        "tree" -> {
            line(60 to 14, 32 to 40, o = 0.6f); line(60 to 14, 88 to 40, o = 0.6f); line(32 to 40, 18 to 66, o = 0.6f)
            line(32 to 40, 46 to 66, o = 0.6f); line(88 to 40, 102 to 66, o = 0.6f)
            listOf(60 to 14, 32 to 40, 88 to 40, 18 to 66, 46 to 66, 102 to 66).forEachIndexed { i, (x, y) -> dot(x.toFloat(), y.toFloat(), i == 0) }
        }
        "bars" -> listOf(14, 24, 34, 44, 54, 64).forEachIndexed { i, h ->
            rect(12f + i * 17, 72f - h, 11f, h.toFloat(), 2f, if (i == 5) "fill" else "none")
        }
        "graph" -> {
            val N = listOf(18 to 20, 58 to 12, 100 to 24, 32 to 62, 74 to 50, 104 to 68)
            for ((a, b) in listOf(0 to 1, 1 to 2, 0 to 3, 1 to 4, 3 to 4, 4 to 5, 2 to 4)) line(N[a], N[b], o = 0.6f)
            N.forEachIndexed { i, (x, y) -> dot(x.toFloat(), y.toFloat(), i == 4) }
        }
        "grid" -> for (r in 0 until 3) for (c in 0 until 4) {
            rect(14f + c * 24, 10f + r * 22, 20f, 16f, 2f, if ((r + c) % 3 == 0) "fill" else "none")
        }
        "arrows" -> {
            rect(8f, 16f, 28f, 48f, 4f); rect(84f, 16f, 28f, 48f, 4f, "fill")
            line(44 to 32, 74 to 32); line(66 to 25, 74 to 32, 66 to 39)
            line(76 to 50, 46 to 50, o = 0.6f); line(54 to 43, 46 to 50, 54 to 57, o = 0.6f)
        }
        "braces" -> {
            P("M44 10 C30 10 32 36 22 40 C32 44 30 70 44 70")
            P("M76 10 C90 10 88 36 98 40 C88 44 90 70 76 70")
            disc(55f, 35f, 10f)
        }
        "lock" -> {
            P("M46 34 L46 24 A14 14 0 0 1 74 24 L74 34")
            rect(34f, 34f, 52f, 38f, 6f); disc(56f, 48f, 8f)
        }
        "bolt" -> line(68 to 6, 36 to 46, 58 to 46, 52 to 74, 84 to 32, 62 to 32, 68 to 6)
        "stack" -> { rect(24f, 50f, 72f, 18f, 4f); rect(24f, 30f, 72f, 18f, 4f, "bg"); rect(24f, 10f, 72f, 18f, 4f, "fill") }
        "boxes" -> {
            line(38 to 26, 82 to 54, o = 0.6f); line(38 to 26, 38 to 54, o = 0.6f)
            rect(18f, 10f, 40f, 22f, 4f, "fill"); rect(18f, 50f, 34f, 20f, 4f, "bg"); rect(66f, 44f, 40f, 26f, 4f, "bg")
        }
        "waves" -> listOf(20, 40, 60).forEachIndexed { i, y ->
            val sb = StringBuilder("M8 $y")
            var x = 8
            repeat(3) { sb.append(" C${x + 12} ${y - 12} ${x + 24} ${y + 12} ${x + 36} $y"); x += 36 }
            P(sb.toString(), if (i == 1) 1f else 0.5f)
        }
        "terminal" -> { rect(10f, 10f, 100f, 60f, 6f); line(28 to 30, 40 to 40, 28 to 50); line(50 to 52, 74 to 52) }
        "branch" -> {
            line(26 to 72, 26 to 8)
            P("M26 52 C26 38 66 44 66 28 L66 16", 0.7f)
            listOf(26 to 64, 26 to 40, 26 to 14, 66 to 16).forEachIndexed { i, (x, y) -> dot(x.toFloat(), y.toFloat(), i == 3) }
        }
        else -> Unit
    }
    return els
}

@Composable
fun Illo(kind: String, color: Color, modifier: Modifier) {
    val surface = pal.surface
    val ops = remember(kind, color, surface) { illoOps(kind, color, surface) }
    OpsCanvas(ops, 120f, 80f, modifier)
}
