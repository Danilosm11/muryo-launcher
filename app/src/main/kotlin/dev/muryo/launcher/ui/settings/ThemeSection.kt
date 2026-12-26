package dev.muryo.launcher.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.BORDER_WIDTH_RANGE
import dev.muryo.launcher.settings.BuiltInThemes
import dev.muryo.launcher.settings.CORNER_RANGE
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.MuryoTheme
import dev.muryo.launcher.settings.SpecialThemes
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.settings.ThemeOrigin
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.theme.ImportResult
import dev.muryo.launcher.theme.MIN_CONTRAST
import dev.muryo.launcher.theme.addTheme
import dev.muryo.launcher.theme.applyTheme
import dev.muryo.launcher.theme.contrast
import dev.muryo.launcher.theme.deleteTheme
import dev.muryo.launcher.theme.duplicateTheme
import dev.muryo.launcher.theme.editActiveTheme
import dev.muryo.launcher.theme.renameTheme
import dev.muryo.launcher.theme.toHex
import dev.muryo.launcher.ui.ItemMenu
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.MenuItem
import kotlin.math.roundToInt

private enum class ColorSlot(
    @StringRes val title: Int,
    val get: (ThemeColors) -> Int,
    val set: (ThemeColors, Int) -> ThemeColors,
    /** Se mudar esta cor pode deixar o texto ilegível. */
    val affectsText: Boolean = false,
) {
    BACKGROUND(R.string.color_background, { it.background }, { c, v -> c.copy(background = v) }, true),
    SURFACE(R.string.color_surface, { it.surface }, { c, v -> c.copy(surface = v) }, true),
    SURFACE2(R.string.color_surface2, { it.surface2 }, { c, v -> c.copy(surface2 = v) }, true),
    TEXT(R.string.color_text, { it.text }, { c, v -> c.copy(text = v) }, true),
    ACCENT(R.string.color_accent, { it.accent }, { c, v -> c.copy(accent = v) }, true),
    BORDER(R.string.color_border, { it.border }, { c, v -> c.copy(border = v) }),
    ALERT(R.string.color_alert, { it.alert }, { c, v -> c.copy(alert = v) }, true),
    ;

    fun hardToRead(colors: ThemeColors, candidate: Int): Boolean {
        if (!affectsText) return false
        val new = set(colors, candidate)
        return when (this) {
            // Usadas para escrever: títulos, "Apagar", letras da lista.
            TEXT, ACCENT, ALERT -> listOf(new.background, new.surface).any { contrast(candidate, it) < MIN_CONTRAST }
            else -> contrast(new.text, candidate) < MIN_CONTRAST
        }
    }
}

