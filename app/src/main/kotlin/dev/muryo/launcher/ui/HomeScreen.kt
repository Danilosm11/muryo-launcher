package dev.muryo.launcher.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.GRID_PAGES
import dev.muryo.launcher.settings.GRID_ROWS
import dev.muryo.launcher.settings.GRID_SLOTS
import dev.muryo.launcher.settings.Gesture
import dev.muryo.launcher.settings.GestureAction
import dev.muryo.launcher.settings.Moment
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.PAGE_SLOTS
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.settings.cells
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.settings.fits
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.settings.folderKey
import dev.muryo.launcher.settings.pages
import dev.muryo.launcher.settings.spaced
import dev.muryo.launcher.settings.visible
import dev.muryo.launcher.ui.settings.title
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Se a tela inicial está bloqueada: nada nela sai do lugar. */
internal val LocalHomeLocked = staticCompositionLocalOf { false }

sealed interface HomeEvent {
    data class Lock(val on: Boolean) : HomeEvent
    data object OpenDrawer : HomeEvent
    data object OpenSearch : HomeEvent
    data object OpenSettings : HomeEvent
    data object ChangeWallpaper : HomeEvent
    data class Launch(val key: AppKey) : HomeEvent
    data class PickFor(val ref: SlotRef) : HomeEvent
    data class Remove(val ref: SlotRef) : HomeEvent
    /** Soltar um app em [to], vindo de [from], de uma pasta ou da gaveta. */
    data class Drop(
        val key: AppKey,
        val from: SlotRef?,
        val to: SlotRef,
        val folder: String? = null,
        val join: Boolean = false,
    ) : HomeEvent

    data object OpenNotifications : HomeEvent
    data object OpenBrowser : HomeEvent
    data object LockScreen : HomeEvent

    /** O app de um gesto foi desinstalado. */
    data object GestureAppGone : HomeEvent
    data object AddWidget : HomeEvent
    data class MoveWidget(val id: Int, val to: Int) : HomeEvent
    data class ResizeWidget(val id: Int, val columns: Int, val rows: Int) : HomeEvent
    data class RemoveWidget(val id: Int) : HomeEvent
    data class StyleWidget(val id: Int, val look: WidgetLook) : HomeEvent

    /** [now] é a hora do toque, para o tempo sair certo mesmo se demorar a gravar. */
    data class ToggleStopwatch(val id: Int, val now: Moment) : HomeEvent
    data class ResetStopwatch(val id: Int) : HomeEvent
    data class OpenFolder(val id: String, val from: Rect? = null) : HomeEvent
    data class AskFolderName(val id: String) : HomeEvent
    data class RenameFolder(val id: String, val name: String) : HomeEvent
    data class MakeFolder(val ref: SlotRef) : HomeEvent

    /** Escolher na gaveta um app para a pasta de [ref]. */
    data class AddInto(val ref: SlotRef) : HomeEvent
    data class TakeOut(val folder: String, val key: AppKey, val keep: Boolean = false) : HomeEvent
    data class Move(val ref: SlotRef, val delta: Int) : HomeEvent
}

internal val SWIPE_DISTANCE = 64.dp
internal const val SWIPE_VELOCITY = 700f

