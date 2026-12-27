package dev.muryo.launcher.ui

import android.os.Trace
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.calculate
import dev.muryo.launcher.settings.AddPlace
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.DrawerSettings
import dev.muryo.launcher.settings.GestureAction
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.allCurrent
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.settings.folderKey
import dev.muryo.launcher.settings.placeFor
import dev.muryo.launcher.settings.spaced
import dev.muryo.launcher.settings.visible
import dev.muryo.launcher.theme.softText
import dev.muryo.launcher.ui.settings.ThemedDialog
import kotlinx.coroutines.launch

sealed interface DrawerEvent {
    data class Launch(val key: AppKey) : DrawerEvent
    data class Picked(val ref: SlotRef, val key: AppKey) : DrawerEvent
    data class AddTo(val slots: Slots, val key: AppKey) : DrawerEvent
    data class Info(val key: AppKey) : DrawerEvent
    data class Hide(val key: AppKey) : DrawerEvent
    data class Uninstall(val key: AppKey) : DrawerEvent
    data class Copy(val text: String) : DrawerEvent
    data class SearchWeb(val text: String) : DrawerEvent
    data class SearchStore(val text: String) : DrawerEvent
    /** Um gesto na gaveta que faz o mesmo que na tela inicial. */
    data class Home(val event: HomeEvent) : DrawerEvent
}

private const val DRAWER_MILLIS = 250
private const val CLOSE_VELOCITY = 700f
private const val KEEP_OPEN = 0.8f

/** Se a lista sumiu durante o arraste, o fim do gesto não chega por ela: quem solta a gaveta é este aviso. */
private suspend fun DrawerState.releaseIfForgotten(touching: () -> Boolean) {
    repeat(2) { withFrameNanos {} }
    if (dragging && !touching()) if (progress < KEEP_OPEN) hide() else settle()
}

/** Move a gaveta entre fechada e aberta. Ela fica montada fora da tela para abrir sem espera. */
@Composable
fun DrawerHost(state: DrawerState, content: @Composable () -> Unit) {
    val motion = LocalMotion.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var height by remember { mutableIntStateOf(1) }

    LaunchedEffect(state.request, state.dragging) {
        if (state.dragging) return@LaunchedEffect
        val target = if (state.open) 1f else 0f
        if (!state.open) {
            focus.clearFocus()
            keyboard?.hide()
        }
        val millis = (DRAWER_MILLIS * motion.factor).toInt()
        if (millis == 0) {
            state.progress = target
        } else {
            animate(state.progress, target, animationSpec = tween(millis, easing = FastOutSlowInEasing)) { value, _ ->
                state.progress = value
            }
        }
        if (!state.open) state.closed()
    }
    BackHandler(enabled = state.open) { state.hide() }
    val drag = LocalHomeDrag.current
    // Voltar no meio de um arraste desiste dele.
    LaunchedEffect(state.open) { if (!state.open && drag?.inDrawer == true) drag.cancel() }

    val touching = remember { booleanArrayOf(false) }
    val scope = rememberCoroutineScope()
    val closing = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Com a gaveta já descendo, o dedo move a gaveta antes da lista.
                if (!state.dragging || available.y >= 0) return Offset.Zero
                state.drag(-available.y / height)
                return available.copy(x = 0f)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // O TalkBack rola sem dedo: a gaveta desceria e ninguém a soltaria.
                if (available.y <= 0 || source != NestedScrollSource.UserInput || !touching[0]) return Offset.Zero
                state.drag(-available.y / height)
                return available.copy(x = 0f)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!state.dragging) return Velocity.Zero
                if (available.y > CLOSE_VELOCITY || state.progress < KEEP_OPEN) state.hide() else state.settle()
                return available
            }
        }
    }
    val hidden = !state.open && !state.dragging
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { height = it.height.coerceAtLeast(1) }
            // Telas que variam a taxa de atualização usam a mais alta enquanto a gaveta se move ou rola.
            .preferredFrameRate(FrameRateCategory.High)
            .graphicsLayer { translationY = (1 - state.progress) * size.height }
            .nestedScroll(closing)
            // Além de saber se há um dedo na tela, impede que toques no vazio cheguem à tela inicial.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val was = touching[0]
                        touching[0] = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                        if (was && !touching[0]) scope.launch { state.releaseIfForgotten { touching[0] } }
                    }
                }
            }
            .then(if (hidden) Modifier.clearAndSetSemantics {} else Modifier),
    ) { content() }
}

