package dev.muryo.launcher.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.ui.AppIcon
import dev.muryo.launcher.ui.themedPanel

private const val SAMPLE = 5

/** [packs] é `null` enquanto a lista é lida. */
@Composable
fun IconSection(settings: MuryoSettings, onUpdate: SettingsUpdate, packs: List<IconPackInfo>?, badges: Boolean = false, onBadges: () -> Unit = {}) {
    val sample = (settings.home.dockApps.orEmpty() + settings.home.rowApps).filterNotNull().filter { it.folderId == null }.distinct().take(SAMPLE)
    if (sample.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).themedPanel()
                .padding(vertical = 12.dp).clearAndSetSemantics {},
            Arrangement.SpaceEvenly,
        ) { for (key in sample) AppIcon(key, settings.drawer.iconSizeDp.coerceAtMost(56)) }
    }

    SwitchRow(
        stringResource(R.string.tint_icons), settings.tintIcons, stringResource(R.string.tint_icons_hint),
    ) { on -> onUpdate { it.copy(tintIcons = on) } }

    // Quem liga e desliga é o Android, na tela dele.
    SwitchRow(stringResource(R.string.badges), badges, stringResource(R.string.badges_hint)) { onBadges() }

    Heading(stringResource(R.string.icon_pack))
    RadioRow(stringResource(R.string.icons_original), settings.iconPack == null) { onUpdate { it.copy(iconPack = null) } }
    for (pack in packs.orEmpty()) {
        RadioRow(pack.label, settings.iconPack == pack.packageName) { onUpdate { it.copy(iconPack = pack.packageName) } }
    }
    val missing = settings.iconPack?.takeIf { chosen -> packs != null && packs.none { it.packageName == chosen } }
    if (missing != null) RadioRow(missing, selected = true, hint = stringResource(R.string.pack_missing)) {}
    if (packs?.isEmpty() == true) Hint(stringResource(R.string.no_packs))
}
