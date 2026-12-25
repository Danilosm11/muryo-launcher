package dev.muryo.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots

/** App no dedo. [from] é nulo quando ele veio da gaveta. */
data class DragItem(val key: AppKey, val from: SlotRef?)

/**
 * Arrastar um app: quem é segurado chama [arm], e a [DragLayer] acompanha o dedo dali em diante.
 * O gesto fica na camada de fora porque a gaveta fecha, e a lista dela muda, com o dedo ainda na tela.
 */
@Stable
class HomeDrag {
    var item by mutableStateOf<DragItem?>(null)
        private set
    var finger by mutableStateOf(Offset.Zero)
        private set
    internal val places = HashMap<SlotRef, Rect>()
    internal var removeArea = Rect.Zero

    val removing by derivedStateOf { item?.from != null && removeArea.contains(finger) }

    /** Lugar da tela inicial sob o dedo. */
    val target: SlotRef? by derivedStateOf {
        val at = finger
        if (item == null || removing) null else places.entries.firstOrNull { it.value.contains(at) }?.key
    }

    private class Armed(val item: DragItem, val at: Offset, val onStart: () -> Unit)

    private var armed: Armed? = null
    private var pointer: PointerId? = null

    /** [onStart] é chamado se o dedo andar: é a hora de fechar o menu. */
    fun arm(key: AppKey, from: SlotRef?, onStart: () -> Unit) {
        // O TalkBack também segura, mas sem dedo na tela.
        if (pointer != null) armed = Armed(DragItem(key, from), finger, onStart)
    }

    fun cancel() {
        armed = null
        item = null
    }

    internal fun onPointer(event: PointerEvent, slop: Float, onStart: (SlotRef?) -> Unit, onEvent: (HomeEvent) -> Unit) {
        val change = event.changes.firstOrNull { it.id == pointer }
            ?: event.changes.firstOrNull { it.pressed && !it.previousPressed }
            ?: return
        // O Android tomou o gesto: ele chega aqui já consumido.
        if (change.isConsumed) {
            pointer = null
            return cancel()
        }
        pointer = change.id.takeIf { change.pressed }
        finger = change.position
        armed?.let {
            if (change.pressed && (finger - it.at).getDistance() > slop) {
                armed = null
                item = it.item
                it.onStart()
                onStart(it.item.from)
            }
        }
        val moving = item
        if (moving != null) {
            event.changes.forEach { it.consume() }
            if (!change.pressed) {
                val to = target
                if (removing) {
                    onEvent(HomeEvent.Remove(moving.from!!))
                } else if (to != null && to != moving.from) {
                    onEvent(HomeEvent.Drop(moving.key, moving.from, to))
                }
            }
        }
        if (!change.pressed) cancel()
    }
}

/** Nulo onde não há o que arrastar. */
val LocalHomeDrag = staticCompositionLocalOf<HomeDrag?> { null }

/** Um lugar que recebe apps; fica marcado quando o dedo passa com um app. */
@Composable
fun Modifier.dropTarget(ref: SlotRef): Modifier {
    val drag = LocalHomeDrag.current ?: return this
    val ink = LocalWallpaperInk.current.color
    val accent = Color(LocalColors.current.accent)
    val corner = LocalBorders.current.cornerDp.dp
    DisposableEffect(drag, ref) { onDispose { drag.places.remove(ref) } }
    return onGloballyPositioned { drag.places[ref] = it.boundsInRoot() }.drawBehind {
        if (drag.target != ref) return@drawBehind
        val color = if (ref.slots == Slots.DOCK) accent else ink
        drawRoundRect(color.copy(alpha = 0.3f), cornerRadius = CornerRadius(corner.toPx()))
    }
}

private const val LIFTED = 1.2f

/** Fica por fora da tela inicial e da gaveta. [onStart] diz de onde o app saiu. */
@Composable
fun DragLayer(
    drag: HomeDrag,
    iconSize: Int,
    onStart: (SlotRef?) -> Unit,
    onEvent: (HomeEvent) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val started by rememberUpdatedState(onStart)
    val event by rememberUpdatedState(onEvent)
    Box(
        Modifier.fillMaxSize().pointerInput(drag) {
            awaitPointerEventScope {
                // Antes de todos, para a lista e a gaveta não rolarem junto com o app.
                while (true) {
                    drag.onPointer(awaitPointerEvent(PointerEventPass.Initial), viewConfiguration.touchSlop, { started(it) }, { event(it) })
                }
            }
        },
    ) {
        content()
        val item = drag.item ?: return@Box
        if (item.from != null) {
            val hot = drag.removing
            val colors = LocalColors.current
            Box(
                Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 8.dp)
                    .testTag("remover").onGloballyPositioned { drag.removeArea = it.boundsInRoot() }
                    .graphicsLayer { if (hot) { scaleX = 1.1f; scaleY = 1.1f } }
                    .themedPanel().padding(horizontal = 36.dp, vertical = 18.dp),
            ) {
                Text(
                    stringResource(R.string.slot_remove), color = Color(if (hot) colors.alert else colors.text),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        Box(
            Modifier.preferredFrameRate(FrameRateCategory.High).graphicsLayer {
                translationX = drag.finger.x - size.width / 2
                translationY = drag.finger.y - size.height / 2
                scaleX = LIFTED
                scaleY = LIFTED
            },
        ) { AppIcon(item.key, iconSize) }
    }
}
