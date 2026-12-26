package dev.muryo.launcher.ui.settings

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.LayoutPreset
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.resetKeepingLibrary
import dev.muryo.launcher.settings.withPreset

typealias SettingsUpdate = ((MuryoSettings) -> MuryoSettings) -> Unit

enum class Section(@StringRes val title: Int) {
    HOME(R.string.section_home),
    DRAWER(R.string.section_drawer),
    THEME(R.string.section_theme),
    ICONS(R.string.section_icons),
    FONT(R.string.section_font),
    WALLPAPER(R.string.section_wallpaper),
    ANIMATION(R.string.section_animation),
    GESTURES(R.string.section_gestures),
}

private val PRESETS = listOf(
    LayoutPreset.A to R.string.layout_a_hint,
    LayoutPreset.B to R.string.layout_b_hint,
    LayoutPreset.C to R.string.layout_c_hint,
)

/** [onMakeDefault] é `null` quando o Muryo já é o launcher padrão. */
@Composable
fun SettingsRoot(
    settings: MuryoSettings,
    onUpdate: SettingsUpdate,
    onSection: (Section) -> Unit,
    onMakeDefault: (() -> Unit)? = null,
    onExport: () -> Unit = {},
    onImport: () -> Unit = {},
) {
    var confirmReset by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }

    if (onMakeDefault != null) ActionRow(stringResource(R.string.make_default), onClick = onMakeDefault)
    for (section in Section.entries) ActionRow(stringResource(section.title)) { onSection(section) }

    Heading(stringResource(R.string.layouts))
    Hint(stringResource(R.string.layouts_hint))
    for ((preset, hint) in PRESETS) {
        RadioRow(preset.name, selected = settings == settings.withPreset(preset), hint = stringResource(hint)) {
            onUpdate { it.withPreset(preset) }
        }
    }

    Heading(stringResource(R.string.settings_file))
    ActionRow(stringResource(R.string.export_settings), onClick = onExport)
    ActionRow(stringResource(R.string.import_settings)) { confirmImport = true }
    if (confirmImport) {
        ThemedDialog(
            title = null,
            confirm = stringResource(R.string.choose_file),
            onConfirm = {
                confirmImport = false
                onImport()
            },
            onDismiss = { confirmImport = false },
        ) { Text(stringResource(R.string.import_settings_text)) }
    }
    ActionRow(stringResource(R.string.reset), alert = true) { confirmReset = true }
    if (confirmReset) {
        ThemedDialog(
            title = null,
            confirm = stringResource(R.string.reset_confirm),
            onConfirm = {
                confirmReset = false
                onUpdate { it.resetKeepingLibrary() }
            },
            onDismiss = { confirmReset = false },
            alert = true,
        ) { Text(stringResource(R.string.reset_text)) }
    }
}
