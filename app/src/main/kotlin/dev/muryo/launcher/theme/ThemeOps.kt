package dev.muryo.launcher.theme

import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.BuiltInThemes
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.MuryoTheme
import dev.muryo.launcher.settings.ThemeOrigin
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.uniqueName
import java.util.UUID

private fun newId() = UUID.randomUUID().toString()

fun MuryoSettings.addTheme(t: MuryoTheme, activate: Boolean): MuryoSettings =
    copy(themes = themes + t.copy(name = uniqueName(t.name, (themes + BuiltInThemes).map { it.name })), themeId = if (activate) t.id else themeId)

fun MuryoSettings.applyTheme(id: String): MuryoSettings =
    if ((themes + BuiltInThemes).any { it.id == id }) copy(themeId = id) else this

fun MuryoSettings.renameTheme(id: String, name: String): MuryoSettings {
    val clean = name.trim()
    if (clean.isEmpty()) return this
    return copy(themes = themes.map { if (it.id == id) it.copy(name = clean) else it })
}

fun MuryoSettings.duplicateTheme(id: String): MuryoSettings {
    val source = (themes + BuiltInThemes).firstOrNull { it.id == id } ?: return this
    val copy = source.copy(id = newId(), name = "${source.name} (cópia)", origin = ThemeOrigin.EDITED)
    return addTheme(copy, activate = false)
}

fun MuryoSettings.deleteTheme(id: String): MuryoSettings = copy(
    themes = themes.filterNot { it.id == id },
    themeId = if (themeId == id) BuiltInTheme.id else themeId,
)

/** Muda o tema ativo. Temas importados e o embutido ficam intactos: a mudança vai para uma cópia. */
fun MuryoSettings.editActiveTheme(change: (MuryoTheme) -> MuryoTheme): MuryoSettings {
    val current = activeTheme
    val changed = change(current).copy(id = current.id, origin = current.origin)
    if (changed == current) return this
    if (current.origin == ThemeOrigin.EDITED) {
        return copy(themes = themes.map { if (it.id == current.id) changed else it })
    }
    val edited = changed.copy(id = newId(), name = "${current.name} (editado)", origin = ThemeOrigin.EDITED)
    return addTheme(edited, activate = true)
}
