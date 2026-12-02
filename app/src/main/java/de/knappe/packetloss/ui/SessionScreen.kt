package de.knappe.packetloss.ui

// Session-Bildschirm: Lektion, Wiederholung, Einstufung (SessionView.swift / Session.tsx)

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.Flip
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.Question
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.StepCheck
import de.knappe.packetloss.kernel.StreakResult
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.roundToLong

@Composable
fun SessionScreen(S: SessionModel) {
    val E = useE()
    val p = pal
    val color = p.tint(E.colorOfSession(S))
    val addon = if (S.kind == SessionKind.LESSON) E.C.addonOf(S.section) else null
    val total = S.steps.size
    val n = min(S.i + 1, total)
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Column560 {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Symbol bündig mit dem Seitenrand, Tippfläche 48 dp
                Box(Modifier.offset(x = (-13).dp).size(48.dp).clickable(role = Role.Button) { E.endSession() }.semantics { contentDescription = "Session beenden" },
                    contentAlignment = Alignment.Center) { LineIcon(Icons.close, p.muted, Modifier.size(22.dp)) }
                Box(Modifier.weight(1f).height(4.dp).background(p.line, RoundedCornerShape(2.dp))) {
                    Box(Modifier.fillMaxWidth(S.progress.toFloat()).height(4.dp).background(color, RoundedCornerShape(2.dp)))
                }
                Text(if (S.atEnd) "fertig" else "${Fmt.pad(n)}/${Fmt.pad(total)}", style = code(TS.FOOTNOTE, color = p.muted))
            }
            if (addon?.brand != null) Box(Modifier.padding(bottom = 6.dp)) { BrandMark(addon, color, 15f) }
        }
        key(S.i, S.atEnd) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column560(Modifier.padding(top = 20.dp, bottom = 28.dp), gap = 20) { SessionContent(S, color) }
            }
        }
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) { FootView(S) }
        }
    }
}

@Composable
private fun ColumnScope.SessionContent(S: SessionModel, color: Color) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    if (S.atEnd) {
        when (S.kind) {
            SessionKind.PLACEMENT -> PlacementResults(S)
            SessionKind.SHOWCASE -> ShowcaseEnd(S)
            else -> Results(S)
        }
        return
    }
    if (S.kind == SessionKind.SHOWCASE) ShowcaseTag(S, color)
    when (val st = S.current!!) {
        is Step.CardSearch -> ExploreView(S, st.p, color)
        is Step.Doubling -> ExploreView(S, st.p, color)
        is Step.Name -> ExploreView(S, st.p, color)
        is Step.Topology -> TopologyView(S, st.p, color)
        is Step.Sort -> SortView(S, st.p, color)
        is Step.Match -> MatchView(S, st.p, color)
        is Step.Subnet -> SubnetView(S, st.p, color)
        is Step.Trace -> TraceView(S, st.p, color)
        is Step.Fill -> FillView(S, st.p, color)
        is Step.Bugline -> BuglineView(S, st.p, color)
        is Step.Stepper -> StepperView(S, st.p, color)
        is Step.Git -> GitView(S, st.p, color)
        is Step.Sequence -> SequenceView(S, st.p, color)
        is Step.Estimate -> EstimateView(S, st.p, color)
        is Step.Buckets -> BucketsView(S, st.p, color)
        is Step.Terminal -> TerminalView(S, st.p, color)
        is Step.Packet -> PacketView(S, st.p, color)
        is Step.Sim -> SimView(S, st.p, color)
        Step.Offer -> Offer(S)
        else -> QuestionBody(S, st, color)
    }
}

/** Rundgang: welcher Schritttyp, woher das Beispiel stammt, Überspringen */
@Composable
private fun ShowcaseTag(S: SessionModel, color: Color) {
    val E = useE()
    val it = S.showcase.getOrNull(S.i) ?: return
    val sec = E.C.sections[it.section]
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag2("Rundgang · ${it.label} · ${it.type}", color)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) { Note("Beispiel aus ${sec?.name ?: it.section} · Lektion ${Fmt.pad(it.lesson + 1)}") }
            Btn(if (S.i + 1 < S.steps.size) "Überspringen" else "Beenden", { S.next() }, s = BtnStyle.Outline, small = true, full = false)
        }
    }
}

