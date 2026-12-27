package dev.muryo.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import kotlin.math.abs

/**
 * Arrastar para a direita. Olha antes dos filhos, para valer em cima dos ícones e das páginas.
 * Só assume depois de meio caminho: antes disso é um toque torto, que continua sendo de quem foi tocado.
 * Assumido, consome o movimento, e o que estava embaixo desiste do toque.
 * [enabled] é perguntado quando o dedo desce, e não ao soltar.
 */
@Composable
internal fun Modifier.swipeRight(active: Boolean, enabled: () -> Boolean, onSwipe: () -> Unit): Modifier {
    val able by rememberUpdatedState(enabled)
    val swipe by rememberUpdatedState(onSwipe)
    val drag = LocalHomeDrag.current
    if (!active) return this
    return pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!able()) return@awaitEachGesture
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            var mine = false
            val far = SWIPE_DISTANCE.toPx()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                // Consumido é o Android tomando o gesto (o de voltar, por exemplo). Dois dedos, ou um app no dedo, também não são daqui.
                if (change.isConsumed || drag?.item != null || event.changes.count { it.pressed } > 1) break
                tracker.addPointerInputChange(change)
                val moved = change.position - down.position
                if (!mine) {
                    // Segurar e depois mover é arrastar o app.
                    if (!change.pressed || change.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) break
                    val slop = viewConfiguration.touchSlop
                    val sideways = moved.x > 2 * abs(moved.y)
                    if (moved.x < -slop || (!sideways && abs(moved.y) > slop)) break
                    if (!sideways || moved.x <= far / 2) continue
                    mine = true
                }
                change.consume()
                if (!change.pressed) {
                    val velocity = tracker.calculateVelocity().x
                    if (moved.x > far / 2 && (velocity > SWIPE_VELOCITY || (moved.x > far && velocity > -SWIPE_VELOCITY))) swipe()
                    break
                }
            }
        }
    }
}
