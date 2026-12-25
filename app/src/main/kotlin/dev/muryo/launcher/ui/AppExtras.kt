package dev.muryo.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.muryo.launcher.R
import dev.muryo.launcher.apps.AppOwner
import dev.muryo.launcher.apps.AppShortcut
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.folderId
import kotlinx.coroutines.withTimeoutOrNull

/** Mais que isso não caberia no menu em telas pequenas. */
private const val MAX_SHORTCUTS = 4
private const val SHORTCUT_WAIT_MS = 200L

class ShortcutHost(val load: suspend (AppKey) -> List<AppShortcut>, val open: (AppKey, String) -> Unit)

val LocalShortcuts = staticCompositionLocalOf<ShortcutHost?> { null }

/** `null` enquanto os atalhos são lidos: o menu espera um instante por eles, para não mudar de lugar já aberto. */
@Composable
internal fun shortcutItems(key: AppKey): List<MenuItem>? {
    val host = LocalShortcuts.current ?: return emptyList()
    val found by produceState<List<MenuItem>?>(null, key, host) {
        val list = withTimeoutOrNull(SHORTCUT_WAIT_MS) { host.load(key) }.orEmpty()
        value = list.take(MAX_SHORTCUTS).map { MenuItem(it.label) { host.open(key, it.id) } }
    }
    return found
}

private val noBadges = mutableStateOf(emptySet<AppOwner>())

/** Apps com notificação. É um estado para que só a bolinha seja redesenhada quando ele muda. */
val LocalBadges = staticCompositionLocalOf<State<Set<AppOwner>>> { noBadges }

private fun AppKey.owner() = AppOwner(packageName, userSerial)

@Composable
internal fun Modifier.badge(key: AppKey): Modifier {
    val badges = LocalBadges.current
    val colors = LocalColors.current
    return drawWithContent {
        drawContent()
        if (key.owner() !in badges.value) return@drawWithContent
        val radius = size.minDimension / 9
        val center = Offset(size.width - radius, radius)
        // O anel separa a bolinha de um ícone da mesma cor.
        drawCircle(Color(colors.background), radius * 1.35f, center)
        drawCircle(Color(colors.alert), radius, center)
    }
}

@Composable
internal fun Modifier.spokenBadge(key: AppKey): Modifier {
    val badges = LocalBadges.current
    val folders = LocalFolders.current
    val text = stringResource(R.string.has_notification)
    // Uma notificação de outro app não refaz este lugar.
    val marked by remember(key, badges, folders) {
        val apps = key.folderId?.let { id -> folders.firstOrNull { it.id == id }?.apps.orEmpty() } ?: listOf(key)
        val owners = apps.map { it.owner() }
        derivedStateOf { owners.any { it in badges.value } }
    }
    return if (marked) semantics { stateDescription = text } else this
}
