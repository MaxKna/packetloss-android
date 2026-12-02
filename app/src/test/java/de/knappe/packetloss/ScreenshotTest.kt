package de.knappe.packetloss

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.MemoryStore
import de.knappe.packetloss.kernel.SessionKind
import de.knappe.packetloss.kernel.Step
import de.knappe.packetloss.kernel.Tab
import de.knappe.packetloss.kernel.decodeManifest
import de.knappe.packetloss.kernel.readCandidates
import de.knappe.packetloss.ui.EngineApp
import de.knappe.packetloss.ui.LocalPal
import de.knappe.packetloss.ui.Pal
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Screenshots der wichtigsten Seiten (hell, dunkel, große Schrift) für Pull Requests.
 * Läuft nur mit PACKETLOSS_SHOTS=<Ordner>, sonst übersprungen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w402dp-h874dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val out: File? = System.getenv("PACKETLOSS_SHOTS")?.let(::File)

    private fun content(): Content {
        val dirs = (File(repoRoot, "content-sources").listFiles() ?: emptyArray()).map { File(it, "content") }
            .filter { File(it, "manifest.json").isFile }.associateBy { decodeManifest(File(it, "manifest.json").readText()).id }
            .filterKeys { it == "core" }
        if (dirs.isNotEmpty()) {
            val read = { p: String -> File(dirs.getValue(p.substringBefore('/')), p.substringAfter('/')).readText() }
            return Content(readCandidates(read, dirs.keys.toList(), BuildConfig.VERSION_NAME))
        }
        return Content(readCandidates(fsReader(File(repoRoot, "app/src/main/assets/content")), listOf("sample"), BuildConfig.VERSION_NAME))
    }

    /** Ein Lernstand mit gelernten Lektionen und fälligen Wiederholungen */
    private fun engine(): Engine {
        val C = content()
        val E = Engine(C, MemoryStore(), { local(2026, 11, 30, 9) }, { ZONE })
        val secs = C.sectionOrder.filter { C.section(it).firstPlayable != null }.take(3)
        for ((k, sid) in secs.withIndex()) {
            val n = if (k == 0) 3 else 1
            for (i in 0 until minOf(n, C.section(sid).lessons.size)) {
                E.lessonAtoms(sid, i).distinct().forEach { E.grade(it, true, false, 0, false) }
                E.completeLesson(sid, i)
                E.addXP(10)
            }
            E.state.courses[sid] = "active"
            E.state.streakHistory.add(E.day)
            E.advanceDay()
        }
        repeat(3) { E.advanceDay(); E.state.streakHistory.add(E.day) }
        E.state.streak = 4
        E.state.lastStreakDay = E.day - 1
        E.addXP(20)
        return E
    }

    private var scale = 1f

    private fun mount(E: Engine, dark: Boolean) {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalPal provides Pal(dark), LocalDensity provides Density(d.density, scale)) {
                // Hintergrund wie in AppRoot
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(Pal(dark).bg)) { EngineApp(E) }
            }
        }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = out ?: return
        dir.mkdirs()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(android.graphics.Canvas(bmp)) }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun run(suffix: String, dark: Boolean, pages: Set<String>) {
        assumeTrue(out != null)
        val E = engine()
        mount(E, dark)
        if ("heute" in pages) { rule.runOnIdle { E.setTab(Tab.TODAY) }; shot("01-heute-$suffix") }
        if ("kurse" in pages) { rule.runOnIdle { E.setTab(Tab.COURSES) }; shot("02-kurse-$suffix") }
        if ("abschnitt" in pages) {
            rule.runOnIdle {
                val sid = E.C.sectionOrder.first { E.C.section(it).firstPlayable != null }
                val P = E.pathsOf(sid).first()
                E.setTab(Tab.COURSES)
                E.setCoursesPath(listOf(de.knappe.packetloss.kernel.Route.Path(P.id), de.knappe.packetloss.kernel.Route.Sec(sid)))
            }
            shot("04-abschnitt-$suffix")
        }
        if ("gedaechtnis" in pages) {
            rule.runOnIdle { E.setTab(Tab.MEMORY) }
            shot("05-gedaechtnis-$suffix")
            if (suffix == "hell") {
                // Ein Abschnitt aufgeklappt, ein Konzept angetippt (falls die Oberfläche das kann)
                val name = E.C.section(E.C.sectionOrder.first { E.state.courses[it] != null }).name
                val n = rule.onAllNodesWithText(name)
                if (n.fetchSemanticsNodes().isNotEmpty()) {
                    n[0].performScrollTo().performClick()
                    rule.waitForIdle()
                    rule.onRoot().performTouchInput { swipeUp() }
                    shot("05-gedaechtnis-offen-$suffix")
                }
            }
        }
        if ("einstellungen" in pages) { rule.runOnIdle { E.setTab(Tab.SETTINGS) }; shot("06-einstellungen-$suffix") }
        if ("lektion" in pages) {
            rule.runOnIdle {
                val sid = E.C.sectionOrder.first { E.C.section(it).firstPlayable != null }
                E.startSection(SessionKind.LESSON, sid, 0)
            }
            rule.waitForIdle()
            val S = E.session!!
            shot("07-lektion-erklaerung-$suffix")
            var guard = 0
            while (S.current !is Step.Q && guard++ < 30) { rule.runOnIdle { S.next() }; rule.waitForIdle() }
            shot("08-lektion-frage-$suffix")
            rule.runOnIdle { val q = S.question(S.current!!)!!; S.select((q.answerIndex!! + 1) % q.choices.size); S.check() }
            shot("09-lektion-antwort-$suffix")
        }
    }

    private val all = setOf("heute", "kurse", "abschnitt", "gedaechtnis", "einstellungen", "lektion")

    @Test fun hell() = run("hell", false, all)
    @Test fun dunkel() = run("dunkel", true, all)
    @Test fun gross() { scale = 2f; run("gross", false, setOf("heute", "abschnitt", "gedaechtnis", "lektion")) }
}
