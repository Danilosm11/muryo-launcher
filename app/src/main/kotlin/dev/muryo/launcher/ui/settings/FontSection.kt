package dev.muryo.launcher.ui.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.ImportedFont
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.TEXT_SCALE_RANGE
import dev.muryo.launcher.ui.LocalColors
import kotlin.math.roundToInt

/** [families] traz as fontes já lidas, para cada nome aparecer com a própria letra. */
@Composable
fun FontSection(
    settings: MuryoSettings,
    onUpdate: SettingsUpdate,
    families: Map<String, FontFamily>,
    onImport: () -> Unit,
    onDelete: (String) -> Unit,
) {
    var deleting by remember { mutableStateOf<ImportedFont?>(null) }
    val sample = stringResource(R.string.font_sample)

    @Composable
    fun Choices(selected: String?, default: String, describe: Int, onPick: (String?) -> Unit) {
        RadioRow(default, selected == null) { onPick(null) }
        for (font in settings.fonts) {
            RadioRow(
                font.name, selected == font.id,
                description = stringResource(describe, font.name),
                titleStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = families[font.id]),
            ) { onPick(font.id) }
        }
    }

    ActionRow(stringResource(R.string.import_font), stringResource(R.string.import_font_hint), onClick = onImport)
    SliderRow(
        stringResource(R.string.text_size), settings.textScale, TEXT_SCALE_RANGE,
        format = { "${(it * 100).roundToInt()}%" },
    ) { scale -> onUpdate { it.copy(textScale = (scale * 100).roundToInt() / 100f) } }

    Heading(stringResource(R.string.launcher_font))
    Choices(settings.launcherFontId, stringResource(R.string.font_system), R.string.font_use_launcher) { id ->
        onUpdate { it.copy(launcherFontId = id) }
    }
    Heading(stringResource(R.string.clock_font))
    Choices(settings.clockFontId, stringResource(R.string.font_same), R.string.font_use_clock) { id ->
        onUpdate { it.copy(clockFontId = id) }
    }

    if (settings.fonts.isNotEmpty()) Heading(stringResource(R.string.my_fonts))
    for (font in settings.fonts) {
        FontRow(font, sample, families[font.id]) { deleting = font }
    }

    deleting?.let { font ->
        ThemedDialog(
            null, stringResource(R.string.delete),
            onConfirm = {
                deleting = null
                onDelete(font.id)
            },
            onDismiss = { deleting = null },
            alert = true,
        ) { Text(stringResource(R.string.delete_font_text, font.name)) }
    }
}

@Composable
private fun FontRow(font: ImportedFont, sample: String, family: FontFamily?, onDelete: () -> Unit) {
    val description = stringResource(R.string.font_delete, font.name)
    InfoRow(sample, font.name, MaterialTheme.typography.titleLarge.copy(fontFamily = family)) {
        TextButton(onDelete, Modifier.semantics { contentDescription = description }) {
            Text(stringResource(R.string.delete), color = Color(LocalColors.current.alert))
        }
    }
}
