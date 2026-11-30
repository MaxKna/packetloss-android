package de.knappe.packetloss.ui

// Bausteine aus Theme.swift, SessionView.swift und SettingsView.swift (bits.tsx im Web-Port)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.heading
import de.knappe.packetloss.kernel.Addon
import de.knappe.packetloss.kernel.CodeByLang
import de.knappe.packetloss.kernel.LearningPath
import de.knappe.packetloss.kernel.brandTint
import de.knappe.packetloss.kernel.pathTint
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun Hairline(color: Color = pal.line) = Box(Modifier.fillMaxWidth().height(1.dp).background(color))

/** Abschnittsüberschrift einer Seite: Satzanfang groß, ohne Linie */
@Composable
fun Label2(text: String, modifier: Modifier = Modifier) =
    Text(text.sentenceCased(), style = ui(TS.HEADLINE, FontWeight.SemiBold, pal.ink), modifier = modifier.padding(top = 4.dp).semantics { heading() })

@Composable
fun Eyebrow(text: String, color: Color = pal.muted) = Text(text.sentenceCased(), style = ui(TS.FOOTNOTE, FontWeight.Medium, color))

@Composable
fun Note(text: String, mono: Boolean = false, color: Color = pal.muted) =
    Text(text, style = if (mono) code(TS.FOOTNOTE, color = color) else ui(TS.CALLOUT, color = color))

@Composable
fun Lead(text: String, color: Color = pal.ink2) = Text(text, style = ui(TS.BODY, color = color))

@Composable
fun H1(text: String) =
    Text(text, style = ui(TS.LARGE, FontWeight.SemiBold, pal.ink, lh = 1.2f), modifier = Modifier.semantics { heading() })

@Composable
fun H2(text: String) = Text(text, style = ui(TS.TITLE, FontWeight.SemiBold, pal.ink, lh = 1.3f), modifier = Modifier.semantics { heading() })

@Composable
fun Tag2(text: String, color: Color) = Text(text, style = ui(TS.FOOTNOTE, FontWeight.Medium, color))

@Composable
fun FbText(t: String) = Text(t, style = ui(TS.BODY, color = pal.ink2))

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    Column(
        Modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(14.dp)).border(1.dp, p.line, RoundedCornerShape(14.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    Column(
        modifier.fillMaxWidth().background(p.surface, RoundedCornerShape(14.dp)).border(1.dp, p.line, RoundedCornerShape(14.dp)).padding(16.dp),
        content = content,
    )
}

@Composable
fun Callout(text: AnnotatedString) {
    Text(text, style = ui(TS.BODY, color = pal.ink), modifier = Modifier.fillMaxWidth().background(pal.sunk, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 12.dp))
}

@Composable
fun Callout(text: String) = Callout(AnnotatedString(text))

fun bold(s: String): AnnotatedString = buildAnnotatedString { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s) } }

sealed interface BtnStyle {
    data object Primary : BtnStyle
    data object Outline : BtnStyle
    data object Ok : BtnStyle
    data object Bad : BtnStyle
    data class Tinted(val c: Color) : BtnStyle
}

@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    s: BtnStyle = BtnStyle.Primary,
    small: Boolean = false,
    full: Boolean = true,
    enabled: Boolean = true,
) {
    val p = pal
    val (bg, fg, border) = when {
        !enabled -> Triple(p.sunk, p.muted, p.line)
        s == BtnStyle.Primary -> Triple(p.ink, p.bg, p.ink)
        s == BtnStyle.Outline -> Triple(Color.Transparent, p.ink, p.line2)
        s == BtnStyle.Ok -> Triple(p.ok, p.surface, p.ok)
        s == BtnStyle.Bad -> Triple(p.bad, p.surface, p.bad)
        else -> (s as BtnStyle.Tinted).c.let { Triple(it, p.surface, it) }
    }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(12.dp)
    Box(
        (if (full) modifier.fillMaxWidth() else modifier).heightIn(min = 48.dp)
            .offset { androidx.compose.ui.unit.IntOffset(0, if (pressed) 1.dp.roundToPx() else 0) }
            .alpha(if (pressed) 0.88f else 1f)
            .background(bg, shape).border(1.dp, border, shape)
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 14.dp else 18.dp, vertical = if (small) 8.dp else 13.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ui(if (small) TS.CALLOUT else TS.BODY, FontWeight.SemiBold, fg, lh = 1.3f), textAlign = TextAlign.Center)
    }
}

/** Zwei Knöpfe nebeneinander, gleich breit */
@Composable
fun BtnRow(content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
fun MonoLink(text: String, onClick: () -> Unit, color: Color = pal.accent) {
    Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.CenterStart) {
        Text(text.sentenceCased(), style = ui(TS.CALLOUT, FontWeight.Medium, color))
    }
}

@Composable
fun Chip(onClick: () -> Unit, color: Color = pal.ink, borderColor: Color = pal.line2, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(99.dp)
    Row(
        Modifier.heightIn(min = 48.dp).background(pal.surface, shape).border(1.dp, borderColor, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides color) { content() } }
}

