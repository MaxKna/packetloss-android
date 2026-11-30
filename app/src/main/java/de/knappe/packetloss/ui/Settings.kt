package de.knappe.packetloss.ui

// Tab „Einstellungen“ (SettingsView.swift / Settings.tsx). Statt Inhalts-Updates: Sicherung als Datei.

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.BuildConfig
import de.knappe.packetloss.kernel.Showcase
import de.knappe.packetloss.kernel.Backup
import de.knappe.packetloss.kernel.BackupError
import de.knappe.packetloss.kernel.DeviceSettings
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.Fmt
import de.knappe.packetloss.kernel.brandTint
import de.knappe.packetloss.kernel.pathTint
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsView() {
    val E = useE()
    val p = pal
    var langWarn by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val tips = E.state.langs.filter { E.C.tips[it] != null }
    val sample = E.C.sample
    TabPage("settings") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("${Fmt.int(E.state.xp)} xp gesamt · tagesziel ${Engine.GOAL} xp")
            H1("Einstellungen")
        }
        if (E.C.langs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label2("programmiersprachen")
                Note("Code erscheint in den Sprachen, die du auswählst. Bei mehreren schaltest du in jeder Aufgabe um. Die Konzepte sind überall gleich. Lektion 01 bis 03 von O-Klassen kommen ohne Code aus.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (l in E.C.langs) {
                        val on = l.id in E.state.langs
                        val shape = RoundedCornerShape(8.dp)
                        Text(l.name, style = mono(13f, color = if (on) p.bg else p.ink),
                            modifier = Modifier.background(if (on) p.ink else p.surface, shape).border(1.dp, if (on) p.ink else p.line2, shape)
                                .clickable(role = Role.Checkbox) { langWarn = !E.toggleLang(l.id) }.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
                if (langWarn) Text("Mindestens eine Sprache muss ausgewählt bleiben.", style = sans(13f, color = p.bad))
            }
        }
        if (sample.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label2("vorschau · o-klassen, lektion 02")
                Note("Gibt es in der Liste ein Element doppelt? Zwei Schleifen ineinander vergleichen jedes Paar: O(n²).")
                CodeBlock(sample)
            }
        }
        if (tips.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Label2("sprachspezifisch · o-klassen, lektion 04")
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (l in tips) Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(E.C.langName(l).lowercase(), style = mono(11.5f, FontWeight.Medium, p.muted))
                        Text(inline(E.C.tips[l] ?: ""), style = sans(14f, color = p.ink))
                    }
                }
            }
        }
        LearnSection()
        AddonSection()
        ContentSection()
        BackupSection()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label2("debug")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Tag vorspulen", { E.advanceDay() }, s = BtnStyle.Outline, small = true, full = false)
                Btn("Zurücksetzen", { confirmReset = true }, s = BtnStyle.Outline, small = true, full = false)
            }
            Note("Simulierter Tag ${E.day + 1}. Vorspulen lässt Wiederholungen fällig werden.")
        }
    }
    if (confirmReset) ResetDialog { confirmReset = false }
}

/** Lernen: Tagesbudget für neue Konzepte und Demo-Modus, pro Gerät */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LearnSection() {
    val E = useE()
    val p = pal
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label2("lernen")
        Text("Neue Konzepte pro Tag", style = sans(15f, FontWeight.SemiBold, p.ink))
        Note("Ist das Budget erreicht, fragt die App vor einer neuen Lektion nach. Weiterlernen geht trotzdem. Wiederholungen zählen nicht mit.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in DeviceSettings.BUDGETS) {
                val on = E.device.budget == n
                val shape = RoundedCornerShape(8.dp)
                Text("$n", style = mono(13f, color = if (on) p.bg else p.ink),
                    modifier = Modifier.background(if (on) p.ink else p.surface, shape).border(1.dp, if (on) p.ink else p.line2, shape)
                        .clickable(role = Role.RadioButton) { E.setBudget(n) }.padding(horizontal = 14.dp, vertical = 7.dp))
            }
        }
        Card(Modifier.clickable(role = Role.Switch) { E.setDemo(!E.device.demo) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Demo-Modus", style = sans(15f, FontWeight.SemiBold, p.ink))
                    Text("Unbegrenzt neue Lektionen, zum Ausprobieren und Vorführen.", style = sans(13f, color = p.ink2))
                }
                Switch(E.device.demo, { E.setDemo(it) }, colors = SwitchDefaults.colors(
                    checkedTrackColor = p.accent, checkedThumbColor = Color.White, checkedBorderColor = p.accent,
                    uncheckedTrackColor = p.line2, uncheckedThumbColor = Color.White, uncheckedBorderColor = p.line2,
                ))
            }
        }
        if (E.device.demo) ShowcaseList()
    }
}

