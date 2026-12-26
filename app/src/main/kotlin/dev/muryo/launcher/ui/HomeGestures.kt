package dev.muryo.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Dois toques mais longe que isto são dois lugares, não um gesto. */
private val DOUBLE_TAP_REACH = 100.dp

private sealed interface Press {
    data class Tap(val at: Offset, val time: Long) : Press
    data class Pull(val change: PointerInputChange, val over: Float) : Press
    data object Held : Press
    data object Gone : Press
}

/**
 * Os gestos do espaço vazio da tela inicial, num detector só: quem segura não puxa, e quem desliza não toca.
 * [onPullEnd] recebe a velocidade; [onPullCancel] avisa que o Android ou outro elemento tomou o gesto.
 * Uma [key] nova desiste do gesto em andamento.
 */
@Composable
internal fun Modifier.homeGestures(
    key: Any?,
    onDoubleTap: () -> Unit,
    onHold: (Offset) -> Unit,
    onPullStart: () -> Unit,
    onPull: (Float) -> Unit,
    onPullEnd: (Float) -> Unit,
    onPullCancel: () -> Unit,
): Modifier {
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val hold by rememberUpdatedState(onHold)
    val start by rememberUpdatedState(onPullStart)
    val pull by rememberUpdatedState(onPull)
    val end by rememberUpdatedState(onPullEnd)
    val cancel by rememberUpdatedState(onPullCancel)
    return pointerInput(key) {
        awaitEachGesture {
            var last: Press.Tap? = null
            while (true) {
                val before = last
                val wait = viewConfiguration.doubleTapTimeoutMillis
                // Puxar vale também começando num ícone, que já consumiu o toque.
                val down = if (before == null) awaitFirstDown(requireUnconsumed = false)
                else withTimeoutOrNull(wait) { awaitFirstDown(requireUnconsumed = false) } ?: return@awaitEachGesture
                val free = !down.isConsumed
                if (free) down.consume()
                when (val press = awaitPress(down, free)) {
                    is Press.Tap -> {
                        val near = before != null && (press.at - before.at).getDistance() <= DOUBLE_TAP_REACH.toPx() &&
                            down.uptimeMillis - before.time >= viewConfiguration.doubleTapMinTimeMillis
                        if (near) {
                            doubleTap()
                            return@awaitEachGesture
                        }
                        last = press
                    }
                    is Press.Pull -> {
                        var finished = false
                        try {
                            start()
                            finished = follow(down, press) { pull(it) }?.let { end(it) } != null
                        } finally {
                            if (!finished) cancel()
                        }
                        return@awaitEachGesture
                    }
                    Press.Held -> {
                        hold(down.position)
                        return@awaitEachGesture consumeUntilUp()
                    }
                    Press.Gone -> return@awaitEachGesture
                }
            }
        }
    }
}

/** Sem [free], um filho cuida do toque, e aqui só puxar conta. */
private suspend fun AwaitPointerEventScope.awaitPress(down: PointerInputChange, free: Boolean): Press {
    if (!free) return awaitPull(down)
    var timedOut = true
    val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { awaitTapOrPull(down).also { timedOut = false } }
    return first ?: if (timedOut) Press.Held else awaitPull(down)
}

private suspend fun AwaitPointerEventScope.awaitPull(down: PointerInputChange): Press {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed || !change.pressed) return Press.Gone
        pullOrNull(down, change)?.let { return it }
    }
}

/** `null` se o dedo foi para o lado: já não é toque, mas ainda pode puxar. */
private suspend fun AwaitPointerEventScope.awaitTapOrPull(down: PointerInputChange): Press? {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed) return Press.Gone
        if (!change.pressed) {
            change.consume()
            return Press.Tap(change.position, change.uptimeMillis)
        }
        pullOrNull(down, change)?.let { return it }
        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) return null
    }
}

private fun AwaitPointerEventScope.pullOrNull(down: PointerInputChange, change: PointerInputChange): Press.Pull? {
    val slop = viewConfiguration.touchSlop
    val moved = change.position.y - down.position.y
    if (abs(moved) <= slop) return null
    change.consume()
    return Press.Pull(change, moved - if (moved > 0) slop else -slop)
}

/** A velocidade no fim, ou `null` se o gesto foi tomado. */
private suspend fun AwaitPointerEventScope.follow(down: PointerInputChange, from: Press.Pull, onPull: (Float) -> Unit): Float? {
    val tracker = VelocityTracker()
    tracker.addPointerInputChange(down)
    tracker.addPointerInputChange(from.change)
    onPull(from.over)
    var y = from.change.position.y
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed) return null
        tracker.addPointerInputChange(change)
        change.consume()
        if (!change.pressed) return tracker.calculateVelocity().y
        onPull(change.position.y - y)
        y = change.position.y
    }
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    do {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
    } while (event.changes.any { it.pressed })
}

/** O dedo que está num elemento: com dois na tela, é ele que arrasta. */
internal class Held {
    var pointer: PointerId? = null
}

internal fun Modifier.noting(held: Held): Modifier = pointerInput(held) {
    awaitEachGesture { held.pointer = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).id }
}
