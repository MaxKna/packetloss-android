package de.knappe.packetloss

import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ablage beim Ziehen (spec-dragdrop): gleiche Ergebnisse wie die Tipp-Bedienung, gesperrte Elemente bleiben liegen */
class DragDropTest {
    private fun session(steps: MutableList<Any?>, minApp: String): SessionModel {
        val spec = basic().apply { sections = listOf(SecSpec("a"), SecSpec("b", lessons = 1)); this.minApp = minApp }
        val files = source(spec)
        val list = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        list.clear(); list.addAll(steps); list += obj("type" to "quiz", "atoms" to arr("a1"))
        val t = TestEngine(compose(files, appVersion = "0.8.0"))
        var x = 0.3
        t.E.startSession(SessionKind.LESSON, topic = "a", lesson = 0, rng = { x = (x * 7.31 + 0.137) % 1.0; x })
        return t.E.session!!
    }

    private fun at05(i: Int) = session(steps05(), "0.5.0").also { S -> repeat(i) { S.next() } }
    /** 0.7-Beispiel: fill ist Schritt 0, sequence Schritt 4 */
    private fun at07(type: String) = session(steps07(), "0.7.0").also { S -> repeat(if (type == "fill") 0 else 4) { S.next() } }
    private fun at08() = session(steps08(), "0.8.0")

    @Test fun sortZiehenRueckenDieAnderen() {
        val S = at05(0)
        val start = S.sortOrder
        S.sortDrop(0, 2)
        assertEquals(listOf(start[1], start[2], start[0]), S.sortOrder)
        S.sortDrop(2, 0)
        assertEquals(start, S.sortOrder)
        // ungültige Positionen ändern nichts
        S.sortDrop(0, 5); S.sortDrop(-1, 1)
        assertEquals(start, S.sortOrder)
        // per Ziehen lösen
        val right = listOf("s1", "s2", "s3")
        for (k in right.indices) S.sortDrop(S.sortOrder.indexOf(right[k]), k)
        assertEquals(right, S.sortOrder)
        S.sortCheck()
        assertTrue(S.sortDone)
        // gelöst: fest
        S.sortDrop(0, 2)
        assertEquals(right, S.sortOrder)
    }

    @Test fun sortZiehenSetztPruefungZurueck() {
        val S = at05(0)
        S.sortCheck()
        assertTrue(S.sortWrong!!.isNotEmpty())
        S.sortDrop(1, 0)
        assertNull(S.sortWrong)
    }

    @Test fun matchZiehenBildetPaarUndLoestAlte() {
        val S = at05(1)
        S.matchDrop("p1", "p2")
        assertEquals(mapOf("p1" to "p2"), S.matchLinks.toMap())
        // dasselbe Rechts auf ein anderes Links: altes Paar wird gelöst
        S.matchDrop("p3", "p2")
        assertEquals(mapOf("p3" to "p2"), S.matchLinks.toMap())
        // anderes Rechts auf ein gepaartes Links: ersetzt
        S.matchDrop("p3", "p3")
        assertEquals(mapOf("p3" to "p3"), S.matchLinks.toMap())
        assertNull(S.matchSel)
        S.matchDrop("p1", "p1"); S.matchDrop("p2", "p2")
        S.matchDrop("x", "p1")
        assertEquals(3, S.matchLinks.size)
        S.matchCheck()
        assertTrue(S.matchDone)
        S.matchDrop("p1", "p2")
        assertEquals("p1", S.matchLinks["p1"])
    }

    @Test fun fillZiehenFuelltUndUeberschreibt() {
        val S = at07("fill")
        S.fillDrop("n", "b")
        assertEquals("n", S.fillVals["b"])
        S.fillDrop("n - 1", "b")
        assertEquals("n - 1", S.fillVals["b"])
        // Kachel mehrfach nutzbar, unbekannte ändern nichts
        S.fillDrop("n - 1", "a")
        assertEquals("n - 1", S.fillVals["a"])
        S.fillDrop("gibt es nicht", "a"); S.fillDrop("<=", "zz")
        assertEquals("n - 1", S.fillVals["a"])
        S.fillCheck()
        assertEquals(true, S.fillMarks["b"])
        assertEquals(false, S.fillMarks["a"])
        // richtig geprüfte Lücke ist fest
        S.fillDrop("n", "b")
        assertEquals("n - 1", S.fillVals["b"])
        S.fillDrop("<=", "a")
        S.fillCheck()
        assertTrue(S.fillDone)
    }

