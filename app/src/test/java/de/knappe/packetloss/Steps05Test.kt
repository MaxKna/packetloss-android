package de.knappe.packetloss

import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.StepCheck
import de.knappe.packetloss.kernel.Subnet
import de.knappe.packetloss.kernel.knownStepTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubnetMathTest {
    @Test fun parseUndFormat() {
        assertEquals(0xC0A80A00L, Subnet.parse("192.168.10.0"))
        assertEquals("192.168.10.0", Subnet.format(0xC0A80A00L))
        assertEquals("0.0.0.0", Subnet.format(Subnet.parse("0.0.0.0")!!))
        assertEquals("255.255.255.255", Subnet.format(Subnet.parse("255.255.255.255")!!))
        for (bad in listOf("", "1.2.3", "1.2.3.4.5", "256.1.1.1", "1.2.3.x", "1..2.3", " 1.2.3.-4", "1.2.3.1234")) assertNull(bad, Subnet.parse(bad))
    }

    @Test fun bekannteFaelle() {
        val a = Subnet.parse("192.168.10.77")!!
        fun all(ip: Long, p: Int) = listOf(Subnet.mask(p), Subnet.network(ip, p), Subnet.broadcast(ip, p), Subnet.firstHost(ip, p), Subnet.lastHost(ip, p)).map(Subnet::format) + Subnet.usable(p).toString()
        assertEquals(listOf("255.255.255.0", "192.168.10.0", "192.168.10.255", "192.168.10.1", "192.168.10.254", "254"), all(a, 24))
        assertEquals(listOf("255.255.255.192", "192.168.10.64", "192.168.10.127", "192.168.10.65", "192.168.10.126", "62"), all(a, 26))
        assertEquals(listOf("255.255.255.252", "192.168.10.76", "192.168.10.79", "192.168.10.77", "192.168.10.78", "2"), all(a, 30))
        assertEquals(listOf("255.0.0.0", "10.0.0.0", "10.255.255.255", "10.0.0.1", "10.255.255.254", "16777214"), all(Subnet.parse("10.20.30.40")!!, 8))
        assertEquals(listOf("255.255.240.0", "172.16.32.0", "172.16.47.255", "172.16.32.1", "172.16.47.254", "4094"), all(Subnet.parse("172.16.37.5")!!, 20))
        assertEquals(listOf("255.255.0.0", "172.16.0.0", "172.16.255.255", "172.16.0.1", "172.16.255.254", "65534"), all(Subnet.parse("172.16.37.5")!!, 16))
    }

    /** /8 bis /30 gegen eine unabhängige Rechnung über Bit-Zeichenketten */
    @Test fun alleVon8Bis30() {
        val ip = Subnet.parse("203.0.113.201")!!
        val bits = Subnet.bits(ip).joinToString("") { if (it) "1" else "0" }
        assertEquals("11001011000000000111000111001001", bits)
        for (p in 8..30) {
            val maskStr = "1".repeat(p) + "0".repeat(32 - p)
            assertEquals("/$p Maske", maskStr.toLong(2), Subnet.mask(p))
            assertEquals("/$p Netz", (bits.take(p) + "0".repeat(32 - p)).toLong(2), Subnet.network(ip, p))
            assertEquals("/$p Broadcast", (bits.take(p) + "1".repeat(32 - p)).toLong(2), Subnet.broadcast(ip, p))
            assertEquals("/$p erste", Subnet.network(ip, p) + 1, Subnet.firstHost(ip, p))
            assertEquals("/$p letzte", Subnet.broadcast(ip, p) - 1, Subnet.lastHost(ip, p))
            assertEquals("/$p nutzbar", Math.pow(2.0, (32 - p).toDouble()).toLong() - 2, Subnet.usable(p))
            assertEquals("/$p Anzahl", Subnet.usable(p), Subnet.lastHost(ip, p) - Subnet.firstHost(ip, p) + 1)
        }
    }
}

class Steps05Test {
    /** Abschnitt a, Lektion 0 = die vier neuen Schritte (plus Quiz); Level wählbar */
    private fun session(level: String = "Fortgeschritten", seed: Double = 0.3, mutate: (MutableList<Any?>) -> Unit = {}): Pair<TestEngine, SessionModel> {
        val spec = basic().apply { sections = listOf(SecSpec("a", level = level), SecSpec("b", lessons = 1)); minApp = "0.5.0" }
        val files = source(spec)
        val steps = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        steps.clear(); steps.addAll(steps05()); steps += obj("type" to "quiz", "atoms" to arr("a1"))
        mutate(steps)
        val t = TestEngine(compose(files))
        var x = seed
        t.E.startSession(SessionKind.LESSON, topic = "a", lesson = 0, rng = { x = (x * 7.31 + 0.137) % 1.0; x })
        return t to t.E.session!!
    }

