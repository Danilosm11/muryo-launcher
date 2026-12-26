package dev.muryo.launcher.ui

import dev.muryo.launcher.settings.GRID_ROWS
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.settings.PAGE_SLOTS
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.cells
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.settings.folderKey
import dev.muryo.launcher.settings.movedTo
import kotlin.math.abs

/**
 * App no dedo. [from] é o lugar e [folder] a pasta de onde ele saiu; sem os dois, veio da gaveta. Um [widget] não tem [key].
 * Com [drawer], ainda está na gaveta, e [folder] é uma pasta dela.
 */
data class DragItem(val key: AppKey?, val from: SlotRef?, val folder: String? = null, val widget: HomeWidget? = null, val drawer: Boolean = false)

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
    /** Vale um estado: com o dedo parado, as páginas passam por baixo dele. */
    internal val places = mutableStateMapOf<SlotRef, Rect>()
    internal val occupants = HashMap<SlotRef, AppKey?>()

    /** Se o app no dedo ainda está na gaveta. */
    val inDrawer: Boolean get() = item?.drawer == true

    /** Os apps e pastas da gaveta. Guarda o lugar vivo, que muda quando a lista rola. */
    internal val cells = HashMap<AppKey, LayoutCoordinates>()
    internal var exit = Rect.Zero

    /** O que na gaveta receberia o app se ele fosse solto agora. */
    var onto by mutableStateOf<AppKey?>(null)
        private set

    /** Se uma pasta ainda está fechando na frente: a pessoa não vê o que há atrás dela. */
    internal var cover by mutableStateOf<(() -> Boolean)?>(null)
    private val hidden: Boolean get() = cover?.invoke() == true

    /** Se um widget cabe onde o dedo está. */
    internal var accepts: (HomeWidget) -> Boolean = { true }

    private fun under(key: AppKey) = cells[key]?.let { it.isAttached && it.boundsInRoot().contains(finger) } == true

    internal fun aim() {
        val moving = item?.takeIf { it.drawer }
        onto = moving?.let { cells.keys.firstOrNull { it != moving.key && (moving.folder == null || it.folderId != moving.folder) && under(it) } }
    }

    /** Se soltar agora junta os dois apps numa pasta. */
    val joining: Boolean get() = joinAt != null

    internal var removeArea = Rect.Zero

    val removable: Boolean get() = item?.takeIf { !it.drawer }?.let { it.from != null || it.folder != null || it.widget != null } == true

    val removing by derivedStateOf { removable && removeArea.contains(finger) }

    /** Lugar da tela inicial sob o dedo. */
    val target: SlotRef? by derivedStateOf {
        val at = finger
        if (item == null || inDrawer || removing || hidden) null else places.entries.firstOrNull { it.value.contains(at) }?.key
    }

    /** O app ou a pasta sob o dedo que receberia o app: vale em cima do ícone; ao lado dele, os dois trocam de lugar. */
    val joinAt: SlotRef? by derivedStateOf {
        val key = item?.key?.takeIf { it.folderId == null }
        val to = target?.takeIf { it != item?.from }
        val there = occupants[to]
        val place = places[to]
        if (key == null || there == null || there == key || place == null) return@derivedStateOf null
        to.takeIf { there.folderId != null || abs(finger.x - place.center.x) <= place.width * JOIN_ZONE }
    }

    /** Onde o widget cairia: ele anda tantos lugares quanto o dedo andou, na página sob o dedo. `null` onde não cabe. */
    private fun landing(widget: HomeWidget): HomeWidget? {
        val over = target?.takeIf { it.slots == Slots.GRID } ?: return null
        val cell = places[over]?.takeIf { it.width > 0 && it.height > 0 } ?: return null
        val column = widget.at % GRID_COLUMNS + ((finger.x - start.x) / cell.width).roundToInt()
        val row = widget.at % PAGE_SLOTS / GRID_COLUMNS + ((finger.y - start.y) / cell.height).roundToInt()
        val at = row.coerceIn(0, GRID_ROWS - 1) * GRID_COLUMNS + column.coerceIn(0, GRID_COLUMNS - 1)
        return widget.movedTo(over.index / PAGE_SLOTS * PAGE_SLOTS + at).takeIf(accepts)
    }

    /** Se [ref] recebe o que está no dedo. */
    fun marks(ref: SlotRef): Boolean {
        val widget = item?.widget ?: return target == ref
        return ref.slots == Slots.GRID && landing(widget)?.cells?.contains(ref.index) == true
    }

    private class Armed(val item: DragItem, val at: Offset, val onStart: () -> Unit)

    private var armed: Armed? = null

    /** Onde o dedo segurou o que está arrastando. */
    private var start = Offset.Zero
    private var pointer: PointerId? = null
    private val pressed = HashMap<PointerId, Offset>()

    /** [by] é o dedo que segurou, e [onStart] é chamado se ele andar: é a hora de fechar o menu. */
    fun arm(item: DragItem, by: PointerId?, onStart: () -> Unit) {
        // O TalkBack também segura, mas sem dedo na tela.
        val at = pressed[by] ?: return
        pointer = by
        finger = at
        armed = Armed(item, at, onStart)
    }

    fun cancel() {
        armed = null
        item = null
        onto = null
    }

    internal fun onPointer(event: PointerEvent, slop: Float, onStart: (SlotRef?) -> Unit, onEvent: (HomeEvent) -> Unit) {
        for (it in event.changes) if (it.pressed && !it.isConsumed) pressed[it.id] = it.position else pressed.remove(it.id)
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
            val inFolder = it.item.folder != null
            // Senão, a lista da pasta rolaria antes de o arraste começar.
            if (inFolder) event.changes.forEach { finger -> finger.consume() }
            // Sair da pasta a fecha: um tremor do dedo ao segurar não basta.
            if (change.pressed && (finger - it.at).getDistance() > if (inFolder) slop * FOLDER_SLOP else slop) {
                armed = null
                start = it.at
                item = it.item
                it.onStart()
                if (!it.item.drawer) onStart(it.item.from)
            }
        }
        if (inDrawer && exit.contains(finger)) {
            // Dali em diante é como um app vindo da gaveta, que fica também na pasta dele.
            item = DragItem(item?.key, from = null)
            onStart(null)
        }
        aim()
        val moving = item
        if (moving != null) {
            event.changes.forEach { it.consume() }
            if (!change.pressed) {
                result(moving)?.let(onEvent)
            }
        }
        if (!change.pressed) cancel()
    }

    private fun result(moving: DragItem): HomeEvent? {
        val to = target
        if (moving.widget != null) {
            if (removing) return HomeEvent.RemoveWidget(moving.widget.id)
            return landing(moving.widget)?.takeIf { it != moving.widget }?.let { HomeEvent.MoveWidget(it.id, it.at) }
        }
        val key = moving.key ?: return null
        if (moving.drawer) {
            if (hidden) return null
            onto?.let { return DrawerFolderEvent.Join(key, it) }
            return moving.folder?.takeIf { !under(folderKey(it)) }?.let { DrawerFolderEvent.TakeOut(it, key) }
        }
        return when {
            removing && moving.from != null -> HomeEvent.Remove(moving.from)
            removing && moving.folder != null -> HomeEvent.TakeOut(moving.folder, key)
            to != null && to != moving.from -> HomeEvent.Drop(key, moving.from, to, moving.folder, joining)
            else -> null
        }
    }
}