    @Test fun sequenceZiehenTauschtAufBelegtemPlatz() {
        val S = at07("sequence")
        val p = (S.current as Step.Sequence).p
        val pool = S.seqRest
        assertEquals(4, pool.size)
        // fester Platz 0 nimmt nichts an, feste Nachricht ist nicht ziehbar
        S.seqDrop(pool[0], 0); S.seqDrop("m1", 2)
        assertTrue(S.seqPlaced.isEmpty())
        // auf freien Platz: wie Tippen auf den nächsten freien
        S.seqDrop(pool[0], 4)
        assertEquals(listOf("m1", pool[0], null, null, null), S.seqSlots(p))
        S.seqDrop(pool[1], 2)
        assertEquals(listOf("m1", pool[0], pool[1], null, null), S.seqSlots(p))
        // gelegt auf gelegt: Tausch
        S.seqDrop(pool[1], 1)
        assertEquals(listOf("m1", pool[1], pool[0], null, null), S.seqSlots(p))
        // aus dem Vorrat auf belegt: die verdrängte geht in den Vorrat
        S.seqDrop(pool[2], 2)
        assertEquals(listOf("m1", pool[1], pool[2], null, null), S.seqSlots(p))
        assertTrue(pool[0] in S.seqRest)
        // gelegt in den Vorrat
        S.seqDrop(pool[1], null)
        assertEquals(listOf("m1", pool[2], null, null, null), S.seqSlots(p))
        // per Ziehen lösen und prüfen
        for ((k, id) in listOf("m2", "m3", "m4", "m5").withIndex()) S.seqDrop(id, k + 1)
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), S.seqSlots(p))
        S.seqCheck()
        assertTrue(S.seqDone)
        S.seqDrop("m2", null)
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), S.seqSlots(p))
    }

    @Test fun sequenceZiehenSetztPruefungZurueck() {
        val S = at07("sequence")
        val p = (S.current as Step.Sequence).p
        for (id in listOf("m3", "m2", "m4", "m5")) S.seqPlace(id)
        S.seqCheck()
        assertEquals(1, S.seqGood)
        S.seqDrop("m2", 1)
        assertNull(S.seqGood)
        assertEquals("m2", S.seqSlots(p)[1])
    }

    @Test fun bucketsZiehenInEimerUndZurueck() {
        val S = at08()
        val st = (S.current as Step.Buckets).p
        S.bkDrop("router", "l2")
        assertEquals("l2", S.bkPlace["router"])
        assertNull(S.bkSel)
        // von Eimer zu Eimer
        S.bkDrop("router", "l3")
        assertEquals("l3", S.bkPlace["router"])
        // zurück in den Vorrat
        S.bkDrop("router", null)
        assertFalse("router" in S.bkPlace)
        assertTrue("router" in S.bkPool)
        // unbekannter Eimer ändert nichts
        S.bkDrop("router", "zz")
        assertFalse("router" in S.bkPlace)
        // Auswahl einer anderen Kachel stört nicht
        S.bkTapItem("mac")
        S.bkDrop("ip", "l3")
        assertEquals("l3", S.bkPlace["ip"])
        for (it in st.items!!) S.bkDrop(it.id!!, if (it.id == "switch") "l4" else it.bucket)
        assertTrue(S.bkComplete)
        S.bkCheck()
        assertTrue("mac" in S.bkLocked)
        assertTrue("switch" in S.bkWrong)
        // feste Kachel ist nicht ziehbar
        S.bkDrop("mac", "l4")
        assertEquals("l2", S.bkPlace["mac"])
        S.bkDrop("switch", "l2")
        S.bkCheck()
        assertTrue(S.bkDone)
    }
}
