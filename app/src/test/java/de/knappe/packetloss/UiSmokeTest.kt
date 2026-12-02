package de.knappe.packetloss

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.MemoryStore
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.decodeManifest
import de.knappe.packetloss.kernel.readCandidates
import de.knappe.packetloss.ui.EngineApp
import de.knappe.packetloss.ui.LocalPal
import de.knappe.packetloss.ui.Pal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Rauchtest der Oberfläche unter Robolectric: rendert alle Tabs und spielt Lektionen über die Bedienung durch. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class UiSmokeTest {
    @get:Rule val rule = createComposeRule()

    /** Echte Inhalte, wenn vorhanden, sonst das Beispielpaket */
    private fun content(): Content {
        val dirs = (File(repoRoot, "content-sources").listFiles() ?: emptyArray()).map { File(it, "content") }
            .filter { File(it, "manifest.json").isFile }.associateBy { decodeManifest(File(it, "manifest.json").readText()).id }
        if (dirs.isNotEmpty()) {
            val read = { p: String -> File(dirs.getValue(p.substringBefore('/')), p.substringAfter('/')).readText() }
            return Content(readCandidates(read, dirs.keys.toList(), BuildConfig.VERSION_NAME))
        }
        return Content(readCandidates(fsReader(File(repoRoot, "app/src/main/assets/content")), listOf("sample"), BuildConfig.VERSION_NAME))
    }

    private fun mount(E: Engine, dark: Boolean = false) {
        rule.setContent { CompositionLocalProvider(LocalPal provides Pal(dark)) { EngineApp(E) } }
        rule.waitForIdle()
    }

    private fun click(text: String) {
        val exact = rule.onAllNodesWithText(text)
        val n = if (exact.fetchSemanticsNodes().isNotEmpty()) exact[0] else rule.onAllNodesWithText(text, substring = true)[0]
        try { n.performScrollTo() } catch (_: AssertionError) { /* nicht in einer Scroll-Ansicht (Tabbar, Fuß) */ }
        n.performClick()
        rule.waitForIdle()
    }

    @Test fun tabsUndEineLektionUeberDieBedienung() {
        val C = content()
        val E = Engine(C, MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
        mount(E)
        rule.onNodeWithText("Starte einen Abschnitt im Tab Kurse.").assertIsDisplayed()
        click("Kurse")
        rule.onNodeWithText("Lernpfade").assertIsDisplayed()
        val P = E.paths.first()
        rule.onNodeWithContentDescription("Lernpfad ${P.name} öffnen").performClick(); rule.waitForIdle()
        rule.onNodeWithText("Abschnitte").performScrollTo().assertIsDisplayed()
        val sid = P.sections.first { C.section(it).firstPlayable != null }
        click(C.section(sid).name)
        rule.onNodeWithText("Voraussetzungen").performScrollTo().assertIsDisplayed()
        click("Von vorn beginnen")
        val S = E.session
        assertNotNull(S)
        var guard = 0
        while (!S!!.atEnd && guard++ < 200) {
            val st = S.current!!
            rule.runOnIdle {
                when (st) {
                    is Step.CardSearch -> if (st.p.sorted == true) { while (!S.found) S.flipSorted((S.lo + S.hi) / 2) } else finishCards(S)
                    is Step.Doubling -> S.doubleN()
                    is Step.Sort, is Step.Match, is Step.Subnet, is Step.Trace, is Step.Fill, is Step.Bugline, is Step.Stepper,
                    is Step.Git, is Step.Sequence, is Step.Estimate, is Step.Buckets, is Step.Terminal, is Step.Packet, is Step.Sim -> solve05(S)
                    is Step.Topology -> { st.p.nodes!!.forEach { S.tapNode(it.id, st.p) }; st.p.ask?.let { S.startAsk(st.p); S.tapNode(it.answer!!, st.p) } }
                    is Step.Q, is Step.Predict, is Step.Check -> S.select(S.question(st)!!.answerIndex!!)
                    else -> Unit
                }
            }
            rule.waitForIdle()
            if (st is Step.Q || st is Step.Predict || st is Step.Check) click("Prüfen")
            val next = listOf("Weiter", "Alles machen", "Los geht").firstOrNull { rule.onAllNodesWithText(it, substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertNotNull("kein Weiter bei $st checked=${S.checked} ok=${S.ok} sel=${S.sel}\n" + rule.onRoot().printToString(), next)
            click(next!!)
        }
        assertTrue(S.atEnd)
        rule.onNodeWithText("Lektion abgeschlossen").assertIsDisplayed()
        click("Zum Pfad")
        assertNull(E.session)
        click("Heute")
        rule.onNodeWithText("Als Nächstes").assertIsDisplayed()
        rule.onNodeWithText("Laufende Abschnitte").performScrollTo().assertIsDisplayed()
        click("Gedächtnis")
        rule.onNodeWithText("In Wiederholung").assertIsDisplayed()
        click("Einstellungen")
        rule.onNodeWithText("Sicherung").performScrollTo().assertIsDisplayed()
        // Debug-Elemente nur im Demo-Modus
        assertTrue(rule.onAllNodesWithText("Tag vorspulen").fetchSemanticsNodes().isEmpty())
        click("Demo-Modus")
        click("Tag vorspulen")
        assertEquals(1, E.day)
    }

    @Test fun jedeLektionRendertDunkel() {
        val C = content()
        val E = Engine(C, MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
        C.addons.forEach { E.setAddon(it.id, true) }
        mount(E, dark = true)
        var lessons = 0
        for (sid in C.sectionOrder) C.section(sid).lessons.forEachIndexed { li, L ->
            if (L.steps == null) return@forEachIndexed
            rule.runOnIdle { E.endSession(); E.startSection(SessionKind.LESSON, sid, li) }
            rule.waitForIdle()
            val S = E.session ?: return@forEachIndexed // heute schon eine neue Lektion im Abschnitt
            var guard = 0
            while (!S.atEnd && guard++ < 300) {
                rule.runOnIdle {
                    val st = S.current!!
                    when (st) {
                        is Step.CardSearch -> if (st.p.sorted == true) { while (!S.found) S.flipSorted((S.lo + S.hi) / 2) } else finishCards(S)
                        is Step.Doubling -> { S.doubleN(); S.jumpMillion() }
                        is Step.Sort, is Step.Match, is Step.Subnet, is Step.Trace, is Step.Fill, is Step.Bugline, is Step.Stepper,
                        is Step.Git, is Step.Sequence, is Step.Estimate, is Step.Buckets, is Step.Terminal, is Step.Packet, is Step.Sim -> solve05(S)
                        is Step.Topology -> { st.p.nodes!!.forEach { S.tapNode(it.id, st.p) }; st.p.ask?.let { S.startAsk(st.p); S.tapNode(it.answer!!, st.p) } }
                        is Step.Q, is Step.Predict, is Step.Check, is Step.Cp -> {
                            val q = S.question(st)!!
                            S.select((q.answerIndex!! + if (guard % 3 == 0) 1 else 0) % q.choices.size)
                            if (st !is Step.Cp) S.check()
                        }
                        else -> Unit
                    }
                }
                rule.waitForIdle()
                rule.runOnIdle { if (S.current is Step.Cp) S.cpAnswer(false) else S.next() }
                rule.waitForIdle()
            }
            rule.onNodeWithText("abgeschlossen", substring = true).assertIsDisplayed()
            lessons++
            rule.runOnIdle { E.advanceDay() }
        }
        assertTrue(lessons > 0)
        // Einstufung und Wiederholung
        C.placement.keys.firstOrNull()?.let { sid ->
            rule.runOnIdle { E.endSession(); E.startSection(SessionKind.PLACEMENT, sid) }
            rule.waitForIdle()
            val S = E.session!!
            while (!S.atEnd) { rule.runOnIdle { S.select(0); S.cpAnswer(false) }; rule.waitForIdle() }
            rule.onNodeWithText("Einstufung abgeschlossen").assertIsDisplayed()
        }
        rule.runOnIdle {
            E.endSession()
            val atom = C.atomOrder.first()
            E.grade(atom, false, false, 0, false)
            repeat(30) { E.advanceDay() }
            E.startSession(SessionKind.REVIEW)
        }
        rule.waitForIdle()
        rule.onNodeWithText("Wiederholung ·", substring = true).assertIsDisplayed()
    }

    @Test fun neueSchritteUeberDieBedienung() {
        val spec = basic().apply { minApp = "0.5.0" }
        val files = source(spec)
        val steps = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        steps.clear(); steps.addAll(steps05())
        val E = Engine(compose(files), MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
        mount(E)
        rule.runOnIdle { E.startSection(SessionKind.LESSON, "a", 0) }
        rule.waitForIdle()
        val S = E.session!!
        // sort: erst falsch prüfen (Hinweis), dann lösen
        rule.onNodeWithText("Entdecken · Reihenfolge").assertIsDisplayed()
        click("Prüfen")
        rule.onNodeWithText("noch nicht an der richtigen Stelle", substring = true).performScrollTo().assertIsDisplayed()
        click(S.sortOrder.let { o -> mapOf("s1" to "SYN", "s2" to "SYN-ACK", "s3" to "ACK")[o[1]]!! })
        rule.onNodeWithContentDescription("nach oben").performScrollTo().performClick(); rule.waitForIdle()
        rule.runOnIdle { solve05(S) }
        rule.onNodeWithText("Erst danach fließen Daten.").performScrollTo().assertIsDisplayed()
        click("Weiter")
        // match über die Bedienung
        rule.onNodeWithText("Entdecken · Zuordnen").performScrollTo().assertIsDisplayed()
        for ((l, r) in listOf("https" to "443", "DNS" to "53", "ssh" to "22")) { click(l); click(r) }
        click("Prüfen")
        assertTrue(S.matchDone)
        rule.onNodeWithText("Ports sagen", substring = true).performScrollTo().assertIsDisplayed()
        click("Weiter")
        // subnet: zweimal größer → /26
        rule.onNodeWithText("192.168.10.0/24").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("255.255.255.0").performScrollTo().assertIsDisplayed()
        repeat(2) { rule.onNodeWithContentDescription("Präfix größer").performScrollTo().performClick(); rule.waitForIdle() }
        rule.onNodeWithText("192.168.10.0/26").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("255.255.255.192").performScrollTo().assertIsDisplayed()
        click("Prüfen")
        assertTrue(S.exploreReady)
        click("Weiter")
        // trace: zwei Stationen, Frage, Ende
        rule.onNodeWithText("Station 1/4").performScrollTo().assertIsDisplayed()
        click("Nächster Schritt"); click("Nächster Schritt")
        rule.onNodeWithText("Wohin als Nächstes?").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("PC").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Versuch es noch einmal", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Internet").performScrollTo().performClick(); rule.waitForIdle()
        click("Nächster Schritt")
        rule.onNodeWithText("Auf dem Rückweg dieselbe Strecke.").performScrollTo().assertIsDisplayed()
        click("Weiter")
        assertTrue(S.atEnd)
        rule.onNodeWithText("Lektion abgeschlossen").assertIsDisplayed()
    }

    /** Beispielpaket, Lektion 3: die sechs 0.7-Schritte */
    private fun sampleLesson07(dark: Boolean): Pair<Engine, de.knappe.packetloss.kernel.SessionModel> {
        val C = Content(readCandidates(fsReader(File(repoRoot, "app/src/main/assets/content")), listOf("sample"), BuildConfig.VERSION_NAME))
        val E = Engine(C, MemoryStore(), { local(2026, 11, 30, 9) }, { ZONE })
        mount(E, dark)
        rule.runOnIdle { E.startSection(SessionKind.LESSON, "demo", 2) }
        rule.waitForIdle()
        return E to E.session!!
    }

    private fun desc(d: String) { rule.onNodeWithContentDescription(d).performScrollTo().performClick(); rule.waitForIdle() }
    private fun shown(t: String) {
        val n = rule.onNodeWithText(t, substring = true)
        try { n.performScrollTo() } catch (_: AssertionError) { /* Fuß */ }
        try { n.assertIsDisplayed() } catch (e: AssertionError) { throw AssertionError("$t\n" + rule.onRoot().printToString(), e) }
    }

    @Test fun schritte07UeberDieBedienung() {
        val (_, S) = sampleLesson07(dark = false)
        // fill: eine falsch, prüfen, nochmal falsch, Lösung zeigen
        shown("Entdecken · Code-Lücke")
        shown("Erst alle Lücken füllen")
        desc("Kachel <="); desc("Kachel n + 1")
        click("Prüfen")
        shown("Eine Lücke stimmte nicht")
        desc("Kachel n"); click("Prüfen")
        click("Lösung zeigen")
        shown("Ohne Abbruch ruft sich fak")
        click("Weiter")
        // bugline
        shown("Entdecken · Fehler finden")
        desc("Zeile 1: summe = 0"); click("Prüfen")
        shown("Mit 0 anzufangen")
        desc("Zeile 2: for i in range(1, len(werte)):"); click("Prüfen")
        shown("So stimmt es:")
        shown("range(1, …) beginnt")
        click("Weiter")
        // stepper
        shown("Schritt 1/4")
        click("Nächster Schritt"); click("Nächster Schritt")
        shown("Welchen Wert hat summe jetzt?")
        shown("Erst den Wert wählen")
        desc("summe = 5")
        shown("Noch nicht – rechne die Zeile nach.")
        desc("summe = 8")
        click("Nächster Schritt")
        desc("summe = 10")
        shown("8 + 2 = 10")
        click("Zurück"); shown("Schritt 3/4"); click("Nächster Schritt")
        click("Weiter")
        // gitgraph
        shown("Entdecken · Git-Graph")
        exists("$ git merge feature")
        click("Option ${S.gitOrder.indexOf("o2") + 1}"); click("Prüfen")
        shown("So sähe ein Rebase")
        click("Option ${S.gitOrder.indexOf("o1") + 1}"); click("Prüfen")
        shown("Der Merge-Commit M")
        click("Weiter")
        // sequence
        shown("Entdecken · Ablaufdiagramm")
        desc("Finished, Server an Browser")
        desc("ServerHello + Zertifikat, Server an Browser")
        desc("Schlüsselaustausch + Finished, Browser an Server")
        desc("Verschlüsselte Anfrage (HTTP), Browser an Server")
        click("Prüfen")
        shown("Bis Nachricht 1 stimmt es.")
        for (d in listOf("ServerHello + Zertifikat, Server an Browser", "Schlüsselaustausch + Finished, Browser an Server",
            "Finished, Server an Browser", "Verschlüsselte Anfrage (HTTP), Browser an Server")) desc(d)
        click("Prüfen")
        shown("Erst wenn beide Seiten Finished")
        click("Weiter")
        // estimate
        shown("Entdecken · Schätzen")
        shown("1.000 Vergleiche")
        click("Prüfen")
        shown("Zu hoch")
        rule.runOnIdle { S.estSet(20.0) }
        click("Prüfen")
        shown("Genau: 20 Vergleiche")
        click("Weiter")
        assertTrue(S.current is Step.Q)
    }

    @Test fun schritte07LoesungZeigenDunkel() {
        val (_, S) = sampleLesson07(dark = true)
        repeat(6) {
            rule.runOnIdle {
                val st = S.current!!
                when (st) {
                    is Step.Fill -> repeat(2) { S.fillTile("n"); S.fillTile("n"); S.fillCheck() }
                    is Step.Bugline -> repeat(2) { S.bugTap(it + 3); S.bugCheck() }
                    is Step.Stepper -> { S.stepNext(); S.stepNext(); S.stepPick("5"); S.stepPick("15") }
                    is Step.Git -> { S.gitSelect("o2"); S.gitCheck(); S.gitSelect("o3"); S.gitCheck() }
                    is Step.Sequence -> repeat(2) { listOf("m4", "m3", "m2", "m5").forEach { S.seqPlace(it) }; S.seqCheck() }
                    is Step.Estimate -> { S.estCheck(); S.estNudge(1); S.estCheck() }
                    else -> error("unerwartet: $st")
                }
            }
            rule.waitForIdle()
            assertTrue("${S.current} fails=${S.fails}\n" + rule.onRoot().printToString(), rule.onAllNodesWithText("Lösung zeigen").fetchSemanticsNodes().isNotEmpty())
            click("Lösung zeigen")
            if (S.current is Step.Stepper) {
                shown("Lösung: summe = 8")
                click("Nächster Schritt"); desc("summe = 10")
            } else shown("Lösung gezeigt")
            click("Weiter")
        }
        assertTrue(S.current is Step.Q)
    }
    /** Beispielpaket, Lektion 4: die vier 0.8-Schritte */
    private fun sampleLesson08(dark: Boolean): de.knappe.packetloss.kernel.SessionModel {
        val C = Content(readCandidates(fsReader(File(repoRoot, "app/src/main/assets/content")), listOf("sample"), BuildConfig.VERSION_NAME))
        val E = Engine(C, MemoryStore(), { local(2026, 11, 30, 9) }, { ZONE })
        mount(E, dark)
        rule.runOnIdle { E.startSection(SessionKind.LESSON, "demo", 3) }
        rule.waitForIdle()
        return E.session!!
    }

    /** Kategorie antippen per Semantik-Aktion (ein Klick in die Mitte träfe eine schon einsortierte Kachel) */
    private fun bucket(label: String) {
        rule.onNode(androidx.compose.ui.test.hasContentDescription("Kategorie $label", substring = true)).performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** Text im waagerecht scrollbaren Terminal: performScrollTo scrollt dort nur waagerecht, also nur Vorhandensein prüfen */
    private fun exists(t: String) =
        assertTrue(t, rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty())

    @Test fun schritte08UeberDieBedienung() {
        val S = sampleLesson08(dark = false)
        // buckets: Router falsch, Rest richtig, prüfen, dann korrigieren
        shown("Entdecken · Kategorien")
        shown("Erst alles einsortieren")
        val target = mapOf("mac" to "Schicht 2", "switch" to "Schicht 2", "ip" to "Schicht 3", "router" to "Schicht 2", "ttl" to "Schicht 3", "port" to "Schicht 4")
        val text = mapOf("mac" to "MAC-Adresse", "switch" to "Switch", "ip" to "IP-Adresse", "router" to "Router", "ttl" to "TTL", "port" to "Portnummer")
        for ((id, b) in target) {
            desc("Kachel ${text[id]}")
            bucket(b)
        }
        assertTrue("${S.bkPlace} sel=${S.bkSel}\n" + rule.onRoot().printToString(), S.bkComplete)
        click("Prüfen")
        shown("Ein Router entscheidet anhand der Ziel-IP-Adresse")
        desc("Kachel Router")
        bucket("Schicht 3")
        click("Prüfen")
        assertTrue(S.bkDone)
        shown("Schicht 2 bringt Rahmen")
        click("Weiter")
        // terminal: erst ein falscher Befehl mit Ausgabe, dann die richtigen
        shown("Entdecken · Terminal")
        shown("Bekommt der Name überhaupt eine Adresse?")
        desc("Befehl ip -br addr")
        exists("198.51.100.20/24")
        shown("Zeigt nur die eigenen Adressen")
        desc("Befehl dig +short intern.example")
        exists("# DNS funktioniert")
        desc("Befehl nc -zv 192.0.2.5 443")
        exists("Connection refused")
        shown("Schicht für Schicht")
        click("Weiter")
        // packet: falsch, dann die drei Fragen
        shown("Entdecken · Paket zerlegen")
        shown("Welches Feld verhindert")
        desc("Feld Protokoll, Wert 6, 8 Bit")
        shown("Das ist Protokoll.")
        desc("Feld TTL, Wert 64, 8 Bit")
        shown("Erreicht die TTL 0")
        desc("Feld Quelladresse, Wert 192.0.2.10, 32 Bit")
        desc("Feld Protokoll, Wert 6, 8 Bit")
        shown("Router lesen nur den Kopf")
        click("Weiter")
        // sim: Regler auf 1 % per +, erst zu wenig
        shown("Entdecken · Simulation")
        rule.onNodeWithContentDescription("Durchsatz: 95 Mbit/s").performScrollTo().assertIsDisplayed()
        desc("Paketverlust größer")
        rule.onNodeWithContentDescription("Durchsatz: 71 Mbit/s").performScrollTo().assertIsDisplayed()
        click("Prüfen")
        shown("Noch nicht – probier den Regler aus.")
        desc("Paketverlust größer"); desc("Paketverlust größer")
        rule.onNodeWithContentDescription("Durchsatz: 7 Mbit/s").performScrollTo().assertIsDisplayed()
        click("Prüfen")
        shown("Schon 0,1 % Verlust")
        click("Weiter")
        assertTrue(S.current is Step.Q)
    }

    @Test fun schritte08LoesungZeigenDunkel() {
        val S = sampleLesson08(dark = true)
        rule.runOnIdle { for (id in S.bkPool) { S.bkTapItem(id); S.bkTapBucket("l4") }; S.bkCheck() }
        rule.runOnIdle { for (id in S.bkPool.toList()) { S.bkTapItem(id); S.bkTapBucket("l4") }; S.bkCheck() }
        rule.waitForIdle()
        click("Lösung zeigen")
        shown("Switch → Schicht 2 · Sicherung")
        click("Weiter")
        // terminal: zwei falsche je Turn, Lösung zweimal
        repeat(2) {
            rule.runOnIdle { val t = S.termCurrent((S.current as Step.Terminal).p)!!; t.options.filter { !it.ok }.take(2).forEach { S.termRun(it.cmd) } }
            rule.waitForIdle()
            click("Lösung zeigen")
        }
        assertEquals(2, rule.onAllNodesWithText("# Lösung eingesetzt").fetchSemanticsNodes().size)
        shown("Schicht für Schicht")
        click("Weiter")
        rule.runOnIdle { repeat(3) { S.pktTap("ver"); S.pktTap("ihl"); S.reveal() } }
        rule.waitForIdle()
        shown("Router lesen nur den Kopf")
        click("Weiter")
        rule.runOnIdle { S.simCheck(); S.simNudge(1); S.simCheck() }
        rule.waitForIdle()
        click("Lösung zeigen")
        shown("Lösung: 0,1 %")
        click("Weiter")
        assertTrue(S.current is Step.Q)
    }
}