@Composable
private fun ShowcaseEnd(S: SessionModel) {
    H2("Rundgang beendet")
    Lead("${if (S.steps.size == 1) "Ein Schritttyp" else "${S.steps.size} Schritttypen"} angesehen. Der Lernstand ist unverändert.")
}

@Composable
private fun Offer(S: SessionModel) {
    val E = useE()
    val known = E.placeResult(S.section, S.lessonIndex) == "known"
    Tag2("Aus deiner Einstufung", pal.muted)
    H2(if (known) "Das kennst du schon" else "Einiges davon kennst du schon")
    Lead(if (known) "Laut Einstufung kennst du diese Lektion. Ihre Konzepte sind schon für eine Wiederholung eingeplant. Du kannst sie trotzdem ganz durchgehen oder direkt zu den Abfragen springen."
    else "Du kannst den Teil zum Ausprobieren überspringen und direkt zu den Abfragen gehen. Richtige Antworten starten dann eine Stufe höher.")
}

// MARK: Fuß

/** Fuß im Rahmen der zentrierten Spalte */
@Composable
private fun FootC(kind: FootKind = FootKind.PLAIN, content: @Composable ColumnScope.() -> Unit) {
    Foot(kind) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 528.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
private fun FootView(S: SessionModel) {
    val E = useE()
    if (S.atEnd) { FootC { Btn(if (S.kind == SessionKind.SHOWCASE) "Fertig" else "Zum Pfad", { E.endSession() }) }; return }
    when (val st = S.current!!) {
        is Step.Sort -> FootC { if (S.sortDone) Btn("Weiter", { S.next() }) else Btn("Prüfen", { S.sortCheck() }) }
        is Step.Match -> FootC {
            if (S.matchDone) Btn("Weiter", { S.next() })
            else Btn(if (S.matchComplete) "Prüfen" else "Erst alle zuordnen", { S.matchCheck() }, enabled = S.matchComplete)
        }
        is Step.Subnet -> FootC {
            when {
                S.exploreReady -> Btn("Weiter", { S.next() })
                StepCheck.subnetAsk(st.p) != null -> Btn("Prüfen", { S.subnetCheck() })
                else -> Btn("Erst den Regler bewegen", { }, enabled = false)
            }
        }
        is Step.Trace -> FootC {
            when {
                S.traceDone(st.p) -> Btn("Weiter", { S.next() })
                S.traceCanGo(st.p) -> Btn("Nächster Schritt", { S.traceNext(st.p) })
                else -> Btn("Erst das Gerät antippen", { }, enabled = false)
            }
        }
        is Step.Fill -> FootC {
            if (S.fillDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn(if (S.fillComplete) "Prüfen" else "Erst alle Lücken füllen", { S.fillCheck() }, Modifier.weight(1f), enabled = S.fillComplete) }
        }
        is Step.Bugline -> FootC {
            if (S.bugDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn(if (S.bugSel != null) "Prüfen" else "Erst eine Zeile antippen", { S.bugCheck() }, Modifier.weight(1f), enabled = S.bugSel != null) }
        }
        is Step.Stepper -> FootC {
            BtnRow {
                Btn("Zurück", { S.stepBack() }, Modifier.weight(1f), s = BtnStyle.Outline, enabled = S.stepFrame > 0)
                when {
                    S.stepDone(st.p) -> Btn("Weiter", { S.next() }, Modifier.weight(1f))
                    S.stepCanGo(st.p) -> Btn("Nächster Schritt", { S.stepNext() }, Modifier.weight(1f))
                    else -> Btn("Erst den Wert wählen", { }, Modifier.weight(1f), enabled = false)
                }
            }
        }
        is Step.Git -> FootC {
            when {
                S.gitDone -> Btn("Weiter", { S.next() })
                st.p.options == null -> Btn("Ausführen", { S.gitRun() })
                else -> RevealRow(S) { Btn(if (S.gitPick != null) "Prüfen" else "Erst eine Option wählen", { S.gitCheck() }, Modifier.weight(1f), enabled = S.gitPick != null) }
            }
        }
        is Step.Sequence -> FootC {
            if (S.seqDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn(if (S.seqComplete) "Prüfen" else "Erst alle Nachrichten legen", { S.seqCheck() }, Modifier.weight(1f), enabled = S.seqComplete) }
        }
        is Step.Estimate -> FootC {
            if (S.estDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn("Prüfen", { S.estCheck() }, Modifier.weight(1f)) }
        }
        is Step.Buckets -> FootC {
            if (S.bkDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn(if (S.bkComplete) "Prüfen" else "Erst alles einsortieren", { S.bkCheck() }, Modifier.weight(1f), enabled = S.bkComplete) }
        }
        is Step.Terminal -> FootC {
            if (S.termDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn("Erst den passenden Befehl ausführen", { }, Modifier.weight(1f), enabled = false) }
        }
        is Step.Packet -> FootC {
            if (S.pktDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn("Erst das Feld antippen", { }, Modifier.weight(1f), enabled = false) }
        }
        is Step.Sim -> FootC {
            if (S.simDone) Btn("Weiter", { S.next() })
            else RevealRow(S) { Btn(if (S.simCanCheck) "Prüfen" else "Erst eine Antwort wählen", { S.simCheck() }, Modifier.weight(1f), enabled = S.simCanCheck) }
        }
        is Step.Topology, is Step.CardSearch, is Step.Doubling, is Step.Name -> {
            if (st is Step.Topology && st.p.ask != null && S.topologyExplored(st.p) && !S.askStarted) {
                FootC { Btn("Zur Frage", { S.startAsk(st.p) }) }
                return
            }
            val label = when {
                S.exploreReady -> "Weiter"
                st is Step.Doubling -> "Erst verdoppeln"
                st is Step.Topology -> if (st.p.ask != null && S.askStarted) "Erst das Gerät antippen" else "Erst die Geräte erkunden"
                else -> "Erst die Karte finden"
            }
            FootC { Btn(label, { S.next() }, enabled = S.exploreReady) }
        }
        Step.Offer -> FootC {
            if (S.canSkip) BtnRow {
                Btn("Alles machen", { S.next() }, Modifier.weight(1f), s = BtnStyle.Outline)
                Btn("Zu den Abfragen", { S.skipExplore() }, Modifier.weight(1f))
            } else Btn("Weiter", { S.next() })
        }
        is Step.Cp -> FootC {
            BtnRow {
                Btn("Weiß ich nicht", { S.cpAnswer(true) }, Modifier.weight(1f), s = BtnStyle.Outline)
                Btn("Weiter", { S.cpAnswer(false) }, Modifier.weight(1f), enabled = S.sel != null)
            }
        }
        else -> QuestionFoot(S, st)
    }
}

@Composable
private fun QuestionFoot(S: SessionModel, st: Step) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    val p = pal
    val q = S.question(st) ?: return
    if (!S.checked) {
        FootC {
            if (st.isCheck) BtnRow {
                Btn("Weiß ich nicht", { S.unknown() }, Modifier.weight(1f), s = BtnStyle.Outline)
                Btn("Prüfen", { S.check() }, Modifier.weight(1f), enabled = S.canCheck)
            } else Btn("Prüfen", { S.check() }, enabled = S.canCheck)
        }
        return
    }
    if (st.isCheck) {
        if (S.ok == true) {
            FootC(FootKind.OK) {
                Text("✓ Richtig, das kennst du schon", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ok))
                if (S.canSkip) {
                    FbText(q.explain + " Du kannst das Entdecken überspringen. Die Abfragen kommen trotzdem, und richtige Antworten starten dann eine Stufe höher.")
                    BtnRow {
                        Btn("Alles machen", { S.next() }, Modifier.weight(1f), s = BtnStyle.Outline)
                        Btn("Überspringen", { S.skipExplore() }, Modifier.weight(1f), s = BtnStyle.Ok)
                    }
                } else {
                    // Basic: immer alle Schritte
                    FbText(q.explain + " Die Lektion festigt es trotzdem Schritt für Schritt.")
                    Btn("Weiter", { S.next() }, s = BtnStyle.Ok)
                }
            }
        } else {
            FootC(FootKind.INFO) {
                Text("Kein Problem", style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink))
                FbText("Genau das baust du in den nächsten Minuten selbst auf. Am Ende kannst du diese Frage beantworten.")
                Btn("Los geht’s", { S.next() })
            }
        }
        return
    }
    val ok = S.ok == true
    val isQ = st is Step.Q
    val retry = st is Step.Q && st.retry
    val sched = when {
        !isQ -> null
        S.lastGraded != null -> "Nächste Abfrage in ${Fmt.days(S.lastGraded!!)}"
        retry -> "Sitzt besser. Die Planung bleibt bei morgen."
        else -> null
    }
    val why = if (!ok) q.why(S.sel) else null
    FootC(if (ok) FootKind.OK else FootKind.BAD) {
        Text(if (ok) "✓ Richtig" else "✗ Nicht ganz", style = ui(TS.HEADLINE, FontWeight.SemiBold, if (ok) p.ok else p.bad))
        if (!ok) Text(buildAnnotatedString {
            append("Richtig wäre: ")
            // Antworttext in Sans, auch bei Code-Optionen: die Rückmeldung soll ruhig lesbar bleiben
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = p.ink)) { append(q.rightText) }
        }, style = ui(TS.BODY, color = p.ink2))
        // Die gewählte Option ist oben schon rot markiert, darum hier nur der Grund
        if (!ok && why != null) FbText(why)
        // Nach „Richtig wäre: …“ nicht dieselbe Antwort noch einmal als Erklärung
        if (q.explain.isNotEmpty() && !(!ok && sameText(q.explain, q.rightText))) FbText(q.explain)
        if (!ok && isQ) Text("Kommt in dieser Session nochmal, anders gefragt.", style = ui(TS.FOOTNOTE, color = p.muted))
        if (ok && sched != null) Text(sched, style = ui(TS.FOOTNOTE, color = p.muted))
        Btn("Weiter", { S.next() }, s = if (ok) BtnStyle.Ok else BtnStyle.Bad)
    }
}