    private fun Step.n() = this::class.simpleName

    @Test fun typenBekanntUndGeparst() {
        assertTrue(listOf("sort", "match", "subnet", "trace").all { it in knownStepTypes })
        val (t, S) = session()
        assertTrue(t.E.C.rejected.isEmpty())
        assertEquals(listOf("Sort", "Match", "Subnet", "Trace", "Q"), S.steps.map { it.n() })
        val trace = (S.steps[3] as Step.Trace).p
        assertEquals("inet", trace.hops!![2].ask!!.answer)
        assertEquals(26, (S.steps[2] as Step.Subnet).p.ask!!.prefix)
    }

    @Test fun minAppSchuetztAeltereApps() {
        val spec = basic().apply { minApp = "0.5.0" }
        val sample = source(SrcSpec("sample", sample = true, paths = listOf(PathSpec("demo", listOf("demo"))), sections = listOf(SecSpec("demo"))))
        assertEquals(mapOf("core" to "braucht App 0.5.0"), compose(source(spec), sample, appVersion = "0.4.0").rejected)
        assertTrue(compose(source(spec), sample, appVersion = "0.5.0").rejected.isEmpty())
    }

    @Test fun unvollstaendigeSchritteWerdenUebersprungen() {
        val (_, S) = session { steps ->
            steps[0].obj()["items"] = arr(obj("id" to "s1", "text" to "nur einer"))
            steps[1].obj()["pairs"].list()[1].obj()["right"] = "443" // rechts doppelt
            steps[2].obj()["address"] = "300.1.1.1"
            steps[3].obj()["hops"].list()[0].obj()["at"] = "gibtsnicht"
        }
        assertEquals(listOf("Q"), S.steps.map { it.n() })
    }

