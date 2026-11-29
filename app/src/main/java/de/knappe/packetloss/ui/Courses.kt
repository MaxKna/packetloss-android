package de.knappe.packetloss.ui

// Tab „Kurse“: Lernpfade → Pfad-Detail → Abschnitt-Detail (CoursesView.swift / Courses.tsx)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.LearningPath
import de.knappe.packetloss.kernel.Lesson
import de.knappe.packetloss.kernel.NodeState
import de.knappe.packetloss.kernel.Route
import de.knappe.packetloss.kernel.Section
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.pathTint
import kotlin.math.max

@Composable
fun CoursesView() {
    val E = useE()
    val r = E.coursesPath.lastOrNull()
    val key = if (r == null) "list" else "$r:${E.coursesPath.size}"
    when (r) {
        null -> PathList()
        is Route.Path -> PathDetail(r.id, key)
        is Route.Sec -> SectionDetail(r.id, key)
    }
}

@Composable
private fun BackLink(text: String) {
    val E = useE()
    Text("← $text", style = mono(12.5f, color = pal.muted),
        modifier = Modifier.clickable(role = Role.Button) { E.setCoursesPath(E.coursesPath.dropLast(1)) }.padding(vertical = 4.dp))
}

@Composable
private fun PathList() {
    val E = useE()
    TabPage("list") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("${E.paths.size} lernpfade · ${E.paths.flatMap { it.sections }.toSet().size} abschnitte")
            H1("Lernpfade")
            Lead("Jeder Pfad ist eine empfohlene Reihenfolge. Jeden Abschnitt kannst du auch einzeln starten.", pal.muted)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = max(1, ((maxWidth.value + 12) / (158 + 12)).toInt())
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (row in E.paths.chunked(cols)) {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (P in row) PathTile(P, Modifier.weight(1f).fillMaxHeight())
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** Lernpfad als Kachel: Illustration in der Pfadfarbe, Name, Umfang, Fortschritt. */
@Composable
private fun PathTile(P: LearningPath, modifier: Modifier) {
    val E = useE()
    val p = pal
    val c = p.tint(pathTint(P.color))
    val done = P.sections.count { E.state.courses[it] == "done" }
    val active = P.sections.firstOrNull { E.state.courses[it] == "active" }
    val total = P.sections.sumOf { E.C.section(it).minutes }
    val home = E.state.path == P.id
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(p.surface).border(1.dp, if (home) c.copy(alpha = 0.45f) else p.line, shape)
            .clickable(role = Role.Button) { E.setCoursesPath(listOf(Route.Path(P.id))) }
            .semantics { contentDescription = "Lernpfad ${P.name} öffnen" },
    ) {
        Box(Modifier.fillMaxWidth().height(92.dp).background(c.copy(alpha = 0.08f))) {
            Illo(P.art, c, Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 16.dp))
            if (home) {
                Text("● startseite", style = mono(10.5f, FontWeight.Medium, c),
                    modifier = Modifier.padding(8.dp).background(p.surface.copy(alpha = 0.85f), RoundedCornerShape(99.dp)).padding(horizontal = 7.dp, vertical = 3.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.copy(alpha = 0.18f)))
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(P.name, style = sans(15.5f, FontWeight.SemiBold, p.ink, lh = 1.3f, ls = (-0.2f).sp2()), minLines = 2)
            Text("${P.sections.size} abschnitte · ${Fmt.dur(total)}", style = mono(11.5f, color = p.muted))
            Box(Modifier.padding(top = 2.dp)) { Segs(P) }
            when {
                active != null -> Text("weiter: ${E.C.section(active).name.lowercase()} →", style = mono(11.5f, color = c), maxLines = 1, overflow = TextOverflow.Ellipsis)
                done > 0 -> Text("$done von ${P.sections.size} fertig", style = mono(11.5f, color = p.muted), maxLines = 1)
                else -> Text("noch nicht begonnen", style = mono(11.5f, color = p.faint), maxLines = 1)
            }
        }
    }
}

/** Kopf mit blasser Illustration rechts oben */
@Composable
private fun Hero(art: String, color: Color, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        Illo(art, color, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-10).dp).size(150.dp, 100.dp).alpha(0.16f))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun PathDetail(pid: String, key: String) {
    val E = useE()
    val p = pal
    val P = E.path(pid) ?: E.paths.first()
    val c = p.tint(pathTint(P.color))
    val total = P.sections.sumOf { E.C.section(it).minutes }
    TabPage(key) {
        BackLink("lernpfade")
        Hero(P.art, c) {
            Eyebrow("pfad/${P.id}")
            H1(P.name, big = true)
            Lead(P.desc)
            Text("${P.sections.size} abschnitte · ${Fmt.dur(total)}", style = mono(12f, color = p.muted))
            Segs(P)
            if (E.state.path == pid) Text("● auf deiner startseite", style = mono(12f, color = c))
            else Btn("Auf die Startseite", { E.setHomePath(pid) }, s = BtnStyle.Outline, small = true, full = false)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("abschnitte · empfohlene reihenfolge, jeder einzeln startbar")
            Column {
                P.sections.forEachIndexed { i, sid ->
                    SectionRow(sid, i, P)
                    Hairline()
                }
            }
        }
    }
}

