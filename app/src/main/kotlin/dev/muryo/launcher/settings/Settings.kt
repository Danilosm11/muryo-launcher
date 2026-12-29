package dev.muryo.launcher.settings

import kotlinx.serialization.Serializable

/** Identifica um app: o mesmo pacote pode existir em mais de um perfil. */
@Serializable
data class AppKey(val packageName: String, val activity: String, val userSerial: Long)

enum class SearchPlace { BOTTOM, TOP, HIDDEN }

enum class DrawerLayout { GRID, LIST }

enum class AnimationSpeed(val factor: Float) { NORMAL(1f), FAST(0.5f), OFF(0f) }

enum class ThemeOrigin { BUILT_IN, IMPORTED, EDITED }

/** Cor do texto que fica sobre o wallpaper. */
enum class ClockColor { AUTO, LIGHT, DARK, THEME }

/** [AUTO] deixa cada ícone como o pack, o app ou o tema o faz; [NONE] tira o fundo que o Muryo põe. */
enum class IconShape { AUTO, CIRCLE, SQUIRCLE, ROUNDED, SQUARE, DROP, HEXAGON, NONE, PEBBLE }

/** O que fica atrás das letras escritas sobre o wallpaper. */
enum class TextShadow { AUTO, DARK, LIGHT, NONE }

enum class LayoutPreset { A, B, C }

const val ROW_SLOTS = 4

/** Lugares livres entre o relógio e o dock. */
const val GRID_COLUMNS = 4
const val GRID_ROWS = 5
const val PAGE_SLOTS = GRID_COLUMNS * GRID_ROWS
const val GRID_PAGES = 5
const val GRID_SLOTS = PAGE_SLOTS * GRID_PAGES

@Serializable
data class HomeSettings(
    val search: SearchPlace = SearchPlace.BOTTOM,
    val dockEnabled: Boolean = true,
    val dockCount: Int = 4,
    /** `null` até a primeira abertura, quando o dock recebe os apps padrão. */
    val dockApps: List<AppKey?>? = null,
    val rowEnabled: Boolean = false,
    val rowApps: List<AppKey?> = List(ROW_SLOTS) { null },
    val rowLabels: Boolean = true,
    val clockEnabled: Boolean = true,
    val clockColor: ClockColor = ClockColor.AUTO,
    val gridApps: List<AppKey?> = List(GRID_SLOTS) { null },
    val folders: List<Folder> = emptyList(),
    val widgets: List<HomeWidget> = emptyList(),
    /** Nada na tela inicial sai do lugar nem é removido. */
    val locked: Boolean = false,
)

/** Se há relógio, widget ou nomes de apps direto sobre o wallpaper. */
val HomeSettings.writesOnWallpaper: Boolean
    get() = clockEnabled || rowEnabled || gridApps.any { it != null } || widgets.any { it.own?.look == WidgetLook.MINIMAL }

/** Sem nada escrito no wallpaper, a opção some da tela e a cor volta a seguir o wallpaper. */
val HomeSettings.shownClockColor: ClockColor
    get() = if (writesOnWallpaper) clockColor else ClockColor.AUTO

@Serializable
data class DrawerSettings(
    val layout: DrawerLayout = DrawerLayout.GRID,
    val search: SearchPlace = SearchPlace.BOTTOM,
    val columns: Int = 4,
    val iconSizeDp: Int = 48,
    val showLabels: Boolean = true,
    /** Aparecem antes dos apps, na ordem em que foram criadas. */
    val folders: List<Folder> = emptyList(),
    /** Uma fila com os últimos apps abertos, no alto. */
    val recents: Boolean = false,
    /** As letras do lado, para pular na lista. */
    val letters: Boolean = false,
)

/** Cores em ARGB. */
@Serializable
data class ThemeColors(
    val background: Int,
    val surface: Int,
    val surface2: Int,
    val text: Int,
    val accent: Int,
    val border: Int,
    val alert: Int,
)

@Serializable
data class Borders(val cornerDp: Float = 14f, val widthDp: Float = 2f)

/** O material dos painéis, de 0 a 1: [glass] deixa ver o wallpaper através deles, e [gloss] põe reflexo e luz. */
@Serializable
data class Finish(val glass: Float = 0f, val gloss: Float = 0f)

