package dev.muryo.launcher.settings

fun MuryoSettings.addFont(font: ImportedFont): MuryoSettings = copy(fonts = fonts + font)

/** Quem usava a fonte apagada volta ao padrão. */
fun MuryoSettings.deleteFont(id: String): MuryoSettings = copy(
    fonts = fonts.filterNot { it.id == id },
    launcherFontId = launcherFontId.takeIf { it != id },
    clockFontId = clockFontId.takeIf { it != id },
)

/** Volta aos ícones originais se o pack escolhido foi desinstalado. */
fun MuryoSettings.withoutMissingPack(installed: Set<String>): MuryoSettings =
    if (iconPack == null || iconPack in installed) this else copy(iconPack = null)
