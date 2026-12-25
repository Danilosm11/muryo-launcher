package dev.muryo.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.GRID_ROWS
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.settings.visible
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.awaitCancellation

sealed interface HomeEvent {
    data object OpenDrawer : HomeEvent
    data object OpenSearch : HomeEvent
    data object OpenSettings : HomeEvent
    data object ChangeWallpaper : HomeEvent
    data class Launch(val key: AppKey) : HomeEvent
    data class PickFor(val ref: SlotRef) : HomeEvent
    data class Remove(val ref: SlotRef) : HomeEvent
    /** Soltar um app em [to]; [from] é nulo quando ele veio da gaveta. */
    data class Drop(val key: AppKey, val from: SlotRef?, val to: SlotRef) : HomeEvent
    data class Move(val ref: SlotRef, val delta: Int) : HomeEvent
}

private val SWIPE_DISTANCE = 64.dp
private const val SWIPE_VELOCITY = 700f

/**
 * [onDrag] recebe cada movimento vertical, para a gaveta acompanhar o dedo;
 * [onDragCancel] avisa que o gesto terminou sem abrir a gaveta.
 */
@Composable
fun HomeScreen(
    settings: MuryoSettings,
    apps: Map<AppKey, AppEntry>,
    onEvent: (HomeEvent) -> Unit,
    gridAvailable: Boolean = true,
    onDrag: (Float) -> Unit = {},
    onDragCancel: () -> Unit = {},
) {
    val home = settings.home
    val homePresses = LocalHomePresses.current
    var menuAt by remember(homePresses) { mutableStateOf<Offset?>(null) }
    var dragged by remember { mutableFloatStateOf(0f) }
    var pressesAtStart by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val swipePx = with(density) { SWIPE_DISTANCE.toPx() }
    val screenName = stringResource(R.string.section_home)
    val openDrawer = stringResource(R.string.open_drawer)

    Box(
        Modifier
            .fillMaxSize()
            // Recomeça junto com o estado do menu; senão, gravaria no estado antigo.
            .pointerInput(homePresses) { detectTapGestures(onLongPress = { menuAt = it }) }
            .semantics {
                contentDescription = screenName
                onLongClick { menuAt = Offset.Zero; true }
                // O gesto de puxar não existe para quem usa o TalkBack.
                customActions = listOf(CustomAccessibilityAction(openDrawer) { onEvent(HomeEvent.OpenDrawer); true })
            }
            .draggable(
                state = rememberDraggableState { delta ->
                    dragged += delta
                    onDrag(delta)
                },
                orientation = Orientation.Vertical,
                onDragStarted = {
                    dragged = 0f
                    pressesAtStart = homePresses
                },
                onDragStopped = { velocity ->
                    val opens = velocity < -SWIPE_VELOCITY || (dragged < -swipePx && velocity < SWIPE_VELOCITY)
                    // O botão de início no meio do arraste desiste dele.
                    if (opens && pressesAtStart == homePresses) onEvent(HomeEvent.OpenDrawer) else onDragCancel()
                },
            ),
    ) {
        // Sem o teclado na conta: ele abre sobre a gaveta, e aqui só faria a tela se refazer escondida.
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (home.search == SearchPlace.TOP) SearchBar { onEvent(HomeEvent.OpenSearch) }
            if (home.clockEnabled) Clock()
            if (gridAvailable) SlotGrid(settings, apps, onEvent, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            if (home.rowEnabled) SlotRow(Slots.ROW, settings, apps, onEvent, Modifier.testTag("fileira"))
            if (home.dockEnabled) {
                SlotRow(
                    Slots.DOCK, settings, apps, onEvent,
                    Modifier.themedPanel().testTag("dock").padding(vertical = 10.dp, horizontal = 6.dp),
                )
            }
            if (home.search == SearchPlace.BOTTOM) SearchBar { onEvent(HomeEvent.OpenSearch) }
        }
        menuAt?.let { at ->
            Box(Modifier.offset(with(density) { at.x.toDp() }, with(density) { at.y.toDp() })) {
                ItemMenu(
                    open = true,
                    onDismiss = { menuAt = null },
                    items = listOf(
                        MenuItem(stringResource(R.string.settings)) { onEvent(HomeEvent.OpenSettings) },
                        MenuItem(stringResource(R.string.change_wallpaper)) { onEvent(HomeEvent.ChangeWallpaper) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun SearchBar(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().themedPanel().testTag("busca").clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Text(stringResource(R.string.search_apps), color = Color(LocalColors.current.text), maxLines = 1)
    }
}

@Composable
private fun SlotRow(
    slots: Slots,
    settings: MuryoSettings,
    apps: Map<AppKey, AppEntry>,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
) {
    val keys = settings.home.visible(slots)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Com muitos apps e ícones grandes, o ícone encolhe para caber.
        val room = ((maxWidth.value - 12) / keys.size - 4).toInt()
        val iconSize = settings.drawer.iconSizeDp.coerceAtMost(room)
        Row(modifier.fillMaxWidth()) {
            keys.forEachIndexed { index, key ->
                Slot(
                    SlotRef(slots, index), keys.size, key?.let(apps.keys::current)?.let(apps::get), iconSize,
                    showLabel = slots == Slots.ROW && settings.home.rowLabels,
                    onEvent, Modifier.weight(1f),
                )
            }
        }
    }
}

private const val LABEL_ROOM = 24
private const val SMALLEST_ICON = 24

/** Os lugares livres. Vazios, não aparecem nem recebem toques: segurar ali ainda abre o menu da tela inicial. */
@Composable
private fun SlotGrid(
    settings: MuryoSettings,
    apps: Map<AppKey, AppEntry>,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
) {
    val keys = settings.home.visible(Slots.GRID)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // Com pouco espaço, primeiro o ícone encolhe; se nem assim couber, o nome sai.
        val label = with(LocalDensity.current) { LABEL_ROOM.sp.toDp().value }
        val height = maxHeight.value / GRID_ROWS - 4
        val showLabel = settings.home.rowLabels && height - label >= SMALLEST_ICON
        val room = minOf(height - if (showLabel) label else 0f, maxWidth.value / GRID_COLUMNS - 8)
        val iconSize = settings.drawer.iconSizeDp.coerceAtMost(room.toInt()).coerceAtLeast(1)
        Column {
            for (row in 0 until GRID_ROWS) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (column in 0 until GRID_COLUMNS) {
                        val ref = SlotRef(Slots.GRID, row * GRID_COLUMNS + column)
                        val app = keys[ref.index]?.let(apps.keys::current)?.let(apps::get)
                        Box(
                            Modifier.weight(1f).fillMaxHeight().testTag("grade-${ref.index}")
                                .then(if (app == null) Modifier.dropTarget(ref) else Modifier),
                            Alignment.Center,
                        ) { if (app != null) Slot(ref, keys.size, app, iconSize, showLabel, onEvent, Modifier.fillMaxWidth()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Slot(
    ref: SlotRef,
    count: Int,
    app: AppEntry?,
    iconSize: Int,
    showLabel: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val description = app?.spoken ?: stringResource(R.string.add_app)
    val drag = LocalHomeDrag.current
    Column(
        modifier
            .dropTarget(ref)
            .graphicsLayer { alpha = if (drag?.item?.from == ref) 0.3f else 1f }
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(if (app != null) Modifier.spokenBadge(app.key) else Modifier)
            .combinedClickable(
                onClick = { onEvent(if (app != null) HomeEvent.Launch(app.key) else HomeEvent.PickFor(ref)) },
                onLongClick = {
                    if (app != null) {
                        menu = true
                        drag?.arm(app.key, ref) { menu = false }
                    } else {
                        onEvent(HomeEvent.PickFor(ref))
                    }
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (app != null) {
            AppIcon(app.key, iconSize)
        } else {
            Box(Modifier.size(iconSize.dp), Alignment.Center) {
                // O dock tem o fundo do tema; a fileira fica direto sobre o wallpaper.
                val ink = LocalWallpaperInk.current
                if (ref.slots == Slots.DOCK) {
                    Text("+", color = Color(LocalColors.current.accent), fontSize = 24.sp)
                } else {
                    Text("+", color = ink.color, fontSize = 24.sp, style = LocalTextStyle.current.copy(shadow = ink.shadow))
                }
            }
        }
        if (showLabel) {
            Text(
                app?.label.orEmpty(),
                Modifier.padding(top = 4.dp),
                color = LocalWallpaperInk.current.color, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelMedium.copy(shadow = LocalWallpaperInk.current.shadow),
            )
        }
        ItemMenu(
            open = menu,
            onDismiss = { menu = false },
            app = app?.key,
            items = buildList {
                add(MenuItem(stringResource(R.string.slot_replace)) { onEvent(HomeEvent.PickFor(ref)) })
                add(MenuItem(stringResource(R.string.slot_remove)) { onEvent(HomeEvent.Remove(ref)) })
                val grid = ref.slots == Slots.GRID
                val width = if (grid) GRID_COLUMNS else count
                if (ref.index % width > 0) add(MenuItem(stringResource(R.string.slot_left)) { onEvent(HomeEvent.Move(ref, -1)) })
                if (ref.index % width < width - 1) add(MenuItem(stringResource(R.string.slot_right)) { onEvent(HomeEvent.Move(ref, 1)) })
                if (grid && ref.index >= width) add(MenuItem(stringResource(R.string.slot_up)) { onEvent(HomeEvent.Move(ref, -width)) })
                if (grid && ref.index < count - width) add(MenuItem(stringResource(R.string.slot_down)) { onEvent(HomeEvent.Move(ref, width)) })
            },
        )
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", Locale.forLanguageTag("pt-BR"))

@Composable
private fun Clock() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(LocalDateTime.now(), lifecycle) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { value = LocalDateTime.now() }
        }
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        // Fora da tela, acordar a cada minuto só gastaria bateria.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            value = LocalDateTime.now()
            try {
                awaitCancellation()
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val ink = LocalWallpaperInk.current
    val font = LocalClockFont.current
    BoxWithConstraints(Modifier.testTag("relogio").padding(horizontal = 4.dp)) {
        val room = constraints.maxWidth
        Column {
            FittedLine(
                now.format(DateTimeFormatter.ofPattern(pattern)), room,
                MaterialTheme.typography.displayLarge.copy(
                    color = ink.color, shadow = ink.shadow, fontFamily = font,
                    fontSize = 60.sp, lineHeight = 66.sp, fontWeight = FontWeight.Light,
                ),
            )
            FittedLine(
                now.format(dateFormat), room,
                MaterialTheme.typography.titleMedium.copy(color = ink.color, shadow = ink.shadow, fontFamily = font),
            )
        }
    }
}

/** Uma linha que encolhe quando a letra grande do sistema e a do launcher juntas não cabem na largura. */
@Composable
private fun FittedLine(text: String, maxWidth: Int, style: TextStyle) {
    val measurer = rememberTextMeasurer()
    val width = remember(text, style, measurer) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
    // Um pouco menos que a conta exata, porque a largura da letra não cresce em linha reta.
    val fit = if (width > maxWidth) maxWidth.toFloat() / width * 0.97f else 1f
    Text(text, maxLines = 1, softWrap = false, style = style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit))
}