/** O que o gesto pede, igual na tela inicial e na gaveta. */
internal fun Gesture.event(installed: Set<AppKey>): HomeEvent? = when (action) {
    GestureAction.NONE -> null
    GestureAction.NOTIFICATIONS -> HomeEvent.OpenNotifications
    GestureAction.LOCK -> HomeEvent.LockScreen
    GestureAction.SEARCH -> HomeEvent.OpenSearch
    GestureAction.DRAWER -> HomeEvent.OpenDrawer
    GestureAction.SETTINGS -> HomeEvent.OpenSettings
    GestureAction.BROWSER -> HomeEvent.OpenBrowser
    GestureAction.APP -> app?.let { installed.current(it) }?.let(HomeEvent::Launch) ?: HomeEvent.GestureAppGone
}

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
) = CompositionLocalProvider(LocalFolders provides installedFolders(settings.home.folders, apps), LocalHomeLocked provides settings.home.locked) {
    val home = settings.home
    val homePresses = LocalHomePresses.current
    var menuAt by remember(homePresses) { mutableStateOf<Offset?>(null) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val swipePx = with(density) { SWIPE_DISTANCE.toPx() }
    val screenName = stringResource(R.string.section_home)
    val openDrawer = stringResource(R.string.open_drawer)
    var folderShown by remember { mutableStateOf<HomeEvent.OpenFolder?>(null) }
    var folderOpen by remember(homePresses) { mutableStateOf(false) }
    var naming by remember(homePresses) { mutableStateOf<String?>(null) }
    val send: (HomeEvent) -> Unit = { event ->
        when (event) {
            is HomeEvent.OpenFolder -> {
                folderShown = event
                folderOpen = true
            }
            is HomeEvent.AskFolderName -> naming = event.id
            else -> onEvent(event)
        }
    }
    val run: (Gesture) -> Unit = { gesture -> gesture.event(apps.keys)?.let(onEvent) }
    var firstPage by remember { mutableStateOf(true) }
    // Os gestos não existem para quem usa o TalkBack: cada um vira uma ação com nome.
    val spokenGestures = listOf(settings.gestures.doubleTap, settings.gestures.swipeDown, settings.gestures.swipeRight)
        .filter { it.action != GestureAction.NONE && it.action != GestureAction.DRAWER }.distinct().map { gesture ->
            val app = gesture.app?.takeIf { gesture.action == GestureAction.APP }?.let { apps.keys.current(it) }?.let(apps::get)
            CustomAccessibilityAction(if (app != null) stringResource(R.string.open_app, app.spoken) else stringResource(gesture.action.title)) { run(gesture); true }
        }
    val dragging = LocalHomeDrag.current?.item != null
    LaunchedEffect(dragging) { if (dragging) folderOpen = false }

    Box(
        Modifier
            .fillMaxSize()
            // Nas outras páginas, arrastar para a direita volta uma.
            .swipeRight(settings.gestures.swipeRight.action != GestureAction.NONE, { firstPage }) { run(settings.gestures.swipeRight) }
            // Recomeça junto com o estado do menu; senão, gravaria no estado antigo.
            .homeGestures(
                homePresses,
                onDoubleTap = { run(settings.gestures.doubleTap) },
                onHold = { menuAt = it },
                onPullStart = { dragged = 0f },
                onPull = { delta ->
                    dragged += delta
                    onDrag(delta)
                },
                onPullEnd = { velocity ->
                    val opens = velocity < -SWIPE_VELOCITY || (dragged < -swipePx && velocity < SWIPE_VELOCITY)
                    val down = velocity > SWIPE_VELOCITY || (dragged > swipePx && velocity > -SWIPE_VELOCITY)
                    if (opens) {
                        onEvent(HomeEvent.OpenDrawer)
                    } else {
                        onDragCancel()
                        // Puxar para cima e voltar atrás é só desistir da gaveta.
                        if (down && dragged > swipePx / 2) run(settings.gestures.swipeDown)
                    }
                },
                onPullCancel = onDragCancel,
            )
            .semantics {
                contentDescription = screenName
                onLongClick { menuAt = Offset.Zero; true }
                customActions = listOf(CustomAccessibilityAction(openDrawer) { onEvent(HomeEvent.OpenDrawer); true }) + spokenGestures
            },
    ) {
        // Sem o teclado na conta: ele abre sobre a gaveta, e aqui só faria a tela se refazer escondida.
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (home.search == SearchPlace.TOP) SearchBar { onEvent(HomeEvent.OpenSearch) }
            if (home.clockEnabled) Clock()
            CompositionLocalProvider(LocalIconOnLight provides iconsOnLight()) {
                if (gridAvailable) SlotPages(settings, apps, send, Modifier.weight(1f)) { firstPage = it } else Spacer(Modifier.weight(1f))
                if (home.rowEnabled) SlotRow(Slots.ROW, settings, apps, send, Modifier.testTag("fileira"))
            }
            if (home.dockEnabled) {
                CompositionLocalProvider(LocalIconOnLight provides isLight(LocalColors.current.surface)) {
                    SlotRow(
                        Slots.DOCK, settings, apps, send,
                        Modifier.themedPanel().testTag("dock").padding(vertical = 10.dp, horizontal = 6.dp),
                    )
                }
            }
            if (home.search == SearchPlace.BOTTOM) SearchBar { onEvent(HomeEvent.OpenSearch) }
        }
        menuAt?.let { at ->
            Box(Modifier.offset(with(density) { at.x.toDp() }, with(density) { at.y.toDp() })) {
                ItemMenu(
                    open = true,
                    onDismiss = { menuAt = null },
                    items = buildList {
                        add(MenuItem(stringResource(R.string.settings)) { onEvent(HomeEvent.OpenSettings) })
                        add(MenuItem(stringResource(R.string.change_wallpaper)) { onEvent(HomeEvent.ChangeWallpaper) })
                        if (gridAvailable && !home.locked) add(MenuItem(stringResource(R.string.add_widget)) { onEvent(HomeEvent.AddWidget) })
                        // No modo seguro as opções da pessoa não estão na tela.
                        if (gridAvailable) add(if (home.locked) unlockItem(onEvent) else MenuItem(stringResource(R.string.lock_home)) { onEvent(HomeEvent.Lock(true)) })
                    },
                )
            }
        }
    }
    folderShown?.let { shown -> settings.home.folders.firstOrNull { it.id == shown.id } }?.let { folder ->
        FolderPanel(
            folder, settings.drawer.iconSizeDp.coerceAtMost(56), apps,
            onClose = { folderOpen = false },
            onLaunch = {
                folderShown = null
                onEvent(HomeEvent.Launch(it))
            },
            onTakeOut = { onEvent(HomeEvent.TakeOut(folder.id, it, keep = true)) },
            onUnlock = { onEvent(HomeEvent.Lock(false)) },
            onAdd = if (settings.home.locked) null else ({
                val ref = Slots.entries.firstNotNullOfOrNull { slots ->
                    settings.home.visible(slots).indexOf(folderKey(folder.id)).takeIf { it >= 0 }?.let { SlotRef(slots, it) }
                }
                folderShown = null
                if (ref != null) onEvent(HomeEvent.AddInto(ref))
            }),
            onRename = { naming = folder.id },
            open = folderOpen,
            origin = folderShown?.from,
            onClosed = { folderShown = null },
        )
    }
    naming?.let { id -> settings.home.folders.firstOrNull { it.id == id } }?.let { folder ->
        FolderNameDialog(folder, onDismiss = { naming = null }) {
            naming = null
            onEvent(HomeEvent.RenameFolder(folder.id, it))
        }
    }
}

