package dev.muryo.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconStyle
import dev.muryo.launcher.icons.cuts
import dev.muryo.launcher.icons.path
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.Finish
import dev.muryo.launcher.settings.IconShape
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.theme.contrast
import dev.muryo.launcher.theme.readableText
import kotlinx.coroutines.delay

val LocalColors = staticCompositionLocalOf { BuiltInTheme.colors }
val LocalBorders = staticCompositionLocalOf { BuiltInTheme.borders }
val LocalFinish = staticCompositionLocalOf { BuiltInTheme.finish }
val LocalMotion = staticCompositionLocalOf { AnimationSpeed.NORMAL }
val LocalClockFont = staticCompositionLocalOf<FontFamily?> { null }

private const val PRELOAD_DELAY_MS = 500L

/** Pack e pintura escolhidos nas opções. */
data class IconChoice(val pack: String?, val tint: Boolean, val shape: IconShape = IconShape.AUTO)

val LocalIconChoice = staticCompositionLocalOf { IconChoice(null, false) }
val LocalIconLoader = staticCompositionLocalOf<IconLoader?> { null }

/** Se o que está atrás dos ícones é claro; `null` onde é o fundo da gaveta. */
val LocalIconOnLight = staticCompositionLocalOf<Boolean?> { null }

/** Se o wallpaper é claro onde ficam os ícones; `null` deixa a cor das letras dizer. */
val LocalWallpaperLight = staticCompositionLocalOf<Boolean?> { null }

/** O valor de [LocalIconOnLight] para ícones direto sobre o wallpaper. */
@Composable
internal fun iconsOnLight(): Boolean = LocalWallpaperLight.current ?: (LocalWallpaperInk.current.color.luminance() < 0.4f)

/** Muda quando algum ícone precisa ser lido de novo. */
val LocalIconVersion = staticCompositionLocalOf { 0 }

/** Aumenta a cada volta ao início; menus abertos recomeçam fechados. */
val LocalHomePresses = compositionLocalOf { 0 }

