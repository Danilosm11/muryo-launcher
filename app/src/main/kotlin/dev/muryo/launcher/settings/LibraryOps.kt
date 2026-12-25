package dev.muryo.launcher.settings

/** Numera um nome repetido: "Tema", "Tema 2", "Tema 3". */
internal fun uniqueName(name: String, taken: Collection<String>): String =
    if (name !in taken) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it !in taken }

fun MuryoSettings.addFont(font: ImportedFont): MuryoSettings =
    copy(fonts = fonts + font.copy(name = uniqueName(font.name, fonts.map { it.name })))

/** Quem usava a fonte apagada volta ao padrão. */
fun MuryoSettings.deleteFont(id: String): MuryoSettings = copy(
    fonts = fonts.filterNot { it.id == id },
    launcherFontId = launcherFontId.takeIf { it != id },
    clockFontId = clockFontId.takeIf { it != id },
)