private const val SIDE = 16
private const val ICON_GAP = 14

/** O menor espaço entre dois ícones, em dp. */
private const val TIGHT_GAP = 14f

/** Com muitas colunas e ícones grandes, o ícone encolhe para não encostar no vizinho. Tudo em dp. */
internal fun fittingIcon(size: Int, width: Int, columns: Int): Int = size.coerceAtMost(width / columns - ICON_GAP)

/** Trecho medido: da letra digitada até o quadro com o resultado. */
private const val KEY_TO_FRAME = "search.keyToFrame"

@Composable
fun DrawerScreen(
    state: DrawerState,
    settings: MuryoSettings,
    index: SearchIndex,
    apps: Map<AppKey, AppEntry>,
    lastOpened: Map<AppKey, Long>,
    rowAvailable: Boolean = true,
    onEvent: (DrawerEvent) -> Unit,
) {
    val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }.value.toInt() - 2 * SIDE
    val drawer = remember(settings.drawer, room) {
        val chosen = settings.drawer
        if (chosen.layout == DrawerLayout.LIST) chosen else chosen.copy(iconSizeDp = fittingIcon(chosen.iconSizeDp, room, chosen.columns))
    }
    val mode = state.mode
    val allHidden = remember(settings.hiddenApps, settings.hiddenAlone, apps) { apps.keys.allCurrent(settings.hiddenApps, settings.hiddenAlone) }
    val hidden = if (mode is DrawerMode.Browse) allHidden else emptySet()
    // A ordem de uma busca não muda enquanto a pessoa olha para ela, nem ao tocar num app.
    val recent = remember(state.query, state.visits) { lastOpened }
    val results = remember(state.query, index, recent, hidden) {
        Trace.beginSection("search.filter")
        try {
            val found = index.query(state.query, recent)
            if (hidden.isEmpty()) found else found.filter { it.key !in hidden }
        } finally {
            Trace.endSection()
        }
    }
    val view = LocalView.current
    LaunchedEffect(state.query) {
        // Roda antes do desenho deste quadro; o aviso vem quando ele é entregue à tela.
        val cookie = state.query.hashCode()
        view.viewTreeObserver.registerFrameCommitCallback { Trace.endAsyncSection(KEY_TO_FRAME, cookie) }
    }
    // Procurando ou escolhendo um app, todos aparecem soltos.
    val grouped = mode is DrawerMode.Browse && state.query.isBlank()
    val folders = installedFolders(settings.drawer.folders, apps)
        .let { all -> remember(all, hidden) { all.map { folder -> folder.copy(apps = folder.apps - hidden) }.filter { it.apps.isNotEmpty() } } }
    val folderWord = stringResource(R.string.folder)
    val shown = remember(results, folders, grouped) {
        if (!grouped || folders.isEmpty()) return@remember results
        val inside = folders.flatMapTo(HashSet()) { it.apps }
        folders.map { AppEntry(folderKey(it.id), it.name, spoken = it.name.ifEmpty { folderWord }) } + results.filter { it.key !in inside }
    }
    // Só muda ao abrir a gaveta: a fila não pode andar embaixo do dedo.
    val recents = remember(state.visits, state.open, lastOpened.isEmpty(), grouped, drawer.recents, drawer.columns, hidden, apps) {
        if (!grouped || !drawer.recents) return@remember emptyList()
        lastOpened.entries.asSequence().filter { it.key in apps && it.key !in hidden }.sortedByDescending { it.value }.take(drawer.columns).mapNotNull { apps[it.key] }.toList()
    }
    val sum = remember(state.query) { calculate(state.query) }
    val drag = LocalHomeDrag.current
    val choose: (AppKey) -> Unit = { key ->
        onEvent(if (mode is DrawerMode.Pick) DrawerEvent.Picked(mode.ref, key) else DrawerEvent.Launch(key))
    }
    PreloadIcons(index.apps, drawer.iconSizeDp)
    var replacing by remember(LocalHomePresses.current) { mutableStateOf<Pair<Slots, AppKey>?>(null) }
    var folderShown by remember(LocalHomePresses.current, state.visits) { mutableStateOf<HomeEvent.OpenFolder?>(null) }
    var folderOpen by remember(LocalHomePresses.current, state.visits) { mutableStateOf(false) }
    var naming by remember(LocalHomePresses.current, state.visits) { mutableStateOf<String?>(null) }
    var filing by remember(LocalHomePresses.current, state.visits) { mutableStateOf<AppKey?>(null) }
    // A pasta que está recebendo apps pela lista; vazio é uma pasta nova.
    var filling by remember(LocalHomePresses.current, state.visits) { mutableStateOf<String?>(null) }
    val inDrawer = drag?.inDrawer == true
    LaunchedEffect(inDrawer) { if (inDrawer) folderOpen = false }
    val focus = LocalFocusManager.current
    val addTo: (Slots, AppKey) -> Unit = { slots, key ->
        if (settings.home.placeFor(slots, key, apps.keys) == AddPlace.Full) {
            replacing = slots to key
        } else {
            onEvent(DrawerEvent.AddTo(slots, key))
        }
    }

    CompositionLocalProvider(LocalFolders provides folders) {
        Column(
            Modifier
                .fillMaxSize()
                // Escolhendo um app para um lugar, o gesto tiraria a pessoa do meio da escolha.
                .swipeRight(settings.gestures.swipeRight.action != GestureAction.NONE && mode is DrawerMode.Browse, { true }) {
                    settings.gestures.swipeRight.event(apps.keys)?.let { onEvent(DrawerEvent.Home(it)) }
                }
                .themedBackground()
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding()
                .padding(horizontal = SIDE.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (mode is DrawerMode.Pick) {
                Text(
                    stringResource(R.string.pick_app),
                    color = Color(LocalColors.current.text), style = MaterialTheme.typography.titleMedium,
                )
            }
            val search = @Composable {
                if (drag != null && inDrawer) {
                    ToHomeArea(drag)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SearchField(state, Modifier.weight(1f)) { if (state.query.isNotBlank()) results.firstOrNull()?.let { choose(it.key) } }
                        // No modo seguro as pastas não aparecem.
                        if (mode is DrawerMode.Browse && rowAvailable) NewFolderButton { filling = "" }
                    }
                }
            }
            // O resultado fica encostado na busca, perto do dedo.
            val result = @Composable { if (sum != null && mode is DrawerMode.Browse) SumResult(sum) { onEvent(DrawerEvent.Copy(sum)) } }
            if (drawer.search == SearchPlace.TOP) {
                search()
                result()
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (results.isEmpty() && (state.query.isNotBlank() || hidden.isNotEmpty())) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (sum == null) {
                            Text(
                                stringResource(if (state.query.isBlank()) R.string.all_hidden else R.string.no_results),
                                color = Color(LocalColors.current.text), textAlign = TextAlign.Center,
                            )
                        }
                        val wanted = state.query.trim()
                        if (wanted.isNotEmpty() && mode is DrawerMode.Browse) {
                            Outside(R.string.search_web) { onEvent(DrawerEvent.SearchWeb(wanted)) }
                            Outside(R.string.search_store) { onEvent(DrawerEvent.SearchStore(wanted)) }
                        }
                    }
                } else {
                    val latest: (@Composable () -> Unit)? = if (recents.isEmpty()) {
                        null
                    } else {
                        {
                            Recents(recents, drawer) { key, content ->
                                AppCell(key, browse = true, rowAvailable, grouped = false, choose, addTo, { filing = it }, onEvent, content)
                            }
                        }
                    }
                    Results(shown, index.letters, state.query, state.visits, drawer, settings, room, latest, strip = grouped && drawer.letters) { key, content ->
                        val folder = key.folderId
                        if (folder != null) {
                            DrawerFolderCell(
                                folder,
                                onOpen = {
                                    // O teclado cobriria a pasta.
                                    focus.clearFocus()
                                    folderShown = HomeEvent.OpenFolder(folder, it)
                                    folderOpen = true
                                },
                                onAdd = { filling = folder }, onRename = { naming = folder }, onUndo = { onEvent(DrawerFolderEvent.Undo(folder)) }, content,
                            )
                        } else {
                            AppCell(key, browse = mode is DrawerMode.Browse, rowAvailable, grouped, choose, addTo, { filing = it }, onEvent, content)
                        }
                    }
                }
            }
            if (drawer.search != SearchPlace.TOP) {
                result()
                search()
            }
        }
        folderShown?.let { open -> folders.firstOrNull { it.id == open.id } }?.let { folder ->
            FolderPanel(
                folder, drawer.iconSizeDp.coerceAtMost(56), apps,
                onClose = { folderOpen = false },
                onLaunch = {
                    folderShown = null
                    choose(it)
                },
                onTakeOut = { onEvent(DrawerFolderEvent.TakeOut(folder.id, it)) },
                onAddHome = if (rowAvailable && mode is DrawerMode.Browse) ({ addTo(Slots.GRID, it) }) else null,
                onAdd = { filling = folder.id },
                onRename = { naming = folder.id },
                open = folderOpen,
                origin = folderShown?.from,
                onClosed = { folderShown = null },
                inDrawer = true,
            )
        }
        filling?.let { id ->
            val folder = folders.firstOrNull { it.id == id }
            // A pasta pode ter sumido, se os apps dela foram desinstalados.
            if (folder != null || id.isEmpty()) {
                DisposableEffect(state) {
                    state.choosing = true
                    onDispose { state.choosing = false }
                }
                FolderAppsScreen(folder, index, allHidden, onDismiss = { filling = null }) { name, chosen, listed ->
                    filling = null
                    onEvent(DrawerFolderEvent.Fill(folder?.id, name, chosen, listed))
                }
            }
        }
        naming?.let { id -> folders.firstOrNull { it.id == id } }?.let { folder ->
            FolderNameDialog(folder, onDismiss = { naming = null }) {
                naming = null
                onEvent(DrawerFolderEvent.Rename(folder.id, it))
            }
        }
        filing?.let { key ->
            PickFolderDialog(key, onDismiss = { filing = null }) {
                filing = null
                onEvent(it)
            }
        }
    }

    replacing?.let { (slots, key) ->
        ReplaceDialog(
            current = settings.home.visible(slots).map { entryAt(it, apps) },
            onDismiss = { replacing = null },
            onChoose = { position ->
                replacing = null
                onEvent(DrawerEvent.Picked(SlotRef(slots, position), key))
            },
        )
    }
}

