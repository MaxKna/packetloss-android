package de.knappe.packetloss.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import de.knappe.packetloss.kernel.BudgetHint
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import de.knappe.packetloss.PacketLossApp
import de.knappe.packetloss.kernel.Engine
import de.knappe.packetloss.kernel.NoContent
import de.knappe.packetloss.kernel.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppRoot(app: PacketLossApp) {
    val dark = isSystemInDarkTheme()
    val p = remember(dark) { Pal(dark) }
    var engine by remember { mutableStateOf<Engine?>(null) }
    var failed by remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(Unit) {
        try { engine = withContext(Dispatchers.IO) { app.engine() } } catch (e: Throwable) { failed = e }
    }
    val scheme = if (dark) darkColorScheme(surface = p.surface, background = p.bg, primary = p.accent, onSurface = p.ink)
    else lightColorScheme(surface = p.surface, background = p.bg, primary = p.accent, onSurface = p.ink)
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalPal provides p) {
            Box(Modifier.fillMaxSize().background(p.bg)) {
                val E = engine
                when {
                    E != null -> EngineApp(E)
                    failed != null -> Splash(
                        if (failed is NoContent) "Keine Inhalte" else "Laden fehlgeschlagen",
                        if (failed is NoContent) "Es wurde kein lesbarer Inhalt gefunden, auch kein Beispielinhalt." else "Die Inhalte konnten nicht geladen werden.",
                    )
                    else -> Splash(null, null)
                }
            }
        }
    }
}

@Composable
private fun Splash(title: String?, text: String?) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Wordmark(22f)
        title?.let { H2(it) }
        text?.let { Text(it, style = ui(TS.CALLOUT, color = pal.muted), textAlign = TextAlign.Center) }
    }
}

/** Oberfläche zu einer geladenen Engine (auch für den Rauchtest) */
@Composable
internal fun EngineApp(E: Engine) {
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(E) {
        val un = E.subscribe { tick++ }
        onDispose { un() }
    }
    // Wie scenePhase .active in iOS: beim Zurückkehren die Uhr nachziehen
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, E) {
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) E.activate() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    CompositionLocalProvider(LocalEngine provides E, LocalTick provides tick) {
        Shell()
    }
}

@Composable
private fun Shell() {
    val E = useE()
    val S = E.session
    // Zurück-Taste: Session schließen, im Kurse-Tab eine Ebene hoch, sonst zu „Heute“
    BackHandler(enabled = S != null || (E.tab == Tab.COURSES && E.coursesPath.isNotEmpty()) || E.tab != Tab.TODAY) {
        when {
            E.session != null -> E.endSession()
            E.tab == Tab.COURSES && E.coursesPath.isNotEmpty() -> E.setCoursesPath(E.coursesPath.dropLast(1))
            else -> E.setTab(Tab.TODAY)
        }
    }
    E.prompt?.let { h -> BudgetDialog(h) }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
        if (S != null) {
            key(S) { SessionScreen(S) }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (E.tab) {
                        Tab.TODAY -> TodayView()
                        Tab.COURSES -> CoursesView()
                        Tab.MEMORY -> MemoryView()
                        Tab.SETTINGS -> SettingsView()
                    }
                }
                TabBar()
            }
        }
    }
}

/** Hinweis statt Sperre, wenn eine neue Lektion das Tagesbudget überschreitet */
@Composable
private fun BudgetDialog(h: BudgetHint) {
    val E = useE()
    val p = pal
    AlertDialog(
        onDismissRequest = { E.dismissPrompt() },
        containerColor = p.surface,
        title = { Text("Für heute hast du genug Neues", style = ui(TS.TITLE, FontWeight.SemiBold, p.ink)) },
        text = {
            Text("Du hast heute schon ${h.newToday} neue Konzepte gelernt. Morgen sitzt Neues besser." +
                (if (h.due > 0) " Erst ${h.due} Wiederholungen?" else ""), style = ui(TS.BODY, color = p.ink2))
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton({ E.confirmPrompt() }) { Text("Trotzdem weiter", style = ui(TS.BODY, FontWeight.SemiBold, p.accent)) }
                if (h.due > 0) TextButton({ E.reviewFromPrompt() }) { Text("Wiederholen", style = ui(TS.BODY, FontWeight.SemiBold, p.ink)) }
                TextButton({ E.dismissPrompt() }) { Text("Später", style = ui(TS.BODY, color = p.muted)) }
            }
        },
    )
}