// MARK: Fragen

@Composable
private fun QuestionBody(S: SessionModel, st: Step, color: Color) {
    val E = useE()
    val p = pal
    val q = S.question(st) ?: return
    val code = E.C.codeFor(q.codeRef)
    when (st) {
        is Step.Cp -> Tag2("Einstufung · Frage ${st.i + 1}/${S.steps.size} · Lektion ${Fmt.pad((q.lesson ?: 0) + 1)}", p.muted)
        is Step.Check -> Tag2("Einstufung · wird nicht bewertet", p.muted)
        is Step.Predict -> Tag2("Vorhersage", color)
        is Step.Q -> when {
            st.retry -> Tag2("Nochmal · anders gefragt", p.bad)
            st.review -> Tag2("Wiederholung · ${E.C.section(E.C.atom(st.atom).topic).name}", p.warn)
            else -> Tag2(if (q.kind == "transfer") "Abfrage · anwenden" else "Abfrage", color)
        }
        else -> Unit
    }
    if (st.isCheck) {
        H2("Weißt du das schon?")
        Lead(if (S.canSkip) "Wenn ja, überspringst du den Entdecken-Teil und gehst direkt zu den Abfragen."
        else "Probier es einfach. Danach geht es mit der Lektion weiter.")
    }
    q.image?.let { img ->
        val shape = RoundedCornerShape(12.dp)
        Box(Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line, shape).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            DeviceGlyph(img, Modifier.height(120.dp).aspectRatio(1.5f), accent = color)
        }
    }
    // Stufe statt freier Größe: in der Einstufungsfrage Zeilentitel, sonst Überschrift
    if (st.isCheck) Text(q.prompt, style = ui(TS.HEADLINE, FontWeight.SemiBold, p.ink)) else H2(q.prompt)
    if (code != null) CodeBlock(code)
    if (q.type == "fill") Fill(S, q, color) else Options(S, q)
}

