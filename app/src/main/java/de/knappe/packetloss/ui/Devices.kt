package de.knappe.packetloss.ui

// Geräte-Piktogramme für Netzwerk-Lektionen (Devices.swift / Devices.tsx): Frontansicht, Viewbox 120×80.
// Unbekannte Namen zeichnen ein Fragezeichen, damit neue Inhalte ältere Apps nicht brechen.

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlin.math.sqrt

val knownDevices = setOf(
    "internet", "router", "switch", "patchpanel", "ap", "modem", "firewall", "pc", "laptop", "printer",
    "server", "nas", "phone", "konnektor", "terminal", "rj45", "fiber", "usv", "rack", "cable",
    "ct", "mrt", "xray", "card", "workstation", "node",
)

fun deviceOps(kind: String, ink: Color, acc: Color, p: Pal): List<Op> {
    val els = mutableListOf<Op>()
    fun strokeD(d: String, c: Color = ink) { els += Op.StrokeP(d, c, 3f) }
    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float = 4f, c: Color = ink) { els += Op.StrokeP(rectD(x, y, w, h, r), c, 3f) }
    fun fillRR(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) { els += Op.FillP(rectD(x, y, w, h, r), c) }
    fun ellipse(x: Float, y: Float, w: Float, h: Float, c: Color = ink) { els += Op.StrokeP(ellipseD(x, y, w, h), c, 3f) }
    fun dot(x: Float, y: Float, r: Float, c: Color) { els += Op.FillP(circleD(x, y, r), c) }
    fun line(vararg pts: Pair<Number, Number>, c: Color = ink) { strokeD(lineD(pts.map { it.first.toFloat() to it.second.toFloat() }), c) }
    /** Ein RJ45-Port von vorn */
    fun port(x: Float, y: Float, w: Float = 8f, h: Float = 7f) {
        els += Op.StrokeP(
            "M${f(x)} ${f(y)} L${f(x + w)} ${f(y)} L${f(x + w)} ${f(y + h - 2)} L${f(x + w * 0.7f)} ${f(y + h - 2)} L${f(x + w * 0.7f)} ${f(y + h)} " +
                "L${f(x + w * 0.3f)} ${f(y + h)} L${f(x + w * 0.3f)} ${f(y + h - 2)} L${f(x)} ${f(y + h - 2)} Z",
            ink, 1.6f,
        )
    }
    fun text(t: String, x: Float, y: Float, size: Float) { els += Op.Txt(t, x, y, size, ink) }
    fun a(c: Color, v: Float) = c.copy(alpha = v)

    when (kind) {
        "internet" -> strokeD("M30 60 C14 60 16 38 36 36 C38 20 58 14 66 22 C76 16 90 24 90 36 C106 38 108 60 92 60 Z")
        "router" -> {
            rr(14f, 34f, 92f, 30f)
            line(30 to 34, 24 to 12); line(90 to 34, 96 to 12)
            for (i in 0 until 4) port(22f + i * 12, 44f)
            port(84f, 44f); dot(86f, 58f, 1.8f, acc)
            for (i in 0 until 3) dot(24f + i * 8, 58f, 1.8f, p.ok)
        }
        "switch" -> {
            rr(6f, 24f, 108f, 34f, 3f)
            for (r in 0 until 2) for (i in 0 until 8) port(14 + i * 11.5f, 32f + r * 12)
            for (i in 0 until 8) dot(18 + i * 11.5f, 28f, 1.3f, if (i % 3 == 0) p.warn else p.ok)
        }
        "patchpanel" -> {
            rr(6f, 24f, 108f, 34f, 3f)
            for (i in 0 until 8) port(14 + i * 11.5f, 38f)
            for (i in 0 until 8) text("${i + 1}", 18 + i * 11.5f, 31f, 6f)
            line(12 to 52, 108 to 52, c = a(ink, 0.4f))
        }
        "ap" -> {
            ellipse(22f, 40f, 76f, 26f)
            dot(60f, 53f, 2.2f, p.ok)
            listOf(14f, 24f).forEachIndexed { i, r ->
                val dx = r * sqrt(0.5f)
                strokeD("M${f(60 - dx)} ${f(38 - dx)} A${f(r)} ${f(r)} 0 0 1 ${f(60 + dx)} ${f(38 - dx)}", a(acc, if (i == 0) 1f else 0.6f))
            }
        }
        "modem" -> {
            rr(36f, 14f, 48f, 56f, 6f)
            for (i in 0 until 4) dot(48f + i * 8, 26f, 1.8f, if (i < 3) p.ok else p.faint)
            line(46 to 44, 74 to 44, c = a(ink, 0.5f)); line(46 to 52, 74 to 52, c = a(ink, 0.5f))
            line(60 to 70, 60 to 78)
        }
        "firewall" -> {
            rr(14f, 30f, 92f, 34f, 3f)
            for (r in 0 until 3) for (i in 0 until 5) {
                val off = if (r % 2 == 0) 0f else 9f
                rr(18f + i * 18 + off - (if (r % 2 == 0) 0f else 9f), 33f + r * 10, 16f, 8f, 1f, a(ink, 0.6f))
            }
            dot(60f, 20f, 6f, acc)
        }
        "pc" -> {
            rr(18f, 10f, 84f, 50f, 4f)
            line(60 to 60, 60 to 70); line(42 to 72, 78 to 72)
        }
        "laptop" -> {
            rr(26f, 14f, 68f, 42f, 3f)
            line(14 to 64, 106 to 64); line(26 to 56, 14 to 64); line(94 to 56, 106 to 64)
        }
        "printer" -> {
            rr(34f, 8f, 52f, 18f, 2f); rr(16f, 26f, 88f, 32f, 4f); rr(34f, 48f, 52f, 24f, 2f)
            dot(92f, 36f, 2f, p.ok)
        }
        "server" -> for (r in 0 until 3) {
            val y = 12f + r * 20
            rr(20f, y, 80f, 16f, 3f); dot(30f, y + 8, 2f, p.ok); line(62 to y + 8, 92 to y + 8, c = a(ink, 0.5f))
        }
        "nas" -> {
            rr(34f, 8f, 52f, 64f, 5f)
            for (r in 0 until 4) rr(40f, 14f + r * 12, 40f, 9f, 2f, a(ink, 0.7f))
            dot(60f, 66f, 2f, p.ok)
        }
        "phone" -> {
            rr(22f, 30f, 76f, 40f, 6f)
            strokeD("M28 30 L28 18 Q60 6 92 18 L92 30")
            for (r in 0 until 2) for (i in 0 until 3) dot(48f + i * 12, 44f + r * 12, 2.4f, ink)
        }
        "konnektor" -> {
            rr(16f, 22f, 88f, 40f, 5f)
            val shield = "M38 30 L50 26 L62 30 L62 40 Q62 50 50 54 Q38 50 38 40 Z"
            els += Op.FillP(shield, a(acc, 0.15f))
            strokeD(shield, acc)
            port(72f, 32f); port(86f, 32f)
            dot(76f, 50f, 1.8f, p.ok); dot(84f, 50f, 1.8f, p.ok)
        }
        "terminal" -> {
            rr(36f, 10f, 48f, 62f, 6f); rr(42f, 16f, 36f, 14f, 2f)
            for (r in 0 until 3) for (i in 0 until 3) dot(50f + i * 10, 40f + r * 9, 2.2f, ink)
            line(46 to 6, 74 to 6, c = acc)
            rr(50f, 0f, 20f, 10f, 1f, acc)
        }
        "rj45" -> {
            rr(30f, 26f, 44f, 28f, 3f)
            line(74 to 30, 98 to 30, 98 to 50, 74 to 50)
            line(30 to 26, 20 to 18, 14 to 18, c = acc)
            for (i in 0 until 8) line(36 + i * 4.6f to 32, 36 + i * 4.6f to 40, c = acc)
            line(98 to 40, 116 to 40)
        }
        "fiber" -> listOf(p.warn, acc).forEachIndexed { i, c ->
            val y = 26f + i * 18
            rr(36f, y, 34f, 12f, 2f)
            line(70 to y + 6, 80 to y + 6)
            fillRR(26f, y + 3, 10f, 6f, 1f, c)
            line(80 to y + 6, 110 to y + 6, c = c)
        }
        "usv" -> {
            rr(36f, 8f, 48f, 66f, 5f); rr(42f, 14f, 36f, 14f, 2f)
            els += Op.FillP("M64 36 L54 50 L62 50 L56 64 L68 48 L60 48 Z", p.warn)
        }
        "rack" -> {
            rr(30f, 4f, 60f, 72f, 3f)
            for (r in 0 until 5) {
                val y = 10f + r * 12
                rr(36f, y, 48f, 9f, 1f, a(ink, if (r == 4) 0.3f else 0.8f))
                if (r < 4) dot(42f, y + 4.5f, 1.4f, p.ok)
            }
        }
        "ct", "mrt" -> {
            if (kind == "mrt") { rr(30f, 6f, 60f, 54f, 10f); ellipse(45f, 18f, 30f, 30f) }
            else { ellipse(32f, 6f, 56f, 56f); ellipse(46f, 20f, 28f, 28f) }
            fillRR(10f, 32f, 70f, 7f, 2f, a(acc, 0.25f)); rr(10f, 32f, 70f, 7f, 2f, acc)
            line(24 to 39, 24 to 70); line(14 to 70, 34 to 70)
            line(60 to 62, 60 to 74); line(44 to 74, 76 to 74)
        }
        "xray" -> {
            line(20 to 74, 20 to 8); line(20 to 8, 62 to 8)
            rr(54f, 8f, 18f, 14f, 3f)
            els += Op.StrokeP("M58 22 L46 48 M68 22 L80 48", a(acc, 0.7f), 1.6f, floatArrayOf(3f, 3f))
            fillRR(34f, 48f, 58f, 8f, 2f, a(acc, 0.25f)); rr(34f, 48f, 58f, 8f, 2f, acc)
            line(44 to 56, 44 to 74); line(82 to 56, 82 to 74)
        }
        "card" -> {
            rr(18f, 16f, 84f, 50f, 6f)
            fillRR(28f, 30f, 18f, 14f, 2f, a(p.warn, 0.8f))
            line(28 to 37, 46 to 37, c = a(ink, 0.5f)); line(37 to 30, 37 to 44, c = a(ink, 0.5f))
            line(56 to 30, 92 to 30, c = a(ink, 0.6f)); line(56 to 40, 84 to 40, c = a(ink, 0.6f))
            line(28 to 56, 70 to 56, c = a(ink, 0.4f))
        }
        "workstation" -> {
            rr(8f, 12f, 50f, 36f, 3f); rr(62f, 12f, 50f, 36f, 3f)
            line(33 to 48, 33 to 58); line(87 to 48, 87 to 58); line(20 to 60, 100 to 60)
            rr(16f, 18f, 38f, 24f, 1f, a(acc, 0.5f)); rr(66f, 18f, 38f, 24f, 1f, a(acc, 0.5f))
        }
        "cable" -> strokeD("M10 56 C50 70 70 10 110 24", acc)
        "node" -> {
            // Neutraler Knoten für Graphen und Aufrufbäume
            dot(60f, 40f, 24f, a(acc, 0.12f)); ellipse(36f, 16f, 48f, 48f, acc); dot(60f, 40f, 5f, ink)
        }
        else -> text("?", 60f, 40f, 34f)
    }
    return els
}

@Composable
fun DeviceGlyph(kind: String, modifier: Modifier, accent: Color? = null, color: Color? = null) {
    val p = pal
    val ink = color ?: p.ink
    val acc = accent ?: p.accent
    val ops = remember(kind, ink, acc, p.dark) { deviceOps(kind, ink, acc, p) }
    OpsCanvas(ops, 120f, 80f, modifier)
}