@Composable
internal fun unlockItem(onEvent: (HomeEvent) -> Unit): MenuItem =
    MenuItem(stringResource(R.string.unlock_home)) { onEvent(HomeEvent.Lock(false)) }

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
        // A largura de sobra fica dos lados, com os ícones juntos no meio.
        val place = settings.spaced(iconSize + TIGHT_GAP, maxWidth.value / keys.size).dp
        Row(modifier.fillMaxWidth(), Arrangement.Center) {
            keys.forEachIndexed { index, key ->
                Slot(
                    SlotRef(slots, index), keys.size, entryAt(key, apps), iconSize,
                    showLabel = slots == Slots.ROW && settings.home.rowLabels,
                    onEvent, Modifier.weight(1f, fill = false).width(place),
                )
            }
        }
    }
}

private const val LABEL_ROOM = 24

/** O menor espaço entre dois ícones, em dp. */
private const val TIGHT_GAP = 10f
private const val SMALLEST_ICON = 24

/** Os lugares livres, em páginas. Vazios, não aparecem nem recebem toques: segurar ali ainda abre o menu da tela inicial. */
@Composable
private fun SlotPages(
    settings: MuryoSettings,
    apps: Map<AppKey, AppEntry>,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier,
    onFirstPage: (Boolean) -> Unit,
) {
    val home = settings.home
    val drag = LocalHomeDrag.current
    // A página onde a pessoa está não some enquanto ela está ali, mesmo vazia.
    var here by remember { mutableIntStateOf(0) }
    val used = remember(home, apps) { home.pages(apps.keys) }
    // Com um app no dedo há sempre uma página nova no fim.
    val wanted = if (drag?.item != null) (used + 1).coerceAtMost(GRID_PAGES) else used
    val count = rememberUpdatedState(maxOf(wanted, here + 1))
    val pager = rememberPagerState { count.value }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { here = it } }
    val first by rememberUpdatedState(onFirstPage)
    // Parada na primeira: no meio de uma virada, o arrasto ainda é das páginas.
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage == 0 && !pager.isScrollInProgress }.collect { first(it) } }
    val homePresses = LocalHomePresses.current
    LaunchedEffect(homePresses) { if (pager.currentPage != 0) pager.animateScrollToPage(0) }

    var bounds by remember { mutableStateOf(Rect.Zero) }
    if (drag != null) TurnPages(drag, pager) { bounds }

    BoxWithConstraints(modifier.fillMaxWidth().onGloballyPositioned { bounds = it.boundsInRoot() }) {
        // Com pouco espaço, primeiro o ícone encolhe; se nem assim couber, o nome sai.
        val label = with(LocalDensity.current) { LABEL_ROOM.sp.toDp().value }
        val height = maxHeight.value / GRID_ROWS - 4
        val showLabel = home.rowLabels && height - label >= SMALLEST_ICON
        val room = minOf(height - if (showLabel) label else 0f, maxWidth.value / GRID_COLUMNS - 8)
        val iconSize = settings.drawer.iconSizeDp.coerceAtMost(room.toInt()).coerceAtLeast(1)
        val area = Size(maxWidth.value, maxHeight.value)
        val tight = Size(
            settings.spaced(iconSize + TIGHT_GAP, area.width / GRID_COLUMNS),
            settings.spaced(iconSize + TIGHT_GAP + if (showLabel) label else 0f, area.height / GRID_ROWS),
        )
        val grids = remember(area, tight, home.widgets) { List(GRID_PAGES) { PageGrid(area, tight, home.widgets.rowsOn(it)) } }
        val keys = home.visible(Slots.GRID)
        // Os lugares do widget que está no dedo voltam a receber, para dar para movê-lo só um passo.
        val lifted = drag?.item?.widget?.id
        val under = remember(home.widgets, lifted) { home.widgets.filter { it.id != lifted }.flatMapTo(HashSet()) { it.cells } }
        val installed = apps.keys
        val density = LocalDensity.current.density
        if (drag != null) SideEffect {
            drag.accepts = { home.fits(it, installed) }
            drag.landsAt = { widget, moved ->
                val page = pager.currentPage
                val corner = grids[widget.at / PAGE_SLOTS].place(widget.at % PAGE_SLOTS).topLeft + moved / density
                if (bounds.contains(drag.finger)) page * PAGE_SLOTS + grids[page].nearest(corner) else null
            }
        }
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = count.value > 1) { page ->
            val grid = grids[page]
            Box(Modifier.fillMaxSize()) {
                for (at in 0 until PAGE_SLOTS) {
                    val ref = SlotRef(Slots.GRID, page * PAGE_SLOTS + at)
                    if (ref.index in under) continue
                    val app = entryAt(keys[ref.index], apps)
                    Box(
                        Modifier.at(grid.place(at))
                            .testTag("grade-${ref.index}").dropTarget(ref, app?.key),
                        Alignment.Center,
                    ) { if (app != null) Slot(ref, GRID_SLOTS, app, iconSize, showLabel, onEvent, Modifier.fillMaxWidth(), under, target = false) }
                }
                for (widget in home.widgets) {
                    if (widget.at / PAGE_SLOTS != page) continue
                    val at = widget.at % PAGE_SLOTS
                    key(widget.id) {
                        WidgetBox(
                            home, widget, installed, onEvent,
                            Modifier.at(grid.place(at, widget.columns, widget.rows)),
                        )
                    }
                }
            }
        }
        if (count.value > 1) PageDots(pager.currentPage, count.value, Modifier.align(Alignment.BottomCenter).offset(y = 9.dp))
    }
}