@Composable
private fun StatusText(sid: String) {
    val E = useE()
    val p = pal
    val s = E.C.section(sid)
    val st = E.state.courses[sid]
    val (t, c) = when {
        st == "done" -> "fertig" to p.ok
        st == "active" -> "aktiv" to p.tint(E.colorOf(sid))
        s.soon -> if (sid in E.state.watch) "vorgemerkt" to p.warn else "bald" to p.faint
        else -> "verfügbar" to p.ink
    }
    Text(t, style = mono(12f, color = c), maxLines = 1)
}

@Composable
private fun SectionRow(sid: String, idx: Int, P: LearningPath) {
    val E = useE()
    val p = pal
    val s = E.C.section(sid)
    val others = E.pathsOf(sid).filter { it.id != P.id }
    val soon = s.soon && E.state.courses[sid] == null
    val c = p.tint(E.colorOf(sid, P))
    val addon = E.C.addonOf(sid)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { E.setCoursesPath(E.coursesPath + Route.Sec(sid)) }.padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("§${Fmt.pad(idx + 1)}", style = mono(12f, color = c), modifier = Modifier.width(36.dp).padding(top = 3.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (addon != null) AddonBadge(addon, c)
            Text(s.name, style = sans(16f, FontWeight.SemiBold, if (soon) p.muted else p.ink))
            Text("${s.sub} · ${s.lessons.size} lektionen" + (if (others.isNotEmpty()) " · auch in ${others.joinToString(", ") { it.short }}" else ""),
                style = sans(13f, color = p.muted))
        }
        Box(Modifier.padding(top = 3.dp)) { StatusText(sid) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionDetail(sid: String, key: String) {
    val E = useE()
    val p = pal
    // -2 = Standard (aktuelle Lektion offen), -1 = alle zu, sonst offene Zeile
    var openRow by remember(key) { mutableIntStateOf(-2) }
    val s = E.C.section(sid)
    val st = E.state.courses[sid]
    val first = E.coursesPath.firstOrNull()
    val fromPath = (first as? Route.Path)?.let { E.path(it.id) }
    val P = if (fromPath != null && sid in fromPath.sections) fromPath else E.homePathFor(sid)
    val c = p.tint(E.colorOf(sid, P))
    val others = E.pathsOf(sid).filter { it.id != P.id }
    val addon = E.C.addonOf(sid)
    TabPage(key) {
        BackLink(P.name.lowercase())
        if (addon?.brand != null) BrandBanner(addon)
        Hero(s.art, c) {
            Eyebrow("§${Fmt.pad(P.sections.indexOf(sid) + 1)} · ${s.level.lowercase()} · ${s.lessons.size} lektionen · ${Fmt.dur(s.minutes)}")
            if (addon != null && addon.brand == null) AddonBadge(addon, c)
            H1(s.name, big = true)
            Lead(s.desc)
            if (others.isNotEmpty()) Text("auch im pfad ${others.joinToString(", ") { it.name }}", style = mono(12f, color = p.muted))
        }
        Panel { StartPanel(sid, s, st, c) }
        s.learn?.let { learn ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label2("lernziele")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (x in learn) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("→", style = mono(14f, color = c), modifier = Modifier.width(18.dp))
                        Text(x, style = sans(14.5f, color = p.ink))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("voraussetzungen")
            if (s.prereq.isEmpty()) Note("Keine. Du kannst direkt einsteigen.")
            else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (pid in s.prereq) {
                        val met = E.state.courses[pid] != null
                        Chip({ E.setCoursesPath(E.coursesPath + Route.Sec(pid)) }, borderColor = if (met) p.ok.copy(alpha = 0.4f) else p.line2) {
                            Text((if (met) "✓ " else "") + E.C.section(pid).name, style = mono(12.5f, color = if (met) p.ok else p.ink))
                        }
                    }
                }
                Note("Empfohlen, aber keine Pflicht.")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("lektionen · eine pro tag")
            if (s.allReal) LessonRail(sid, c, openRow) { openRow = it }
            else Note("${s.lessons.size} Lektionen werden gerade erstellt.")
        }
    }
}

@Composable
private fun StartPanel(sid: String, s: Section, st: String?, c: Color) {
    val E = useE()
    val p = pal
    if (s.soon && st == null) {
        val w = sid in E.state.watch
        Lead("Dieser Abschnitt ist in Arbeit. Merk ihn dir vor, dann siehst du ihn, sobald er fertig ist.", p.ink)
        Btn(if (w) "✓ Vorgemerkt" else "Vormerken", { E.toggleWatch(sid) }, s = BtnStyle.Outline, small = true, full = false)
        return
    }
    if (st == "done") {
        val due = E.C.atomsOf(sid).count(E::isDue)
        Eyebrow("status: fertig")
        Lead("Die Konzepte sind in der Wiederholung" + (if (due > 0) ", $due davon heute fällig." else " und gerade nicht fällig."), p.ink)
        RBar(E.topicR(sid))
        if (due > 0) Btn("Diesen Abschnitt wiederholen", { E.startSession(SessionKind.REVIEW, topic = sid) }, small = true, full = false)
        return
    }
    if (st == "active") {
        val next = E.nextLesson(sid)
        val playable = next != null && s.isPlayable(next)
        val hasPlacement = E.C.placement[sid] != null
        val f = s.firstPlayable
        Eyebrow("status: aktiv")
        Lead(
            if (next != null) "Nächste Lektion: ${Fmt.pad(next + 1)} · ${s.lessons.getOrNull(next)?.t ?: ""}" + (if (playable) "" else ". Noch nicht spielbar.")
            else "Alle Lektionen erledigt. Die Konzepte sind in der Wiederholung.", p.ink,
        )
        when {
            next != null && playable && E.lockedToday(sid, next) -> Text("ab morgen frei · eine lektion pro tag", style = mono(12f, color = p.muted))
            next != null && playable -> Btn("Lektion ${Fmt.pad(next + 1)} starten →", { E.startSession(SessionKind.LESSON, topic = sid, lesson = next) },
                s = BtnStyle.Tinted(c), small = true, full = false)
            f != null -> Btn("Lektion ${Fmt.pad(f + 1)} nochmal üben →", { E.startSession(SessionKind.LESSON, topic = sid, lesson = f) },
                s = BtnStyle.Outline, small = true, full = false)
        }
        if (hasPlacement) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (E.state.place != null) {
                    Text("einstufung: ${E.placeCount("known")} bekannt · ${E.placeCount("partial")} kürzer · ${E.placeCount("new")} neu ·",
                        style = mono(12f, color = p.muted), modifier = Modifier.weight(1f, fill = false))
                    MonoLink("neu einstufen", { E.startSession(SessionKind.PLACEMENT, topic = sid) })
                } else {
                    Text("vorwissen?", style = mono(12f, color = p.muted))
                    MonoLink("einstufung nachholen", { E.startSession(SessionKind.PLACEMENT, topic = sid) })
                }
            }
        }
        return
    }
    val f = s.firstPlayable
    if (f != null) {
        val pl = E.C.placement[sid]
        if (pl != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Btn("Mit Einstufung starten", { E.startSection(SessionKind.PLACEMENT, sid) }, s = BtnStyle.Tinted(c))
                Note("${pl.size} Fragen, ca. 3 min. Für alle mit Vorwissen. Was du schon kannst, überspringst du.")
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Btn("Von vorn beginnen", { E.startSection(SessionKind.LESSON, sid) }, s = if (pl != null) BtnStyle.Outline else BtnStyle.Tinted(c))
            Note("Startet direkt mit Lektion ${Fmt.pad(f + 1)}. Ohne Vorwissen der beste Weg.")
        }
        return
    }
    Eyebrow("status: verfügbar")
    Lead("Für diesen Abschnitt gibt es noch keine spielbaren Lektionen.", p.ink)
}