@Composable
fun MuryoTheme(
    settings: MuryoSettings,
    launcherFont: FontFamily?,
    clockFont: FontFamily?,
    content: @Composable () -> Unit,
) {
    val theme = settings.activeTheme
    val density = LocalDensity.current
    val scheme = remember(theme.colors) { theme.colors.toScheme() }
    val typography = remember(launcherFont) { Typography().withFont(launcherFont) }
    CompositionLocalProvider(
        LocalFolders provides settings.home.folders,
        LocalColors provides theme.colors,
        LocalBorders provides theme.borders,
        LocalFinish provides theme.finish,
        LocalMotion provides settings.animation,
        LocalClockFont provides (clockFont ?: launcherFont),
        LocalIconChoice provides IconChoice(settings.iconPack, settings.tintIcons, settings.iconShape),
        LocalDensity provides Density(density.density, density.fontScale * settings.textScale),
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

private fun ThemeColors.toScheme() = run {
    val dark = contrast(background, Color.White.toArgb()) > contrast(background, Color.Black.toArgb())
    val onAccent = Color(readableText(background, listOf(accent)))
    val bg = Color(background)
    val panel = Color(surface)
    val raised = Color(surface2)
    val ink = Color(text)
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Color(accent), onPrimary = onAccent,
        primaryContainer = raised, onPrimaryContainer = ink,
        secondary = Color(accent), onSecondary = onAccent,
        secondaryContainer = raised, onSecondaryContainer = ink,
        background = bg, onBackground = ink,
        surface = bg, onSurface = ink,
        surfaceVariant = raised, onSurfaceVariant = ink,
        surfaceContainerLowest = bg, surfaceContainerLow = panel,
        surfaceContainer = panel, surfaceContainerHigh = panel, surfaceContainerHighest = raised,
        outline = Color(border), outlineVariant = raised,
        error = Color(alert), onError = Color(readableText(background, listOf(alert))),
    )
}

private fun Typography.withFont(font: FontFamily?): Typography {
    if (font == null) return this
    fun TextStyle.f() = copy(fontFamily = font)
    return Typography(
        displayLarge.f(), displayMedium.f(), displaySmall.f(),
        headlineLarge.f(), headlineMedium.f(), headlineSmall.f(),
        titleLarge.f(), titleMedium.f(), titleSmall.f(),
        bodyLarge.f(), bodyMedium.f(), bodySmall.f(),
        labelLarge.f(), labelMedium.f(), labelSmall.f(),
    )
}

/** Menus e janelas voltam ao tamanho de texto do sistema; isto leva junto o tamanho escolhido nas opções. */
@Composable
fun keepTextScale(): @Composable (@Composable () -> Unit) -> Unit {
    val density = LocalDensity.current
    return { content -> CompositionLocalProvider(LocalDensity provides density, content = content) }
}

/** O formato escolhido para os ícones, ou o dos painéis. */
@Composable
internal fun folderShape(): Shape {
    val shape = LocalIconChoice.current.shape
    if (!shape.cuts) return panelShape()
    return remember(shape) { GenericShape { size, _ -> addPath(shape.path(size.minDimension).asComposePath()) } }
}

@Composable
fun panelShape() = RoundedCornerShape(LocalBorders.current.cornerDp.dp)

/** Superfície, cantos, borda, vidro e brilho do tema. */
@Composable
fun Modifier.themedPanel(shape: Shape = panelShape()): Modifier {
    val colors = LocalColors.current
    val width = LocalBorders.current.widthDp
    val chosen = LocalFinish.current
    // Numa superfície clara, a cor de destaque pura pareceria sujeira.
    val base = Color(colors.surface)
    val glow = if (base.luminance() > 0.5f) lerp(Color(colors.accent), Color.White, 0.45f) else Color(colors.accent)
    val finish = remember(colors, chosen) {
        readableFinish(chosen, colors.text, base, lerp(base, Color(colors.surface2), chosen.gloss), glow)
    }
    val filled = clip(shape).then(
        if (finish == Finish()) Modifier.background(Color(colors.surface)) else Modifier.drawBehind {
            drawFinish(base, glow, finish, below = lerp(base, Color(colors.surface2), chosen.gloss))
        },
    )
    return when {
        width <= 0f -> filled
        finish.gloss > 0f -> filled.border(width.dp, finishBorder(Color(colors.border), finish), shape)
        else -> filled.border(width.dp, Color(colors.border), shape)
    }
}

/** Se uma linha escura aparece melhor que uma clara sobre [color]. */
internal fun isLight(color: Int) = contrast(color, BLACK) > contrast(color, WHITE)

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val PAINT_CONTRAST = 2.0

@Composable
private fun iconStyle(sizeDp: Int, paint: Int? = null): IconStyle {
    val choice = LocalIconChoice.current
    val colors = LocalColors.current
    val corner = LocalBorders.current.cornerDp
    val sizePx = with(LocalDensity.current) { sizeDp.dp.roundToPx() }
    val behind = LocalIconOnLight.current
    return remember(choice, colors, corner, sizePx, behind, paint) {
        // Mais claro que o dock, para o formato aparecer também nele.
        val themed = if (choice.shape.cuts) colors.surface2 else colors.surface
        val plate = when {
            // Uma cor igual à do fundo esconderia o desenho.
            paint == null || contrast(paint, themed) >= PAINT_CONTRAST -> themed
            isLight(paint) -> BLACK
            else -> WHITE
        }
        IconStyle(
            choice.pack, choice.tint || paint != null, paint ?: colors.accent, plate, corner, sizePx, choice.shape,
            // Só os packs têm desenhos soltos; sem um, a gaveta e a tela inicial usam o mesmo ícone guardado.
            onLight = when {
                choice.pack == null -> null
                choice.shape.cuts -> isLight(plate)
                else -> behind ?: isLight(colors.background)
            },
        )
    }
}

/** Desenha os ícones da gaveta com calma, para rolar e buscar sem esperar por nenhum. */
@Composable
fun PreloadIcons(keys: Collection<AppKey>, sizeDp: Int) {
    val loader = LocalIconLoader.current ?: return
    val style = iconStyle(sizeDp)
    val painted = LocalIconColors.current
    LaunchedEffect(loader, keys, style, painted, LocalIconVersion.current) {
        // A tela inicial vem primeiro.
        delay(PRELOAD_DELAY_MS)
        // Os do alto da lista. Mais do que cabe na memória tiraria de lá justamente eles.
        // Os pintados são poucos, e cada um é desenhado quando aparece.
        for (key in keys.take(loader.capacity(style.sizePx))) if (key !in painted) loader.load(key, style)
    }
}

@Composable
fun AppIcon(key: AppKey, sizeDp: Int) {
    key.folderId?.let { return FolderIcon(it, sizeDp) }
    val loader = LocalIconLoader.current
    val version = LocalIconVersion.current
    val style = iconStyle(sizeDp, LocalIconColors.current[key])
    var icon by remember(key, style, version) { mutableStateOf(loader?.cached(key, style)) }
    if (icon == null && loader != null) {
        LaunchedEffect(key, style, version) { icon = loader.load(key, style) }
    }
    Box(Modifier.size(sizeDp.dp).badge(key)) {
        icon?.let { Image(it, contentDescription = null, Modifier.size(sizeDp.dp)) }
    }
}
