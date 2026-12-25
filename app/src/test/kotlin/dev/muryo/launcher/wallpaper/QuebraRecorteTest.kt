package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuebraRecorteTest {
    private val screen = Size(1080f, 2340f)

    @Test
    fun proporcoesExtremas() {
        val r = Random(1)
        repeat(200_000) {
            fun side() = listOf(1f, 2f, 7f, 100f, 4000f, 100_000f)[r.nextInt(6)]
            val image = Size(side(), side())
            val area = visibleRect(image, screen, r.nextFloat() * 8 - 1, Offset(r.nextFloat() * image.width * 2, (r.nextFloat() - 0.5f) * image.height * 3))
            val case = "$image $area"
            assertTrue(case, area.left >= 0 && area.top >= 0 && area.width > 0 && area.height > 0)
            assertTrue(case, area.right <= image.width * 1.0001f && area.bottom <= image.height * 1.0001f)
        }
    }

    @Test
    fun amostraDeImagensAbsurdas() {
        for ((w, h) in listOf(1 to 1, 1 to Int.MAX_VALUE, Int.MAX_VALUE to 1, 65_535 to 65_535, 100_000 to 100_000)) {
            val by = sampleSize(w, h)
            assertTrue((w / by).toLong() * (h / by) <= MAX_PIXELS)
        }
    }

    /** Aplica de verdade e devolve o que chegou ao sistema. */
    private fun applied(image: Bitmap, area: Rect): Bitmap {
        val activity = Robolectric.buildActivity(WallpaperActivity::class.java).create().get()
        WallpaperActivity::class.java.getDeclaredMethod("apply", Bitmap::class.java, Rect::class.java, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }.invoke(activity, image, area, WallpaperManager.FLAG_LOCK)
        val shadow = shadowOf(WallpaperManager.getInstance(activity))
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            shadow.getBitmap(WallpaperManager.FLAG_LOCK)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("nada foi aplicado")
    }

    private fun white(w: Int, h: Int) = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }

    @Test
    fun imagemComumEAplicada() {
        val result = applied(white(400, 300), visibleRect(Size(400f, 300f), screen, 1f, Offset(200f, 150f)))
        assertEquals(Color.WHITE, result.getPixel(result.width / 2, result.height / 2))
    }

    @Test
    fun imagemMinusculaNaoViraPreto() {
        // Qual a maior imagem em que o recorte arredondado fica vazio.
        var worst = 0
        for (side in 1..200) for (zoom in listOf(1f, 2f, 5f)) for (i in 0..200) {
            val a = visibleRect(Size(side.toFloat(), side.toFloat()), screen, zoom, Offset(side * i / 200f, side / 2f))
            if (a.left.roundToInt() == a.right.roundToInt()) worst = side
        }
        println("QUEBRA recorte vazio até imagens de $worst px de lado")
        val result = applied(white(1, 1), visibleRect(Size(1f, 1f), screen, 1f, Offset.Zero))
        assertEquals("wallpaper preto", Color.WHITE, result.getPixel(result.width / 2, result.height / 2))
    }
}
