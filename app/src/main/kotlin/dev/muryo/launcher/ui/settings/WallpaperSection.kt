package dev.muryo.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.wallpaper.WallpaperPicker

/** [pickers] é `null` enquanto a lista é lida. */
@Composable
fun WallpaperSection(
    settings: MuryoSettings,
    onUpdate: SettingsUpdate,
    pickers: List<WallpaperPicker>?,
    onChange: () -> Unit,
    onFactory: () -> Unit = {},
) {
    ActionRow(stringResource(R.string.change_wallpaper), onClick = onChange)
    ActionRow(stringResource(R.string.factory_wallpapers), stringResource(R.string.factory_wallpapers_hint), onClick = onFactory)
    Heading(stringResource(R.string.wallpaper_app))
    PickerList(pickers, settings.wallpaperPicker) { picker -> onUpdate { it.copy(wallpaperPicker = picker.id) } }
}

@Composable
fun PickerList(pickers: List<WallpaperPicker>?, selected: String?, onPick: (WallpaperPicker) -> Unit) {
    for (picker in pickers.orEmpty()) RadioRow(picker.label, picker.id == selected, picker.hint) { onPick(picker) }
    if (pickers?.isEmpty() == true) Hint(stringResource(R.string.no_wallpaper_apps))
}
