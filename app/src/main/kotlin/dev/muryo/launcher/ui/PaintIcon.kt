package dev.muryo.launcher.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.IconColor
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.ui.settings.ColorPicker
import dev.muryo.launcher.ui.settings.Swatch
import dev.muryo.launcher.ui.settings.ThemedDialog

/** A cor de cada app que a pessoa pintou. */
internal val LocalIconColors = staticCompositionLocalOf<Map<AppKey, Int>> { emptyMap() }

/** Pergunta a cor de um app; nulo onde não dá para pintar. */
internal val LocalPaintIcon = staticCompositionLocalOf<((AppKey) -> Unit)?> { null }

private val PAINTS = listOf(
    R.string.paint_red to 0xFFF44336.toInt(),
    R.string.paint_orange to 0xFFFF9800.toInt(),
    R.string.paint_yellow to 0xFFFFEB3B.toInt(),
    R.string.paint_green to 0xFF4CAF50.toInt(),
    R.string.paint_cyan to 0xFF26C6DA.toInt(),
    R.string.paint_blue to 0xFF2196F3.toInt(),
    R.string.paint_purple to 0xFF9C6BFF.toInt(),
    R.string.paint_pink to 0xFFFF6FAE.toInt(),
    R.string.paint_white to 0xFFFFFFFF.toInt(),
    R.string.paint_black to 0xFF000000.toInt(),
)

/** Mostra em [content] os ícones já pintados e, com [onPaint], deixa pintar outros. A cor nula volta ao normal. */
@Composable
fun IconPainter(saved: List<IconColor>, apps: Map<AppKey, AppEntry>, onPaint: ((AppKey, Int?) -> Unit)?, content: @Composable () -> Unit) {
    // Uma atualização do app pode ter trocado a entrada dele.
    val colors = remember(saved, apps) { saved.mapNotNull { (key, color) -> apps.keys.current(key)?.let { it to color } }.toMap() }
    var painting by remember(LocalHomePresses.current) { mutableStateOf<AppKey?>(null) }
    val ask: (AppKey) -> Unit = remember(LocalHomePresses.current) { { painting = it } }
    CompositionLocalProvider(LocalIconColors provides colors, LocalPaintIcon provides ask.takeIf { onPaint != null }) {
        content()
        val app = painting?.let(apps::get)
        if (app != null && onPaint != null) {
            PaintDialog(app, colors[app.key], onDismiss = { painting = null }) {
                painting = null
                onPaint(app.key, it)
            }
        }
    }
}

@Composable
private fun PaintDialog(app: AppEntry, current: Int?, onDismiss: () -> Unit, onPaint: (Int?) -> Unit) {
    var color by remember { mutableStateOf(current) }
    ThemedDialog(
        stringResource(R.string.paint_title, app.label), stringResource(R.string.save),
        onConfirm = { onPaint(color) }, onDismiss = onDismiss, confirmEnabled = color != null,
        second = if (current != null) stringResource(R.string.paint_clear) to { onPaint(null) } else null,
    ) { PaintChoices(app.key, color) { color = it } }
}

/** O ícone como vai ficar e as cores. [onColor] recebe `null` enquanto o código digitado está incompleto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaintChoices(key: AppKey, color: Int?, onColor: (Int?) -> Unit) {
    val colors = LocalColors.current
    var custom by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
    ) {
        CompositionLocalProvider(LocalIconColors provides if (color != null) mapOf(key to color) else emptyMap()) {
            AppIcon(key, 72)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            for ((name, paint) in listOf(R.string.paint_theme to colors.accent) + PAINTS) {
                val label = stringResource(name)
                val on = paint == color
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .selectable(on, role = Role.RadioButton) {
                            custom = false
                            onColor(paint)
                        }
                        .semantics { contentDescription = label }
                        .then(if (on) Modifier.border(3.dp, Color(colors.text), CircleShape) else Modifier),
                    Alignment.Center,
                ) { Swatch(paint, 36) }
            }
        }
        if (custom) {
            ColorPicker(color ?: colors.accent, onPick = onColor)
        } else {
            TextButton({ custom = true }) { Text(stringResource(R.string.paint_other)) }
        }
    }
}