@Composable
private fun Options(S: SessionModel, q: Question) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    val p = pal
    val opts = q.options
    val ans = q.answerIndex
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in S.perm) {
            val selected = S.sel == i
            val right = S.checked && i == ans
            val wrong = S.checked && selected && i != ans
            val (bg, border, bw) = when {
                right -> Triple(p.okSoft, p.ok, 2)
                wrong -> Triple(p.badSoft, p.bad, 2)
                selected -> Triple(p.surface, p.ink, 2)
                else -> Triple(p.surface, p.line2, 1)
            }
            val shape = RoundedCornerShape(12.dp)
            Text(
                opts[i], style = if (q.mono) code(TS.BODY, color = p.ink) else ui(TS.BODY, color = p.ink),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).background(bg, shape).border(bw.dp, border, shape)
                    .clickable(enabled = !S.checked, role = Role.RadioButton) { S.select(i) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fill(S: SessionModel, q: Question, color: Color) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    val p = pal
    val parts = (q.sentence ?: "").split("___")
    val tokens = q.options
    val sel = S.sel
    val blank = if (sel != null && sel >= 0) tokens[sel] else "      "
    val c = if (S.checked) (if (S.ok == true) p.ok else p.bad) else color
    Text(buildAnnotatedString {
        append(parts.getOrElse(0) { "" })
        withStyle(SpanStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, color = c, textDecoration = TextDecoration.Underline)) { append(" $blank ") }
        if (parts.size > 1) append(parts[1])
    }, style = ui(TS.BODY, color = p.ink, lh = 2f))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (i in S.perm) {
            val shape = RoundedCornerShape(8.dp)
            Text(tokens[i], style = code(TS.CALLOUT, color = p.ink),
                modifier = Modifier.alpha(if (S.sel == i) 0f else 1f).heightIn(min = 48.dp).background(p.surface, shape).border(1.dp, p.line2, shape)
                    .clickable(enabled = !S.checked && S.sel != i, role = Role.Button) { S.select(i) }
                    .padding(horizontal = 14.dp, vertical = 12.dp))
        }
    }
}

