package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.scale
import dev.muryo.launcher.settings.KnownWallpaper
import dev.muryo.launcher.settings.SettingsStore
import dev.muryo.launcher.ui.isLight
import dev.muryo.launcher.ui.prefersDarkText
import java.io.IOException
import kotlinx.coroutines.CancellationException

private const val TAG = "Muryo"

/** Aplica [image], já no tamanho da tela, e guarda se ela é clara. Devolve `false` se o sistema recusar. */
suspend fun applyWallpaper(context: Context, store: SettingsStore, image: Bitmap, which: Int): Boolean = try {
    val manager = WallpaperManager.getInstance(context)
    if (manager.setBitmap(image, null, true, which) == 0) throw IOException("Recusado pelo sistema")
    if (which and WallpaperManager.FLAG_SYSTEM != 0) {
        val known = KnownWallpaper(manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM), isLightBehindClock(image), isLightBehindIcons(image))
        store.update { it.copy(knownWallpaper = known) }
    }
    true
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    Log.w(TAG, "Wallpaper não aplicado", e)
    false
} catch (e: RuntimeException) {
    // O serviço de wallpaper da fabricante pode recusar de formas não documentadas.
    Log.w(TAG, "Wallpaper recusado pelo sistema", e)
    false
}

/** Cor média do meio para baixo, onde ficam os ícones. */
fun isLightBehindIcons(wallpaper: Bitmap): Boolean {
    val top = wallpaper.height / 4
    return isLight(average(Bitmap.createBitmap(wallpaper, 0, top, wallpaper.width, (wallpaper.height * 3 / 5).coerceAtLeast(1))))
}

/** Cor média do canto superior esquerdo, onde ficam o relógio e a data. */
fun isLightBehindClock(wallpaper: Bitmap): Boolean {
    val corner = Bitmap.createBitmap(wallpaper, 0, 0, (wallpaper.width * 3 / 5).coerceAtLeast(1), (wallpaper.height / 5).coerceAtLeast(1))
    return prefersDarkText(false, average(corner))
}

private fun average(image: Bitmap): Int {
    val pixels = IntArray(16 * 16)
    image.scale(16, 16).getPixels(pixels, 0, 16, 0, 0, 16, 16)
    fun channel(shift: Int) = pixels.sumOf { it shr shift and 0xFF } / pixels.size
    return 0xFF000000.toInt() or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