/** Fortschrittssegmente eines Pfads */
@Composable
fun Segs(path: LearningPath) {
    val E = useE()
    val p = pal
    val c = p.tint(pathTint(path.color))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (id in path.sections) {
            val st = E.state.courses[id]
            if (st == null && E.C.section(id).soon) {
                Canvas(Modifier.weight(1f).height(4.dp)) {
                    drawRoundRect(p.line2, cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))))
                }
            } else {
                val col = when (st) { "done" -> c; "active" -> c.copy(alpha = 0.45f); else -> p.line2 }
                Box(Modifier.weight(1f).height(4.dp).background(col, RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** R-Balken mit 10 Segmenten */
@Composable
fun RBar(r: Double?) {
    val p = pal
    val on = if (r == null) 0 else (r * 10).roundToInt()
    val c = when {
        r == null -> p.line2
        r >= 0.9 -> p.ok
        r >= 0.75 -> p.warn
        else -> p.bad
    }
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "Erinnerung ${((r ?: 0.0) * 100).roundToInt()} %" }, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(10) { i -> Box(Modifier.weight(1f).height(3.dp).background(if (i < on) c else p.line2, RoundedCornerShape(1.dp))) }
    }
}

/** Wortmarke „packet loss“: Das „o“ ist das verlorene Bit, ein gestrichelter Ring wie im App-Icon. */
@Composable
fun Wordmark(size: Float = 15f) {
    val p = pal
    val st = mono(size, FontWeight.SemiBold, p.ink, lh = 1.2f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "Packet Loss" }) {
        Text("packet l", style = st, softWrap = false)
        Canvas(Modifier.width((size * 0.6f).dp).height((size * 0.56f).dp).offset(y = (size * 0.06f).dp)) {
            val lw = max(1.5f, size * 0.11f).dp.toPx()
            val ring = (size * 0.56f).dp.toPx()
            val r = (ring - lw) / 2
            drawCircle(p.accent, r, center = Offset(this.size.width / 2, this.size.height / 2),
                style = Stroke(lw, pathEffect = PathEffect.dashPathEffect(floatArrayOf((size * 0.12f).dp.toPx(), (size * 0.07f).dp.toPx()))))
        }
        Text("ss", style = st, softWrap = false)
    }
}

// MARK: Symbole (statt SF Symbols)

object Icons {
    val today = listOf(circleD(6f, 5f, 2f), circleD(6f, 19f, 2f), circleD(18f, 9f, 2f), "M6 7v10M18 11c0 4-6 3-11.5 6.5")
    val courses = listOf("M4 5.5C4 4.7 4.7 4 5.5 4H11v16H5.5A1.5 1.5 0 0 1 4 18.5z", "M20 5.5c0-.8-.7-1.5-1.5-1.5H13v16h5.5c.8 0 1.5-.7 1.5-1.5z")
    val memory = listOf("M2 12h3l2-6 3 12 3-15 3 15 2-6h4")
    val settings = listOf("M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0", circleD(16f, 6f, 2f), circleD(10f, 12f, 2f), circleD(18f, 18f, 2f))
    val flame = listOf("M12 21c-3.9 0-6-2.6-6-5.6 0-3.4 3-5.4 3.5-8.9 2.2 1.4 3.2 3.5 3.2 5.2 1-.6 1.6-1.7 1.8-2.9 2 1.6 3.5 3.8 3.5 6.6 0 3-2.1 5.6-6 5.6z")
    val bug = listOf(rectD(7f, 7f, 10f, 13f, 5f), "M9 7a3 3 0 0 1 6 0M12 11v9M7 12H3M21 12h-4M7 16H4M20 16h-3M7.5 9 5 7M16.5 9 19 7")
    val close = listOf("M6 6l12 12M18 6 6 18")
    val chevron = listOf("M9 5l7 7-7 7")
    val chevronDown = listOf("M5 9l7 7 7-7")
    val chevronLeft = listOf("M15 5l-7 7 7 7")
    val forward = listOf("M5 6l8 6-8 6zM17 6v12")
    val reset = listOf("M4 12a8 8 0 1 0 2.4-5.7", "M4 4v4h4")
    val puzzle = listOf("M10 3a2 2 0 0 1 4 0v2h4v4h-2a2 2 0 0 0 0 4h2v5H5v-5h2a2 2 0 0 0 0-4H5V5h5z")
}

// MARK: Inline-Code

/** `code` in Backticks → Mono mit Hintergrund */
@Composable
fun inline(text: String): AnnotatedString {
    val p = pal
    return buildAnnotatedString {
        text.split('`').forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(SpanStyle(fontFamily = Mono, fontSize = 0.94.em, background = p.codeBg)) { append(part) }
            else append(part)
        }
    }
}

// MARK: Code

