package de.knappe.packetloss

import de.knappe.packetloss.kernel.Content
import de.knappe.packetloss.kernel.NoContent
import de.knappe.packetloss.kernel.isOlder
import de.knappe.packetloss.kernel.readCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VersionTest {
    @Test fun vergleichtNumerisch() {
        assertTrue(isOlder("0.4.0", "0.10.0"))
        assertFalse(isOlder("0.10.0", "0.9.0"))
        assertFalse(isOlder("0.4.0", "0.4.0"))
        assertTrue(isOlder("0.4", "0.4.1"))
        assertFalse(isOlder("0.4.0", "0.3.0"))
    }

    @Test fun versionNameIst082() {
        // minApp wird gegen versionName geprüft; die Reihe ist dieselbe wie bei iOS und Web
        assertEquals("0.8.2", BuildConfig.VERSION_NAME)
    }
}

class SampleTest {
    @Test fun laedtAusAssets() {
        val root = File(repoRoot, "app/src/main/assets/content")
        val C = Content(readCandidates(fsReader(root), listOf("sample"), BuildConfig.VERSION_NAME))
        assertEquals(emptyMap<String, String>(), C.rejected)
        assertEquals(listOf("demo"), C.paths.map { it.id })
        val s = C.sources[0]
        assertEquals("sample", s.id); assertTrue(s.isSample); assertEquals(1, s.packs)
        assertTrue(C.sections["demo"]!!.lessons.all { it.steps != null })
        assertEquals("router", C.atoms["demo-router"]!!.qs[0].image)
        // je 0.7-Typ ein Schritt, alle gültig; ältere Apps lehnen das Beispielpaket ab
        val steps = C.sections["demo"]!!.lessons[2].steps!!
        assertEquals(listOf("fill", "bugline", "stepper", "gitgraph", "sequence", "estimate", "quiz"), steps.map { it.type })
        assertTrue(steps.dropLast(1).all { de.knappe.packetloss.kernel.Check07.ok(it) })
        // je 0.8-Typ ein Schritt, alle gültig
        val steps08 = C.sections["demo"]!!.lessons[3].steps!!
        assertEquals(listOf("buckets", "terminal", "packet", "sim", "quiz"), steps08.map { it.type })
        assertTrue(steps08.dropLast(1).all { de.knappe.packetloss.kernel.Check08.ok(it) })
        assertEquals(mapOf("sample" to "braucht App 0.8.0"), readCandidates(fsReader(root), listOf("sample"), "0.7.0").unreadable.associate { it.id to it.reason })
    }
}

class ComposeTest {
    @Test fun beispielNurErsatzweise() {
        val sample = source(SrcSpec("sample", sample = true, paths = listOf(PathSpec("demo", listOf("demo"))), sections = listOf(SecSpec("demo"))))
        val C = compose(source(basic()), sample)
        assertEquals(listOf("algo"), C.paths.map { it.id })
        assertNull(C.source("sample"))
        val S = compose(sample)
        assertEquals(listOf("demo"), S.paths.map { it.id })
    }

    @Test fun wirftOhneLernpfade() {
        assertThrows(NoContent::class.java) { compose() }
    }

    @Test fun pfadeVorReinenAddons() {
        val addon = source(SrcSpec("aaa", sections = listOf(SecSpec("x")), atoms = mapOf("x" to listOf("x1")),
            addons = listOf(AddonSpec("aaa", "algo", listOf("x" to "a")))))
        val C = compose(addon, source(basic().copy(id = "zzz")))
        assertEquals(listOf("zzz", "aaa"), C.sources.map { it.id })
        assertEquals(listOf("aaa"), C.addons.map { it.id })
    }

    @Test fun addonAbschnitteHinterZielUndVorigenAddonAbschnitten() {
        val addon = source(SrcSpec("extra", sections = listOf(SecSpec("x"), SecSpec("y"), SecSpec("z")),
            addons = listOf(AddonSpec("extra", "algo", listOf("x" to "a", "y" to "a", "z" to null)))))
        val C = compose(source(basic()), addon)
        assertEquals(listOf("a", "b"), C.pathsWithAddons(emptySet()).first { it.id == "algo" }.sections)
        assertEquals(listOf("a", "x", "y", "b", "z"), C.pathsWithAddons(setOf("extra")).first { it.id == "algo" }.sections)
        // Add-on-Abschnitte gehören immer zum ergänzten Pfad
        assertEquals(listOf("algo"), C.pathsOf("x").map { it.id })
        assertEquals(listOf("a", "b"), C.paths.first { it.id == "algo" }.sections)
    }

    @Test fun entferntVoraussetzungenAusNichtGeladenenQuellen() {
        val spec = basic().apply { sections = listOf(SecSpec("a", prereq = listOf("b", "woanders")), SecSpec("b", lessons = 1)) }
        val C = compose(source(spec))
        assertEquals(listOf("b"), C.sections["a"]!!.prereq)
    }

