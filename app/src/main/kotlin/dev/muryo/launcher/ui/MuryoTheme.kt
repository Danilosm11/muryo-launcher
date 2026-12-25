package dev.muryo.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconStyle
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.Borders
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.theme.contrast
import dev.muryo.launcher.theme.readableText

val LocalColors = staticCompositionLocalOf { BuiltInTheme.colors }
val LocalBorders = staticCompositionLocalOf { BuiltInTheme.borders }
val LocalMotion = staticCompositionLocalOf { AnimationSpeed.NORMAL }
val LocalClockFont = staticCompositionLocalOf<FontFamily?> { null }

/** Pack e pintura escolhidos nas opções. */
data class IconChoice(val pack: String?, val tint: Boolean)

val LocalIconChoice = staticCompositionLocalOf { IconChoice(null, false) }
val LocalIconLoader = staticCompositionLocalOf<IconLoader?> { null }

/** Muda quando algum ícone precisa ser lido de novo. */
val LocalIconVersion = staticCompositionLocalOf { 0 }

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
        LocalColors provides theme.colors,
        LocalBorders provides theme.borders,
        LocalMotion provides settings.animation,
        LocalClockFont provides (clockFont ?: launcherFont),
        LocalIconChoice provides IconChoice(settings.iconPack, settings.tintIcons),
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

@Composable
fun panelShape() = RoundedCornerShape(LocalBorders.current.cornerDp.dp)

/** Superfície, cantos e borda do tema. */
@Composable
fun Modifier.themedPanel(): Modifier {
    val colors = LocalColors.current
    val width = LocalBorders.current.widthDp
    val shape = panelShape()
    val filled = clip(shape).background(Color(colors.surface))
    return if (width > 0f) filled.border(width.dp, Color(colors.border), shape) else filled
}

@Composable
fun AppIcon(key: AppKey, sizeDp: Int) {
    val loader = LocalIconLoader.current
    val choice = LocalIconChoice.current
    val colors = LocalColors.current
    val corner = LocalBorders.current.cornerDp
    val version = LocalIconVersion.current
    val sizePx = with(LocalDensity.current) { sizeDp.dp.roundToPx() }
    val style = remember(choice, colors, corner, sizePx) {
        IconStyle(choice.pack, choice.tint, colors.accent, colors.surface, corner, sizePx)
    }
    var icon by remember(key, style, version) { mutableStateOf(loader?.cached(key, style)) }
    LaunchedEffect(key, style, version) {
        if (icon == null && loader != null) icon = loader.load(key, style)
    }
    Box(Modifier.size(sizeDp.dp)) {
        icon?.let { Image(it, contentDescription = null, Modifier.size(sizeDp.dp)) }
    }
}