private val kws = setOf(
    "function", "const", "let", "for", "of", "while", "if", "else", "return", "def", "in", "range",
    "True", "False", "true", "false", "func", "bool", "boolean", "int", "size_t", "foreach", "var",
    "für", "jedes", "wenn", "gib", "zurück",
)

private fun isWordChar(ch: Char) = ch.isLetterOrDigit() || ch == '_'

/** Einfache Hervorhebung wie `Highlight.render`: Schlüsselwörter und freistehende Zahlen */
fun highlight(src: String, kw: Color, num: Color): AnnotatedString = buildAnnotatedString {
    var word = StringBuilder()
    var prev = ' '
    var before = ' '
    fun flush() {
        if (word.isEmpty()) return
        val w = word.toString()
        when {
            w in kws -> withStyle(SpanStyle(color = kw)) { append(w) }
            w.all { it.isDigit() } && !(prev.isLetter() || prev == '_' || prev == '#') -> withStyle(SpanStyle(color = num)) { append(w) }
            else -> append(w)
        }
        word = StringBuilder()
    }
    for (ch in src) {
        if (isWordChar(ch)) {
            if (word.isEmpty()) prev = before
            word.append(ch)
        } else {
            flush(); append(ch)
        }
        before = ch
    }
    flush()
}

/** Code-Block mit Sprach-Tabs */
@Composable
fun CodeBlock(code: CodeByLang) {
    val E = useE()
    val p = pal
    val sel = E.state.langs.filter { code[it] != null }
    val list = sel.ifEmpty { listOf(code.keys.sorted().firstOrNull() ?: "") }
    val act = if (E.state.codeTab in list) E.state.codeTab else list[0]
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (list.size > 1) {
            Column {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (l in list) {
                        Column(
                            Modifier.width(IntrinsicSize.Max).heightIn(min = 48.dp).clickable(role = Role.Tab) { E.setCodeTab(l) }.padding(start = 12.dp, end = 12.dp, top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(E.C.langName(l), style = ui(TS.CALLOUT, FontWeight.Medium, if (l == act) p.ink else p.muted), softWrap = false)
                            Box(Modifier.height(2.dp).fillMaxWidth().background(if (l == act) p.ink else Color.Transparent))
                        }
                    }
                }
                Hairline()
            }
        }
        val shape = RoundedCornerShape(10.dp)
        Box(Modifier.fillMaxWidth().background(p.codeBg, shape).border(1.dp, p.line, shape).horizontalScroll(rememberScrollState())) {
            Text(
                highlight(code[act] ?: "", p.kw, p.num),
                style = code(TS.CALLOUT, color = p.ink, lh = 1.6f),
                softWrap = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

// MARK: Fuß der Session

enum class FootKind { PLAIN, OK, BAD, INFO }

@Composable
fun Foot(kind: FootKind = FootKind.PLAIN, content: @Composable ColumnScope.() -> Unit) {
    val p = pal
    val bg = when (kind) { FootKind.OK -> p.okSoft; FootKind.BAD -> p.badSoft; FootKind.INFO -> p.sunk; FootKind.PLAIN -> p.bg }
    Column(Modifier.fillMaxWidth().background(bg)) {
        Hairline()
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

// MARK: Add-ons

/** Kennzeichnet Abschnitte aus einem Add-on mit Herausgeber */
@Composable
fun AddonBadge(addon: Addon, color: Color) {
    Row(
        Modifier.background(color.copy(alpha = 0.1f), RoundedCornerShape(99.dp)).padding(horizontal = 7.dp, vertical = 3.dp)
            .semantics { contentDescription = "Add-on ${addon.name} von ${addon.publisher}" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        LineIcon(Icons.puzzle, color, Modifier.size(13.dp))
        Text("${addon.publisher} · ${addon.name}", style = ui(TS.FOOTNOTE, FontWeight.Medium, color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Schriftzug des Herausgebers (Logos aus dem Asset-Katalog gibt es hier nicht) */
@Composable
fun BrandMark(addon: Addon, color: Color, size: Float = 18f) {
    Text(addon.brand?.wordmark ?: addon.publisher,
        style = TextStyle(fontFamily = if (addon.brand?.serif == true) FontFamily.Serif else Sans, fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = color))
}

/** Markenband über Abschnitten eines Add-ons */
@Composable
fun BrandBanner(addon: Addon) {
    val p = pal
    val c = addon.brand?.let { p.tint(brandTint(it)) } ?: p.accent
    Row(
        Modifier.fillMaxWidth().background(c.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(44.dp).background(c, RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp)))
        Row(Modifier.weight(1f).padding(horizontal = 11.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(addon, c)
            Spacer(Modifier.weight(1f))
            Text("Add-on · ${addon.name}", style = ui(TS.FOOTNOTE, color = p.muted))
        }
    }
}

/** Farbiger Punkt */
@Composable
fun Dot(color: Color, size: Int = 6) = Box(Modifier.size(size.dp).background(color, RoundedCornerShape(50)))
