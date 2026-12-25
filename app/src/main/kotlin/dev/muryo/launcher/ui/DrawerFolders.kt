package dev.muryo.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.settings.folderKey
import dev.muryo.launcher.ui.settings.ThemedDialog
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** O que muda as pastas da gaveta. Vem dos menus dela ou de um app solto pelo dedo. */
sealed interface DrawerFolderEvent : HomeEvent, DrawerEvent {
    data class Join(val key: AppKey, val onto: AppKey) : DrawerFolderEvent
    data class Start(val key: AppKey) : DrawerFolderEvent
    /** [folder] nulo é uma pasta nova. */
    data class Fill(val folder: String?, val name: String, val apps: List<AppKey>, val listed: Set<AppKey>) : DrawerFolderEvent
    data class TakeOut(val folder: String, val key: AppKey) : DrawerFolderEvent
    data class Rename(val folder: String, val name: String) : DrawerFolderEvent
    data class Undo(val folder: String) : DrawerFolderEvent
}

private const val MARK_MILLIS = 160

/** Um app ou pasta da gaveta que recebe o app solto em cima. */
@Composable
internal fun Modifier.joinTarget(key: AppKey): Modifier {
    val drag = LocalHomeDrag.current ?: return this
    val here by remember(drag, key) { derivedStateOf { drag.onto == key } }
    val mark by animateFloatAsState(if (here) 1f else 0f, tween((MARK_MILLIS * LocalMotion.current.factor).toInt()), label = "juntar")
    val accent = Color(LocalColors.current.accent)
    DisposableEffect(drag, key) { onDispose { drag.cells.remove(key) } }
    return onGloballyPositioned { drag.cells[key] = it }.drawBehind {
        if (mark > 0f) drawCircle(accent.copy(alpha = 0.5f * mark), size.minDimension / 2 * (0.6f + 0.4f * mark))
    }
}

private const val SCROLL_AFTER_MS = 250L
private val SCROLL_EDGE = 56.dp
private val SCROLL_STEP = 9.dp

/** Com um app no dedo perto do alto ou do fim da lista, ela rola sozinha. */
@Composable
internal fun ScrollWhileDragging(list: ScrollableState, area: () -> Rect) {
    val drag = LocalHomeDrag.current ?: return
    val density = LocalDensity.current
    LaunchedEffect(drag, list) {
        val edge = with(density) { SCROLL_EDGE.toPx() }
        val step = with(density) { SCROLL_STEP.toPx() }
        snapshotFlow {
            val at = drag.finger.y
            val place = area()
            when {
                !drag.inDrawer || at !in place.top..place.bottom -> 0
                at < place.top + edge -> -1
                at > place.bottom - edge -> 1
                else -> 0
            }
        }.collectLatest { side ->
            if (side == 0) return@collectLatest
            delay(SCROLL_AFTER_MS)
            do {
                withFrameNanos {}
                val moved = list.scrollBy(side * step)
                drag.aim()
            } while (moved != 0f)
        }
    }
}

/** Fica no lugar da busca durante o arraste: passar por aqui fecha a gaveta e leva o app para a tela inicial. */
@Composable
internal fun ToHomeArea(drag: HomeDrag) {
    DisposableEffect(drag) { onDispose { drag.exit = Rect.Zero } }
    Box(
        Modifier.fillMaxWidth().testTag("para-a-tela").onGloballyPositioned { drag.exit = it.boundsInRoot() }
            .themedPanel().padding(horizontal = 18.dp, vertical = 14.dp),
        Alignment.Center,
    ) {
        Text(
            stringResource(R.string.drag_to_home), color = Color(LocalColors.current.accent), textAlign = TextAlign.Center,
            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
internal fun DrawerFolderCell(id: String, onOpen: (Rect?) -> Unit, onAdd: () -> Unit, onRename: () -> Unit, onUndo: () -> Unit, content: @Composable () -> Unit) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val place = remember { arrayOfNulls<Rect>(1) }
    Box(
        Modifier.fillMaxWidth().testTag("pasta-da-gaveta").joinTarget(folderKey(id)).onGloballyPositioned { place[0] = it.boundsInRoot() }
            .combinedClickable(onClick = { onOpen(place[0]) }, onLongClick = { menu = true }),
        Alignment.Center,
    ) {
        content()
        ItemMenu(
            open = menu,
            onDismiss = { menu = false },
            items = listOf(
                MenuItem(stringResource(R.string.add_apps), action = onAdd),
                MenuItem(stringResource(R.string.rename), action = onRename),
                MenuItem(stringResource(R.string.undo_folder), action = onUndo),
            ),
        )
    }
}

/** O caminho por botões: escolher uma pasta da gaveta ou começar outra. */
@Composable
internal fun PickFolderDialog(key: AppKey, onDismiss: () -> Unit, onEvent: (DrawerFolderEvent) -> Unit) {
    ThemedDialog(
        stringResource(R.string.put_in_folder), stringResource(R.string.new_folder),
        onConfirm = { onEvent(DrawerFolderEvent.Start(key)) }, onDismiss = onDismiss,
    ) {
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            for (folder in LocalFolders.current) {
                Row(
                    Modifier.fillMaxWidth().testTag("escolher-pasta").clickable { onEvent(DrawerFolderEvent.Join(key, folderKey(folder.id))) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(folderKey(folder.id), 36)
                    Text(
                        folder.name.ifEmpty { stringResource(R.string.folder) }, Modifier.padding(start = 14.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