/** Nulo onde não há o que arrastar. */
val LocalHomeDrag = staticCompositionLocalOf<HomeDrag?> { null }

/** Um lugar que recebe apps; fica marcado quando o dedo passa com um app. */
@Composable
fun Modifier.dropTarget(ref: SlotRef, occupant: AppKey? = null): Modifier {
    val drag = LocalHomeDrag.current ?: return this
    val ink = LocalWallpaperInk.current.color
    val accent = Color(LocalColors.current.accent)
    val corner = LocalBorders.current.cornerDp.dp
    SideEffect { drag.occupants[ref] = occupant }
    DisposableEffect(drag, ref) { onDispose { drag.places.remove(ref) } }
    val join by animateFloatAsState(if (drag.joinsAt(ref)) 1f else 0f, tween((JOIN_MILLIS * LocalMotion.current.factor).toInt()), label = "juntar")
    return onGloballyPositioned { drag.places[ref] = it.boundsInRoot() }.drawBehind {
        if (!drag.marks(ref) && join == 0f) return@drawBehind
        val color = if (ref.slots == Slots.DOCK) accent else ink
        if (join > 0f) {
            drawCircle(color.copy(alpha = 0.6f * join), size.minDimension / 2 * (0.6f + 0.4f * join))
        } else {
            drawRoundRect(color.copy(alpha = 0.3f), cornerRadius = CornerRadius(corner.toPx()))
        }
    }
}

private const val FOLDER_SLOP = 3
private const val LIFTED = 1.2f
private const val JOIN_MILLIS = 160

/** Que parte da largura do lugar, para cada lado do meio, conta como em cima do ícone. */
private const val JOIN_ZONE = 0.3f

/** Só avisa quando a resposta muda, e não a cada movimento do dedo. */
@Composable
private fun HomeDrag.joinsAt(ref: SlotRef): Boolean = remember(this, ref) { derivedStateOf { joinAt == ref } }.value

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
        if (drag.joining) {
            Text(
                stringResource(R.string.join_hint),
                Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 84.dp).themedPanel()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                color = Color(LocalColors.current.text), style = MaterialTheme.typography.labelLarge,
            )
        }
        if (drag.removable) {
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
        ) {
            // Sobre a tela inicial, o que há atrás é o wallpaper.
            if (item.key != null) CompositionLocalProvider(LocalIconOnLight provides if (drag.inDrawer) null else iconsOnLight()) {
                AppIcon(item.key, iconSize)
            } else {
                Box(Modifier.size(iconSize.dp).themedPanel())
            }
        }
    }
}
