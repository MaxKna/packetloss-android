package de.knappe.packetloss

import de.knappe.packetloss.kernel.Check07
import de.knappe.packetloss.kernel.EventKind
import de.knappe.packetloss.kernel.Estimator
import de.knappe.packetloss.kernel.FillCode
import de.knappe.packetloss.kernel.FillSeg
import de.knappe.packetloss.kernel.GitLayout
import de.knappe.packetloss.kernel.LessonStep
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.contentJson
import de.knappe.packetloss.kernel.knownStepTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Steps07Test {
    private val types = listOf("fill", "bugline", "stepper", "gitgraph", "sequence", "estimate")

    /** Abschnitt a, Lektion 0 = die sechs 0.7-Schritte aus dem Beispielpaket plus Quiz */
    private fun session(level: String = "Fortgeschritten", seed: Double = 0.3, mutate: (MutableList<Any?>) -> Unit = {}): Pair<TestEngine, SessionModel> {
        val spec = basic().apply { sections = listOf(SecSpec("a", level = level), SecSpec("b", lessons = 1)); minApp = "0.7.0" }
        val files = source(spec)
        val steps = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        steps.clear(); steps.addAll(steps07()); steps += obj("type" to "quiz", "atoms" to arr("a1"))
        mutate(steps)
        val t = TestEngine(compose(files, appVersion = "0.7.0"))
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
        assertEquals(listOf("Fill", "Bugline", "Stepper", "Git", "Sequence", "Estimate", "Q"), S.steps.map { it.n() })
        assertTrue(S.steps.dropLast(1).all { it.isExploreOrPredict && it.is07 })
        val bug = (S.steps[1] as Step.Bugline).p
        assertEquals(2, bug.answerLine)
        assertNull(bug.answerId)
        assertEquals("o1", (S.steps[3] as Step.Git).p.answerId)
        assertEquals(20.0, (S.steps[5] as Step.Estimate).p.answerNum!!, 0.0)
        assertEquals("summe", (S.steps[2] as Step.Stepper).p.frames!![2].ask!!.variable)
    }

    @Test fun minAppSchuetztAeltereApps() {
        val spec = basic().apply { minApp = "0.7.0" }
        val sample = source(SrcSpec("sample", sample = true, paths = listOf(PathSpec("demo", listOf("demo"))), sections = listOf(SecSpec("demo"))))
        assertEquals(mapOf("core" to "braucht App 0.7.0"), compose(source(spec), sample, appVersion = "0.6.0").rejected)
        assertTrue(compose(source(spec), sample, appVersion = "0.7.0").rejected.isEmpty())
    }

    // MARK: Gültigkeit

    @Test fun gueltigkeitJeTyp() {
        val base = steps07().map { it.obj() }.associateBy { it["type"] as String }
        fun ok(type: String, mutate: (Obj) -> Unit): Boolean {
            val o = fromJson(toJson(base.getValue(type))).obj()
            mutate(o)
            return Check07.ok(step(o))
        }
        for (t in types) assertTrue(t, ok(t) {})
        val bad: List<Pair<String, (Obj) -> Unit>> = listOf(
            // fill
            "fill" to { o -> o.remove("code") },
            "fill" to { o -> o["code"] = "x = 1" },                                         // keine Lücke
            "fill" to { o -> o["code"] = "{{a}} {{a}} {{b}}" },                              // Lücke doppelt
            "fill" to { o -> o["code"] = (1..16).joinToString("\n") { "{{a}}{{b}} $it" } },  // zu lang
            "fill" to { o -> o["blanks"].list().removeAt(1) },                               // b ohne Antwort
            "fill" to { o -> o["blanks"].list().add(obj("id" to "c", "answer" to "n")) },    // c nicht im Code
            "fill" to { o -> o["tiles"] = arr("<=", "n - 1") },                              // zu wenige
            "fill" to { o -> o["tiles"] = arr("<=", "n - 1", "n", "n") },                    // doppelt
            "fill" to { o -> o["tiles"] = arr(">=", "n - 1", "n") },                         // Antwort fehlt
            "fill" to { o -> o["tiles"] = arr("<=", "n - 1") ; o["blanks"].list().add(obj("id" to "c", "answer" to "n")); o["code"] = "{{a}}{{b}}{{c}}"; o["tiles"] = arr("<=", "n - 1", "n") }, // keine Ablenkung
            // bugline
            "bugline" to { o -> o["answer"] = 5 },
            "bugline" to { o -> o["answer"] = 0 },
            "bugline" to { o -> o["answer"] = "2" },
            "bugline" to { o -> o["code"] = "nur eine Zeile"; o["answer"] = 1 },
            // stepper
            "stepper" to { o -> o["vars"] = arr("x", "x") },
            "stepper" to { o -> o["frames"].list().forEach { f -> f.obj().remove("ask") } },             // keine Frage
            "stepper" to { o -> o["frames"].list()[0].obj()["values"].obj().remove("x") },               // Wert fehlt
            "stepper" to { o -> o["frames"].list()[0].obj()["line"] = 9 },                               // Zeile außerhalb
            "stepper" to { o -> o["frames"].list()[0].obj().remove("line") },                            // mit Code Pflicht
            "stepper" to { o -> o["frames"].list()[2].obj()["ask"].obj()["answer"] = "5" },              // ≠ Wert
            "stepper" to { o -> o["frames"].list()[2].obj()["ask"].obj()["var"] = "y" },
            "stepper" to { o -> o["frames"].list()[2].obj()["ask"].obj()["options"] = arr("8") },
            "stepper" to { o -> o["frames"] = arr(o["frames"].list()[2]) },                              // zu wenige Frames
            // gitgraph
            "gitgraph" to { o -> o["answer"] = "o9" },
            "gitgraph" to { o -> o["commands"] = arr() },
            "gitgraph" to { o -> o["before"].obj()["head"] = "nirgends" },
            "gitgraph" to { o -> o["before"].obj()["refs"].obj()["main"] = "Z" },
            "gitgraph" to { o -> o["before"].obj()["commits"].list()[1].obj()["parents"] = arr("C") },   // Elter erst später
            "gitgraph" to { o -> o["before"].obj()["commits"].list()[1].obj()["id"] = "ABCDE" },
            "gitgraph" to { o -> o["options"] = arr(o["options"].list()[0]) },
            "gitgraph" to { o -> o["options"].list()[1].obj()["id"] = "o1" },
            "gitgraph" to { o -> o.remove("options") },                                                   // ohne Optionen braucht es after
            // sequence
            "sequence" to { o -> o["messages"].list()[1].obj()["to"] = "s" },                             // from = to
            "sequence" to { o -> o["messages"].list()[1].obj()["from"] = "x" },
            "sequence" to { o -> o["fixed"] = arr("m1", "m2", "m3", "m4", "m5") },                       // alle fest
            "sequence" to { o -> o["fixed"] = arr("m9") },
            "sequence" to { o -> o["actors"] = arr(obj("id" to "c", "label" to "Browser")) },
            "sequence" to { o -> o["messages"] = o["messages"].list().take(2).toMutableList() },
            // estimate
            "estimate" to { o -> o["answer"] = 1000000 },                                                 // nicht unter max
            "estimate" to { o -> o["min"] = 0 },                                                         // log braucht min > 0
            "estimate" to { o -> o["tolerance"] = obj("factor" to 1.0) },
            "estimate" to { o -> o["tolerance"] = obj("factor" to 1.5, "abs" to 2) },
            "estimate" to { o -> o["tolerance"] = linkedMapOf<String, Any?>() },
            "estimate" to { o -> o["scale"] = "quadrat" },
            "estimate" to { o -> o["decimals"] = 3 },
            "estimate" to { o -> o["start"] = 0.5 },
            "estimate" to { o -> o["scale"] = "lin"; o["step"] = 10; o["tolerance"] = obj("abs" to 0.5) }, // gerastet 21: außerhalb des Fensters

        )
        for ((i, b) in bad.withIndex()) assertFalse("${b.first} Fall $i", ok(b.first, b.second))
        // erlaubt: ohne Optionen mit after, stepper ohne Code (dann ohne line)
        assertTrue(ok("gitgraph") { o -> o.remove("options"); o.remove("answer"); o["after"] = o["before"] })
        assertTrue(ok("stepper") { o -> o.remove("code"); o["frames"].list().forEach { it.obj().remove("line") } })
        assertTrue(ok("estimate") { o -> o["scale"] = "lin"; o["min"] = 0; o["tolerance"] = obj("abs" to 3) })
    }

    @Test fun ungueltigeSchritteWerdenUebersprungen() {
        val (_, S) = session { steps ->
            steps[0].obj()["tiles"] = arr("a", "b", "c")
            steps[2].obj()["vars"] = arr()
            steps[4].obj()["fixed"] = arr("m1", "m2", "m3", "m4", "m5")
        }
        assertEquals(listOf("Bugline", "Git", "Estimate", "Q"), S.steps.map { it.n() })
    }

    // MARK: fill

    @Test fun codeLueckenZerlegen() {
        assertEquals(listOf("a", "b"), FillCode.ids("x {{a}} y\n{{b}}"))
        assertEquals(listOf(FillSeg.Text("if n "), FillSeg.Blank("a"), FillSeg.Text(" 1:")), FillCode.parse("if n {{a}} 1:")[0])
        assertEquals(listOf(listOf(FillSeg.Blank("x"), FillSeg.Blank("y"))), FillCode.parse("{{x}}{{y}}"))
        assertEquals(listOf("{{A}}"), FillCode.parse("{{A}}")[0].map { (it as FillSeg.Text).s }) // keine gültige ID
    }

    @Test fun lueckenPruefen() {
        val S = at("fill")
        assertEquals("a", S.fillSel) // erste leere ausgewählt
        assertFalse(S.fillComplete)
        S.fillCheck(); assertEquals(0, S.fails) // unvollständig: nichts
        S.fillTile("<=")
        assertEquals(mapOf("a" to "<="), S.fillVals.toMap())
        assertEquals("b", S.fillSel) // springt zur nächsten leeren
        S.fillTile("n + 1")
        assertNull(S.fillSel)
        assertTrue(S.fillComplete)
        // gefüllte Lücke: antippen wählt, nochmal antippen leert
        S.fillTapBlank("b"); assertEquals("b", S.fillSel); assertEquals("n + 1", S.fillVals["b"])
        S.fillTapBlank("b"); assertNull(S.fillVals["b"]); assertEquals("b", S.fillSel)
        S.fillTile("n"); S.fillTapBlank("a"); S.fillTile("<=") // Kacheln beliebig oft
        S.fillCheck()
        assertEquals(mapOf("a" to true, "b" to false), S.fillMarks.toMap())
        assertEquals(mapOf("a" to "<="), S.fillVals.toMap()) // falsche geleert
        assertEquals("b", S.fillSel)
        assertEquals(1, S.fails)
        assertFalse(S.exploreReady)
        // richtige bleiben fest
        S.fillTapBlank("a")
        assertEquals("b", S.fillSel)
        S.fillCheck() // b leer: nichts
        assertEquals(1, S.fails)
        S.fillTile("n - 1")
        assertEquals(null, S.fillMarks["b"]) // neu belegt: Markierung weg
        S.fillCheck()
        assertTrue(S.fillDone)
        assertTrue(S.exploreReady)
        assertFalse(S.revealed)
    }

    // MARK: bugline

    @Test fun fehlerzeile() {
        val S = at("bugline") { o -> o["notes"].obj().remove("4") }
        val p = (S.current as Step.Bugline).p
        S.bugCheck(); assertEquals(0, S.fails) // ohne Auswahl nichts
        S.bugTap(9); assertNull(S.bugSel)      // außerhalb
        S.bugTap(1); S.bugCheck()
        assertEquals(setOf(1), S.bugWrong.toSet())
        assertNull(S.bugSel)
        assertEquals("Mit 0 anzufangen ist richtig: Noch nichts addiert.", S.bugHint(p))
        S.bugTap(4); S.bugCheck()
        assertEquals("Diese Zeile ist in Ordnung.", S.bugHint(p))
        assertEquals(2, S.fails)
        S.bugTap(2); S.bugCheck()
        assertTrue(S.bugDone)
        assertTrue(S.exploreReady)
        assertEquals("for i in range(len(werte)):", p.fix)
    }

    // MARK: stepper

    @Test fun stepperFragen() {
        val S = at("stepper")
        val p = (S.current as Step.Stepper).p
        assertEquals(0, S.stepFrame)
        S.stepBack(); assertEquals(0, S.stepFrame)
        assertTrue(S.stepCanGo(p))
        S.stepNext(); S.stepNext()
        assertEquals(2, S.stepFrame)
        assertFalse(S.stepCanGo(p))
        assertEquals("?", S.stepValue(p, 2, "summe"))
        assertEquals("5", S.stepValue(p, 2, "x"))
        S.stepNext(); assertEquals(2, S.stepFrame) // erst den Wert wählen
        S.stepPick("5")
        assertEquals(setOf("5"), S.stepWrong.toSet())
        S.stepPick("5") // dieselbe falsche zählt nicht doppelt
        assertEquals(1, S.stepFails[2])
        assertFalse(S.canReveal)
        S.stepPick("99") // keine Option: nichts
        S.stepPick("15")
        assertTrue(S.canReveal)
        S.reveal()
        assertTrue(2 in S.stepAnswered)
        assertEquals("8", S.stepValue(p, 2, "summe"))
        assertFalse(S.stepDone(p))
        S.stepNext()
        assertEquals(3, S.stepFrame)
        assertFalse(S.canReveal) // Fehler zählen je Frame
        S.stepBack()
        assertEquals("8", S.stepValue(p, 2, "summe")) // zurückblättern zeigt beantwortete Werte
        S.stepNext()
        assertFalse(S.exploreReady)
        S.stepPick("10")
        assertTrue(S.stepDone(p))
        assertTrue(S.exploreReady)
        S.stepNext(); assertEquals(3, S.stepFrame) // am Ende: bleibt
    }

    // MARK: gitgraph

    @Test fun gitgraphSpurenUndEtiketten() {
        val p = step(steps07().map { it.obj() }.first { it["type"] == "gitgraph" })
        val before = p.before!!
        assertEquals(listOf("main", "feature"), GitLayout.lanes(before))
        assertEquals(mapOf("B" to listOf("HEAD → main" to true), "C" to listOf("feature" to false)), GitLayout.labels(before))
        val o2 = p.options!![1].graph
        assertEquals(listOf("main", "feature"), GitLayout.lanes(o2))
        assertEquals("feature", GitLayout.headBranch(o2))
        // Spuren in Reihenfolge des ersten Auftretens, nicht alphabetisch
        val g = before.copy(commits = listOf(before.commits[0].copy(lane = "zeta")) + before.commits.drop(1))
        assertEquals(listOf("zeta", "main", "feature"), GitLayout.lanes(g))
        // detached HEAD: eigenes Etikett
        val det = before.copy(head = "A")
        assertNull(GitLayout.headBranch(det))
        assertEquals(listOf("HEAD" to true), GitLayout.labels(det)["A"])
        assertEquals(listOf("main" to false), GitLayout.labels(det)["B"])
        assertTrue(GitLayout.describe(before).contains("Commit C auf feature, Eltern A, Login-Seite"))
    }

    @Test fun gitgraphVorhersage() {
        for (seed in listOf(0.0, 0.3, 0.77)) {
            val (_, T) = session(seed = seed); repeat(3) { T.next() }
            assertNotEquals(listOf("o1", "o2", "o3"), T.gitOrder)
            assertEquals(setOf("o1", "o2", "o3"), T.gitOrder.toSet())
        }
        val S = at("gitgraph")
        S.gitCheck(); assertEquals(0, S.fails)
        S.gitSelect("o2"); S.gitCheck()
        assertEquals(setOf("o2"), S.gitWrong.toSet())
        assertNull(S.gitPick)
        S.gitSelect("o2"); assertNull(S.gitPick) // falsch markierte nicht erneut wählbar
        S.gitRun(); assertFalse(S.gitDone)       // nur ohne Optionen
        S.gitSelect("o1"); S.gitCheck()
        assertTrue(S.gitDone)
        assertTrue(S.exploreReady)
    }

    @Test fun gitgraphAusfuehren() {
        val S = at("gitgraph") { o -> o.remove("options"); o.remove("answer"); o["after"] = o["before"] }
        assertFalse(S.exploreReady)
        assertFalse(S.canReveal)
        S.gitRun()
        assertTrue(S.gitDone)
        assertTrue(S.exploreReady)
    }

    // MARK: sequence

    @Test fun sequenceZurueckAbErsterFalscherPosition() {
        for (seed in listOf(0.0, 0.1, 0.3, 0.5, 0.77, 0.99)) {
            val (_, S) = session(seed = seed)
            repeat(4) { S.next() }
            assertNotEquals(listOf("m2", "m3", "m4", "m5"), S.seqPool)
            assertFalse("m1" in S.seqPool) // feste nicht im Vorrat
        }
        val S = at("sequence")
        val p = (S.current as Step.Sequence).p
        assertEquals(listOf("m1", null, null, null, null), S.seqSlots(p))
        S.seqPlace("m2"); S.seqPlace("m4"); S.seqPlace("m3")
        assertEquals(listOf("m1", "m2", "m4", "m3", null), S.seqSlots(p))
        // antippen nimmt zurück, Nachfolgende rücken auf
        S.seqRemove("m4")
        assertEquals(listOf("m1", "m2", "m3", null, null), S.seqSlots(p))
        S.seqRemove("m1") // fest: bleibt
        assertEquals("m1", S.seqSlots(p)[0])
        S.seqPlace("m5"); S.seqPlace("m4")
        assertTrue(S.seqComplete)
        S.seqCheck()
        assertEquals(3, S.seqGood) // m1, m2, m3 stimmen
        assertEquals(listOf("m1", "m2", "m3", null, null), S.seqSlots(p))
        assertEquals(setOf("m4", "m5"), S.seqRest.toSet())
        assertEquals(1, S.fails)
        S.seqPlace("m4"); assertNull(S.seqGood)
        S.seqPlace("m5"); S.seqCheck()
        assertTrue(S.seqDone)
        assertTrue(S.exploreReady)
    }

    @Test fun sequenceSchonDieErsteFalsch() {
        val S = at("sequence") { o -> o.remove("fixed") }
        val p = (S.current as Step.Sequence).p
        for (id in listOf("m2", "m1", "m3", "m4", "m5")) S.seqPlace(id)
        S.seqCheck()
        assertEquals(0, S.seqGood)
        assertEquals(listOf<String?>(null, null, null, null, null), S.seqSlots(p))
        assertEquals(5, S.seqRest.size)
    }

    // MARK: estimate

    private fun est(vararg kv: Pair<String, Any?>): LessonStep = step(obj("type" to "estimate", "min" to 1, "max" to 1000000, "answer" to 20,
        "scale" to "log", "tolerance" to obj("factor" to 1.5)).apply { kv.forEach { (k, v) -> if (v == null) remove(k) else this[k] = v } })

    @Test fun schaetzenRastenLog() {
        val p = est()
        assertEquals(1200.0, Estimator.snap(p, 1234.0), 0.0)
        assertEquals(990000.0, Estimator.snap(p, 987654.0), 0.0)
        assertEquals(1000000.0, Estimator.snap(p, 999999.0), 0.0)
        assertEquals(1.0, Estimator.snap(p, 0.2), 0.0)          // nie unter min
        assertEquals(1000000.0, Estimator.snap(p, 5e6), 0.0)    // nie über max
        assertEquals(1000.0, Estimator.start(p), 0.0)           // Mitte des log-Wegs
        assertEquals(1.0, Estimator.fromT(p, 0.0), 0.0)
        assertEquals(1000000.0, Estimator.fromT(p, 1.0), 0.0)
        assertEquals(0.5, Estimator.toT(p, 1000.0), 1e-9)
        assertEquals(1100.0, Estimator.nudge(p, 1000.0, 1), 0.0)
        assertEquals(990.0, Estimator.nudge(p, 1000.0, -1), 0.0)
        assertEquals(100.0, Estimator.nudge(p, 99.0, 1), 0.0)
        assertEquals(99.0, Estimator.nudge(p, 100.0, -1), 0.0)
        assertEquals(2.0, Estimator.nudge(p, 1.0, 1), 0.0)      // ganze Zahlen bei decimals 0
        assertEquals(1.0, Estimator.nudge(p, 1.0, -1), 0.0)
        assertEquals(1000000.0, Estimator.nudge(p, 1000000.0, 1), 0.0)
        // mit Nachkommastellen
        val d = est("min" to 0.01, "max" to 10, "answer" to 0.5, "decimals" to 2)
        assertEquals(0.12, Estimator.snap(d, 0.1234), 0.0)
        assertEquals(0.13, Estimator.nudge(d, 0.12, 1), 0.0)
    }

    @Test fun schaetzenRastenLin() {
        val p = est("scale" to "lin", "min" to 0, "max" to 100, "answer" to 37, "step" to 5, "tolerance" to obj("abs" to 4))
        assertEquals(10.0, Estimator.snap(p, 12.0), 0.0)
        assertEquals(15.0, Estimator.snap(p, 13.0), 0.0)
        assertEquals(100.0, Estimator.snap(p, 140.0), 0.0)
        assertEquals(50.0, Estimator.start(p), 0.0)
        assertEquals(55.0, Estimator.nudge(p, 50.0, 1), 0.0)
        assertEquals(0.0, Estimator.nudge(p, 0.0, -1), 0.0)
        // step versetzt zu min: Rasten ab min
        val q = est("scale" to null, "min" to 3, "max" to 23, "answer" to 10, "step" to 2, "tolerance" to obj("abs" to 1), "start" to 8)
        assertEquals(9.0, Estimator.start(q), 0.0)
        assertEquals(1.0, Estimator.snap(est("scale" to "lin", "min" to 0, "max" to 10, "answer" to 5, "tolerance" to obj("abs" to 1)), 1.4), 0.0) // step 1
        val dec = est("scale" to "lin", "min" to 0, "max" to 1, "answer" to 0.5, "step" to 0.05, "decimals" to 2, "tolerance" to obj("abs" to 0.1))
        assertEquals(0.35, Estimator.snap(dec, 0.34), 0.0)
        assertEquals(0.4, Estimator.nudge(dec, 0.35, 1), 0.0)
    }

    @Test fun schaetzenToleranz() {
        val f = est()
        assertEquals(0, Estimator.verdict(f, 20.0))
        assertEquals(0, Estimator.verdict(f, 30.0))
        assertEquals(1, Estimator.verdict(f, 31.0))
        assertEquals(0, Estimator.verdict(f, 13.4))
        assertEquals(-1, Estimator.verdict(f, 13.3))
        val a = est("scale" to "lin", "min" to 0, "max" to 100, "answer" to 10, "tolerance" to obj("abs" to 2))
        assertEquals(0, Estimator.verdict(a, 12.0))
        assertEquals(0, Estimator.verdict(a, 8.0))
        assertEquals(1, Estimator.verdict(a, 12.5))
        assertEquals(-1, Estimator.verdict(a, 7.9))
    }

    @Test fun schaetzenInDerSession() {
        val S = at("estimate")
        assertEquals(1000.0, S.estValue, 0.0)
        S.estCheck()
        assertEquals(1, S.estVerdict)    // zu hoch
        S.estCheck()
        assertEquals(1, S.fails)         // ohne Verschieben kein weiterer Fehlversuch
        S.estSlide(0.0)
        assertEquals(1.0, S.estValue, 0.0)
        assertNull(S.estVerdict)         // verstellt: Ergebnis weg
        S.estNudge(1); S.estNudge(1)
        assertEquals(3.0, S.estValue, 0.0)
        S.estCheck()
        assertEquals(-1, S.estVerdict)   // zu niedrig
        assertTrue(S.canReveal)
        S.reveal()
        assertEquals(20.0, S.estValue, 0.0)
        assertTrue(S.estDone && S.revealed)
        S.estSet(500.0); assertEquals(20.0, S.estValue, 0.0) // gelöst: fest
        assertTrue(S.exploreReady)
    }

    // MARK: Lösung zeigen

    /** Je Typ: eine falsche Prüfung ergibt den Knopf noch nicht, zwei schon; „Lösung zeigen“ löst den Schritt */
    @Test fun loesungZeigenAbZweiFehlern() {
        val wrong: Map<String, (SessionModel) -> Unit> = mapOf(
            "fill" to { S -> S.fillTile("n"); S.fillTile("n"); S.fillCheck() },
            "bugline" to { S -> S.bugTap(if (S.bugWrong.isEmpty()) 1 else 3); S.bugCheck() },
            "gitgraph" to { S -> S.gitSelect(if (S.gitWrong.isEmpty()) "o2" else "o3"); S.gitCheck() },
            "sequence" to { S -> listOf("m3", "m2", "m4", "m5").forEach { S.seqPlace(it) }; S.seqCheck() },
            "estimate" to { S -> S.estNudge(1); S.estCheck() },
        )
        for ((type, w) in wrong) {
            val S = at(type)
            assertFalse(type, S.canReveal)
            S.reveal(); assertFalse(type, S.exploreReady) // vorher ohne Wirkung
            w(S)
            assertEquals(type, 1, S.fails)
            assertFalse(type, S.canReveal)
            w(S)
            assertEquals(type, 2, S.fails)
            assertTrue(type, S.canReveal)
            assertFalse(type, S.exploreReady)
            S.reveal()
            assertTrue(type, S.exploreReady)
            assertTrue(type, S.revealed)
            assertFalse(type, S.canReveal)
        }
        // Lösung zeigen setzt die richtigen Werte
        val F = at("fill"); repeat(2) { F.fillTile("n"); F.fillTile("n"); F.fillCheck() }; F.reveal()
        assertEquals(mapOf("a" to "<=", "b" to "n - 1"), F.fillVals.toMap())
        val Q = at("sequence"); repeat(2) { listOf("m3", "m2", "m4", "m5").forEach { Q.seqPlace(it) }; Q.seqCheck() }; Q.reveal()
        assertEquals(listOf("m1", "m2", "m3", "m4", "m5"), Q.seqSlots((Q.current as Step.Sequence).p))
        val B = at("bugline"); repeat(2) { B.bugTap(1); B.bugCheck() }; B.reveal()
        assertEquals(2, B.bugSel)
        // Neuer Schritt: Zähler wieder bei 0
        F.next()
        assertEquals(0, F.fails)
        assertFalse(F.revealed)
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
        assertEquals(8, B.steps.size)
    }

    @Test fun lektionDurchspielenOhneBewertung() {
        val (t, S) = session()
        while (S.current !is Step.Q) { solve07(S); assertTrue("${S.current}", S.exploreReady); assertFalse(S.revealed); S.next() }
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
        val i = tour.indexOfFirst { it.first == "fill" }
        assertEquals(listOf("fill" to "Code-Lücke", "bugline" to "Fehler finden", "stepper" to "Schritt für Schritt", "gitgraph" to "Git-Graph",
            "sequence" to "Ablaufdiagramm", "estimate" to "Schätzen", "quiz" to "Abfrage"), tour.drop(i))
        while (!S.atEnd) { if (S.current!!.is07) { solve07(S); assertTrue(S.exploreReady) }; S.next() }
        assertTrue(t.E.mem.isEmpty())
        // fehlt ein Beispiel, erscheint der Typ nicht
        val (u, _) = session { steps -> steps.removeAt(3) }
        u.E.endSession(); u.E.startShowcase()
        assertFalse(u.E.session!!.showcase.any { it.type == "gitgraph" })
    }
}
