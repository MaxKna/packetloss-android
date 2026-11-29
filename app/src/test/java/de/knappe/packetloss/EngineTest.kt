package de.knappe.packetloss

import de.knappe.packetloss.kernel.BackupError
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.EventKind
import de.knappe.packetloss.kernel.FileStore
import de.knappe.packetloss.kernel.MemState
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.StreakResult
import de.knappe.packetloss.kernel.eventToJson
import de.knappe.packetloss.kernel.newEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import kotlin.math.pow

private const val EPS = 1e-9

class EngineTest {
    private fun C0() = compose(source(basic()))

    @Test fun beginntOhneBeispieldatenBei0() {
        val E = TestEngine(C0()).E
        assertEquals(0, E.state.xp)
        assertEquals(0, E.state.streak)
        assertEquals(emptyList<Int>(), E.state.streakHistory)
        assertEquals(emptyMap<String, String>(), E.state.courses)
        assertTrue(E.events.isEmpty())
        assertTrue(E.mem.isEmpty())
        assertEquals(0, E.day)
        assertTrue(E.todayPlan().isEmpty())
    }

    // MARK: Replay und Scheduler

    @Test fun neueAtome() {
        val E = TestEngine(C0()).E
        E.grade("a1", true, false, 0, false)
        E.grade("a2", true, true, 0, false)
        E.grade("b1", false, false, 0, false)
        assertEquals(MemState(2.0, 0, 1, 0), E.mem["a1"])
        assertEquals(5.0, E.mem["a2"]!!.s, EPS)
        assertEquals(MemState(1.0, 0, 1, 1), E.mem["b1"])
    }

    @Test fun richtigMal25FalschMal03() {
        val E = TestEngine(C0()).E
        E.grade("a1", true, true, 0, false) // 5
        E.advanceDay()
        assertEquals(13, E.grade("a1", true, false, 1, false)) // 12,5 → 13
        assertEquals(12.5, E.mem["a1"]!!.s, EPS)
        E.grade("a1", false, false, 0, false)
        assertEquals(3.75, E.mem["a1"]!!.s, EPS)
        E.grade("a1", false, false, 0, false)
        assertEquals(1.125, E.mem["a1"]!!.s, EPS)
        E.grade("a1", false, false, 0, false)
        assertEquals(1.0, E.mem["a1"]!!.s, EPS)
        assertEquals(3, E.mem["a1"]!!.lapses)
        assertEquals(5, E.mem["a1"]!!.reps)
        assertEquals(1, E.mem["a1"]!!.last)
    }

    @Test fun replaySortiertNachTagUndZeitUndIgnoriertUnbekannte() {
        val t = TestEngine(C0())
        val late = newEvent(EventKind.GRADE, 3, "a1", local(2026, 1, 1)).copy(ok = false)
        val early = newEvent(EventKind.GRADE, 1, "a1", local(2026, 1, 5)).copy(ok = true)
        val ghost = newEvent(EventKind.GRADE, 0, "weg")
        t.store.eventLines += listOf(late, early, ghost).map { eventToJson(it).toString() }
        t.store.eventLines += "{kaputt"
        t.E.reload()
        // erst richtig (S=2) an Tag 1, dann falsch an Tag 3
        assertEquals(MemState(1.0, 3, 2, 1), t.E.mem["a1"])
        assertNull(t.E.mem["weg"])
        assertEquals(3, t.E.events.size)
    }

    @Test fun bekanntStartetMitS7() {
        val E = TestEngine(C0()).E
        E.enterKnown("a1")
        assertEquals(MemState(7.0, 0, 1, 0), E.mem["a1"])
        assertEquals(3, Engine.stage(E.mem["a1"]!!))
        E.grade("a2", true, false, 0, false)
        E.enterKnown("a2")
        assertEquals(2.0, E.mem["a2"]!!.s, EPS)
        assertEquals(1, E.events.count { it.kind == EventKind.KNOWN })
    }

