package de.knappe.packetloss.ui

// Gerüst: Kopfzeile, Debug-Menü, Tab-Seite, Tabbar

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.Tab
import kotlin.math.min

/** Zentrierte Spalte mit Rand wie `.column` im Web (max. 560 dp) */
@Composable
fun Column560(modifier: Modifier = Modifier, gap: Int = 0, pad: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = pad.dp),
            verticalArrangement = Arrangement.spacedBy(gap.dp), content = content,
        )
    }
}

/** Kopfzeile wie im Prototyp: packet loss▌ · Streak · Tagesziel */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopBar() {
    val E = useE()
    val p = pal
    val st = E.shownStreak
    val x = E.xpToday
    val goal = Engine.GOAL
    Column(Modifier.fillMaxWidth().background(p.bg).statusBarsPadding()) {
        Column560 {
            // Bei großer Schrift rutschen Streak und Tagesziel in eine zweite Zeile, statt umzubrechen
            FlowRow(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Wordmark(17f)
                    Cursor()
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Streak $st Tage" }) {
                        LineIcon(Icons.flame, if (st > 0) p.warn else p.muted, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$st d", style = code(TS.CALLOUT, FontWeight.SemiBold, if (st > 0) p.warn else p.ink), softWrap = false)
                    }
                    Spacer(Modifier.width(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Tagesziel: $x von $goal XP" }) {
                        Box(Modifier.width(34.dp).height(4.dp).background(p.line2, RoundedCornerShape(2.dp))) {
                            Box(Modifier.fillMaxWidth(min(1f, x / goal.toFloat())).height(4.dp).background(p.ok, RoundedCornerShape(2.dp)))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("${min(x, goal)}", style = code(TS.CALLOUT, FontWeight.SemiBold, p.ink), softWrap = false)
                        Text("/$goal xp", style = code(TS.CALLOUT, color = p.muted), softWrap = false)
                    }
                    // Debug-Menü nur im Demo-Modus
                    if (E.device.demo) {
                        Spacer(Modifier.width(4.dp))
                        DebugMenu()
                    }
                }
            }
        }
        Hairline()
    }
}

@Composable
private fun Cursor() {
    val t = rememberInfiniteTransition(label = "cursor")
    val a by t.animateFloat(
        1f, 1f,
        infiniteRepeatable(keyframes { durationMillis = 1100; 1f at 0; 0f at 550 }, RepeatMode.Restart, StartOffset(0)),
        label = "blink",
    )
    Box(Modifier.padding(start = 2.dp).width(9.dp).height(17.dp).alpha(a).background(pal.accent))
}

/** Debug-Menü: Tag vorspulen, Zurücksetzen */
@Composable
private fun DebugMenu() {
    val E = useE()
    val p = pal
    var open by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(48.dp).clickable(role = Role.Button) { open = true }.semantics { contentDescription = "Debug" }, contentAlignment = Alignment.Center) {
            LineIcon(Icons.bug, p.muted, Modifier.size(20.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = p.surface) {
            Text("Debug · Tag ${E.day + 1}", style = ui(TS.FOOTNOTE, color = p.muted), modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            DropdownMenuItem(
                text = { Text("Tag vorspulen", style = ui(TS.BODY, color = p.ink)) },
                leadingIcon = { LineIcon(Icons.forward, p.muted, Modifier.size(16.dp)) },
                onClick = { E.advanceDay(); open = false },
            )
            DropdownMenuItem(
                text = { Text("Zurücksetzen", style = ui(TS.BODY, color = p.bad)) },
                leadingIcon = { LineIcon(Icons.reset, p.bad, Modifier.size(16.dp)) },
                onClick = { open = false; confirm = true },
            )
        }
    }
    if (confirm) ResetDialog { confirm = false }
}

@Composable
fun ResetDialog(onDismiss: () -> Unit) {
    val E = useE()
    ConfirmDialog(
        title = "Alle Daten zurücksetzen?",
        text = "Fortschritt und Wiederholungen auf diesem Gerät gehen verloren.",
        confirm = "Zurücksetzen", danger = true,
        onConfirm = { onDismiss(); E.reset() }, onDismiss = onDismiss,
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false) {
    val p = pal
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text(title, style = ui(TS.TITLE, FontWeight.SemiBold, p.ink)) },
        text = { Text(text, style = ui(TS.BODY, color = p.ink2)) },
        confirmButton = { TextButton(onConfirm) { Text(confirm, style = ui(TS.BODY, FontWeight.SemiBold, if (danger) p.bad else p.accent)) } },
        dismissButton = { TextButton(onDismiss) { Text("Abbrechen", style = ui(TS.BODY, color = p.ink)) } },
    )
}

/** Scroll-Seite eines Tabs; [key] wechselt bei Navigation, dann beginnt die Seite oben */
@Composable
fun TabPage(pageKey: Any, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar()
        key(pageKey) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                Column560(Modifier.padding(top = 28.dp, bottom = 40.dp), gap = 28, content = content)
            }
        }
    }
}

@Composable
fun TabBar() {
    val E = useE()
    val p = pal
    val tabs = listOf(
        Triple(Tab.TODAY, "Heute", Icons.today), Triple(Tab.COURSES, "Kurse", Icons.courses),
        Triple(Tab.MEMORY, "Gedächtnis", Icons.memory), Triple(Tab.SETTINGS, "Einstellungen", Icons.settings),
    )
    Column(Modifier.fillMaxWidth().background(p.bg).navigationBarsPadding()) {
        Hairline()
        // Passt eine Beschriftung bei großer Schrift nicht in ihre Spalte, zeigt die Leiste nur Symbole (mit Beschreibung)
        val scale = LocalDensity.current.fontScale
        var labels by remember(scale) { mutableStateOf(true) }
        Column560(pad = 4) {
            Row(Modifier.fillMaxWidth().height(64.dp)) {
                for ((t, label, icon) in tabs) {
                    val cur = E.tab == t
                    val c = if (cur) p.ink else p.muted
                    Column(
                        // Breite nach Länge der Beschriftung, damit „Einstellungen“ auch auf schmalen Geräten passt
                        Modifier.weight(maxOf(1f, label.length / 8f)).fillMaxSize().semantics(mergeDescendants = true) { if (!labels) contentDescription = label }.clickable(role = Role.Tab) {
                            if (E.tab == t && t == Tab.COURSES) E.setCoursesPath(emptyList()) else E.setTab(t)
                        },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        Box(Modifier.background(if (cur) p.sunk else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(99.dp)).padding(horizontal = 16.dp, vertical = 3.dp)) {
                            LineIcon(icon, c, Modifier.size(24.dp))
                        }
                        if (labels) Text(label, style = ui(TS.FOOTNOTE, if (cur) FontWeight.SemiBold else FontWeight.Medium, c), maxLines = 1, softWrap = false,
                            onTextLayout = { if (it.hasVisualOverflow) labels = false })
                    }
                }
            }
        }
    }
}