@Serializable
data class MuryoTheme(
    val id: String,
    val name: String,
    val colors: ThemeColors,
    val borders: Borders,
    /** Uma origem de uma versão mais nova vira esta: sem um padrão, as opções inteiras se perderiam. */
    val origin: ThemeOrigin = ThemeOrigin.IMPORTED,
    val finish: Finish = Finish(),
)

@Serializable
data class ImportedFont(val id: String, val name: String)

val BuiltInTheme = MuryoTheme(
    id = "muryo",
    name = "Muryo",
    colors = ThemeColors(
        background = 0xFF14161B.toInt(),
        surface = 0xFF20242C.toInt(),
        surface2 = 0xFF2D333E.toInt(),
        text = 0xFFE8EAED.toInt(),
        accent = 0xFF7FD1AE.toInt(),
        border = 0xFF7FD1AE.toInt(),
        alert = 0xFFF2777A.toInt(),
    ),
    borders = Borders(),
    origin = ThemeOrigin.BUILT_IN,
)

val DarkTheme = MuryoTheme(
    id = "escuro",
    name = "Escuro",
    colors = ThemeColors(
        background = 0xFF121212.toInt(),
        surface = 0xFF1E1E1E.toInt(),
        surface2 = 0xFF2E2E2E.toInt(),
        text = 0xFFECECEC.toInt(),
        accent = 0xFF8AB4F8.toInt(),
        border = 0xFF3C3C3C.toInt(),
        alert = 0xFFF28B82.toInt(),
    ),
    borders = Borders(cornerDp = 18f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
)

val LightTheme = MuryoTheme(
    id = "claro",
    name = "Claro",
    colors = ThemeColors(
        background = 0xFFF6F6F8.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surface2 = 0xFFE4E5EA.toInt(),
        text = 0xFF1B1B1F.toInt(),
        accent = 0xFF1A5FD0.toInt(),
        border = 0xFFCFD1D8.toInt(),
        alert = 0xFFB3261E.toInt(),
    ),
    borders = Borders(cornerDp = 18f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
)

/** Céu, água e vidro, como nos programas de 2005 a 2012. */
val FrutigerAeroTheme = MuryoTheme(
    id = "frutiger-aero",
    name = "Frutiger Aero",
    colors = ThemeColors(
        background = 0xFFCDEBFA.toInt(),
        surface = 0xFFE3F6FF.toInt(),
        surface2 = 0xFF8FD6F5.toInt(),
        text = 0xFF07364F.toInt(),
        accent = 0xFF075E94.toInt(),
        border = 0xFF5DB9E2.toInt(),
        alert = 0xFFAF2018.toInt(),
    ),
    borders = Borders(cornerDp = 22f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
    finish = Finish(glass = 0.35f, gloss = 1f),
)

/** O vidro azul-escuro das janelas de 2007 a 2009. */
val AeroTheme = MuryoTheme(
    id = "aero",
    name = "Aero",
    colors = ThemeColors(
        background = 0xFF071A2B.toInt(),
        surface = 0xFF0A2238.toInt(),
        surface2 = 0xFF123A5A.toInt(),
        text = 0xFFF6FCFF.toInt(),
        accent = 0xFF6FC4F2.toInt(),
        border = 0xFF4F9CC8.toInt(),
        alert = 0xFFFFA8A0.toInt(),
    ),
    borders = Borders(cornerDp = 10f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
    finish = Finish(glass = 0.35f, gloss = 0.5f),
)

/** Curvas, círculos e cores vivas e chapadas, como nos tocadores de música de 2008 a 2012. */
val FrutigerMetroTheme = MuryoTheme(
    id = "frutiger-metro",
    name = "Frutiger Metro",
    colors = ThemeColors(
        background = 0xFFF3FAE4.toInt(),
        surface = 0xFFFFFFFF.toInt(),
        surface2 = 0xFFCDEB7A.toInt(),
        text = 0xFF1D2B10.toInt(),
        accent = 0xFFB0005F.toInt(),
        border = 0xFF7DB928.toInt(),
        alert = 0xFFB3261E.toInt(),
    ),
    borders = Borders(cornerDp = 6f, widthDp = 2f),
    origin = ThemeOrigin.BUILT_IN,
)

/** Os computadores dos anos 90: cinza, cantos retos e azul-marinho. */
val RetroTheme = MuryoTheme(
    id = "retro",
    name = "Retrô",
    colors = ThemeColors(
        background = 0xFFD6D3CC.toInt(),
        surface = 0xFFC6C6C6.toInt(),
        surface2 = 0xFFE4E4E4.toInt(),
        text = 0xFF111111.toInt(),
        accent = 0xFF000080.toInt(),
        border = 0xFF6E6E6E.toInt(),
        alert = 0xFF9C0000.toInt(),
    ),
    borders = Borders(cornerDp = 0f, widthDp = 2f),
    origin = ThemeOrigin.BUILT_IN,
)

/** As cores oficiais da paleta Catppuccin Mocha, com o roxo de destaque. */
val CatppuccinMochaTheme = MuryoTheme(
    id = "catppuccin-mocha",
    name = "Catppuccin Mocha",
    colors = ThemeColors(
        background = 0xFF1E1E2E.toInt(),
        surface = 0xFF313244.toInt(),
        surface2 = 0xFF45475A.toInt(),
        text = 0xFFCDD6F4.toInt(),
        accent = 0xFFCBA6F7.toInt(),
        border = 0xFFB4BEFE.toInt(),
        alert = 0xFFF38BA8.toInt(),
    ),
    borders = Borders(cornerDp = 16f, widthDp = 1.5f),
    origin = ThemeOrigin.BUILT_IN,
)

/** O vidro do Aero no espaço: nebulosa roxa, planeta e brilho. */
val GalaxyAeroTheme = MuryoTheme(
    id = "galaxy-aero",
    name = "Galaxy Aero",
    colors = ThemeColors(
        background = 0xFF0F0A26.toInt(),
        surface = 0xFF1A1240.toInt(),
        surface2 = 0xFF33256E.toInt(),
        text = 0xFFF8F5FF.toInt(),
        accent = 0xFFC9ABFF.toInt(),
        border = 0xFF8C6FE0.toInt(),
        alert = 0xFFFF9DB0.toInt(),
    ),
    borders = Borders(cornerDp = 22f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
    finish = Finish(glass = 0.3f, gloss = 0.45f),
)

/** As formas chapadas do Metro no espaço, com amarelo de destaque. */
val GalaxyMetroTheme = MuryoTheme(
    id = "galaxy-metro",
    name = "Galaxy Metro",
    colors = ThemeColors(
        background = 0xFF171038.toInt(),
        surface = 0xFF231A4E.toInt(),
        surface2 = 0xFF3A2C78.toInt(),
        text = 0xFFFFFFFF.toInt(),
        accent = 0xFFFFD23F.toInt(),
        border = 0xFF27C4F5.toInt(),
        alert = 0xFFFF8FAB.toInt(),
    ),
    borders = Borders(cornerDp = 6f, widthDp = 2f),
    origin = ThemeOrigin.BUILT_IN,
)

/** Creme, ouro e nuvens. */
val AngelcoreTheme = MuryoTheme(
    id = "angelcore",
    name = "Angelcore",
    colors = ThemeColors(
        background = 0xFFFFF8EC.toInt(),
        surface = 0xFFFFFDF7.toInt(),
        surface2 = 0xFFF3E3C3.toInt(),
        text = 0xFF46361F.toInt(),
        accent = 0xFF7D5100.toInt(),
        border = 0xFFD4AE5E.toInt(),
        alert = 0xFFA3201A.toInt(),
    ),
    borders = Borders(cornerDp = 24f, widthDp = 1.5f),
    origin = ThemeOrigin.BUILT_IN,
    finish = Finish(glass = 0.25f, gloss = 0.6f),
)

/** Quase preto com neon e cantos retos, como uma tela de máquina. */
val CybercoreTheme = MuryoTheme(
    id = "cybercore",
    name = "Cybercore",
    colors = ThemeColors(
        background = 0xFF04070D.toInt(),
        surface = 0xFF0A131F.toInt(),
        surface2 = 0xFF11283C.toInt(),
        text = 0xFFE8FCFF.toInt(),
        accent = 0xFF19F0D0.toInt(),
        border = 0xFF0FB5D6.toInt(),
        alert = 0xFFFF6391.toInt(),
    ),
    borders = Borders(cornerDp = 4f, widthDp = 1.5f),
    origin = ThemeOrigin.BUILT_IN,
)

/** Lilás claro de um sonho estranho. */
val DreamcoreTheme = MuryoTheme(
    id = "dreamcore",
    name = "Dreamcore",
    colors = ThemeColors(
        background = 0xFFF5EEFF.toInt(),
        surface = 0xFFFCF8FF.toInt(),
        surface2 = 0xFFE0CCF7.toInt(),
        text = 0xFF2C1E4C.toInt(),
        accent = 0xFF6A2C9E.toInt(),
        border = 0xFFA488D4.toInt(),
        alert = 0xFFA11C49.toInt(),
    ),
    borders = Borders(cornerDp = 20f, widthDp = 1f),
    origin = ThemeOrigin.BUILT_IN,
    finish = Finish(glass = 0.2f, gloss = 0.5f),
)

/** Os que têm um wallpaper só deles. */
val SpecialThemes = listOf(
    FrutigerAeroTheme, AeroTheme, GalaxyAeroTheme, FrutigerMetroTheme, GalaxyMetroTheme, RetroTheme,
    CatppuccinMochaTheme, AngelcoreTheme, CybercoreTheme, DreamcoreTheme,
)

/** Os que já vêm no app. */
val BuiltInThemes = listOf(BuiltInTheme, DarkTheme, LightTheme) + SpecialThemes

/** O que se sabe do wallpaper aplicado pelo Muryo; [id] é o número que o sistema deu a ele. */
@Serializable
data class KnownWallpaper(
    val id: Int,
    /** Atrás do relógio. */
    val light: Boolean,
    /** Atrás dos ícones; `null` se foi aplicado por uma versão antiga. */
    val iconsLight: Boolean? = null,
)

@Serializable
data class MuryoSettings(
    val home: HomeSettings = HomeSettings(),
    val drawer: DrawerSettings = DrawerSettings(),
    /** Temas importados e editados. Os que vêm no app não entram aqui. */
    val themes: List<MuryoTheme> = emptyList(),
    val themeId: String = BuiltInTheme.id,
    val iconPack: String? = null,
    val tintIcons: Boolean = false,
    val fonts: List<ImportedFont> = emptyList(),
    val launcherFontId: String? = null,
    /** `null` significa a mesma fonte do launcher. */
    val clockFontId: String? = null,
    val textScale: Float = 1f,
    val wallpaperPicker: String? = null,
    val knownWallpaper: KnownWallpaper? = null,
    val animation: AnimationSpeed = AnimationSpeed.NORMAL,
    /** Fora da gaveta e da busca; na tela inicial continuam onde estão. */
    val hiddenApps: Set<AppKey> = emptySet(),
    /** Entre os escondidos, os de um pacote com outros ícones: se a entrada sair, os outros não ficam no lugar dela. */
    val hiddenAlone: Set<AppKey> = emptySet(),
    val iconShape: IconShape = IconShape.AUTO,
    val textShadow: TextShadow = TextShadow.AUTO,
    /** De quase nada (0) a bem forte (1). */
    val shadowStrength: Float = 0.5f,
    val gestures: Gestures = Gestures(),
    /** De ícones quase encostados (0) a espalhados pela tela toda (1). */
    val iconSpacing: Float = 1f,
    /** Os apps com uma cor só deles. */
    val iconColors: List<IconColor> = emptyList(),
)

/** [color] em ARGB, sempre opaca. */
@Serializable
data class IconColor(val key: AppKey, val color: Int)

/** Pinta só o ícone de [key]; com [color] nula, ele volta a ser como os outros. */
fun MuryoSettings.paintIcon(key: AppKey, color: Int?, installed: Set<AppKey>): MuryoSettings =
    copy(iconColors = iconColors.filterNot { installed.same(it.key, key) } + listOfNotNull(color?.let { IconColor(key, it or OPAQUE) }))

private const val OPAQUE = 0xFF000000.toInt()

/** Entre [tight], o menor espaço que serve, e [full], o que há na tela. */
fun MuryoSettings.spaced(tight: Float, full: Float): Float = if (tight >= full) full else tight + (full - tight) * iconSpacing

val MuryoSettings.activeTheme: MuryoTheme
    get() = (themes + BuiltInThemes).firstOrNull { it.id == themeId } ?: BuiltInTheme

val DOCK_RANGE = 3..6
val COLUMN_RANGE = 3..6
val ICON_SIZE_RANGE = 36..72
val CORNER_RANGE = 0f..32f
val BORDER_WIDTH_RANGE = 0f..4f
val TEXT_SCALE_RANGE = 0.8f..1.4f

fun MuryoSettings.sanitized(): MuryoSettings = copy(
    home = home.copy(
        dockCount = home.dockCount.coerceIn(DOCK_RANGE),
        rowApps = List(ROW_SLOTS) { home.rowApps.getOrNull(it) },
        gridApps = List(GRID_SLOTS) { home.gridApps.getOrNull(it) },
    ).withoutLooseFolders().withoutBadWidgets(),
    drawer = drawer.copy(
        // A gaveta sempre tem busca: só a tela inicial pode escondê-la.
        search = if (drawer.search == SearchPlace.HIDDEN) SearchPlace.BOTTOM else drawer.search,
        columns = drawer.columns.coerceIn(COLUMN_RANGE),
        iconSizeDp = drawer.iconSizeDp.coerceIn(ICON_SIZE_RANGE),
        folders = drawer.folders.checked(),
    ),
    themes = themes.map { theme ->
        theme.copy(
            borders = Borders(
                cornerDp = theme.borders.cornerDp.coerceIn(CORNER_RANGE),
                widthDp = theme.borders.widthDp.coerceIn(BORDER_WIDTH_RANGE),
            ),
            finish = Finish(theme.finish.glass.coerceIn(0f, 1f), theme.finish.gloss.coerceIn(0f, 1f)),
        )
    },
    textScale = textScale.coerceIn(TEXT_SCALE_RANGE),
    shadowStrength = shadowStrength.coerceIn(0f, 1f),
    iconSpacing = iconSpacing.coerceIn(0f, 1f),
)

fun MuryoSettings.resetKeepingLibrary(): MuryoSettings = MuryoSettings(themes = themes, fonts = fonts, knownWallpaper = knownWallpaper, hiddenApps = hiddenApps, hiddenAlone = hiddenAlone)

/** O que o modo seguro mostra: tudo no padrão, menos os apps do dock. */
fun MuryoSettings.safe(): MuryoSettings =
    MuryoSettings(home = HomeSettings(dockApps = home.dockApps, folders = home.folders).withoutLooseFolders(), knownWallpaper = knownWallpaper, hiddenApps = hiddenApps, hiddenAlone = hiddenAlone)

/** Tira [key] da gaveta e da busca. */
fun MuryoSettings.hide(key: AppKey, installed: Set<AppKey>): MuryoSettings {
    val others = installed.any { it != key && it.packageName == key.packageName && it.userSerial == key.userSerial }
    return copy(hiddenApps = hiddenApps + key, hiddenAlone = if (others) hiddenAlone + key else hiddenAlone - key)
}

fun MuryoSettings.withPreset(p: LayoutPreset): MuryoSettings {
    val homeSearch = when (p) {
        LayoutPreset.A -> SearchPlace.BOTTOM
        LayoutPreset.B -> SearchPlace.TOP
        LayoutPreset.C -> SearchPlace.HIDDEN
    }
    return copy(
        home = home.copy(
            search = homeSearch,
            dockEnabled = true,
            rowEnabled = p == LayoutPreset.B,
            clockEnabled = true,
        ),
        drawer = drawer.copy(
            layout = if (p == LayoutPreset.C) DrawerLayout.LIST else DrawerLayout.GRID,
            search = if (p == LayoutPreset.B) SearchPlace.TOP else SearchPlace.BOTTOM,
        ),
    )
}
