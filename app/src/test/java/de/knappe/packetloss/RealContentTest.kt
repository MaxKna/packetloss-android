package de.knappe.packetloss

import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.MemoryStore
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.decodeManifest
import de.knappe.packetloss.kernel.readCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Echte Inhalte aus content-sources/<x>/content (lokal, nicht in der CI). Fehlen sie, wird übersprungen.
 * Lädt alle Quellen, prüft, dass keine abgelehnt wird, und spielt jede Lektion über das Session-Modell durch.
 */
class RealContentTest {
    private val dirs: Map<String, File> = (File(repoRoot, "content-sources").listFiles() ?: emptyArray())
        .map { File(it, "content") }
        .filter { File(it, "manifest.json").isFile }
        .associateBy { decodeManifest(File(it, "manifest.json").readText()).id }

    private fun load(): Content {
        assumeTrue("keine privaten Inhalte in content-sources/", dirs.isNotEmpty())
        val read = { p: String -> File(dirs.getValue(p.substringBefore('/')), p.substringAfter('/')).readText() }
        return Content(readCandidates(read, dirs.keys.toList(), BuildConfig.VERSION_NAME))
    }

    @Test fun laedtAlleQuellenOhneAblehnung() {
        val C = load()
        assertEquals(emptyMap<String, String>(), C.rejected)
        assertNull(C.source("sample"))
        assertTrue(C.paths.isNotEmpty())
        assertTrue(C.atomOrder.size > 10)
        for (sid in C.sectionOrder) assertTrue(sid, C.pathsOf(sid).isNotEmpty())
        if (C.source("radiologie") != null) {
            val netz = C.pathsWithAddons(setOf("radiologie")).first { it.id == "netz" }
            val plain = C.paths.first { it.id == "netz" }
            assertTrue(netz.sections.size > plain.sections.size)
            assertEquals(netz.sections.indexOf("netz-internet") + 1, netz.sections.indexOf("rad-ti"))
        }
    }

    @Test fun spieltJedeLektionDurch() {
        val C = load()
        var lessons = 0
        var steps = 0
        for (sid in C.sectionOrder) {
            C.section(sid).lessons.forEachIndexed { li, L ->
                if (L.steps == null) return@forEachIndexed
                val E = Engine(C, MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
                C.addons.forEach { E.setAddon(it.id, true) }
                E.startSection(SessionKind.LESSON, sid, li)
                val S = E.session
                assertNotNull("$sid/$li", S)
                var guard = 0
                while (!S!!.atEnd && guard < 300) {
                    val st = S.current!!
                    when (st) {
                        is Step.CardSearch -> if (st.p.sorted == true) {
                            while (!S.found) S.flipSorted((S.lo + S.hi) / 2)
                        } else finishCards(S)
                        is Step.Doubling -> { S.doubleN(); S.jumpMillion() }
                        is Step.Sort, is Step.Match, is Step.Subnet, is Step.Trace, is Step.Fill, is Step.Bugline, is Step.Stepper,
                        is Step.Git, is Step.Sequence, is Step.Estimate, is Step.Buckets, is Step.Terminal, is Step.Packet, is Step.Sim -> solve05(S)
                        is Step.Topology -> {
                            st.p.nodes!!.forEach { S.tapNode(it.id, st.p) }
                            st.p.ask?.let { S.startAsk(st.p); S.tapNode(it.answer!!, st.p) }
                        }
                        is Step.Q, is Step.Predict, is Step.Check, is Step.Cp -> {
                            val q = S.question(st)!!
                            assertTrue("$sid/$li ohne richtige Antwort", q.answerIndex != null)
                            assertTrue("$sid/$li Lückensatz ohne ___", q.type != "fill" || (q.sentence ?: "").contains("___"))
                            // jede dritte falsch, damit auch Wiederholungsvarianten drankommen
                            S.select((q.answerIndex!! + if (guard % 3 == 0) 1 else 0) % q.choices.size)
                            if (st !is Step.Cp) S.check()
                        }
                        else -> Unit
                    }
                    assertTrue("$sid/$li Schritt nicht fertig: $st", S.exploreReady || st is Step.Cp)
                    if (st is Step.Cp) S.cpAnswer(false) else S.next()
                    guard++; steps++
                }
                assertTrue("$sid/$li", S.atEnd)
                assertTrue("$sid/$li", E.lessonLearned(sid, li))
                lessons++
            }
        }
        assertTrue(lessons > 0)
        println("Durchgespielt: $lessons Lektionen, $steps Schritte")
    }

    @Test fun einstufungUndWiederholung() {
        val C = load()
        for (sid in C.placement.keys) {
            val E = Engine(C, MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
            E.startSection(SessionKind.PLACEMENT, sid)
            val S = E.session!!
            while (!S.atEnd) { S.select(S.question(S.current!!)!!.answerIndex!!); S.cpAnswer(false) }
            assertTrue(S.placeRes!!.all { it == "known" || it == "new" })
        }
        val E = Engine(C, MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
        val atom = C.atomOrder.first()
        E.grade(atom, false, false, 0, false)
        while (!E.isDue(atom)) E.advanceDay()
        E.startSession(SessionKind.REVIEW)
        assertTrue(E.session!!.steps.isNotEmpty())
    }
}