    private val cases: List<Triple<String, (MutableMap<String, Any?>) -> Unit, String>> = listOf(
        Triple("Lernpfad doppelt", { f -> f["two/manifest.json"].obj()["paths"].list()[0].obj()["id"] = "algo" }, "Lernpfad algo doppelt"),
        Triple("Abschnitt doppelt", { f ->
            val m = f["two/manifest.json"].obj()
            m["sections"].list()[0].obj()["id"] = "a"; m["paths"].list()[0].obj()["sections"] = arr("a"); m["packs"] = arr()
        }, "Abschnitt a doppelt"),
        Triple("Atom doppelt", { f -> f["two/q.json"].obj()["atoms"].list()[0].obj()["id"] = "a1" }, "Atom a1 doppelt"),
        Triple("Abschnitt fehlt", { f -> f["two/manifest.json"].obj()["paths"].list()[0].obj()["sections"].list().add("nirgends") }, "Abschnitt nirgends fehlt"),
        Triple("Abschnitt ohne Pfad", { f -> f["two/manifest.json"].obj()["paths"].list()[0].obj()["sections"] = arr() }, "Abschnitt q gehört zu keinem Lernpfad"),
        Triple("Atom fehlt", { f ->
            f["two/q.json"].obj()["lessons"].list()[0].obj()["steps"].list().add(obj("type" to "quiz", "atoms" to arr("gibtsnicht")))
        }, "Atom gibtsnicht fehlt"),
        Triple("Add-on-Pfad fehlt", { f ->
            f["two/manifest.json"].obj()["addons"] = arr(obj("id" to "ad", "name" to "n", "publisher" to "p", "desc" to "d", "path" to "nix", "sections" to arr()))
        }, "Lernpfad nix fehlt"),
        Triple("Add-on doppelt", { f ->
            f["two/manifest.json"].obj()["addons"] = arr(obj("id" to "ad1", "name" to "n", "publisher" to "p", "desc" to "d", "path" to "algo", "sections" to arr()))
        }, "Add-on ad1 doppelt"),
        Triple("Code-Beispiel doppelt", { f -> f["two/manifest.json"].obj()["code"] = obj("SAMPLE" to obj("py" to "anders")) }, "Code-Beispiel SAMPLE doppelt"),
        Triple("minApp zu neu", { f -> f["two/manifest.json"].obj()["minApp"] = "9.0.0" }, "braucht App 9.0.0"),
        Triple("Kennung passt nicht", { f -> f["two/manifest.json"].obj()["id"] = "drei" }, "Kennung drei passt nicht zum Ordner two"),
        Triple("Format", { f -> f["two/manifest.json"].obj()["format"] = 3 }, "Format 3 nicht unterstützt"),
        Triple("Paket passt nicht", { f -> f["two/q.json"].obj()["version"] = 9 }, "q.json passt nicht zum Manifest"),
        Triple("Dateiname", { f -> f["two/manifest.json"].obj()["packs"].list()[0].obj()["file"] = "../q.json" }, "Dateiname ../q.json ungültig"),
        Triple("kaputt", { f -> f["two/q.json"].obj().remove("atoms") }, "nicht lesbar"),
        Triple("Fragetyp unbekannt", { f ->
            f["two/q.json"].obj()["atoms"].list()[0].obj()["variants"].list()[0].obj()["type"] = "slider"
        }, "nicht lesbar"),
    )

    @Test fun laesstUnpassendeQuellenWeg() {
        for ((name, mutate, reason) in cases) {
            val one = basic().apply {
                code = mapOf("SAMPLE" to mapOf("py" to "print(1)"))
                addons = listOf(AddonSpec("ad1", "algo", emptyList()))
            }
            val two = source(SrcSpec("two", paths = listOf(PathSpec("other", listOf("q"))), sections = listOf(SecSpec("q", lessons = 1)),
                atoms = mapOf("q" to listOf("q1"))))
            mutate(two)
            val C = compose(source(one), two)
            assertEquals(name, mapOf("two" to reason), C.rejected)
            assertNull(name, C.source("two"))
            assertEquals(name, listOf("algo"), C.paths.map { it.id })
        }
    }

    @Test fun gleicheCodeBeispieleSindOk() {
        val one = basic().apply { code = mapOf("SAMPLE" to mapOf("py" to "x")) }
        val C = compose(source(one), source(SrcSpec("two", paths = listOf(PathSpec("o", listOf("q"))), sections = listOf(SecSpec("q")),
            code = mapOf("SAMPLE" to mapOf("py" to "x")))))
        assertEquals(emptyMap<String, String>(), C.rejected)
    }

    @Test fun zusatzfelderUndNullWerdenToleriert() {
        val files = source(basic())
        val m = files["core/manifest.json"].obj()
        m["neuesFeld"] = obj("x" to 1)
        m["sections"].list()[0].obj()["soon"] = null
        files["core/a.json"].obj()["atoms"].list()[0].obj()["variants"].list()[0].obj()["kind"] = "zukunft"
        val C = compose(files)
        assertEquals(emptyMap<String, String>(), C.rejected)
        assertFalse(C.section("a").soon)
        assertNull(C.atom("a1").qs[0].kind)
    }
}