/** A prévia fica fixa no topo; o resto rola. */
@Composable
fun ThemeSection(
    settings: MuryoSettings,
    onUpdate: SettingsUpdate,
    result: ImportResult?,
    onImport: () -> Unit,
    onImportSeen: () -> Unit,
    onWallpaper: (MuryoTheme) -> Unit = {},
) {
    val active = settings.activeTheme
    var draft by remember(active) { mutableStateOf(active) }
    val scroll = rememberScrollState()
    var editing by remember { mutableStateOf<ColorSlot?>(null) }
    var special by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        ThemePreview(draft)
        editing?.let { slot ->
            ColorEditor(
                stringResource(slot.title), slot.get(active.colors),
                hardToRead = { slot.hardToRead(active.colors, it) },
                onPreview = { draft = active.copy(colors = slot.set(active.colors, it)) },
                onSave = { color ->
                    editing = null
                    onUpdate { all -> all.editActiveTheme { it.copy(colors = slot.set(it.colors, color)) } }
                },
                onDismiss = {
                    editing = null
                    draft = active
                },
            )
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Heading(stringResource(R.string.my_themes))
            for (theme in BuiltInThemes - SpecialThemes.toSet() + settings.themes) {
                key(theme.id) { ThemeRow(theme, selected = theme.id == active.id, onUpdate) }
            }
            ActionRow(stringResource(R.string.import_theme), stringResource(R.string.import_theme_hint), onClick = onImport)

            Heading(stringResource(R.string.special_themes))
            Hint(stringResource(R.string.special_themes_hint))
            for (theme in SpecialThemes) {
                key(theme.id) { ThemeRow(theme, selected = theme.id == active.id, onUpdate) { special = theme.id } }
            }

            Heading(stringResource(R.string.borders))
            SliderRow(
                stringResource(R.string.corners), active.borders.cornerDp, CORNER_RANGE,
                format = { "${it.roundToInt()} dp" },
                onPreview = { draft = draft.copy(borders = draft.borders.copy(cornerDp = it)) },
            ) { value ->
                val corner = value.roundToInt().toFloat()
                onUpdate { all -> all.editActiveTheme { it.copy(borders = it.borders.copy(cornerDp = corner)) } }
            }
            SliderRow(
                stringResource(R.string.thickness), active.borders.widthDp, BORDER_WIDTH_RANGE,
                format = { "%.1f dp".format(halves(it)) },
                onPreview = { draft = draft.copy(borders = draft.borders.copy(widthDp = it)) },
            ) { value ->
                onUpdate { all -> all.editActiveTheme { it.copy(borders = it.borders.copy(widthDp = halves(value))) } }
            }

            Heading(stringResource(R.string.finish))
            Hint(stringResource(R.string.finish_hint))
            SliderRow(
                stringResource(R.string.glass), active.finish.glass, 0f..1f,
                format = { "${(it * 100).roundToInt()}%" },
                onPreview = { draft = draft.copy(finish = draft.finish.copy(glass = it)) },
            ) { value ->
                onUpdate { all -> all.editActiveTheme { it.copy(finish = it.finish.copy(glass = value)) } }
            }
            SliderRow(
                stringResource(R.string.gloss), active.finish.gloss, 0f..1f,
                format = { "${(it * 100).roundToInt()}%" },
                onPreview = { draft = draft.copy(finish = draft.finish.copy(gloss = it)) },
            ) { value ->
                onUpdate { all -> all.editActiveTheme { it.copy(finish = it.finish.copy(gloss = value)) } }
            }

            Heading(stringResource(R.string.colors))
            for (slot in ColorSlot.entries) {
                val color = slot.get(active.colors)
                ActionRow(stringResource(slot.title), toHex(color), trailing = { Swatch(color, 32) }) { editing = slot }
            }
        }
    }

    SpecialThemes.firstOrNull { it.id == special }?.let { theme ->
        ThemedDialog(
            theme.name, stringResource(R.string.with_wallpaper),
            onConfirm = {
                special = null
                onUpdate { it.applyTheme(theme.id) }
                onWallpaper(theme)
            },
            onDismiss = { special = null },
            second = stringResource(R.string.only_colors) to {
                special = null
                onUpdate { it.applyTheme(theme.id) }
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SpecialPreview(theme, Modifier.weight(1f, fill = false))
                Text(stringResource(R.string.with_wallpaper_hint), textAlign = TextAlign.Center)
            }
        }
    }

    when (result) {
        null -> Unit
        ImportResult.Invalid -> ThemedDialog(
            null, stringResource(R.string.ok), onImportSeen, onImportSeen, cancel = false,
        ) { Text(stringResource(R.string.theme_invalid)) }
        is ImportResult.Ok -> ThemedDialog(
            result.theme.name, stringResource(R.string.apply),
            onConfirm = {
                onUpdate { it.addTheme(result.theme, activate = true) }
                onImportSeen()
            },
            onDismiss = onImportSeen,
        ) { ThemePreview(result.theme) }
    }
}

/** Espessura de meio em meio dp. */
private fun halves(value: Float) = (value * 2).roundToInt() / 2f

private enum class ThemeDialog { RENAME, DELETE }

@Composable
private fun ThemeRow(
    theme: MuryoTheme,
    selected: Boolean,
    onUpdate: SettingsUpdate,
    onPick: () -> Unit = { onUpdate { it.applyTheme(theme.id) } },
) {
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ThemeDialog?>(null) }
    val own = theme.origin != ThemeOrigin.BUILT_IN

    RadioRow(
        theme.name, selected,
        trailing = {
            Swatches(theme.colors)
            Box {
                IconButton({ menu = true }) {
                    Icon(
                        painterResource(R.drawable.ic_more), stringResource(R.string.theme_options, theme.name),
                        tint = Color(LocalColors.current.text),
                    )
                }
                ItemMenu(
                    menu, { menu = false },
                    buildList {
                        if (own) add(MenuItem(stringResource(R.string.rename)) { dialog = ThemeDialog.RENAME })
                        add(MenuItem(stringResource(R.string.duplicate)) { onUpdate { it.duplicateTheme(theme.id) } })
                        if (own) add(MenuItem(stringResource(R.string.delete), alert = true) { dialog = ThemeDialog.DELETE })
                    },
                )
            }
        },
        onClick = onPick,
    )

    when (dialog) {
        null -> Unit
        ThemeDialog.RENAME -> {
            var name by remember { mutableStateOf(theme.name) }
            val save = {
                dialog = null
                onUpdate { it.renameTheme(theme.id, name) }
            }
            // O teclado encolhe a tela: rola até o botão de salvar aparecer também.
            val whole = remember { BringIntoViewRequester() }
            val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
            LaunchedEffect(keyboard) { whole.bringIntoView() }
            Column(Modifier.padding(horizontal = 20.dp).bringIntoViewRequester(whole)) {
                TextInput(
                    name, stringResource(R.string.theme_name), Modifier.testTag("nome"),
                    onDone = { if (name.isNotBlank()) save() }, focus = true,
                ) { name = it }
                SaveRow(
                    enabled = name.isNotBlank(),
                    onSave = save,
                    onDismiss = { dialog = null },
                )
            }
        }
        ThemeDialog.DELETE -> ThemedDialog(
            null, stringResource(R.string.delete),
            onConfirm = {
                dialog = null
                onUpdate { it.deleteTheme(theme.id) }
            },
            onDismiss = { dialog = null },
            alert = true,
        ) { Text(stringResource(R.string.delete_theme_text, theme.name)) }
    }
}