// MARK: Entdecken

@Composable
private fun ExploreHeader(tag: String, step: LessonStep, color: Color) {
    Tag2(tag, color)
    step.title?.let { H2(it) }
    step.lead?.let { Lead(it) }
}

@Composable
private fun GameHead(target: Int, counter: String) {
    val p = pal
    Row(verticalAlignment = Alignment.Bottom) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = p.muted, fontSize = TS.BODY.sans.sp, fontFamily = Sans)) { append("Gesucht ") }
            withStyle(SpanStyle(fontFamily = Mono, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = p.ink)) { append("$target") }
        }, modifier = Modifier.weight(1f))
        Text(counter, style = code(TS.FOOTNOTE, color = p.muted))
    }
}

@Composable
private fun PCard(label: String, up: Boolean, hit: Boolean, out: Boolean, hint: String?, enabled: Boolean, aria: String, onClick: () -> Unit, modifier: Modifier) {
    val p = pal
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier.aspectRatio(3f / 4f).alpha(if (out) 0.25f else 1f).background(if (up) p.surface else p.sunk, shape)
            .border(if (hit) 2.dp else 1.dp, if (hit) p.ok else p.line2, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = aria },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(label, style = mono(18f, FontWeight.Medium, if (hit) p.ok else if (up) p.ink else p.muted))
        if (hint != null) Text(hint, style = code(TS.FOOTNOTE, color = p.muted), maxLines = 1, softWrap = false)
    }
}