/** [place] em dp. */
private fun Modifier.at(place: Rect) = offset(place.left.dp, place.top.dp).size(place.width.dp, place.height.dp)

private const val TURN_AFTER_MS = 700L
private val EDGE = 20.dp

/** Segurar um app na beirada passa para a página do lado. */
@Composable
private fun TurnPages(drag: HomeDrag, pager: PagerState, bounds: () -> Rect) {
    val edge = with(LocalDensity.current) { EDGE.toPx() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(drag, pager) {
        snapshotFlow {
            val at = drag.finger
            val area = bounds()
            when {
                drag.item == null || drag.inDrawer || at.y !in area.top..area.bottom -> 0
                at.x < area.left + edge -> -1
                at.x > area.right - edge -> 1
                else -> 0
            }
        }.collectLatest { side ->
            while (side != 0) {
                delay(TURN_AFTER_MS)
                val next = pager.currentPage + side
                if (next !in 0 until pager.pageCount) break
                // Fora deste laço, para não parar entre duas páginas se o dedo sair da beirada.
                scope.launch { pager.animateScrollToPage(next) }.join()
            }
        }
    }
}

@Composable
private fun PageDots(current: Int, count: Int, modifier: Modifier) {
    val ink = LocalWallpaperInk.current.color
    val text = stringResource(R.string.page_of, current + 1, count)
    Row(modifier.semantics { contentDescription = text }, Arrangement.spacedBy(6.dp)) {
        repeat(count) { Box(Modifier.size(6.dp).background(ink.copy(alpha = if (it == current) 1f else 0.4f), CircleShape)) }
    }
}

@Composable
private fun moveItems(ref: SlotRef, count: Int, blocked: Set<Int>, onEvent: (HomeEvent) -> Unit): List<MenuItem> = buildList {
    @Composable
    fun move(label: Int, delta: Int, possible: Boolean) {
        if (possible && ref.index + delta !in blocked) add(MenuItem(stringResource(label)) { onEvent(HomeEvent.Move(ref, delta)) })
    }
    val grid = ref.slots == Slots.GRID
    val width = if (grid) GRID_COLUMNS else count
    move(R.string.slot_left, -1, ref.index % width > 0)
    move(R.string.slot_right, 1, ref.index % width < width - 1)
    if (!grid) return@buildList
    val row = ref.index % PAGE_SLOTS / GRID_COLUMNS
    move(R.string.slot_up, -GRID_COLUMNS, row > 0)
    move(R.string.slot_down, GRID_COLUMNS, row < GRID_ROWS - 1)
    move(R.string.slot_page_before, -PAGE_SLOTS, ref.index >= PAGE_SLOTS)
    move(R.string.slot_page_after, PAGE_SLOTS, ref.index < GRID_SLOTS - PAGE_SLOTS)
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
    blocked: Set<Int> = emptySet(),
    /** Na grade, quem recebe o que é solto é o lugar inteiro. */
    target: Boolean = true,
) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val description = app?.spoken ?: stringResource(R.string.add_app)
    val folder = app?.key?.folderId
    val icon = remember { arrayOfNulls<Rect>(1) }
    val held = remember { Held() }
    val drag = LocalHomeDrag.current
    val locked = LocalHomeLocked.current
    Column(
        modifier
            .then(if (target) Modifier.dropTarget(ref, app?.key) else Modifier)
            .noting(held)
            .graphicsLayer { alpha = if (drag?.item?.from == ref) 0.3f else 1f }
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(if (app != null) Modifier.spokenBadge(app.key) else Modifier)
            .combinedClickable(
                onClick = {
                    onEvent(
                        when {
                            app == null -> HomeEvent.PickFor(ref)
                            folder != null -> HomeEvent.OpenFolder(folder, icon[0])
                            else -> HomeEvent.Launch(app.key)
                        },
                    )
                },
                onLongClick = {
                    if (app != null) {
                        menu = true
                        if (!locked) drag?.arm(DragItem(app.key, ref), held.pointer) { menu = false }
                    } else {
                        onEvent(HomeEvent.PickFor(ref))
                    }
                },
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (app != null) {
            Box(Modifier.onGloballyPositioned { icon[0] = it.boundsInRoot() }) { AppIcon(app.key, iconSize) }
        } else {
            Box(Modifier.size(iconSize.dp), Alignment.Center) {
                // O dock tem o fundo do tema; a fileira fica direto sobre o wallpaper.
                val ink = LocalWallpaperInk.current
                if (ref.slots == Slots.DOCK) {
                    Text("+", color = Color(LocalColors.current.text), fontSize = 24.sp)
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
            app = app?.key?.takeIf { folder == null },
            items = if (locked) listOf(unlockItem(onEvent)) else buildList {
                if (folder != null) {
                    add(MenuItem(stringResource(R.string.add_app)) { onEvent(HomeEvent.AddInto(ref)) })
                    add(MenuItem(stringResource(R.string.rename)) { onEvent(HomeEvent.AskFolderName(folder)) })
                } else {
                    add(MenuItem(stringResource(R.string.slot_replace)) { onEvent(HomeEvent.PickFor(ref)) })
                    add(MenuItem(stringResource(R.string.make_folder)) { onEvent(HomeEvent.MakeFolder(ref)) })
                }
                add(MenuItem(stringResource(R.string.slot_remove)) { onEvent(HomeEvent.Remove(ref)) })
                addAll(moveItems(ref, count, blocked, onEvent))
            },
        )
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", Locale.forLanguageTag("pt-BR"))

@Composable
private fun Clock() {
    val context = LocalContext.current
    val now by rememberNow()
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