    @Test fun nameOhnePflichtfelderIstNichtLesbar() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list().add(obj("type" to "name", "items" to arr(obj("id" to "x", "text" to "y"))))
        assertEquals(mapOf("core" to "nicht lesbar"), compose(files, source(SrcSpec("two", paths = listOf(PathSpec("o", listOf("q"))), sections = listOf(SecSpec("q"))))).rejected)
    }

    @Test fun sortMischtNieRichtigUndPrueft() {
        for (seed in listOf(0.0, 0.1, 0.3, 0.5, 0.77, 0.99)) {
            val (_, S) = session(seed = seed)
            assertNotEquals(listOf("s1", "s2", "s3"), S.sortOrder)
        }
        val (_, S) = session()
        assertFalse(S.exploreReady)
        S.sortCheck()
        assertTrue(S.sortWrong!!.isNotEmpty())
        assertFalse(S.sortDone)
        // Verschieben setzt die Markierung zurück, Auswahl wandert mit
        S.sortSelect(1); S.sortMove(1, -1)
        assertEquals(0, S.sortSel)
        assertNull(S.sortWrong)
        S.sortMove(0, -1) // außerhalb: nichts
        solve05(S)
        assertEquals(listOf("s1", "s2", "s3"), S.sortOrder)
        assertTrue(S.sortDone)
        assertTrue(S.exploreReady)
    }

    @Test fun matchPaareBildenLoesenPruefen() {
        val (_, S) = session()
        S.next()
        val St = S.current as Step.Match
        assertNotEquals(listOf("p1", "p2", "p3"), S.matchRight)
        assertFalse(S.matchComplete)
        S.matchTapLeft("p1"); S.matchTapRight("p2") // falsch
        S.matchTapLeft("p2"); S.matchTapRight("p1") // falsch
        S.matchTapLeft("p3"); S.matchTapRight("p3")
        assertTrue(S.matchComplete)
        // erneut antippen löst ein Paar
        S.matchTapLeft("p3")
        assertFalse(S.matchComplete)
        S.matchTapLeft("p3"); S.matchTapRight("p3")
        S.matchCheck()
        assertEquals(2, S.matchWrong)
        assertEquals(mapOf("p3" to "p3"), S.matchLinks.toMap())
        assertFalse(S.exploreReady)
        // rechts antippen löst das Paar, zu dem es gehört
        S.matchTapRight("p3")
        assertTrue(S.matchLinks.isEmpty())
        solve05(S)
        assertTrue(S.matchDone)
        assertEquals(0, S.matchWrong)
        assertTrue(S.exploreReady)
        assertEquals(St, S.current)
    }

    @Test fun subnetMitFrage() {
        val (_, S) = session()
        S.next(); S.next()
        val p = (S.current as Step.Subnet).p
        assertEquals(24, S.subnetPrefix)
        assertEquals(16..30, StepCheck.subnetRange(p))
        S.setPrefix(40); assertEquals(30, S.subnetPrefix)
        S.setPrefix(2); assertEquals(16, S.subnetPrefix)
        S.setPrefix(25); S.subnetCheck()
        assertEquals(false, S.subnetOk)
        assertFalse(S.exploreReady)
        S.setPrefix(26)
        assertNull(S.subnetOk)
        S.subnetCheck()
        assertTrue(S.exploreReady)
        S.setPrefix(27) // gelöst: bleibt stehen
        assertEquals(26, S.subnetPrefix)
    }

    @Test fun subnetOhneFrageUndStandardbereich() {
        val (_, S) = session { steps -> val o = steps[2].obj(); o.remove("ask"); o.remove("min"); o.remove("max"); o["prefix"] = 31 }
        S.next(); S.next()
        val p = (S.current as Step.Subnet).p
        assertEquals(8..30, StepCheck.subnetRange(p))
        assertEquals(30, S.subnetPrefix) // auf den Bereich begrenzt
        assertFalse(S.exploreReady)
        S.setPrefix(30) // gleicher Wert: nicht bewegt
        assertFalse(S.exploreReady)
        S.setPrefix(29)
        assertTrue(S.exploreReady)
    }

    @Test fun subnetFrageAusserhalbDesBereichsEntfaellt() {
        val (_, S) = session { steps -> steps[2].obj()["ask"].obj()["prefix"] = 12 }
        S.next(); S.next()
        assertNull(StepCheck.subnetAsk((S.current as Step.Subnet).p))
    }

    @Test fun traceMitFrage() {
        val (_, S) = session()
        repeat(3) { S.next() }
        val p = (S.current as Step.Trace).p
        assertEquals(0, S.traceHop)
        assertFalse(S.exploreReady)
        S.traceTap("router", p) // keine Frage an diesem Hop: ohne Wirkung
        assertNull(S.traceWrong)
        S.traceNext(p); S.traceNext(p)
        assertEquals(2, S.traceHop)
        assertFalse(S.traceCanGo(p))
        S.traceNext(p)
        assertEquals(2, S.traceHop) // erst die Frage
        S.traceTap("pc", p)
        assertEquals("pc", S.traceWrong)
        assertFalse(S.traceSolved)
        S.traceTap("inet", p)
        assertTrue(S.traceSolved)
        assertNull(S.traceWrong)
        S.traceNext(p)
        assertEquals(3, S.traceHop)
        assertTrue(S.traceDone(p))
        assertTrue(S.exploreReady)
        S.traceNext(p) // am Ende: bleibt
        assertEquals(3, S.traceHop)
    }

    @Test fun ueberspringenEntferntDieNeuenSchritteAbFortgeschritten() {
        val (_, S) = session { steps -> steps.add(0, obj("type" to "check", "question" to obj("type" to "choice", "prompt" to "schon?",
            "options" to arr(obj("id" to "a", "text" to "ja", "correct" to true), obj("id" to "b", "text" to "nein"))))) }
        assertTrue(S.canSkip)
        S.select(0); S.check(); S.skipExplore()
        assertEquals(listOf("Check", "Q"), S.steps.map { it.n() })
        val (_, B) = session(level = "Basic") { steps -> steps.add(0, obj("type" to "check", "question" to obj("type" to "choice", "prompt" to "schon?",
            "options" to arr(obj("id" to "a", "text" to "ja", "correct" to true), obj("id" to "b", "text" to "nein"))))) }
        B.select(0); B.check(); B.skipExplore()
        assertEquals(6, B.steps.size)
    }

    @Test fun lektionDurchspielenOhneBewertung() {
        val (t, S) = session()
        while (S.current !is Step.Q) { solve05(S); assertTrue(S.exploreReady); S.next() }
        assertTrue(t.E.events.isEmpty()) // nichts davon im Lernstand
        answer(S, true); S.next()
        assertTrue(S.finished)
        assertEquals(1, t.E.events.count { it.kind == de.knappe.packetloss.kernel.EventKind.GRADE })
    }
}
