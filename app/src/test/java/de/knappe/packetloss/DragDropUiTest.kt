package de.knappe.packetloss

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.MemoryStore
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.SessionModel
import de.knappe.packetloss.kernel.readCandidates
import de.knappe.packetloss.ui.DRAG_HOLD_MS
import de.knappe.packetloss.ui.EngineApp
import de.knappe.packetloss.ui.LocalPal
import de.knappe.packetloss.ui.Pal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Schritte per Ziehen lösen (spec-dragdrop): Finger halten, ziehen, loslassen. Hoher Bildschirm, damit Quelle und Ziel sichtbar sind. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class DragDropUiTest {
    @get:Rule val rule = createComposeRule()

    private fun mount(E: Engine) {
        rule.setContent { CompositionLocalProvider(LocalPal provides Pal(false)) { EngineApp(E) } }
        rule.waitForIdle()
    }

    /** [from] kurz halten und mitten auf [to] ziehen; [hold] = false: sofort ziehen (soll scrollen bzw. nichts tun) */
    private fun drag(from: SemanticsNodeInteraction, to: SemanticsNodeInteraction?, hold: Boolean = true, by: Offset = Offset.Zero) {
        from.performScrollTo()
        val a = from.fetchSemanticsNode().boundsInRoot.center
        val d = to?.let { it.fetchSemanticsNode().boundsInRoot.center - a } ?: by
        from.performTouchInput {
            down(center)
            if (hold) advanceEventTime(DRAG_HOLD_MS + 100)
            for (k in 1..12) moveTo(center + d * (k / 12f))
            up()
        }
        rule.waitForIdle()
    }

    /** „Prüfen“ steht im Fuß, nicht in der Scroll-Ansicht */
    private fun pruefen() { rule.onNodeWithText("Prüfen").performClick(); rule.waitForIdle() }

    private fun kachel(t: String) = rule.onNodeWithContentDescription("Kachel $t")
    private fun kategorie(l: String) = rule.onNode(hasContentDescription("Kategorie $l", substring = true))

    @Test fun bucketsPerZiehen() {
        val C = Content(readCandidates(fsReader(File(repoRoot, "app/src/main/assets/content")), listOf("sample"), BuildConfig.VERSION_NAME))
        val E = Engine(C, MemoryStore(), { local(2026, 11, 30, 9) }, { ZONE })
        mount(E)
        rule.runOnIdle { E.startSection(SessionKind.LESSON, "demo", 3) }
        rule.waitForIdle()
        val S = E.session!!
        rule.onNodeWithText("entdecken · kategorien").assertExists()
        // ohne Halten: kein Ziehen, nichts ändert sich
        drag(kachel("Router"), kategorie("Schicht 2"), hold = false)
        assertTrue(S.bkPlace.isEmpty())
        // daneben losgelassen: zurück, nichts ändert sich
        drag(kachel("Router"), rule.onNodeWithText("entdecken · kategorien"))
        assertTrue(S.bkPlace.isEmpty())
        // in einen Eimer, zwischen Eimern und zurück in den Vorrat
        drag(kachel("Router"), kategorie("Schicht 4"))
        assertEquals("l4", S.bkPlace["router"])
        drag(kachel("Router"), kategorie("Schicht 2"))
        assertEquals("l2", S.bkPlace["router"])
        drag(kachel("Router"), rule.onNodeWithText("vorrat"))
        assertFalse("router" in S.bkPlace)
        // Router falsch, Rest richtig
        val target = mapOf("MAC-Adresse" to "Schicht 2", "Switch" to "Schicht 2", "IP-Adresse" to "Schicht 3", "Router" to "Schicht 2",
            "TTL" to "Schicht 3", "Portnummer" to "Schicht 4")
        for ((t, b) in target) drag(kachel(t), kategorie(b))
        assertTrue("${S.bkPlace}\n" + rule.onRoot().printToString(), S.bkComplete)
        pruefen()
        assertTrue("router" in S.bkWrong)
        drag(kachel("Router"), kategorie("Schicht 3"))
        pruefen()
        assertTrue(S.bkDone)
        // gelöst: nicht mehr ziehbar
        drag(kachel("Router"), kategorie("Schicht 4"))
        assertEquals("l3", S.bkPlace["router"])
    }

    @Test fun sortPerZiehen() {
        val spec = basic().apply { minApp = "0.5.0" }
        val files = source(spec)
        val steps = files["core/a.json"].obj()["lessons"].list()[0].obj()["steps"].list()
        steps.clear(); steps.addAll(steps05())
        val E = Engine(compose(files), MemoryStore(), { local(2026, 11, 29, 9) }, { ZONE })
        mount(E)
        rule.runOnIdle { E.startSection(SessionKind.LESSON, "a", 0) }
        rule.waitForIdle()
        val S: SessionModel = E.session!!
        rule.onNodeWithText("entdecken · reihenfolge").assertExists()
        val text = mapOf("s1" to "SYN", "s2" to "SYN-ACK", "s3" to "ACK")
        val right = listOf("s1", "s2", "s3")
        for (k in right.indices) {
            val from = S.sortOrder.indexOf(right[k])
            if (from == k) continue
            drag(rule.onNodeWithText(text.getValue(right[k])), rule.onNodeWithText(text.getValue(S.sortOrder[k])))
            assertEquals("Position $k", right[k], S.sortOrder[k])
        }
        assertEquals(right, S.sortOrder)
        assertNull(S.sortWrong)
        pruefen()
        assertTrue(S.sortDone)
        rule.onNodeWithText("Erst danach fließen Daten.").performScrollTo().assertExists()
    }
}