/** Demo-Modus: jeden Schritttyp mit einem echten Beispiel ansehen, ohne Bewertung */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShowcaseList() {
    val E = useE()
    val p = pal
    val items = Showcase.items(E.C).map { it.first }
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Schritttypen ansehen", style = sans(15f, FontWeight.SemiBold, p.ink))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val shape = RoundedCornerShape(8.dp)
            val pill = @Composable { label: String, onClick: () -> Unit ->
                Text(label, style = mono(13f, color = p.ink),
                    modifier = Modifier.background(p.surface, shape).border(1.dp, p.line2, shape)
                        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp))
            }
            pill("Alle nacheinander") { E.startShowcase() }
            for (it in items) pill(it.label) { E.startShowcase(it.type) }
        }
        Note("Je ein Beispiel aus den Lektionen. Antworten zählen nicht für den Lernstand.")
    }
}

/** Add-ons: Branchen- oder Firmenwissen, das bestehende Lernpfade ergänzt. Pro Gerät eingeschaltet. */
@Composable
private fun AddonSection() {
    val E = useE()
    val p = pal
    if (E.C.addons.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label2("add-ons")
        Note("Add-ons ergänzen Lernpfade um Abschnitte mit Branchen- oder Firmenwissen. Sie erscheinen im Pfad an passender Stelle.")
        for (a in E.C.addons) {
            val on = a.id in E.enabledAddons
            val c = p.tint(a.brand?.let(::brandTint) ?: pathTint(E.C.path(a.path)?.color ?: "algo"))
            Card(Modifier.clickable(role = Role.Switch) { E.setAddon(a.id, !on) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (a.brand != null) BrandMark(a, c, 14f)
                        Text(a.name, style = sans(15f, FontWeight.SemiBold, p.ink))
                        Text("${a.publisher} · ergänzt ${E.C.path(a.path)?.name ?: a.path} · ${a.sections.size} abschnitte", style = mono(11.5f, color = p.muted))
                        Text(a.desc, style = sans(13f, color = p.ink2))
                    }
                    Switch(on, { E.setAddon(a.id, it) }, colors = SwitchDefaults.colors(
                        checkedTrackColor = c, checkedThumbColor = Color.White, checkedBorderColor = c,
                        uncheckedTrackColor = p.line2, uncheckedThumbColor = Color.White, uncheckedBorderColor = p.line2,
                    ))
                }
            }
        }
    }
}

/** Inhalte: Version und Quellen */
@Composable
private fun ContentSection() {
    val E = useE()
    val p = pal
    val C = E.C
    val rejected = C.rejected.entries.sortedBy { it.key }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label2("inhalte")
        Text("android-app ${BuildConfig.VERSION_NAME}", style = mono(12f, color = p.muted))
        for (s in C.sources) {
            Text("${if (s.isSample) "beispielinhalt" else s.id} v${s.version} · mit der app ausgeliefert · ${s.packs} ${if (s.packs == 1) "paket" else "pakete"}",
                style = mono(12f, color = p.muted))
        }
        for ((id, reason) in rejected) Text("$id nicht geladen · ${reason.lowercase()}", style = mono(12f, color = p.bad))
        Note("Neue Inhalte kommen mit der nächsten App-Version.")
    }
}

/** Sicherung: Lernstand als JSON-Datei exportieren und wieder einlesen (Storage Access Framework) */
@Composable
private fun BackupSection() {
    val E = useE()
    val p = pal
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var pending by remember { mutableStateOf<Backup?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        msg = try {
            val text = E.backupJson(BuildConfig.VERSION_NAME)
            (ctx.contentResolver.openOutputStream(uri, "wt") ?: error("kein Ziel")).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            true to "${E.events.size} Ereignisse exportiert."
        } catch (_: Exception) {
            false to "Die Datei konnte nicht geschrieben werden."
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = (ctx.contentResolver.openInputStream(uri) ?: error("keine Datei")).use { it.readBytes().toString(Charsets.UTF_8) }
            pending = E.parseBackupText(text)
        } catch (e: BackupError) {
            msg = false to (e.message ?: "")
        } catch (_: Exception) {
            msg = false to "Die Datei konnte nicht gelesen werden."
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label2("sicherung")
        Note("Der Lernstand liegt nur auf diesem Gerät. Exportiere ihn als Datei, um ihn zu sichern oder auf ein anderes Gerät mitzunehmen. Sicherungen der Webversion lassen sich hier einlesen und umgekehrt.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Exportieren", { exporter.launch("packetloss-sicherung-${LocalDate.now()}.json") }, s = BtnStyle.Outline, small = true, full = false)
            Btn("Importieren", { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }, s = BtnStyle.Outline, small = true, full = false)
        }
        msg?.let { (ok, text) -> Text(text, style = sans(13f, color = if (ok) p.muted else p.bad)) }
    }
    pending?.let { b ->
        ConfirmDialog(
            title = "Sicherung mit ${b.events.size} Ereignissen einlesen?",
            text = "Der aktuelle Lernstand auf diesem Gerät wird ersetzt.",
            confirm = "Einlesen",
            onConfirm = { pending = null; E.restore(b); msg = true to "Sicherung eingelesen: ${b.events.size} Ereignisse." },
            onDismiss = { pending = null },
        )
    }
}
