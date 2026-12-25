package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.MainActivity
import dev.muryo.launcher.MuryoApp
import dev.muryo.launcher.settings.KnownWallpaper
import dev.muryo.launcher.settings.MuryoSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FirstWallpaperTest {
    private val app = ApplicationProvider.getApplicationContext<MuryoApp>()
    private val manager = shadowOf(WallpaperManager.getInstance(app))

    private fun saved(): MuryoSettings? = runBlocking { app.settingsStore.read() }

    private fun openUntil(what: String, done: () -> Boolean) {
        Robolectric.buildActivity(MainActivity::class.java).create()
        repeat(500) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(20)
        }
        throw AssertionError(what)
    }

    @Test
    fun primeiraAberturaColocaOWallpaperSoNaTelaInicial() {
        openUntil("não colocou") { saved()?.knownWallpaper != null && saved()?.home?.dockApps != null }
        val image = manager.getBitmap(WallpaperManager.FLAG_SYSTEM)!!
        assertTrue("em pé, mesmo com o celular deitado", image.height >= image.width)
        assertFalse("letras claras", saved()!!.knownWallpaper!!.light)
        assertNull("a tela de bloqueio fica como está", manager.getBitmap(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun quemJaUsaOMuryoNaoPerdeOWallpaper() {
        runBlocking { app.settingsStore.update { it.copy(tintIcons = true) } }
        openUntil("dock vazio") { saved()?.home?.dockApps != null }
        Thread.sleep(300)
        assertNull(manager.getBitmap(WallpaperManager.FLAG_SYSTEM))
        assertNull(saved()!!.knownWallpaper)
    }

    @Test
    fun restaurarOPadraoNaoTrocaOWallpaper() {
        runBlocking { app.settingsStore.update { MuryoSettings(knownWallpaper = KnownWallpaper(7, true)) } }
        openUntil("dock vazio") { saved()?.home?.dockApps != null }
        Thread.sleep(300)
        assertEquals(KnownWallpaper(7, true), saved()!!.knownWallpaper)
        assertNull(manager.getBitmap(WallpaperManager.FLAG_SYSTEM))
    }

    @Test
    fun wallpaperEhEscuroOndeFicamAsLetras() {
        val image = muryoWallpaper(270, 585)
        assertEquals(270 to 585, image.width to image.height)
        assertFalse(isLightBehindClock(image))
    }
}