    @Test fun retrievability() {
        val E = TestEngine(C0()).E
        E.grade("a1", true, false, 0, false) // S=2
        assertEquals(1.0, E.R("a1")!!, EPS)
        assertFalse(E.isDue("a1"))
        assertEquals(2, E.dueIn("a1"))
        E.advanceDay()
        assertEquals(0.9.pow(0.5), E.R("a1")!!, EPS)
        assertFalse(E.isDue("a1"))
        E.advanceDay()
        assertTrue(E.isDue("a1"))
        assertEquals(0, E.dueIn("a1"))
        assertNull(E.R("b1"))
        assertFalse(E.isDue("b1"))
    }

    @Test fun faelligeNachRAufsteigend() {
        val E = TestEngine(C0()).E
        E.grade("a1", true, true, 0, false) // S=5
        E.grade("a2", false, false, 0, false) // S=1
        repeat(6) { E.advanceDay() }
        assertEquals(listOf("a2", "a1"), E.dueAtoms())
    }

    @Test fun stufen() {
        fun st(s: Double) = Engine.stage(MemState(s, 0, 1, 0))
        assertEquals(listOf(1, 1, 2, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6),
            listOf(1.0, 1.4, 2.0, 3.0, 3.4, 5.0, 7.0, 8.0, 21.0, 22.0, 60.0, 61.0, 500.0).map(::st))
        assertEquals(1, Engine.ivl(MemState(0.2, 0, 0, 0)))
        assertEquals(3, Engine.ivl(MemState(2.5, 0, 0, 0)))
    }

    @Test fun variantFor() {
        val E = TestEngine(C0()).E
        assertEquals(0, E.variantFor("a1"))
        E.grade("a1", true, false, 0, false)
        assertEquals(1, E.variantFor("a1"))
        E.grade("a1", true, false, 1, false)
        assertEquals(0, E.variantFor("a1"))
        // Varianten-ID wird mitgeschrieben
        assertEquals(listOf("a", "b"), E.events.map { it.variantId })
    }

    // MARK: Tage

    @Test fun kalendertageUeberDieZeitumstellung() {
        val t = TestEngine(C0(), local(2026, 3, 28, 23, 30))
        t.now = local(2026, 3, 30, 0, 10)
        t.E.activate()
        assertEquals(2, t.E.day)
        t.E.advanceDay()
        assertEquals(3, t.E.day)
    }

    // MARK: Lektionen

    @Test fun eineLektionProTag() {
        val E = TestEngine(C0()).E
        assertEquals(0, E.nextLesson("a"))
        assertFalse(E.lockedToday("a", 0))
        E.completeLesson("a", 0)
        assertTrue(E.lessonLearned("a", 0))
        assertEquals(1, E.nextLesson("a"))
        assertTrue(E.lockedToday("a", 1))
        // Üben einer gelernten Lektion bleibt möglich
        assertFalse(E.lockedToday("a", 0))
        // Nochmal üben an einem späteren Tag zählt nicht als neuer erster Abschluss
        E.advanceDay()
        E.completeLesson("a", 0)
        assertFalse(E.lockedToday("a", 1))
    }

    @Test fun lektionGelerntWennAlleAtomeImGedaechtnis() {
        val E = TestEngine(C0()).E
        E.grade("a2", false, false, 0, false)
        assertTrue(E.lessonLearned("a", 1))
        assertEquals(0, E.nextLesson("a"))
    }

    @Test fun nodeStates() {
        val E = TestEngine(C0()).E
        E.state.courses["a"] = "active"
        assertEquals("[CURRENT, LOCKED]", E.nodeStates("a").toString())
        E.completeLesson("a", 0)
        assertEquals("[DONE, CURRENT]", E.nodeStates("a").toString())
        E.state.courses["a"] = "done"
        assertEquals("[DONE, DONE]", E.nodeStates("a").toString())
    }

    @Test fun einstufungKnownUeberspringtLektionen() {
        val spec = basic().apply { placement = mapOf("a" to listOf(0, 1)) }
        val E = TestEngine(compose(source(spec))).E
        E.state.place = mutableListOf("known", "new")
        assertEquals("known", E.placeResult("a", 0))
        assertNull(E.placeResult("b", 0)) // b hat keine Einstufung
        assertEquals(1, E.nextLesson("a"))
        assertEquals("[KNOWN, CURRENT]", E.nodeStates("a").toString())
    }

