package de.knappe.packetloss

import de.knappe.packetloss.kernel.Check08
import de.knappe.packetloss.kernel.EventKind
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.PacketField
import de.knappe.packetloss.kernel.PacketLayout
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.SimFmt
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.contentJson
import de.knappe.packetloss.kernel.knownStepTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Steps08Test {
    private val types = listOf("buckets", "terminal", "packet", "sim")

    /** Abschnitt a, Lektion 0 = die vier 0.8-Schritte aus dem Beispielpaket plus Quiz */
    private fun session(level: String = "Fortgeschritten", seed: Double = 0.3, mutate: (MutableList<Any?>) -> Unit = {}): Pair<TestEngine, SessionModel> {
        val spec = basic().apply { sections = listOf(SecSpec("a", level = level), SecSpec("b", lessons = 1)); minApp = "0.8.0" }
        val files = source(spec)
        val steps = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        steps.clear(); steps.addAll(steps08()); steps += obj("type" to "quiz", "atoms" to arr("a1"))
        mutate(steps)
        val t = TestEngine(compose(files, appVersion = "0.8.0"))
        var x = seed
        t.E.startSession(SessionKind.LESSON, topic = "a", lesson = 0, rng = { x = (x * 7.31 + 0.137) % 1.0; x })
        return t to t.E.session!!
    }

    /** Session, die beim Schritt des Typs [type] steht */
    private fun at(type: String, mutate: (Obj) -> Unit = {}): SessionModel {
        val (_, S) = session { steps -> mutate(steps[types.indexOf(type)].obj()) }
        repeat(types.indexOf(type)) { S.next() }
        return S
    }

    private fun Step.n() = this::class.simpleName

    private fun step(o: Obj): LessonStep = contentJson.decodeFromString(LessonStep.serializer(), toJson(o).toString())

    @Test fun typenBekanntUndGeparst() {
        assertTrue(types.all { it in knownStepTypes })
        val (t, S) = session()
        assertTrue(t.E.C.rejected.isEmpty())
        assertEquals(listOf("Buckets", "Terminal", "Packet", "Sim", "Q"), S.steps.map { it.n() })
        assertTrue(S.steps.dropLast(1).all { it.isExploreOrPredict && it.is08 && !it.is07 })
        val b = (S.steps[0] as Step.Buckets).p
        assertEquals(3, b.buckets!!.size)
        assertEquals("l3", b.items!!.first { it.id == "router" }.bucket)
        val term = (S.steps[1] as Step.Terminal).p
        assertEquals("pc:~$", term.prompt)
        assertEquals(1, term.turns!![0].options.count { it.ok })
        val pkt = (S.steps[2] as Step.Packet).p
        assertEquals(32, pkt.width); assertEquals("Bit", pkt.unit); assertEquals("ttl", pkt.asks!![0].answer)
        val sim = (S.steps[3] as Step.Sim).p
        assertEquals(listOf("0,1", "1", "2", "5"), sim.ask!!.pick)
        assertEquals(95.0, SimFmt.number(sim, 0, "tp")!!, 0.0)
        assertEquals("0,6", SimFmt.text(sim, 1, "rt"))
    }

    @Test fun minAppSchuetztAeltereApps() {
        val spec = basic().apply { minApp = "0.8.0" }
        val sample = source(SrcSpec("sample", sample = true, paths = listOf(PathSpec("demo", listOf("demo"))), sections = listOf(SecSpec("demo"))))
        assertEquals(mapOf("core" to "braucht App 0.8.0"), compose(source(spec), sample, appVersion = "0.7.0").rejected)
        assertTrue(compose(source(spec), sample, appVersion = "0.8.0").rejected.isEmpty())
    }

    // MARK: Gültigkeit

    @Test fun gueltigkeitJeTyp() {
        val base = steps08().map { it.obj() }.associateBy { it["type"] as String }
        fun ok(type: String, mutate: (Obj) -> Unit): Boolean {
            val o = fromJson(toJson(base.getValue(type))).obj()
            mutate(o)
            return Check08.ok(step(o))
        }
        for (t in types) assertTrue(t, ok(t) {})
        val bad: List<Pair<String, (Obj) -> Unit>> = listOf(
            // buckets
            "buckets" to { o -> o["buckets"] = arr(o["buckets"].list()[0]) },                               // nur ein Eimer
            "buckets" to { o -> o["buckets"].list()[1].obj()["id"] = "l2" },                                // ids doppelt
            "buckets" to { o -> o["items"] = o["items"].list().take(3).toMutableList() },                    // zu wenige
            "buckets" to { o -> o["items"].list()[1].obj()["id"] = "mac" },
            "buckets" to { o -> o["items"].list()[0].obj()["bucket"] = "l9" },                              // Eimer fehlt
            "buckets" to { o -> o["items"].list()[0].obj().remove("bucket") },
            "buckets" to { o -> o["items"].list().last().obj()["bucket"] = "l3" },                          // l4 bleibt leer
            "buckets" to { o -> val it = o["items"].list(); repeat(5) { k -> it += obj("id" to "x$k", "text" to "x", "bucket" to "l2") } }, // 11
            // terminal
            "terminal" to { o -> o["turns"] = arr() },
            "terminal" to { o -> o["turns"].list()[0].obj()["options"].list()[1].obj()["ok"] = true },      // zwei richtige
            "terminal" to { o -> o["turns"].list()[0].obj()["options"].list()[0].obj()["ok"] = false },     // keine richtige
            "terminal" to { o -> o["turns"].list()[0].obj()["options"] = o["turns"].list()[0].obj()["options"].list().take(1).toMutableList() },
            "terminal" to { o -> o["turns"].list()[0].obj()["options"].list()[1].obj()["cmd"] = "dig +short intern.example" }, // doppelt
            "terminal" to { o -> o["turns"].list()[0].obj()["options"].list()[1].obj()["cmd"] = "ls\nrm" },
            "terminal" to { o -> o["turns"].list()[0].obj().remove("task") },
            "terminal" to { o -> val t = o["turns"].list(); repeat(4) { t += fromJson(toJson(t[0])) } },  // 6 Turns
            // packet
            "packet" to { o -> o["width"] = 0 },
            "packet" to { o -> o["width"] = 33 },
            "packet" to { o -> o["fields"].list()[0].obj()["span"] = 6 },                                    // ragt über die Zeile
            "packet" to { o -> o["fields"].list()[10].obj()["span"] = 48 },                                  // kein Vielfaches
            "packet" to { o -> o["fields"].list()[1].obj()["id"] = "ver" },
            "packet" to { o -> o["asks"].list()[0].obj()["answer"] = "nix" },
            "packet" to { o -> o["asks"] = arr() },
            "packet" to { o -> o["fields"] = o["fields"].list().take(1).toMutableList(); o["asks"] = arr(obj("q" to "?", "answer" to "ver")) },
            // sim
            "sim" to { o -> o["states"].list().removeAt(5) },                                                // Anzahl ≠ values
            "sim" to { o -> o["states"].list()[0].obj()["values"].obj().remove("rt") },
            "sim" to { o -> o["states"].list()[0].obj()["values"].obj()["tp"] = "viel" },                    // Text bei max
            "sim" to { o -> o["control"].obj()["values"].list()[1] = "0" },                                  // doppelt
            "sim" to { o -> o["control"].obj()["start"] = 6 },
            "sim" to { o -> o["metrics"].list()[0].obj()["max"] = 0 },
            "sim" to { o -> o["ask"].obj()["pick"] = arr("0", "0,01", "0,1", "1", "2", "5") },               // alle
            "sim" to { o -> o["ask"].obj()["pick"] = arr() },
            "sim" to { o -> o["ask"].obj()["pick"] = arr("7") },
            "sim" to { o -> o["ask"].obj()["options"] = arr("a", "b"); o["ask"].obj()["answer"] = "a" },     // beides
            "sim" to { o -> o["ask"].obj().remove("pick") },                                                 // keins
            "sim" to { o -> o["ask"].obj().remove("pick"); o["ask"].obj()["options"] = arr("a", "b"); o["ask"].obj()["answer"] = "c" },
            "sim" to { o -> o.remove("ask") },
        )
        for ((i, b) in bad.withIndex()) assertFalse("${b.first} Fall $i", ok(b.first, b.second))
        // erlaubt: Text bei Metrik ohne max, Optionen statt pick, Feld über mehrere Zeilen, leere Ausgabe
        assertTrue(ok("sim") { o -> o["states"].list()[0].obj()["values"].obj()["rt"] = "keine" })
        assertTrue(ok("sim") { o -> o["ask"].obj().remove("pick"); o["ask"].obj()["options"] = arr("a", "b"); o["ask"].obj()["answer"] = "b" })
        assertTrue(ok("packet") { o -> o["fields"].list()[10].obj()["span"] = 128 })
        assertTrue(ok("terminal") { o -> o["turns"].list()[0].obj()["options"].list()[0].obj()["out"] = "" })
    }

    @Test fun ungueltigeSchritteWerdenUebersprungen() {
        val (_, S) = session { steps ->
            steps[0].obj()["buckets"] = arr()
            steps[2].obj()["width"] = 7
        }
        assertEquals(listOf("Terminal", "Sim", "Q"), S.steps.map { it.n() })
    }

    // MARK: packet-Raster

    @Test fun paketRaster() {
        fun f(id: String, span: Int) = PacketField(id, id, span)
        val cells = PacketLayout.cells(32, listOf(f("a", 4), f("b", 28), f("c", 64), f("d", 16)))!!
        assertEquals(listOf(Triple(0, 0, 4), Triple(0, 4, 28), Triple(1, 0, 32), Triple(3, 0, 16)), cells.map { Triple(it.row, it.col, it.cols) })
        assertEquals(2, cells[2].rows)
        assertNull(PacketLayout.cells(32, listOf(f("a", 16), f("b", 32))))   // mehrzeilig nur am Zeilenanfang
        assertNull(PacketLayout.cells(8, listOf(f("a", 12))))
        assertEquals(3, PacketLayout.rows(32, listOf(f("a", 4), f("b", 28), f("c", 64), f("d", 16))).size)
        assertEquals("TTL", PacketLayout.abbr("TTL"))
        assertEquals("Fla.", PacketLayout.abbr("Flags"))
        assertEquals("FO", PacketLayout.abbr("Fragment-Offset"))
        assertTrue(PacketLayout.abbr("Quelladresse").length <= 4)
        assertEquals(listOf(0, 8, 16, 24, 31), PacketLayout.ticks(32))
        assertEquals((0..7).toList(), PacketLayout.ticks(8))
    }

    // MARK: buckets

    @Test fun kategorienPruefen() {
        val S = at("buckets")
        val p = (S.current as Step.Buckets).p
        assertEquals(6, S.bkPool.size)
        assertFalse(S.bkComplete)
        S.bkTapBucket("l2"); assertTrue(S.bkPlace.isEmpty())   // ohne Auswahl nichts
        S.bkTapItem("mac"); assertEquals("mac", S.bkSel)
        S.bkTapItem("mac"); assertNull(S.bkSel)                // nochmal: abgewählt
        S.bkTapItem("mac"); S.bkTapBucket("l2")
        assertEquals(listOf("mac"), S.bkIn("l2")); assertNull(S.bkSel)
        S.bkTapItem("mac"); assertTrue(S.bkPlace.isEmpty())     // im Eimer antippen: zurück
        // alles einsortieren, zwei falsch
        val wrongly = mapOf("switch" to "l3", "port" to "l3")
        for (it in p.items!!) { S.bkTapItem(it.id!!); S.bkTapBucket(wrongly[it.id] ?: it.bucket!!) }
        assertTrue(S.bkComplete)
        S.bkCheck()
        assertEquals(setOf("switch", "port"), S.bkWrong.toSet())
        assertEquals(setOf("switch", "port"), S.bkPool.toSet())
        assertEquals(4, S.bkLocked.size)
        assertEquals(1, S.fails)
        assertFalse(S.exploreReady)
        // feste bleiben liegen
        S.bkTapItem("mac"); assertEquals("l2", S.bkPlace["mac"])
        S.bkCheck(); assertEquals(1, S.fails)                   // unvollständig: nichts
        S.bkTapItem("switch"); assertEquals(2, S.bkWrong.size)  // Auswahl ist keine Bewegung
        S.bkTapBucket("l2"); assertTrue(S.bkWrong.isEmpty())    // Bewegung: ✗ weg
        S.bkTapItem("port"); S.bkTapBucket("l4")
        S.bkCheck()
        assertTrue(S.bkDone); assertTrue(S.exploreReady); assertFalse(S.revealed)
        assertEquals(1, S.fails)
    }

    // MARK: terminal

    @Test fun terminalTurns() {
        val S = at("terminal")
        val p = (S.current as Step.Terminal).p
        assertEquals(p.turns!![0].options.map { it.cmd }.toSet(), S.termOrder.toSet())
        assertEquals(0, S.termHistory)
        S.termRun("gibt es nicht"); assertEquals(0, S.fails)
        S.termRun("ip -br addr")
        assertEquals("ip -br addr", S.termLast); assertEquals(1, S.fails)
        S.termRun("ip -br addr"); assertEquals(1, S.fails)     // gesperrt
        S.termRun("dig +short intern.example")
        assertEquals(1, S.termTurn); assertEquals(1, S.termHistory)
        assertEquals(0, S.fails); assertNull(S.termLast)       // neuer Turn: Zähler und Kasten zurück
        assertEquals(p.turns[1].options.map { it.cmd }.toSet(), S.termOrder.toSet())
        assertFalse(S.exploreReady)
        S.termRun("nc -zv 192.0.2.5 443")
        assertTrue(S.termDone); assertTrue(S.exploreReady)
        assertEquals(2, S.termHistory)
        assertNull(S.termCurrent(p))
    }

    // MARK: packet

    @Test fun paketFragen() {
        val S = at("packet")
        val p = (S.current as Step.Packet).p
        assertEquals("ttl", S.pktCurrent(p)!!.answer)
        S.pktTap("gibt-es-nicht"); assertEquals(0, S.fails)
        S.pktTap("proto")
        assertEquals("proto", S.pktWrong); assertEquals(1, S.fails)
        S.pktTap("ttl")
        assertNull(S.pktWrong); assertEquals(setOf("ttl"), S.pktRight.toSet())
        assertEquals(0, S.pktLast); assertEquals(1, S.pktAsk); assertEquals(0, S.fails)
        S.pktTap("dst"); assertNull(S.pktLast)                  // nächster Tipp: ✓-Hinweis weg
        S.pktTap("src"); S.pktTap("proto")
        assertTrue(S.pktDone); assertTrue(S.exploreReady)
        assertEquals(setOf("ttl", "src", "proto"), S.pktRight.toSet())
        // danach: Antippen zeigt das Feld
        S.pktTap("ihl"); assertEquals("ihl", S.pktFocus)
        S.pktTap("ihl"); assertNull(S.pktFocus)
    }

    @Test fun paketVerdeckteBeschriftungen() {
        val S = at("packet") { o -> o["hide"] = true }
        val p = (S.current as Step.Packet).p
        assertFalse(S.pktLabelShown(p, "ttl"))
        S.pktTap("ttl")
        assertTrue(S.pktLabelShown(p, "ttl"))
        assertFalse(S.pktLabelShown(p, "ver"))
        S.pktTap("src"); S.pktTap("proto")
        assertTrue(S.pktLabelShown(p, "ver"))                  // nach dem Lösen alle
        val T = at("packet")
        assertTrue(T.pktLabelShown((T.current as Step.Packet).p, "ver"))
    }

    // MARK: sim

    @Test fun simReglerUndPick() {
        val S = at("sim")
        val p = (S.current as Step.Sim).p
        assertEquals(0, S.simIdx)
        assertTrue(S.simCanCheck)
        S.simNudge(-1); assertEquals(0, S.simIdx)
        S.simSet(99); assertEquals(5, S.simIdx)
        S.simSet(1)
        S.simCheck()
        assertEquals(false, S.simOk); assertEquals(1, S.fails)
        S.simCheck(); assertEquals(1, S.fails)                 // ohne Verstellen kein neuer Fehlversuch
        S.simNudge(1); assertNull(S.simOk)
        S.simCheck()
        assertTrue(S.simDone); assertTrue(S.exploreReady); assertFalse(S.revealed)
        // Regler bleibt bedienbar, gelöst bleibt gelöst
        S.simSet(0); assertEquals(0, S.simIdx); assertTrue(S.simDone)
        assertEquals(1.0, SimFmt.bar(p, 5, p.metrics!![0])!! * 100 / 3, 1e-9)
        assertNull(SimFmt.bar(p, 0, p.metrics[1]))
    }

    @Test fun simOptionen() {
        val S = at("sim") { o -> val a = o["ask"].obj(); a.remove("pick"); a["options"] = arr("unter 1 %", "ab 1 %", "ab 5 %"); a["answer"] = "unter 1 %" }
        assertFalse(S.simCanCheck)
        S.simCheck(); assertEquals(0, S.fails)
        S.simSelect("ab 5 %"); S.simCheck()
        assertEquals(false, S.simOk); assertEquals(1, S.fails)
        S.simSelect("nicht da"); assertEquals("ab 5 %", S.simPick)
        S.simSelect("unter 1 %"); assertNull(S.simOk); S.simCheck()
        assertTrue(S.simDone)
    }

    // MARK: Lösung zeigen

    /** Je Typ: eine falsche Prüfung ergibt den Knopf noch nicht, zwei schon; „Lösung zeigen“ setzt die Lösung ein */
    @Test fun loesungZeigenAbZweiFehlern() {
        val wrong: Map<String, (SessionModel) -> Unit> = mapOf(
            "buckets" to { S -> for (id in S.bkPool) { S.bkTapItem(id); S.bkTapBucket("l4") }; S.bkCheck() },
            "terminal" to { S -> S.termRun(S.termOrder.first { it != "dig +short intern.example" && it !in S.termWrong }) },
            "packet" to { S -> S.pktTap(if (S.fails == 0) "ver" else "ihl") },
            "sim" to { S -> S.simSet(if (S.fails == 0) 0 else 1); S.simCheck() },
        )
        for ((type, w) in wrong) {
            val S = at(type)
            assertFalse(type, S.canReveal)
            S.reveal(); assertFalse(type, S.exploreReady)
            w(S)
            assertEquals(type, 1, S.fails)
            assertFalse(type, S.canReveal)
            w(S)
            assertEquals(type, 2, S.fails)
            assertTrue(type, S.canReveal)
            S.reveal()
            assertTrue(type, S.revealed)
            assertFalse(type, S.canReveal)
        }
        // buckets: alles richtig, fertig
        val B = at("buckets"); repeat(2) { wrong.getValue("buckets")(B) }; B.reveal()
        val items = (B.current as Step.Buckets).p.items!!
        assertEquals(items.associate { it.id!! to it.bucket!! }, B.bkPlace.toMap())
        assertTrue(B.bkDone)
        // terminal: Lösung führt den richtigen Befehl aus, nächster Turn mit frischem Zähler
        val T = at("terminal"); repeat(2) { wrong.getValue("terminal")(T) }; T.reveal()
        assertEquals(1, T.termTurn); assertEquals(setOf(0), T.termRevealed.toSet()); assertFalse(T.termDone)
        assertEquals(0, T.fails); assertFalse(T.canReveal)
        // packet: Feld markiert, nächste Frage
        val P = at("packet"); repeat(2) { wrong.getValue("packet")(P) }; P.reveal()
        assertEquals(setOf("ttl"), P.pktRight.toSet()); assertEquals(1, P.pktAsk); assertEquals(setOf(0), P.pktRevealed.toSet())
        // sim: Regler auf den ersten Wert in pick
        val M = at("sim"); repeat(2) { wrong.getValue("sim")(M) }; M.reveal()
        assertEquals(2, M.simIdx); assertTrue(M.simDone)
        val O = at("sim") { o -> val a = o["ask"].obj(); a.remove("pick"); a["options"] = arr("x", "y"); a["answer"] = "y" }
        O.simSelect("x"); O.simCheck(); O.simCheck()
        assertEquals(1, O.fails) // ohne Änderung zählt es einmal
        O.simSelect("y"); O.simSelect("x"); O.simCheck(); assertEquals(2, O.fails)
        O.reveal(); assertEquals("y", O.simPick); assertTrue(O.simDone)
        // neuer Schritt: Zähler wieder bei 0
        B.next(); assertEquals(0, B.fails); assertFalse(B.revealed)
    }

    // MARK: Ablauf

    @Test fun ueberspringenEntferntDieNeuenSchritteAbFortgeschritten() {
        val check = obj("type" to "check", "question" to obj("type" to "choice", "prompt" to "schon?",
            "options" to arr(obj("id" to "a", "text" to "ja", "correct" to true), obj("id" to "b", "text" to "nein"))))
        val (_, S) = session { steps -> steps.add(0, check) }
        assertTrue(S.canSkip)
        S.select(S.question(S.current!!)!!.answerIndex!!); S.check(); S.skipExplore()
        assertEquals(listOf("Check", "Q"), S.steps.map { it.n() })
        val (_, B) = session(level = "Basic") { steps -> steps.add(0, fromJson(toJson(check))) }
        B.skipExplore()
        assertEquals(6, B.steps.size)
    }

    @Test fun lektionDurchspielenOhneBewertung() {
        val (t, S) = session()
        while (S.current !is Step.Q) { solve08(S); assertTrue("${S.current}", S.exploreReady); assertFalse(S.revealed); S.next() }
        assertTrue(t.E.events.isEmpty())
        answer(S, true); S.next()
        assertTrue(S.finished)
        assertEquals(1, t.E.events.count { it.kind == EventKind.GRADE })
    }

    @Test fun rundgangMitDenNeuenTypen() {
        val (t, _) = session()
        t.E.endSession()
        t.E.startShowcase()
        val S = t.E.session!!
        val tour = S.showcase.map { it.type to it.label }
        val i = tour.indexOfFirst { it.first == "buckets" }
        assertEquals(listOf("buckets" to "Kategorien", "terminal" to "Terminal", "packet" to "Paket zerlegen", "sim" to "Simulation",
            "quiz" to "Abfrage"), tour.drop(i))
        while (!S.atEnd) { if (S.current!!.is08) { solve08(S); assertTrue(S.exploreReady) }; S.next() }
        assertTrue(t.E.mem.isEmpty())
        val (u, _) = session { steps -> steps.removeAt(2) }
        u.E.endSession(); u.E.startShowcase()
        assertFalse(u.E.session!!.showcase.any { it.type == "packet" })
    }
}