/** Lektionen als Schiene mit Punkten (wie ein Commit-Graph). */
@Composable
private fun LessonRail(sid: String, color: Color, openRow: Int, setOpenRow: (Int) -> Unit) {
    val E = useE()
    val p = pal
    val s = E.C.section(sid)
    val states = E.nodeStates(sid)
    val curIdx = states.indexOf(NodeState.CURRENT)
    val cur = if (openRow != -2) openRow else curIdx
    val n = s.lessons.size
    Column {
        s.lessons.forEachIndexed { i, L ->
            val ns = states[i]
            val open = cur == i
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.width(36.dp).fillMaxHeight()) {
                    val x = 18.dp.toPx()
                    val cy = 18.5f.dp.toPx()
                    val top = if (i == 0) cy else 0f
                    val bottom = if (i == n - 1) cy else size.height
                    if (bottom > top) drawLine(p.line2, Offset(x, top), Offset(x, bottom), 1.dp.toPx())
                    val r = 5.5f.dp.toPx()
                    when (ns) {
                        NodeState.DONE -> drawCircle(color, r, Offset(x, cy))
                        NodeState.CURRENT -> { drawCircle(color.copy(alpha = 0.22f), 9.5f.dp.toPx(), Offset(x, cy)); drawCircle(color, r, Offset(x, cy)) }
                        NodeState.KNOWN -> {
                            drawCircle(p.bg, 4.75f.dp.toPx(), Offset(x, cy))
                            drawCircle(color, 4.75f.dp.toPx(), Offset(x, cy), style = Stroke(1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx()))))
                        }
                        NodeState.LOCKED -> {
                            drawCircle(p.bg, 4.75f.dp.toPx(), Offset(x, cy))
                            drawCircle(p.line2, 4.75f.dp.toPx(), Offset(x, cy), style = Stroke(1.5f.dp.toPx()))
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 37.dp).clickable(role = Role.Button) { setOpenRow(if (open) -1 else i) }.padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(Fmt.pad(i + 1), style = mono(12f, color = if (ns == NodeState.CURRENT) color else p.faint))
                        Text(L.t ?: "In Arbeit", style = sans(15f, if (ns == NodeState.CURRENT) FontWeight.SemiBold else FontWeight.Medium,
                            if (ns == NodeState.LOCKED) p.muted else p.ink), modifier = Modifier.weight(1f))
                        Text("${L.min} min", style = mono(12f, color = p.faint), maxLines = 1)
                    }
                    if (open) {
                        Column(Modifier.padding(start = 30.dp, bottom = 14.dp).padding(start = 0.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LessonDetail(sid, i, ns, L, color)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonDetail(sid: String, i: Int, ns: NodeState, L: Lesson, color: Color) {
    val E = useE()
    val p = pal
    @Composable fun status(t: String) = Text(t, style = mono(12f, color = p.muted))
    if (L.k.isNotEmpty()) Text(L.k, style = sans(14f, color = p.ink2))
    if (E.lockedToday(sid, i) && ns == NodeState.CURRENT) {
        status("status: ab morgen frei · eine lektion pro tag")
    } else if (E.C.section(sid).isPlayable(i) && ns != NodeState.LOCKED) {
        val known = E.placeResult(sid, i) == "known"
        val learned = E.lessonLearned(sid, i)
        status(if (known) "status: laut einstufung bekannt" else if (learned) "status: erledigt" else "status: bereit")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Btn((if (known) "Trotzdem ansehen" else if (learned) "Nochmal üben" else "Starten") + " →",
                { E.startSection(SessionKind.LESSON, sid, i) }, s = BtnStyle.Tinted(color), small = true, full = false)
            if (E.C.placement[sid] != null && E.state.place == null && !learned) {
                MonoLink("erst einstufen · 3 min", { E.startSection(SessionKind.PLACEMENT, sid) })
            }
        }
    } else {
        status(when (ns) {
            NodeState.DONE -> "status: erledigt · konzepte in der wiederholung"
            NodeState.KNOWN -> "status: laut einstufung bekannt · direkt in der wiederholung"
            NodeState.CURRENT -> "status: als nächstes · im prototyp noch nicht gebaut"
            NodeState.LOCKED -> "status: gesperrt · wird frei nach ${Fmt.pad(i)}"
        })
    }
}

private fun Float.sp2() = androidx.compose.ui.unit.TextUnit(this, androidx.compose.ui.unit.TextUnitType.Sp)
