package dev.muryo.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.theme.readableText
import dev.muryo.launcher.theme.softText
import dev.muryo.launcher.ui.LocalBorders
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.keepTextScale
import dev.muryo.launcher.ui.panelShape

private val SIDE = 20.dp

@Composable
fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(start = SIDE, end = SIDE, top = 24.dp, bottom = 4.dp).semantics { heading() },
        color = Color(LocalColors.current.accent), style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
fun Hint(text: String) {
    Text(
        text, Modifier.padding(horizontal = SIDE, vertical = 6.dp),
        color = Color(LocalColors.current.text), style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun Label(title: String, hint: String?, modifier: Modifier = Modifier, color: Color = Color(LocalColors.current.text)) {
    Column(modifier) {
        Text(title, color = color, style = MaterialTheme.typography.bodyLarge)
        if (hint != null) {
            Text(hint, color = LocalColors.current.let { Color(softText(it.text, it.background)) }, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Poucas opções lado a lado. */
@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, hint: String? = null, onSelect: (T) -> Unit) {
    val colors = LocalColors.current
    val shape = RoundedCornerShape(LocalBorders.current.cornerDp.coerceAtMost(24f).dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 10.dp)) {
        Label(title, hint)
        FlowRow(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for ((value, text) in options) {
                val on = value == selected
                val fill = if (on) colors.accent else colors.surface
                val ink = if (on) readableText(colors.background, listOf(colors.accent)) else colors.text
                Box(
                    Modifier
                        .clip(shape)
                        .background(Color(fill))
                        .border(1.dp, Color(if (on) colors.accent else colors.surface2), shape)
                        .selectable(on, role = Role.RadioButton) { onSelect(value) }
                        .heightIn(min = 48.dp).widthIn(min = 52.dp)
                        .padding(horizontal = 14.dp),
                    Alignment.Center,
                ) {
                    Text(text, color = Color(ink), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(horizontal = SIDE, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, hint, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

/** [onPreview] acompanha o dedo; [onCommit] só é chamado ao soltar. */
@Composable
fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onPreview: (Float) -> Unit = {},
    onCommit: (Float) -> Unit,
) {
    var position by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = SIDE, vertical = 8.dp)) {
        Row {
            Label(title, null, Modifier.weight(1f))
            Text(format(position), color = Color(LocalColors.current.text), style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            value = position,
            onValueChange = {
                position = it
                onPreview(it)
            },
            onValueChangeFinished = { onCommit(position) },
            valueRange = range,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
fun ActionRow(
    title: String,
    hint: String? = null,
    alert: Boolean = false,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = LocalColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = SIDE, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(title, hint, Modifier.weight(1f), Color(if (alert) colors.alert else colors.text))
        trailing()
    }
}

/** Um item de uma lista de escolha única. */
@Composable
fun RadioRow(
    title: String,
    selected: Boolean,
    hint: String? = null,
    description: String? = null,
    titleStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    trailing: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    val colors = LocalColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .selectable(selected, role = Role.RadioButton, onClick = onClick)
                .semantics { if (description != null) contentDescription = description }
                .heightIn(min = 56.dp).padding(start = SIDE, end = 8.dp, top = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected, onClick = null)
            Column {
                Text(title, color = Color(colors.text), style = titleStyle)
                if (hint != null) {
                    Text(hint, color = Color(colors.text).copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        trailing()
    }
}

/** Janela com a superfície e os cantos do tema. */
@Composable
fun ThemedDialog(
    title: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmEnabled: Boolean = true,
    alert: Boolean = false,
    cancel: Boolean = true,
    /** Uma segunda resposta, no lugar de "Cancelar". */
    second: Pair<String, () -> Unit>? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalColors.current
    val scaled = keepTextScale()
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = panelShape(),
        containerColor = Color(colors.surface),
        titleContentColor = Color(colors.text),
        textContentColor = Color(colors.text),
        title = title?.let { { scaled { Text(it) } } },
        text = { scaled(content) },
        confirmButton = {
            TextButton(onConfirm, enabled = confirmEnabled) {
                scaled { if (alert) Text(confirm, color = Color(colors.alert)) else Text(confirm) }
            }
        },
        dismissButton = if (cancel) {
            { TextButton(second?.second ?: onDismiss) { scaled { Text(second?.first ?: stringResource(R.string.cancel)) } } }
        } else {
            null
        },
    )
}

/** Só mostra; a ação fica em [trailing]. */
@Composable
fun InfoRow(title: String, hint: String, titleStyle: TextStyle, trailing: @Composable () -> Unit) {
    val colors = LocalColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = SIDE, end = 8.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(colors.text), style = titleStyle)
            Text(hint, color = Color(colors.text).copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
        }
        trailing()
    }
}

/** Campo de uma linha com as bordas do tema. */
@Composable
fun TextInput(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    onDone: (() -> Unit)? = null,
    focus: Boolean = false,
    onChange: (String) -> Unit,
) {
    // O cursor começa no fim do texto que já existe.
    var typed by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val requester = remember { FocusRequester() }
    if (focus) LaunchedEffect(requester) { requester.requestFocus() }
    val colors = LocalColors.current
    val shape = RoundedCornerShape(LocalBorders.current.cornerDp.coerceAtMost(24f).dp)
    BasicTextField(
        if (typed.text == value) typed else typed.copy(text = value),
        {
            typed = it
            if (it.text != value) onChange(it.text)
        },
        modifier
            .focusRequester(requester)
            .fillMaxWidth()
            .semantics { contentDescription = label }
            .clip(shape)
            .background(Color(colors.surface2))
            .border(1.dp, Color(if (error) colors.alert else colors.border), shape)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(readableText(colors.text, listOf(colors.surface2)))),
        cursorBrush = SolidColor(Color(colors.accent)),
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (onDone != null) onDone() else defaultKeyboardAction(ImeAction.Done) }),
    )
}

/** "Cancelar" e "Salvar" no fim de um editor. */
@Composable
fun SaveRow(enabled: Boolean, onSave: () -> Unit, onDismiss: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.End) {
        TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        TextButton(onSave, enabled = enabled) { Text(stringResource(R.string.save)) }
    }
}