private fun AppKey.listKey() = "$packageName/$activity/$userSerial"

/** Roda antes da medição do mesmo quadro: rolar depois mediria a lista duas vezes por letra. */
@Composable
private fun OnQueryChange(query: Any, action: () -> Unit) {
    val last = remember { arrayOf(query) }
    SideEffect {
        if (last[0] != query) {
            last[0] = query
            action()
        }
    }
}

@Composable
private fun Results(
    results: List<AppEntry>,
    sections: Map<AppKey, Char>,
    query: String,
    visits: Int,
    drawer: DrawerSettings,
    settings: MuryoSettings,
    room: Int,
    /** Vem antes de tudo e rola junto. */
    header: (@Composable () -> Unit)?,
    strip: Boolean,
    cell: @Composable (AppKey, @Composable () -> Unit) -> Unit,
) {
    val firsts = remember(results, sections, strip, header != null) {
        if (!strip) return@remember emptyList()
        results.withIndex().mapNotNull { (i, app) -> sections[app.key]?.let { it to i + if (header != null) 1 else 0 } }.distinctBy { it.first }
    }
    val side = if (firsts.isEmpty()) 0f else STRIP
    var area by remember { mutableStateOf(Rect.Zero) }
    val whole = Modifier.fillMaxSize().onGloballyPositioned { area = it.boundsInRoot() }
    if (drawer.layout == DrawerLayout.GRID) {
        val grid = rememberLazyGridState()
        OnQueryChange(Triple(query, visits, header != null)) { grid.requestScrollToItem(0) }
        ScrollWhileDragging(grid) { area }
        val margin = (room - settings.spaced(drawer.columns * (drawer.iconSizeDp + TIGHT_GAP), room.toFloat())) / 2
        LazyVerticalGrid(
            GridCells.Fixed(drawer.columns), whole, grid,
            verticalArrangement = Arrangement.spacedBy(settings.spaced(4f, 14f).dp),
            contentPadding = PaddingValues(start = margin.dp, end = maxOf(margin, side).dp, top = 4.dp, bottom = 4.dp),
        ) {
            if (header != null) item("recentes", span = { GridItemSpan(maxLineSpan) }, contentType = "recentes") { header() }
            items(results, key = { it.key.listKey() }, contentType = { "app" }) { app ->
                cell(app.key) { GridItem(app, drawer) }
            }
        }
        if (firsts.isNotEmpty()) LetterStrip(firsts) { grid.scrollToItem(it) }
    } else {
        val list = rememberLazyListState()
        OnQueryChange(Triple(query, visits, header != null)) { list.requestScrollToItem(0) }
        ScrollWhileDragging(list) { area }
        // As letras só fazem sentido na ordem alfabética, sem busca.
        val letters = remember(results, sections, query) {
            if (query.isNotBlank()) {
                emptyList()
            } else {
                results.mapIndexed { i, app ->
                    // As pastas vêm antes e não têm letra.
                    val before = results.getOrNull(i - 1)?.takeIf { it.key.folderId == null }
                    if (app.key.folderId != null) null else sections[app.key].takeIf { before == null || sections[before.key] != it }
                }
            }
        }
        LazyColumn(whole, list, contentPadding = PaddingValues(end = side.dp, top = 4.dp, bottom = 4.dp)) {
            if (header != null) item("recentes", contentType = "recentes") { header() }
            itemsIndexed(results, key = { _, app -> app.key.listKey() }, contentType = { _, _ -> "app" }) { i, app ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        letters.getOrNull(i)?.toString().orEmpty(),
                        Modifier.width(28.dp), color = Color(LocalColors.current.accent),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    cell(app.key) { ListItem(app, drawer, settings.spaced(2f, 8f)) }
                }
            }
        }
        if (firsts.isNotEmpty()) LetterStrip(firsts) { list.scrollToItem(it) }
    }
}