@Composable
private fun CardGrid(n: Int, cols: Int, card: @Composable (Int, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (start in 0 until n step cols) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in start until start + cols) if (i < n) card(i, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ExploreView(S: SessionModel, step: LessonStep, color: Color) {
    LocalTick.current // bei jeder Änderung der Session neu zeichnen
    val p = pal
    val cols = if (S.count <= 8) 4 else 5
    when {
        step.type == "explore.cardSearch" && step.sorted != true -> {
            val n = S.upUnsorted.size
            val total = S.count
            val t = S.target
            ExploreHeader("Entdecken", step, color)
            GameHead(t, "$n aufgedeckt")
            CardGrid(S.cards.size, cols) { i, m ->
                val v = S.cards[i]
                val up = i in S.upUnsorted
                PCard(if (up) "$v" else "?", up, up && v == t, false, null, !up && !S.found, if (up) "$v" else "verdeckte Karte", { S.flipUnsorted(i) }, m)
            }
            if (S.found) Callout(buildAnnotatedString {
                if (n == total) { append(bold("Alle $total aufgedeckt.")); append(" Das ist der schlimmste Fall: Die $t lag ganz hinten.") }
                else { append(bold("Gefunden nach $n Karte${if (n > 1) "n" else ""}.")); append(" Das war Glück. Im schlimmsten Fall liegt die $t ganz hinten, dann brauchst du alle $total.") }
                append(" Bei gemischten Karten hilft dir keine aufgedeckte Karte bei der nächsten.")
            })
        }
        step.type == "explore.cardSearch" -> {
            val f = S.flips
            val left = if (S.found) 1 else S.hi - S.lo + 1
            val mx = S.maxTries
            ExploreHeader("Entdecken", step, color)
            GameHead(S.target, "$f Versuch${if (f == 1) "" else "e"} · $left möglich")
            CardGrid(S.cards.size, cols) { i, m ->
                val v = S.cards[i]
                val u = S.upSorted[i]
                val out = u == null && (i < S.lo || i > S.hi)
                PCard(if (u != null) "$v" else "?", u != null, u == Flip.HIT, out && !S.found,
                    when (u) { Flip.HIGHER -> "höher ›"; Flip.LOWER -> "‹ tiefer"; else -> null },
                    u == null && !out && !S.found, if (u != null) "$v" else if (out) "ausgeschlossen" else "verdeckte Karte", { S.flipSorted(i) }, m)
            }
            if (!S.found && f > 0) Note("Ausgegraute Karten können es nicht mehr sein.")
            if (S.found) {
                Callout(buildAnnotatedString {
                    if (f <= mx) {
                        append(bold("Gefunden in $f Versuch${if (f == 1) "" else "en"}."))
                        append(" Jeder Versuch schließt etwa die Hälfte der übrigen Karten aus. Wer immer die Mitte nimmt, braucht bei ${S.count} Karten nie mehr als $mx.")
                    } else {
                        append(bold("Gefunden in $f Versuchen."))
                        append(" Tipp: Nimm immer die Mitte des Bereichs, der noch übrig ist. Dann fällt jedes Mal die Hälfte weg, und $mx Versuche reichen immer.")
                    }
                })
                Btn("Nochmal mit neuen Karten", { S.replaySorted() }, s = BtnStyle.Outline, small = true, full = false)
            }
        }
        step.type == "explore.doubling" -> {
            val n = S.dn
            val lg = Math.round(Math.log(n + 1.0) / Math.log(2.0))
            val show = S.lastOpDouble
            val million = (1L shl 20) - 1
            ExploreHeader("Entdecken", step, color)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("n =", style = code(TS.CALLOUT, color = p.muted))
                    Text(Fmt.int(n), style = mono(26f, FontWeight.Medium, p.ink, lh = 1.2f))
                }
                DblRow("Gemischt durchsuchen", Fmt.int(n), Fmt.time(n.toDouble()), if (show) "×2" else null, true)
                DblRow("Sortiert halbieren", "$lg", Fmt.time(lg.toDouble()), if (show) "+1" else null, false)
                BtnRow {
                    Btn("Verdoppeln", { S.doubleN() }, Modifier.weight(1f), s = BtnStyle.Outline, small = true, enabled = n < (1L shl 30))
                    Btn("Auf 1 Million", { S.jumpMillion() }, Modifier.weight(1f), s = BtnStyle.Outline, small = true, enabled = n < million)
                }
            }
            if (S.presses > 0) {
                if (n >= million) {
                    val size = if (n >= (1L shl 30) - 1) "einer Milliarde" else "${Fmt.int((n / 1e6).roundToLong())} Million" + (if (n >= 2_000_000) "en" else "")
                    Callout(buildAnnotatedString {
                        append("Bei rund $size Karten: "); append(bold(Fmt.time(n.toDouble()))); append(" gegen "); append(bold(Fmt.time(lg.toDouble()) + "."))
                        append(" Je größer n, desto weiter liegen die beiden auseinander.")
                    })
                } else Callout("Gemischt verdoppeln sich die Schritte mit n. Sortiert kommt bei jeder Verdopplung nur ein Schritt dazu.")
            }
            Note("Genau genommen wird aus n jeweils 2n + 1, damit beim Halbieren immer eine Mitte da ist.")
        }
        else -> {
            ExploreHeader("Benennen", step, color)
            Column {
                Hairline()
                for (it in step.items ?: emptyList()) {
                    Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.width(100.dp)) {
                            if (it.image != null) DeviceGlyph(it.image, Modifier.size(64.dp, 42.dp), accent = color)
                            else Text(it.symbol ?: "", style = mono(18f, FontWeight.Medium, color), softWrap = false)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(it.name ?: "", style = ui(TS.BODY, FontWeight.SemiBold, p.ink))
                            Text(it.desc ?: "", style = ui(TS.BODY, color = p.muted))
                        }
                    }
                    Hairline()
                }
            }
            step.note?.let { Callout(it) }
        }
    }
}

