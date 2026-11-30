package de.knappe.packetloss

import de.knappe.packetloss.kernel.EventKind
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.StreakResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

fun answer(S: SessionModel, right: Boolean) {
    val q = S.question(S.current!!)!!
    val a = q.answerIndex!!
    S.select(if (right) a else (a + 1) % q.choices.size)
    S.check()
}

fun finishCards(S: SessionModel) {
    var i = 0
    while (i < S.cards.size && !S.found) S.flipUnsorted(i++)
}

private fun Step.name() = when (this) {
    is Step.Check -> "check"; Step.Offer -> "offer"; is Step.CardSearch -> "cardSearch"; is Step.Doubling -> "doubling"
    is Step.Name -> "name"; is Step.Topology -> "topology"; is Step.Predict -> "predict"; is Step.Q -> "q"; is Step.Cp -> "cp"
    is Step.Sort -> "sort"; is Step.Match -> "match"; is Step.Subnet -> "subnet"; is Step.Trace -> "trace"
    is Step.Fill -> "fill"; is Step.Bugline -> "bugline"; is Step.Stepper -> "stepper"; is Step.Git -> "gitgraph"
    is Step.Sequence -> "sequence"; is Step.Estimate -> "estimate"
    is Step.Buckets -> "buckets"; is Step.Terminal -> "terminal"; is Step.Packet -> "packet"; is Step.Sim -> "sim"
}

