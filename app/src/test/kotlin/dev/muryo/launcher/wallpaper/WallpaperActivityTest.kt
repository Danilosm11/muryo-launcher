package dev.muryo.launcher.wallpaper

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperActivityTest {
    private val png = ByteArrayOutputStream().also {
        Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            .compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun WallpaperActivity.copies() = cacheDir.listFiles().orEmpty().filter { it.name.startsWith("wallpaper-") }

    private fun waitFor(what: String, done: () -> Boolean) {
        repeat(250) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(20)
        }
        throw AssertionError(what)
    }

    @Test
    fun recriadaDuranteACopiaNaoPerdeAImagem() {
        val uri = Uri.parse("content://fotos/1")
        val first = Robolectric.buildActivity(WallpaperActivity::class.java).create()
        val resolver = shadowOf(first.get().contentResolver)
        resolver.registerInputStreamSupplier(uri) { png.inputStream() }
        // O resultado chegou e o Android recria a tela antes de a cópia terminar.
        WallpaperActivity::class.java.getDeclaredMethod("receive", Uri::class.java).apply { isAccessible = true }.invoke(first.get(), uri)
        val state = Bundle()
        first.saveInstanceState(state).destroy()

        val second = Robolectric.buildActivity(WallpaperActivity::class.java).create(state)
        waitFor("a imagem se perdeu") { second.get().copies().any { it.length() == png.size.toLong() } }
        assertTrue(!second.get().isFinishing)
        waitFor("sobrou cópia") { second.get().copies().size == 1 }
    }

    private fun WallpaperActivity.keeps(bytes: ByteArray) {
        val open: () -> java.io.InputStream? = { bytes.inputStream() }
        WallpaperActivity::class.java.getDeclaredMethod("keep", Function0::class.java).apply { isAccessible = true }.invoke(this, open)
    }

    @Test
    fun imagemDeFabricaEhCopiadaParaAPrevia() {
        val intent = android.content.Intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), WallpaperActivity::class.java)
            .putExtra(WallpaperActivity.EXTRA_FACTORY, true)
        val screen = Robolectric.buildActivity(WallpaperActivity::class.java, intent).create()
        screen.get().keeps(png)
        waitFor("a imagem não chegou") { screen.get().copies().any { it.length() == png.size.toLong() } }
        assertTrue(!screen.get().isFinishing)
    }

    private fun WallpaperActivity.step(): String {
        val field = WallpaperActivity::class.java.getDeclaredMethod("getStep").apply { isAccessible = true }
        return field.invoke(this)!!.javaClass.simpleName
    }

    @Test
    fun abertaNosWallpapersDoCelularMostraAGradeEVoltaDaPreviaParaEla() {
        val intent = android.content.Intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), WallpaperActivity::class.java)
            .putExtra(WallpaperActivity.EXTRA_FACTORY, true)
        val screen = Robolectric.buildActivity(WallpaperActivity::class.java, intent).setup()
        waitFor("a grade não abriu") { screen.get().step() == "Factory" }
        screen.get().keeps(png)
        waitFor("a prévia não abriu") { screen.get().step() == "Frame" }
        screen.get().onBackPressedDispatcher.onBackPressed()
        waitFor("voltar não levou à grade") { screen.get().step() == "Factory" }
        assertTrue(!screen.get().isFinishing)
    }

    @Test
    fun copiasEsquecidasSaoApagadas() {
        val old = Robolectric.buildActivity(WallpaperActivity::class.java).get()
        val forgotten = File(old.cacheDir, "wallpaper-velha").apply { writeText("x"); setLastModified(1) }
        val fresh = File(old.cacheDir, "wallpaper-nova").apply { writeText("x") }
        Robolectric.buildActivity(WallpaperActivity::class.java).create()
        waitFor("cópia velha ficou") { !forgotten.exists() }
        assertEquals("pode ser de outra tela aberta", true, fresh.exists())
    }
}