@Composable
private fun DblRow(label: String, steps: String, time: String, delta: String?, lin: Boolean) {
    val p = pal
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().background(p.surface, shape).border(1.dp, p.line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = ui(TS.BODY, color = p.muted))
            Text(steps, style = mono(22f, FontWeight.Medium, p.ink, lh = 1.2f))
            Text("$time im schlimmsten Fall", style = code(TS.FOOTNOTE, color = p.muted))
        }
        if (delta != null) Text(delta, style = code(TS.CALLOUT, FontWeight.Medium, if (lin) p.bad else p.ok),
            modifier = Modifier.background(if (lin) p.badSoft else p.okSoft, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

// MARK: Ergebnisse

@Composable
private fun KPIRow(items: List<Triple<String, String, Boolean>>) {
    val p = pal
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(p.surface, shape).border(1.dp, p.line, shape)) {
        items.forEachIndexed { i, (v, l, ok) ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(p.line))
            Column(Modifier.weight(1f).padding(14.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(v, style = code(TS.TITLE, FontWeight.Medium, if (ok) p.ok else p.ink, lh = 1.2f))
                Text(l, style = ui(TS.FOOTNOTE, color = p.muted))
            }
        }
    }
}

@Composable
private fun Results(S: SessionModel) {
    val E = useE()
    val p = pal
    val ids = S.firstOrder
    val okN = ids.count { S.first[it] == true }
    val left = E.dueAtoms().size
    val x = E.xpToday
    val goal = Engine.GOAL
    val goalHit = S.goalBefore < goal && x >= goal
    val sec = E.C.sections[S.section]
    val next = if (S.kind == SessionKind.LESSON) E.nextLesson(S.section) else null
    val L = next?.let { sec?.lessons?.getOrNull(it) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag2(if (S.kind == SessionKind.LESSON) "Lektion abgeschlossen" else "Wiederholung abgeschlossen", p.tint(E.colorOfSession(S)))
        H2(if (S.kind == SessionKind.LESSON) "${sec?.name ?: ""} · ${Fmt.pad(S.lessonIndex + 1)} ${sec?.lessons?.getOrNull(S.lessonIndex)?.t ?: ""}"
        else "${ids.size} Konzept${if (ids.size == 1) "" else "e"} wiederholt")
        Lead(if (okN == ids.size) "Alles beim ersten Versuch richtig." else "$okN von ${ids.size} beim ersten Versuch richtig. Der Rest kommt morgen wieder.", p.muted)
    }
    KPIRow(listOf(
        Triple("$okN/${ids.size}", "Korrekt", true),
        Triple("+${S.xp}", "XP", false),
        Triple("${min(x, goal)}/$goal", if (goalHit) "Tagesziel ✓" else "Tagesziel", x >= goal),
    ))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Week()
        val st = ui(TS.FOOTNOTE)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = p.muted)) { append("Streak ") }
            when (S.streakResult) {
                StreakResult.COUNTED -> {
                    withStyle(SpanStyle(color = p.ok, fontWeight = FontWeight.SemiBold)) { append("${E.state.streak} ${if (E.state.streak == 1) "Tag" else "Tage"}") }
                    withStyle(SpanStyle(color = p.muted)) { append(" · heute gezählt") }
                }
                StreakResult.ALREADY -> {
                    withStyle(SpanStyle(color = p.ok, fontWeight = FontWeight.SemiBold)) { append("${E.state.streak} Tage") }
                    withStyle(SpanStyle(color = p.muted)) { append(" · heute schon gezählt") }
                }
                else -> {
                    withStyle(SpanStyle(color = p.warn, fontWeight = FontWeight.SemiBold)) { append("offen") }
                    withStyle(SpanStyle(color = p.muted)) { append(" · noch $left Wiederholung${if (left > 1) "en" else ""} fällig, dann zählt der Tag") }
                }
            }
        }, style = st)
    }
    if (ids.isNotEmpty()) {
        Column {
            Label2("Planung · nächste Abfrage", Modifier.padding(bottom = 4.dp))
            for (id in ids) {
                val ok = S.first[id] == true
                val m = E.mem[id]
                Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (ok) "✓" else "✗", style = code(TS.FOOTNOTE, color = if (ok) p.ok else p.bad), modifier = Modifier.width(16.dp))
                    Text(E.C.atom(id).title, style = ui(TS.BODY, color = p.ink), modifier = Modifier.weight(1f))
                    Text("+${S.firstInt[id] ?: 0} d", style = code(TS.FOOTNOTE, color = p.ink), maxLines = 1)
                    Text("s${m?.let { Engine.stage(it) } ?: 1}", style = code(TS.FOOTNOTE, color = p.muted))
                }
                Hairline()
            }
        }
    }
    if (L != null && next != null) Note("Als Nächstes: ${Fmt.pad(next + 1)} · ${L.t ?: ""} · ${L.k.split(':').firstOrNull() ?: ""}")
}

