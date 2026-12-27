package dev.muryo.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.Folder
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.theme.softText
import dev.muryo.launcher.ui.settings.TextInput
import dev.muryo.launcher.ui.settings.ThemedDialog

val LocalFolders = staticCompositionLocalOf<List<Folder>> { emptyList() }

private const val COLUMNS = 4
private const val PREVIEW = 4

/** As pastas só com o que está instalado, para as miniaturas. */
@Composable
internal fun installedFolders(folders: List<Folder>, apps: Map<AppKey, AppEntry>): List<Folder> =
    remember(folders, apps) { folders.map { folder -> folder.copy(apps = folder.apps.mapNotNull { apps.keys.current(it) }.distinct()) } }

/** O que ocupa um lugar: um app instalado ou uma pasta. */
@Composable
internal fun entryAt(key: AppKey?, apps: Map<AppKey, AppEntry>): AppEntry? {
    if (key == null) return null
    val folder = key.folderId ?: return apps.keys.current(key)?.let(apps::get)
    return LocalFolders.current.firstOrNull { it.id == folder }?.takeIf { it.apps.isNotEmpty() }?.let { AppEntry(key, it.name, spoken = it.name.ifEmpty { stringResource(R.string.folder) }) }
}

/** Os primeiros apps da pasta, em miniatura. */
@Composable
internal fun FolderIcon(id: String, sizeDp: Int) {
    val apps = LocalFolders.current.firstOrNull { it.id == id }?.apps.orEmpty().take(PREVIEW)
    val shape = folderShape()
    // Nos formatos sem cantos cabe menos.
    val small = if (shape == panelShape()) sizeDp * 3 / 8 else sizeDp * 5 / 16
    Box(Modifier.size(sizeDp.dp).themedPanel(shape), Alignment.Center) {
        CompositionLocalProvider(LocalIconOnLight provides isLight(LocalColors.current.surface)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (pair in apps.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { for (app in pair) AppIcon(app, small) }
            }
        }
    }
}

private const val FOLDER_MILLIS = 280

/**
 * A pasta aberta. Fica na mesma janela da tela inicial para dar para arrastar apps para fora dela.
 * Cresce de [origin], o ícone dela, e volta para lá quando [open] deixa de valer; [onClosed] avisa que já sumiu.
 */