    // MARK: Streak und XP

    @Test fun streak() {
        val E = TestEngine(C0()).E
        assertEquals(StreakResult.COUNTED, E.countStreak())
        assertEquals(1, E.state.streak)
        assertEquals(StreakResult.ALREADY, E.countStreak())
        E.advanceDay()
        assertEquals(1, E.shownStreak)
        assertEquals(StreakResult.COUNTED, E.countStreak())
        assertEquals(2, E.state.streak)
        E.grade("a1", false, false, 0, false) // S=1, morgen fällig
        E.advanceDay()
        assertEquals(StreakResult.PENDING, E.countStreak())
        E.advanceDay()
        assertEquals(0, E.shownStreak)
        E.grade("a1", true, false, 1, false)
        assertEquals(StreakResult.COUNTED, E.countStreak())
        assertEquals(1, E.state.streak)
        assertEquals(listOf(0, 1, 3), E.state.streakHistory)
    }

    @Test fun xpProTag() {
        val E = TestEngine(C0()).E
        E.addXP(10); E.addXP(10)
        assertEquals(20, E.xpToday)
        E.advanceDay()
        assertEquals(0, E.xpToday)
        E.addXP(10)
        assertEquals(10, E.xpToday)
        assertEquals(30, E.state.xp)
    }

    // MARK: Heute

    @Test fun branchProPfad() {
        val two = source(SrcSpec("two", paths = listOf(PathSpec("web", listOf("w"))), sections = listOf(SecSpec("w")),
            atoms = mapOf("w" to listOf("w1", "w2"))))
        val E = TestEngine(compose(source(basic()), two)).E
        E.startSection(SessionKind.LESSON, "a")
        assertNotNull(E.session)
        E.endSession()
        var plan = E.todayPlan()
        assertEquals(1, plan.size)
        assertEquals(listOf(listOf<Any?>(false, "a", 0, false, false)),
            plan[0].tasks.map { listOf(it.review, it.sec, it.i, it.done, it.locked) })
        E.completeLesson("a", 0)
        E.grade("w1", false, false, 0, false)
        E.advanceDay()
        E.grade("w1", true, false, 1, true) // Wiederholung
        plan = E.todayPlan()
        assertEquals(listOf("algo", "web"), plan.map { it.path.id })
        assertEquals(1, plan[0].open) // Lektion 2 von a ist heute frei
        assertTrue(plan[1].done)
        val t = plan[1].tasks[0]
        assertTrue(t.review); assertEquals("w1", t.atom); assertEquals(true, t.ok); assertTrue(t.done)
        E.completeLesson("a", 1)
        E.state.courses["b"] = "active"
        plan = E.todayPlan()
        val algo = plan[0]
        assertEquals(1, algo.tasks.count { it.done })
        assertFalse(algo.tasks.first { it.sec == "b" }.locked)
    }

    @Test fun gesperrteLektionAbMorgenFrei() {
        val E = TestEngine(C0()).E
        E.state.courses["a"] = "active"
        E.completeLesson("a", 0)
        val t = E.todayPlan()[0].tasks
        assertEquals(listOf(listOf<Any?>(true, false, null), listOf<Any?>(false, true, "ab morgen frei")),
            t.map { listOf(it.done, it.locked, it.note) })
    }

    // MARK: Speichern

    @Test fun eventLogUeberlebtNeustart() {
        val C = C0()
        val t = TestEngine(C)
        t.E.grade("a1", true, false, 0, false)
        t.E.addXP(10)
        val E2 = Engine(C, t.store, { local(2026, 11, 2, 12) }, { ZONE })
        assertEquals(1, E2.events.size)
        assertEquals(10, E2.state.xp)
        assertEquals(2.0, E2.mem["a1"]!!.s, EPS)
    }