class SessionTest {
    @Test fun lektionBautSchritteUndSchliesstAb() {
        val E = TestEngine(compose(source(basic()))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertEquals(listOf("cardSearch", "q"), S.steps.map { it.name() })
        assertEquals(8, S.cards.size)
        assertTrue(37 in S.cards)
        assertEquals(8, S.cards.toSet().size)
        assertFalse(S.exploreReady)
        finishCards(S)
        assertTrue(S.exploreReady)
        S.next()
        answer(S, true)
        assertEquals(2, S.lastGraded)
        S.next()
        assertTrue(S.finished)
        assertEquals(20, S.xp)
        assertEquals(20, E.state.xp)
        assertTrue(E.lessonLearned("a", 0))
        assertEquals(StreakResult.COUNTED, S.streakResult)
        assertEquals("active", E.state.courses["a"])
    }

    @Test fun nurDerErsteVersuchZaehlt() {
        val E = TestEngine(compose(source(basic()))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        finishCards(S); S.next()
        assertEquals(Step.Q("a1", 0, review = false, retry = false), S.current)
        answer(S, false)
        assertEquals(3, S.steps.size)
        assertEquals(Step.Q("a1", 1, review = false, retry = true), S.steps[2])
        S.next()
        answer(S, true)
        assertNull(S.lastGraded) // zweiter Versuch wird nicht bewertet
        assertEquals(1, E.events.count { it.kind == EventKind.GRADE })
        assertEquals(1.0, E.mem["a1"]!!.s, 1e-9)
        assertEquals(1, E.mem["a1"]!!.lapses)
        assertEquals(mapOf("a1" to false), S.first)
        assertEquals(0, S.xp)
        S.next()
        assertTrue(S.finished)
        assertEquals(10, S.xp) // nur der Abschluss
    }

    @Test fun wiederFalschVarianteLaeuftWeiter() {
        val E = TestEngine(compose(source(basic()))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        finishCards(S); S.next()
        answer(S, false); S.next()
        answer(S, false)
        assertEquals(listOf(0, 1, 0), S.steps.drop(1).map { (it as Step.Q).v })
    }

    @Test fun einstufungsfrageRichtigUeberspringen() {
        val spec = basic().apply { checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertEquals(listOf("check", "cardSearch", "q"), S.steps.map { it.name() })
        assertEquals(listOf(0, 1), S.perm.sorted()) // gemischt wie jede Frage
        answer(S, true)
        assertEquals(true, S.ok)
        S.skipExplore()
        assertEquals(listOf("check", "q"), S.steps.map { it.name() })
        assertTrue(S.current is Step.Q)
        answer(S, true)
        assertEquals(5.0, E.mem["a1"]!!.s, 1e-9)
        assertEquals(5, S.lastGraded)
    }

    @Test fun weissIchNichtWirdNichtBewertet() {
        val spec = basic().apply { checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        S.unknown()
        assertTrue(S.checked)
        assertEquals(false, S.ok)
        assertTrue(E.events.isEmpty())
    }

    @Test fun naechsteLektionStartetAmSelbenTag() {
        val E = TestEngine(compose(source(basic()))).E
        E.completeLesson("a", 0)
        E.startSession(SessionKind.LESSON, topic = "a", lesson = 1)
        assertEquals(1, E.session!!.lessonIndex)
    }

    @Test fun unbekannteSchritteWerdenUebersprungen() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list().add(0, obj("type" to "hologram", "x" to 1))
        val E = TestEngine(compose(files)).E
        E.startSection(SessionKind.LESSON, "a")
        assertEquals(listOf("cardSearch", "q"), E.session!!.steps.map { it.name() })
    }

    // MARK: Überspringen nur ab Fortgeschritten

    @Test fun basicBietetKeinUeberspringen() {
        val spec = basic().apply { sections = listOf(SecSpec("a", level = "Basic"), SecSpec("b", lessons = 1)); checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertFalse(S.canSkip)
        answer(S, true)
        S.skipExplore() // ohne Wirkung
        assertFalse(S.boost)
        assertEquals(0, S.i)
        assertEquals(listOf("check", "cardSearch", "q"), S.steps.map { it.name() })
        S.next()
        assertTrue(S.current is Step.CardSearch)
    }

    @Test fun basicOhneAngebotAusDerEinstufung() {
        val spec = basic().apply {
            sections = listOf(SecSpec("a", level = "Basic"), SecSpec("b", lessons = 1))
            placement = mapOf("a" to listOf(0, 1)); checkFirst = listOf("a")
        }
        val E = TestEngine(compose(source(spec))).E
        E.state.place = mutableListOf("known", "new")
        E.startSection(SessionKind.LESSON, "a", 0)
        assertEquals(listOf("cardSearch", "q"), E.session!!.steps.map { it.name() })
    }

    @Test fun fortgeschrittenBietetUeberspringen() {
        val spec = basic().apply { checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertTrue(S.canSkip)
        answer(S, true)
        S.skipExplore()
        assertTrue(S.boost)
        assertTrue(S.current is Step.Q)
    }

    // MARK: Wiederholung

    @Test fun faelligeAtomeAlsWiederholung() {
        val E = TestEngine(compose(source(basic()))).E
        E.grade("a1", true, false, 0, false)
        E.grade("b1", false, false, 0, false)
        E.advanceDay(); E.advanceDay()
        E.startSession(SessionKind.REVIEW, pathId = "algo")
        val S = E.session!!
        // niedrigstes R zuerst
        assertEquals(listOf(Step.Q("b1", 1, true, false), Step.Q("a1", 1, true, false)), S.steps)
        answer(S, true); S.next(); answer(S, true); S.next()
        assertTrue(S.finished)
        assertEquals(listOf("b1", "a1"), E.todayLog.map { it.atom })
        assertEquals(StreakResult.COUNTED, S.streakResult)
    }

    @Test fun leereWiederholungEndetSofort() {
        val E = TestEngine(compose(source(basic()))).E
        E.startSession(SessionKind.REVIEW)
        assertTrue(E.session!!.finished)
        assertTrue(E.session!!.atEnd)
    }

    // MARK: Kurs-Einstufung

    @Test fun kursEinstufung() {
        val spec = basic().apply { placement = mapOf("a" to listOf(0, 0, 1)) }
        val E = TestEngine(compose(source(spec))).E
        E.startSection(SessionKind.PLACEMENT, "a")
        val S = E.session!!
        assertEquals(3, S.steps.size)
        S.select(S.question(S.current!!)!!.answerIndex!!); S.cpAnswer(false)
        S.select(S.question(S.current!!)!!.answerIndex!!); S.cpAnswer(false)
        S.cpAnswer(true)
        assertEquals(listOf("known", "new"), S.placeRes)
        assertEquals(mutableListOf("known", "new"), E.state.place)
        assertEquals(7.0, E.mem["a1"]!!.s, 1e-9)
        assertNull(E.mem["a2"])
        // Lektion 1 bietet bei „known“ das Überspringen an
        E.endSession()
        E.startSession(SessionKind.LESSON, topic = "a", lesson = 0)
        assertNotNull(E.session!!.steps.firstOrNull())
    }

    @Test fun angebotAusDerEinstufung() {
        val spec = basic().apply { placement = mapOf("a" to listOf(0, 1)); checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.state.place = mutableListOf("partial", "new")
        E.startSection(SessionKind.LESSON, "a", 0)
        val S = E.session!!
        assertEquals(listOf("offer", "cardSearch", "q"), S.steps.map { it.name() })
        S.skipExplore()
        assertEquals(listOf("offer", "q"), S.steps.map { it.name() })
        assertTrue(S.boost)
    }

    // MARK: Spiele

    @Test fun sortiertHalbieren() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()[0] = obj("type" to "explore.cardSearch", "count" to 15, "sorted" to true)
        val E = TestEngine(compose(files)).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertEquals(S.cards.sorted(), S.cards)
        assertEquals(4, S.maxTries)
        var n = 0
        while (!S.found) { S.flipSorted((S.lo + S.hi) / 2); n++ }
        assertTrue(n <= 4)
    }

    @Test fun kartenspielVerlangtNichtMehrAlsDerBereichHergibt() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()[0] = obj("type" to "explore.cardSearch", "count" to 200, "target" to 50)
        val E = TestEngine(compose(files)).E
        E.startSection(SessionKind.LESSON, "a")
        assertEquals(90, E.session!!.cards.size)
    }

    @Test fun verdoppeln() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()[0] = obj("type" to "explore.doubling", "start" to 15)
        val E = TestEngine(compose(files)).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        assertFalse(S.exploreReady)
        S.doubleN()
        assertEquals(31L, S.dn)
        assertTrue(S.exploreReady)
        S.jumpMillion()
        assertEquals((1L shl 20) - 1, S.dn)
    }

    @Test fun netzplanErstErkundenDannFrage() {
        val files = source(basic())
        files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()[0] = obj(
            "type" to "topology",
            "nodes" to arr(
                obj("id" to "r", "kind" to "router", "label" to "R", "x" to 0.5, "y" to 0.1, "info" to "i"),
                obj("id" to "s", "kind" to "switch", "label" to "S", "x" to 0.5, "y" to 0.9, "info" to "j"),
                obj("id" to "p", "kind" to "pc", "label" to "P", "x" to 0, "y" to 0),
            ),
            "ask" to obj("prompt" to "?", "answer" to "r"),
        )
        val E = TestEngine(compose(files)).E
        E.startSection(SessionKind.LESSON, "a")
        val S = E.session!!
        val p = (S.current as Step.Topology).p
        S.tapNode("r", p)
        assertFalse(S.topologyExplored(p))
        S.startAsk(p)
        assertFalse(S.askStarted)
        S.tapNode("s", p)
        S.startAsk(p)
        assertTrue(S.askStarted)
        assertFalse(S.exploreReady)
        S.tapNode("s", p); S.tapNode("r", p)
        assertEquals("s", S.askPick) // nur der erste Tipp zählt
        assertEquals("r", S.focusNode)
        assertTrue(S.exploreReady)
    }

    @Test fun rundgangOhneLernstand() {
        val spec = basic().apply { checkFirst = listOf("a") }
        val E = TestEngine(compose(source(spec))).E
        E.startShowcase()
        val S = E.session!!
        assertEquals(SessionKind.SHOWCASE, S.kind)
        assertEquals(listOf("check", "cardSearch", "q"), S.steps.map { it.name() })
        assertEquals(listOf("check", "explore.cardSearch", "quiz"), S.showcase.map { it.type })
        assertFalse(S.canSkip)
        answer(S, true); S.next()
        finishCards(S); S.next()
        answer(S, false)
        assertEquals(3, S.steps.size) // falsch: keine Wiederholung im Rundgang
        S.next()
        assertTrue(S.atEnd)
        assertTrue(E.mem.isEmpty())
        assertEquals(0, E.xpToday)
    }

    @Test fun rundgangEinzelnerTyp() {
        val E = TestEngine(compose(source(basic()))).E
        E.startShowcase("explore.cardSearch")
        assertEquals(listOf("cardSearch"), E.session!!.steps.map { it.name() })
    }
}