@Composable
internal fun FolderPanel(
    folder: Folder,
    iconSize: Int,
    apps: Map<AppKey, AppEntry>,
    onClose: () -> Unit,
    onLaunch: (AppKey) -> Unit,
    onTakeOut: (AppKey) -> Unit,
    onAdd: (() -> Unit)?,
    onRename: () -> Unit,
    open: Boolean = true,
    origin: Rect? = null,
    onClosed: () -> Unit = {},
    inDrawer: Boolean = false,
    onUnlock: () -> Unit = {},
    /** Nulo quando não há o que oferecer: a pasta já está na tela inicial, ou a grade não aparece. */
    onAddHome: ((AppKey) -> Unit)? = null,
) {
    BackHandler(enabled = open, onBack = onClose)
    val millis = (FOLDER_MILLIS * LocalMotion.current.factor).toInt()
    val shown = remember { Animatable(if (millis == 0) 1f else 0f) }
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(open) {
        val target = if (open) 1f else 0f
        if (millis == 0) shown.snapTo(target) else shown.animateTo(target, tween(millis, easing = FastOutSlowInEasing))
        if (!open) closed()
    }
    val drag = LocalHomeDrag.current
    DisposableEffect(drag) {
        val cover = { shown.value > 0.5f }
        drag?.cover = cover
        onDispose { if (drag?.cover === cover) drag.cover = null }
    }
    var place by remember { mutableStateOf(Rect.Zero) }
    val colors = LocalColors.current
    val close = stringResource(R.string.close_folder)
    Box(
        Modifier.fillMaxSize().preferredFrameRate(FrameRateCategory.High)
            .drawBehind { drawRect(Color.Black, alpha = 0.45f * shown.value) }
            // Fechando, os toques já são da tela inicial.
            .then(
                if (open) {
                    Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = close, onClick = onClose)
                } else {
                    Modifier
                },
            ),
        Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp).fillMaxWidth().onGloballyPositioned { place = it.boundsInRoot() }
                // Só a camada pronta muda de tamanho: nada é medido de novo a cada quadro.
                .graphicsLayer {
                    val now = shown.value
                    val small = if (origin == null || place.width == 0f) 0.8f else origin.width / place.width
                    scaleX = small + (1 - small) * now
                    scaleY = scaleX
                    if (origin != null) {
                        translationX = (origin.center.x - place.center.x) * (1 - now)
                        translationY = (origin.center.y - place.center.y) * (1 - now)
                    }
                    alpha = (now * 3).coerceAtMost(1f)
                }
                .testTag("pasta").themedPanel()
                // Tocar entre os apps não fecha.
                .pointerInput(Unit) { detectTapGestures {} }.padding(12.dp),
        ) {
            Text(
                folder.name.ifEmpty { stringResource(R.string.name_folder) },
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.rename), onClick = onRename)
                    .padding(12.dp).semantics { heading() },
                color = Color(if (folder.name.isEmpty()) softText(colors.text, colors.surface) else colors.text),
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
            val inside = folder.apps.mapNotNull { key -> apps.keys.current(key)?.let(apps::get)?.let { key to it } }.distinctBy { it.second.key }
            LazyVerticalGrid(
                GridCells.Fixed(COLUMNS), Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(inside) { (key, app) ->
                    CompositionLocalProvider(LocalIconOnLight provides isLight(colors.surface)) {
                        FolderApp(folder.id, key, app, iconSize, inDrawer, onLaunch, onUnlock, onAddHome) { onTakeOut(key) }
                    }
                }
            }
            if (onAdd != null) TextButton(onAdd, Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(if (inDrawer) R.string.add_apps else R.string.add_app), color = Color(colors.accent))
            }
        }
    }
}

@Composable
private fun FolderApp(folder: String, key: AppKey, app: AppEntry, iconSize: Int, inDrawer: Boolean, onLaunch: (AppKey) -> Unit, onUnlock: () -> Unit, onAddHome: ((AppKey) -> Unit)?, onTakeOut: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val locked = LocalHomeLocked.current && !inDrawer
    val drag = LocalHomeDrag.current
    val held = remember { Held() }
    Column(
        Modifier.fillMaxWidth().noting(held).spoken(app, labelShown = true).spokenBadge(app.key).combinedClickable(
            onClick = { onLaunch(app.key) },
            onLongClick = {
                menu = true
                if (!locked) drag?.arm(DragItem(key, from = null, folder = folder, drawer = inDrawer), held.pointer) { menu = false }
            },
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app.key, iconSize)
        Text(
            app.label, Modifier.padding(top = 6.dp, start = 3.dp, end = 3.dp),
            color = Color(LocalColors.current.text), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            // Uma palavra maior que o lugar passa para a outra linha com hífen.
            style = MaterialTheme.typography.labelMedium.copy(lineBreak = LineBreak.Heading, hyphens = Hyphens.Auto, localeList = LocaleList("pt-BR")),
        )
        ItemMenu(
            open = menu,
            onDismiss = { menu = false },
            app = app.key,
            items = listOfNotNull(
                // A chave do app instalado, que pode não ser a que a pasta guardou.
                onAddHome?.let { add -> MenuItem(stringResource(R.string.add_to_home)) { add(app.key) } },
                if (locked) MenuItem(stringResource(R.string.unlock_home), action = onUnlock) else MenuItem(stringResource(R.string.take_out), action = onTakeOut),
            ),
        )
    }
}

@Composable
internal fun FolderNameDialog(folder: Folder, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(folder.name) }
    ThemedDialog(
        stringResource(R.string.folder_name), stringResource(R.string.save),
        onConfirm = { onRename(name) }, onDismiss = onDismiss,
    ) { TextInput(name, stringResource(R.string.folder_name), Modifier.testTag("nome"), onDone = { onRename(name) }, focus = true) { name = it } }
}
