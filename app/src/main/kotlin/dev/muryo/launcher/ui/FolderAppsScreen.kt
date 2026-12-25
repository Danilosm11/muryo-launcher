package dev.muryo.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.Folder
import dev.muryo.launcher.theme.softText
import dev.muryo.launcher.ui.settings.TextInput

/** No fim da lista, puxar não pode fechar a gaveta: a pessoa perderia o que marcou. */
private val keepsDrawer = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

/** A lista de todos os apps, para marcar os que ficam em [folder] ou, com `null`, numa pasta nova. */
@Composable
internal fun FolderAppsScreen(
    folder: Folder?,
    index: SearchIndex,
    hidden: Set<AppKey>,
    onDismiss: () -> Unit,
    onSave: (name: String, apps: List<AppKey>, listed: Set<AppKey>) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val colors = LocalColors.current
    val all = remember(index, hidden) { index.query("", emptyMap()).filter { it.key !in hidden } }
    var chosen by remember { mutableStateOf(folder?.apps.orEmpty().toSet()) }
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val word = stringResource(R.string.folder)
    val homes = LocalFolders.current.filter { it.id != folder?.id }.flatMap { other -> other.apps.map { it to other.name.ifEmpty { word } } }.toMap()
    // Quem já está em outra pasta vai para o fim, sem mudar a ordem entre eles.
    val shown = remember(all, query, homes) {
        val found = if (query.isBlank()) all else index.query(query, emptyMap()).filter { it.key !in hidden }
        found.sortedBy { it.key in homes }
    }
    Column(
        Modifier.fillMaxSize().testTag("escolher-apps").background(Color(colors.background))
            // Os toques não passam para a gaveta, que está atrás.
            .pointerInput(Unit) { detectTapGestures {} }
            .nestedScroll(keepsDrawer)
            .windowInsetsPadding(WindowInsets.systemBars).imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            folder?.name?.ifEmpty { null } ?: stringResource(if (folder == null) R.string.new_folder else R.string.add_apps),
            Modifier.semantics { heading() }, color = Color(colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        if (folder == null) Field(name, stringResource(R.string.folder_name_optional)) { name = it }
        Field(query, stringResource(R.string.search_apps)) { query = it }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(shown, key = { "${it.key.packageName}/${it.key.activity}/${it.key.userSerial}" }) { app ->
                val on = app.key in chosen
                Row(
                    Modifier.fillMaxWidth().testTag("marcar")
                        .toggleable(on, role = Role.Checkbox) { chosen = if (it) chosen + app.key else chosen - app.key }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.key, 40)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(
                            app.label, Modifier.semantics { contentDescription = app.spoken },
                            color = Color(colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                        )
                        homes[app.key]?.let {
                            Text(
                                stringResource(R.string.already_in_folder, it), color = Color(softText(colors.text, colors.background)),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Checkbox(
                        on, onCheckedChange = null, Modifier.size(40.dp),
                        colors = CheckboxDefaults.colors(
                            checkedColor = Color(colors.accent), uncheckedColor = Color(colors.text), checkmarkColor = Color(colors.background),
                        ),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val listed = all.mapTo(HashSet()) { it.key }
            val picked = all.map { it.key }.filter { it in chosen }
            Text(
                pluralStringResource(R.plurals.apps_chosen, picked.size, picked.size), Modifier.weight(1f),
                color = Color(colors.text), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onDismiss) { Text(stringResource(R.string.cancel), color = Color(colors.text)) }
            val ready = folder != null || picked.isNotEmpty()
            TextButton({ onSave(name, picked, listed) }, enabled = ready) {
                Text(stringResource(R.string.save), color = Color(colors.accent).copy(alpha = if (ready) 1f else 0.4f))
            }
        }
    }
}

/** Um campo que diz para que serve enquanto está vazio. */
@Composable
private fun Field(value: String, label: String, onChange: (String) -> Unit) {
    val colors = LocalColors.current
    Box(Modifier.fillMaxWidth(), Alignment.CenterStart) {
        TextInput(value, label, onChange = onChange)
        if (value.isEmpty()) {
            Text(
                label, Modifier.padding(horizontal = 18.dp).clearAndSetSemantics {}, color = Color(softText(colors.text, colors.surface2)),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** Ao lado da busca: começa uma pasta já escolhendo os apps. */
@Composable
internal fun NewFolderButton(onClick: () -> Unit) {
    val label = stringResource(R.string.new_folder)
    Box(
        Modifier.themedPanel().clickable(onClickLabel = label, role = Role.Button, onClick = onClick).semantics { contentDescription = label }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        Alignment.Center,
    ) { Text("+", Modifier.clearAndSetSemantics {}, color = Color(LocalColors.current.accent), style = MaterialTheme.typography.bodyLarge) }
}
