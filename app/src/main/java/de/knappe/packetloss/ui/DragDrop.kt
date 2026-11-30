package de.knappe.packetloss.ui

// Gemeinsames Ziehen und Ablegen für sort, match, fill, sequence und buckets (spec-dragdrop). Tippen bleibt daneben
// vollständig erhalten; die Ablage ruft dieselben Kernel-Funktionen wie das Tippen (SessionModel.*Drop).
//
// Start: mit dem Finger nach kurzem Halten (DRAG_HOLD_MS), damit senkrechtes Wischen über den Elementen weiter
// scrollt (die Schritte liegen in einer Scroll-Ansicht, Sortier- und Vorratslisten füllen oft die Breite). Bewegt sich
// der Finger vorher über die Berührungsschwelle, scrollt die Seite; Loslassen vorher ist ein Tipp. Mit der Maus beginnt
// das Ziehen sofort ab der Berührungsschwelle. Ziele melden ihre Fläche über onGloballyPositioned; das gezogene
// Element zeichnet [DragHost] als Kopie über allem.

import android.provider.Settings
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** So lange muss ein Finger liegen, bevor das Ziehen beginnt (Maus: sofort) */
const val DRAG_HOLD_MS = 200L

/** „Animationen entfernen“ in den Bedienungshilfen bzw. Entwickleroptionen (Animator-Skala 0) */
@Composable
internal fun reduceMotion(): Boolean {
    val ctx = LocalContext.current
    return try {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } catch (_: Exception) {
        false
    }
}

/** Zustand eines Ziehvorgangs; je Schritt einer, über [rememberDrag] */
class DragState {
    /** Schlüssel des gezogenen Elements, null = es wird nichts gezogen */
    var item by mutableStateOf<Any?>(null)
        private set
    /** Ziel unter dem Finger, das die Quelle annimmt */
    var hover by mutableStateOf<Any?>(null)
        private set
    /** Linke obere Ecke der Kopie in Fensterkoordinaten */
    internal var pos by mutableStateOf(Offset.Zero)
    internal var size by mutableStateOf(IntSize.Zero)
    internal var ghost by mutableStateOf<(@Composable () -> Unit)?>(null)
    internal var host: LayoutCoordinates? = null
    internal val targets = linkedMapOf<Any, Rect>()

    val active: Boolean get() = item != null

    internal fun start(key: Any, topLeft: Offset, size: IntSize, ghost: @Composable () -> Unit) {
        item = key; pos = topLeft; this.size = size; this.ghost = ghost; hover = null
    }

    /** Finger bei [finger] (Fenster): Ziel darunter suchen, das [accept] annimmt */
    internal fun move(topLeft: Offset, finger: Offset, accept: (Any) -> Boolean) {
        pos = topLeft
        hover = targets.entries.lastOrNull { (k, r) -> r.contains(finger) && accept(k) }?.key
    }

    internal fun end() { item = null; hover = null; ghost = null }
}

@Composable
fun rememberDrag(): DragState = remember { DragState() }

/** Bereich, über dem die gezogene Kopie gezeichnet wird; umschließt Quellen und Ziele eines Schritts */
@Composable
fun DragHost(state: DragState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.onGloballyPositioned { state.host = it }) {
        content()
        val g = state.ghost
        if (g != null) {
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.zIndex(10f)
                    .offset2 { state.host?.windowToLocal(state.pos) ?: Offset.Zero }
                    .fixedSize(state.size)
                    .graphicsLayer { scaleX = 1.03f; scaleY = 1.03f }
                    .shadow(8.dp, shape, clip = false)
                    .clearAndSetSemantics { },
            ) { g() }
        }
    }
}

/** Verschiebung ohne Neuzusammensetzung bei jeder Fingerbewegung */
private fun Modifier.offset2(at: () -> Offset) = layout { m, c ->
    val pl = m.measure(c)
    layout(pl.width, pl.height) { val o = at(); pl.placeRelative(IntOffset(o.x.roundToInt(), o.y.roundToInt())) }
}

/** Kopie in der Größe des Originals messen, ohne den Host größer zu machen */
private fun Modifier.fixedSize(s: IntSize) = layout { m, _ ->
    val pl = m.measure(Constraints.fixed(s.width.coerceAtLeast(0), s.height.coerceAtLeast(0)))
    layout(0, 0) { pl.place(0, 0) }
}

/** Ablageziel mit Schlüssel [key]; meldet seine Fläche im Fenster */
@Composable
fun Modifier.dropTarget(state: DragState, key: Any): Modifier {
    DisposableEffect(state, key) { onDispose { state.targets.remove(key) } }
    return onGloballyPositioned { state.targets[key] = it.boundsInWindow() }
}

/**
 * Ziehbares Element mit Schlüssel [key]. [accept] sagt, welche Ziele es annimmt, [onDrop] führt die Ablage aus
 * (Kernel-Funktion wie beim Tippen), [ghost] zeichnet die Kopie unter dem Finger. Ohne [enabled] (gesperrt, gelöst)
 * bleibt nur das Tippen.
 */
@Composable
fun Modifier.dragSource(
    state: DragState,
    key: Any,
    enabled: Boolean,
    accept: (Any) -> Boolean,
    onDrop: (Any) -> Unit,
    ghost: @Composable () -> Unit,
): Modifier {
    if (!enabled) return this
    val haptic = LocalHapticFeedback.current
    val reduce = reduceMotion()
    val scope = rememberCoroutineScope()
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val acc by rememberUpdatedState(accept)
    val drop by rememberUpdatedState(onDrop)
    val gh by rememberUpdatedState(ghost)
    return this
        .onGloballyPositioned { coords[0] = it }
        .graphicsLayer { alpha = if (state.item == key) 0.35f else 1f }
        .pointerInput(state, key) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type == PointerType.Mouse) {
                    // Maus: Ziehen ab der Berührungsschwelle
                    awaitTouchSlopOrCancellation(down.id) { c, _ -> c.consume() } ?: return@awaitEachGesture
                } else {
                    // Finger: kurz halten. Bewegung vorher gehört dem Scrollen, Loslassen dem Tippen.
                    val early = withTimeoutOrNull(DRAG_HOLD_MS) {
                        var over = false
                        while (!over) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            over = c == null || !c.pressed || c.isConsumed ||
                                (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                        }
                        true
                    }
                    if (early != null) return@awaitEachGesture
                }
                val lc = coords[0]?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val origin = lc.localToWindow(Offset.Zero)
                val grab = lc.localToWindow(down.position) - origin
                state.start(key, origin, lc.size, gh)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                var ok = false
                try {
                    ok = drag(down.id) { c ->
                        val f = lc.localToWindow(c.position)
                        state.move(f - grab, f) { acc(it) }
                        c.consume()
                    }
                } finally {
                    val target = state.hover
                    if (ok && target != null) {
                        state.end()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        drop(target)
                    } else if (!ok || reduce) {
                        state.end()
                    } else {
                        // daneben losgelassen: zurück an den Platz (ohne Flug bei „Animationen entfernen“)
                        val from = state.pos
                        scope.launch {
                            try {
                                animate(Offset.VectorConverter, from, origin, animationSpec = tween(160)) { v, _ -> state.pos = v }
                            } finally {
                                if (state.item == key) state.end()
                            }
                        }
                    }
                }
            }
        }
}
