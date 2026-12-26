package dev.muryo.launcher.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import dev.muryo.launcher.settings.ClockColor
import dev.muryo.launcher.settings.KnownWallpaper
import dev.muryo.launcher.settings.TextShadow
import dev.muryo.launcher.theme.contrast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/** Cor e sombra do texto que fica direto sobre o wallpaper. */
data class WallpaperInk(val color: Color, val shadow: Shadow)

fun wallpaperInk(darkText: Boolean): WallpaperInk =
    if (darkText) {
        WallpaperInk(Color(0xFF16181D), Shadow(Color.White.copy(alpha = 0.5f), Offset.Zero, 6f))
    } else {
        WallpaperInk(Color.White, Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 8f))
    }

fun clockInk(choice: ClockColor, wallpaperDarkText: Boolean, accent: Int): WallpaperInk = when (choice) {
    ClockColor.AUTO -> wallpaperInk(wallpaperDarkText)
    ClockColor.LIGHT -> wallpaperInk(darkText = false)
    ClockColor.DARK -> wallpaperInk(darkText = true)
    // Uma cor do tema pode ser parecida com a do wallpaper: a sombra é mais forte, mas justa às letras.
    ClockColor.THEME -> {
        val halo = if (contrast(accent, BLACK) < contrast(accent, WHITE)) Color.White else Color.Black
        WallpaperInk(Color(accent), Shadow(halo.copy(alpha = 0.75f), Offset.Zero, 8f))
    }
}

/** A sombra que a pessoa escolheu. Com [strength] no meio, a automática fica como é. */
fun WallpaperInk.withShadow(choice: TextShadow, strength: Float): WallpaperInk {
    val base = when (choice) {
        TextShadow.AUTO -> shadow
        TextShadow.DARK -> Shadow(Color.Black.copy(alpha = 0.7f), Offset.Zero, 8f)
        TextShadow.LIGHT -> Shadow(Color.White.copy(alpha = 0.7f), Offset.Zero, 8f)
        TextShadow.NONE -> return copy(shadow = Shadow.None)
    }
    if (strength <= 0f) return copy(shadow = Shadow.None)
    if (strength == 0.5f) return copy(shadow = base)
    // Só a cor muda: espalhada, a sombra viraria uma nuvem fraca.
    val normal = base.color.alpha
    val alpha = if (strength < 0.5f) normal * strength * 2 else normal + (1 - normal) * (strength - 0.5f) * 2
    return copy(shadow = base.copy(color = base.color.copy(alpha = alpha)))
}

val LocalWallpaperInk = staticCompositionLocalOf { wallpaperInk(darkText = false) }

/** Se os ícones das barras do sistema devem ser escuros. */
fun darkBarIcons(drawerOpen: Boolean, wallpaperDarkText: Boolean, background: Int): Boolean =
    if (drawerOpen) contrast(background, BLACK) > contrast(background, WHITE) else wallpaperDarkText

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** `null` quando outro app trocou o wallpaper depois do Muryo. */
fun knownDarkText(known: KnownWallpaper?, currentId: Int): Boolean? = known?.takeIf { it.id == currentId }?.light

/** Contraste mínimo entre a cor principal e o preto para ela contar como clara. */
private const val LIGHT_WALLPAPER = 10.0

/** O aviso do sistema falha em wallpapers claros com detalhes escuros; a cor principal cobre esse caso. */
fun prefersDarkText(systemHint: Boolean, primary: Int): Boolean =
    systemHint || contrast(primary, BLACK) >= LIGHT_WALLPAPER

/** Se o wallpaper é claro atrás do relógio, em [text], e atrás dos ícones. */
data class WallpaperLight(val text: Boolean, val icons: Boolean)

/** [visit] muda a cada volta à tela inicial, quando o wallpaper pode ter sido trocado por fora. */
@Composable
fun wallpaperPrefersDarkText(context: Context, known: KnownWallpaper?, visit: Int): State<WallpaperLight> = produceState(WallpaperLight(text = false, icons = false), known, visit) {
    val manager = WallpaperManager.getInstance(context)
    val id = withContext(Dispatchers.IO) { manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM) }
    knownDarkText(known, id)?.let {
        value = WallpaperLight(it, known?.iconsLight ?: it)
        return@produceState
    }
    fun WallpaperColors?.light(): WallpaperLight {
        val color = this?.primaryColor?.toArgb() ?: return WallpaperLight(text = false, icons = false)
        return WallpaperLight(prefersDarkText(colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0, color), isLight(color))
    }
    val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) value = colors.light()
    }
    manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
    try {
        value = withContext(Dispatchers.IO) { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.light()
        awaitCancellation()
    } finally {
        manager.removeOnColorsChangedListener(listener)
    }
}