/** Largura das letras do lado, em dp. */
private const val STRIP = 24f

/** Tocar ou deslizar pelas letras pula para os apps que começam com cada uma. */
@Composable
private fun LetterStrip(letters: List<Pair<Char, Int>>, scroll: suspend (Int) -> Unit) {
    val colors = LocalColors.current
    val haptic = LocalHapticFeedback.current
    var held by remember { mutableIntStateOf(-1) }
    val now by rememberUpdatedState(letters)
    LaunchedEffect(held) { now.getOrNull(held)?.let { scroll(it.second) } }
    // O TalkBack já anda pelos próprios apps.
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}, Alignment.CenterEnd) {
        val step = min(maxHeight / letters.size, 22.dp)
        val size = with(LocalDensity.current) { min(step * 0.72f, 13.dp).toSp() }
        Column(
            Modifier.width(STRIP.dp).testTag("letras").pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun reach(y: Float) {
                        val next = (y / this@pointerInput.size.height * now.size).toInt().coerceIn(0, now.lastIndex)
                        if (next == held) return
                        held = next
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    down.consume()
                    reach(down.position.y)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            reach(change.position.y)
                            change.consume()
                        }
                    } finally {
                        held = -1
                    }
                }
            },
        ) {
            letters.forEachIndexed { i, (letter, _) ->
                Box(Modifier.fillMaxWidth().height(step), Alignment.Center) {
                    Text(
                        "$letter", color = Color(if (i == held) colors.accent else colors.text).copy(alpha = if (i == held) 1f else 0.75f),
                        fontSize = size, lineHeight = size, maxLines = 1, softWrap = false, fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        // O dedo cobre a letra: ela aparece também no meio da tela.
        letters.getOrNull(held)?.let { (letter, _) ->
            Box(Modifier.align(Alignment.Center).size(88.dp).themedPanel(), Alignment.Center) {
                Text("$letter", color = Color(colors.text), style = MaterialTheme.typography.displaySmall)
            }
        }
    }
}

@Composable
private fun Recents(apps: List<AppEntry>, drawer: DrawerSettings, cell: @Composable (AppKey, @Composable () -> Unit) -> Unit) {
    val colors = LocalColors.current
    Column(Modifier.testTag("recentes")) {
        Text(
            stringResource(R.string.recents), Modifier.padding(start = 4.dp, bottom = 8.dp).semantics { heading() },
            color = Color(colors.accent), style = MaterialTheme.typography.labelLarge,
        )
        Row {
            for (app in apps) Box(Modifier.weight(1f)) { cell(app.key) { GridItem(app, drawer) } }
            repeat(drawer.columns - apps.size) { Spacer(Modifier.weight(1f)) }
        }
        HorizontalDivider(Modifier.padding(top = 12.dp), color = Color(colors.text).copy(alpha = 0.2f))
    }
}

/** O resultado de uma conta; tocar copia. */
@Composable
private fun SumResult(result: String, onCopy: () -> Unit) {
    val colors = LocalColors.current
    Row(
        Modifier.fillMaxWidth().themedPanel().clickable(onClickLabel = stringResource(R.string.copy), onClick = onCopy).testTag("conta")
            .padding(horizontal = 18.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Text("= $result", Modifier.weight(1f), color = Color(colors.text), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.copy), color = Color(colors.accent), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Outside(label: Int, onClick: () -> Unit) {
    TextButton(onClick) { Text(stringResource(label), color = Color(LocalColors.current.accent), textAlign = TextAlign.Center) }
}

@Composable
private fun AppCell(
    key: AppKey,
    browse: Boolean,
    rowAvailable: Boolean,
    grouped: Boolean,
    choose: (AppKey) -> Unit,
    addTo: (Slots, AppKey) -> Unit,
    file: (AppKey) -> Unit,
    onEvent: (DrawerEvent) -> Unit,
    content: @Composable () -> Unit,
) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val drag = LocalHomeDrag.current
    val held = remember { Held() }
    Box(
        Modifier.fillMaxWidth().testTag("app").noting(held).then(if (grouped) Modifier.joinTarget(key) else Modifier).combinedClickable(
            onClick = { choose(key) },
            onLongClick = if (browse) {
                {
                    menu = true
                    drag?.arm(DragItem(key, from = null, drawer = grouped), held.pointer) { menu = false }
                }
            } else {
                null
            },
        ),
        Alignment.Center,
    ) {
        content()
        if (menu) {
            ItemMenu(
                open = true,
                onDismiss = { menu = false },
                app = key,
                items = buildList {
                    add(MenuItem(stringResource(R.string.add_to_dock)) { addTo(Slots.DOCK, key) })
                    if (rowAvailable) {
                        add(MenuItem(stringResource(R.string.add_to_row)) { addTo(Slots.ROW, key) })
                        add(MenuItem(stringResource(R.string.add_to_home)) { addTo(Slots.GRID, key) })
                        add(MenuItem(stringResource(R.string.put_in_folder)) { file(key) })
                    }
                    add(MenuItem(stringResource(R.string.hide_app)) { onEvent(DrawerEvent.Hide(key)) })
                    add(MenuItem(stringResource(R.string.app_info)) { onEvent(DrawerEvent.Info(key)) })
                    add(MenuItem(stringResource(R.string.uninstall), alert = true) { onEvent(DrawerEvent.Uninstall(key)) })
                },
            )
        }
    }
}

/** O nome escrito já basta, a não ser que falte ou que não diga de que perfil é o app. */
internal fun Modifier.spoken(app: AppEntry, labelShown: Boolean) =
    if (labelShown && app.spoken == app.label) this else semantics { contentDescription = app.spoken }

@Composable
private fun GridItem(app: AppEntry, drawer: DrawerSettings) {
    Column(
        Modifier.fillMaxWidth().spoken(app, labelShown = drawer.showLabels).spokenBadge(app.key),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app.key, drawer.iconSizeDp)
        if (drawer.showLabels) {
            Text(
                app.label, Modifier.padding(top = 6.dp, start = 3.dp, end = 3.dp),
                color = Color(LocalColors.current.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ListItem(app: AppEntry, drawer: DrawerSettings, gap: Float) {
    Row(Modifier.fillMaxWidth().spoken(app, labelShown = true).spokenBadge(app.key).padding(vertical = gap.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(app.key, drawer.iconSizeDp)
        Text(
            app.label, Modifier.padding(start = 16.dp),
            color = Color(LocalColors.current.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun SearchField(state: DrawerState, modifier: Modifier, onGo: () -> Unit) {
    val colors = LocalColors.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.request, state.wantsKeyboard) {
        if (state.open && state.wantsKeyboard) {
            focus.requestFocus()
            keyboard?.show()
            // Um só pedido: soltar a gaveta depois não pode trazer o teclado de volta.
            state.wantsKeyboard = false
        }
    }
    BasicTextField(
        value = state.query,
        onValueChange = {
            if (it != state.query) Trace.beginAsyncSection(KEY_TO_FRAME, it.hashCode())
            state.query = it
        },
        // Fechada, a gaveta continua montada: sem isto, uma tecla física levaria o foco e o teclado para ela.
        modifier = modifier.focusRequester(focus).focusProperties { canFocus = state.open },
        singleLine = true,
        textStyle = LocalTextStyle.current.merge(MaterialTheme.typography.bodyLarge).copy(color = Color(colors.text)),
        cursorBrush = SolidColor(Color(colors.accent)),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        decorationBox = { field ->
            Box(Modifier.themedPanel().padding(horizontal = 18.dp, vertical = 14.dp)) {
                if (state.query.isEmpty()) {
                    Text(
                        stringResource(R.string.search_apps),
                        color = Color(softText(colors.text, colors.surface)), style = MaterialTheme.typography.bodyLarge,
                    )
                }
                field()
            }
        },
    )
}

@Composable
private fun ReplaceDialog(current: List<AppEntry?>, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    ThemedDialog(
        stringResource(R.string.replace_which), stringResource(R.string.cancel),
        onConfirm = onDismiss, onDismiss = onDismiss, cancel = false,
    ) {
        Column {
            current.forEachIndexed { position, app ->
                if (app != null) {
                    Row(
                        Modifier.fillMaxWidth().testTag("substituir")
                            .combinedClickable(onClick = { onChoose(position) }).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIcon(app.key, 36)
                        Text(app.spoken, Modifier.padding(start = 14.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