private val DAY_NAMES = mapOf(
    DayOfWeek.MONDAY to "Mo", DayOfWeek.TUESDAY to "Di", DayOfWeek.WEDNESDAY to "Mi", DayOfWeek.THURSDAY to "Do",
    DayOfWeek.FRIDAY to "Fr", DayOfWeek.SATURDAY to "Sa", DayOfWeek.SUNDAY to "So",
)

@Composable
private fun Week() {
    val E = useE()
    val p = pal
    val on = E.state.streakHistory.toSet()
    Row(Modifier.fillMaxWidth().semantics { contentDescription = "Streak: ${E.shownStreak} Tage" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (off in -6..0) {
            val d = E.day + off
            val date = LocalDate.now().plusDays(off.toLong())
            val today = off == 0
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.widthIn(max = 36.dp).fillMaxWidth().let { if (today) it.border(1.dp, p.ink, RoundedCornerShape(8.dp)).padding(2.dp) else it }
                    .aspectRatio(1f).background(if (d in on) p.ok else p.sunk, shape).border(1.dp, if (d in on) p.ok else p.line, shape))
                Text(DAY_NAMES[date.dayOfWeek] ?: "", style = code(TS.FOOTNOTE, color = if (today) p.ink else p.muted), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun PlacementResults(S: SessionModel) {
    val E = useE()
    val p = pal
    val r = S.placeRes ?: emptyList()
    fun c(k: String) = r.count { it == k }
    // iOS bezieht sich hier fest auf O-Klassen; wie im Web gilt der eingestufte Abschnitt
    val sec = E.C.section(S.section)
    val lessons = sec.lessons
    val saved = lessons.withIndex().sumOf { (i, l) -> if (r.getOrNull(i) == "known") l.min else 0 }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tag2("Einstufung abgeschlossen", p.tint(E.colorOfSession(S)))
        H2("Dein Einstieg in ${sec.name}")
    }
    KPIRow(listOf(Triple("${c("known")}/${lessons.size}", "Lektionen bekannt", true), Triple("$saved min", "Lektionszeit gespart", false)))
    Column {
        Hairline()
        lessons.forEachIndexed { i, l ->
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Fmt.pad(i + 1), style = code(TS.FOOTNOTE, color = p.muted), modifier = Modifier.width(28.dp))
                Text(l.t ?: "", style = ui(TS.BODY, color = p.ink), modifier = Modifier.weight(1f))
                when (r.getOrNull(i)) {
                    "known" -> Text("Bekannt", style = ui(TS.FOOTNOTE, color = p.ok))
                    "partial" -> Text("Kürzer", style = ui(TS.FOOTNOTE, color = p.warn))
                    else -> Text("Neu", style = ui(TS.FOOTNOTE, color = p.muted))
                }
            }
            Hairline()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        @Composable fun tip(b: String, t: String) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(b, style = ui(TS.FOOTNOTE, FontWeight.SemiBold, p.muted))
            Text(t, style = ui(TS.BODY, color = p.ink))
        }
        tip("Bekannt", "Die Lektion entfällt. Ihre Konzepte steigen auf Stufe 3 ein und kommen in einer Woche als Wiederholung. Sitzen sie dann nicht, fallen sie normal zurück.")
        if (sec.level.trim().equals("Basic", ignoreCase = true)) tip("Kürzer", "In Basic-Abschnitten läuft die Lektion trotzdem ganz durch.")
        else tip("Kürzer", "Den Teil zum Ausprobieren kannst du überspringen. Die Abfragen bleiben.")
        tip("Neu", "Die ganze Lektion, wie gewohnt.")
    }
}


/** Gleicher Text bis auf Leerraum, Schlusspunkt und Groß-/Kleinschreibung */
internal fun sameText(a: String, b: String): Boolean {
    fun norm(x: String) = x.trim().trimEnd('.', '!').lowercase()
    return norm(a) == norm(b)
}