    @Test fun dateiablageUeberlebtNeustartUndAbgebrocheneZeile() {
        val C = C0()
        val dir = Files.createTempDirectory("pl").toFile()
        try {
            val now = local(2026, 11, 2, 9)
            val E = Engine(C, FileStore(dir), { now }, { ZONE })
            E.grade("a1", true, false, 0, false)
            E.addXP(10); E.setAddon("x", true)
            // Absturz mitten im Schreiben: halbe Zeile am Ende
            java.io.File(dir, "events.jsonl").appendText("{\"id\":\"halb")
            val E2 = Engine(C, FileStore(dir), { now }, { ZONE })
            assertEquals(1, E2.events.size)
            assertEquals(10, E2.state.xp)
            assertEquals(setOf("x"), E2.enabledAddons)
            E2.grade("a2", true, false, 0, false)
            val E3 = Engine(C, FileStore(dir), { now }, { ZONE })
            assertEquals(listOf("a1", "a2"), E3.events.map { it.atomId })
            E3.reset()
            val E4 = Engine(C, FileStore(dir), { now }, { ZONE })
            assertTrue(E4.events.isEmpty())
            assertEquals(0, E4.state.xp)
            assertEquals(setOf("x"), E4.enabledAddons)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun zuruecksetzenBehaeltAddons() {
        val E = TestEngine(C0()).E
        E.grade("a1", true, false, 0, false); E.addXP(10); E.setAddon("x", true)
        E.reset()
        assertTrue(E.events.isEmpty())
        assertEquals(0, E.state.xp)
        assertEquals(setOf("x"), E.enabledAddons)
    }

    @Test fun sicherungExportUndImport() {
        val C = C0()
        val E = TestEngine(C).E
        E.grade("a1", true, false, 0, false); E.advanceDay(); E.setAddon("ad", true)
        val text = E.backupJson("0.4.0")
        val F = TestEngine(C).E
        F.restore(F.parseBackupText(text))
        assertEquals(E.events, F.events)
        assertEquals(E.state, F.state)
        assertEquals(setOf("ad"), F.enabledAddons)
        assertTrue(assertThrows(BackupError::class.java) { F.parseBackupText("{\"format\":\"x\"}") }.message!!.contains("keine Packet-Loss-Sicherung"))
        assertTrue(assertThrows(BackupError::class.java) { F.parseBackupText("kaputt") }.message!!.contains("kein JSON"))
    }

    @Test fun sicherungDerWebversionLesen() {
        // So schreibt die Webversion (store.ts, makeBackup) ihre Sicherung
        val web = """
            {"format":"packetloss-backup","version":1,"app":"0.4.0","exportedAt":"2026-11-29T10:00:00.000Z",
             "state":{"startDate":"2026-11-01T23:00:00.000Z","dayOffset":2,"xp":40,"streak":1,"lastStreakDay":2,
               "streakHistory":[2],"langs":["py","js"],"codeTab":"js","path":"algo","xpDayDay":2,"xpDayValue":40,
               "courses":{"a":"active"},"watch":[],"place":["known","new"]},
             "events":[{"id":"e1","at":"2026-11-04T09:00:00.000Z","day":2,"kind":"grade","atomId":"a1","ok":true,
               "variant":0,"variantId":"a","boost":false,"review":false,"section":"","lesson":0,"seedS":0,"seedReps":0,"seedLapses":0},
               {"id":"e2","at":"2026-11-04T09:01:00.000Z","day":2,"kind":"lesson","atomId":"","section":"a","lesson":0}],
             "addons":["radiologie"]}
        """.trimIndent()
        val t = TestEngine(C0(), local(2026, 11, 4, 12))
        val b = t.E.parseBackupText(web)
        t.E.restore(b)
        assertEquals(2, t.E.events.size)
        assertEquals(2.0, t.E.mem["a1"]!!.s, EPS)
        assertTrue(t.E.lessonLearned("a", 0))
        assertEquals(40, t.E.state.xp)
        assertEquals(mutableListOf("known", "new"), t.E.state.place)
        assertEquals(setOf("radiologie"), t.E.enabledAddons)
        // 2.11. lokal, plus 2 vorgespulte Tage
        assertEquals(4, t.E.day)
    }
}
