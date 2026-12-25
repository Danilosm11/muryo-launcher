package dev.muryo.launcher.wallpaper

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropTest {
    private val screen = Size(1080f, 2340f)

    @Test
    fun recorteNuncaSaiDaImagem() {
        for (image in listOf(Size(3000f, 4000f), Size(4000f, 3000f), Size(2000f, 2000f), Size(10f, 10f))) {
            for (zoom in listOf(1f, 5f)) {
                for (center in listOf(Offset(-99f, -99f), Offset.Zero, Offset(image.width, image.height), Offset(9e6f, 5f))) {
                    val r = visibleRect(image, screen, zoom, center)
                    val case = "$image $zoom $center $r"
                    assertTrue(case, r.left >= 0f && r.top >= 0f)
                    assertTrue(case, r.right <= image.width + 0.01f && r.bottom <= image.height + 0.01f)
                    assertEquals(case, screen.width / screen.height, r.width / r.height, 0.001f)
                }
            }
        }
    }

    @Test
    fun zoomUmCobreATela() {
        val r = visibleRect(Size(4000f, 3000f), screen, 1f, Offset(2000f, 1500f))
        assertEquals(3000f, r.height, 0.01f)
        assertEquals(2000f, r.center.x, 0.01f)
        assertEquals(600f, visibleRect(Size(4000f, 3000f), screen, 5f, Offset(2000f, 1500f)).height, 0.01f)
    }

    @Test
    fun fotoGiganteEReduzidaSoOPreciso() {
        for ((w, h) in listOf(12_000 to 9_000, 8160 to 6120, 12_000 to 2_900, 1080 to 12_000, 100 to 100)) {
            val n = sampleSize(w, h)
            fun pixels(by: Int) = (w / by).toLong() * (h / by)
            assertTrue("grande demais $w×$h", pixels(n) <= MAX_PIXELS)
            assertTrue("reduziu demais $w×$h", n == 1 || pixels(n - 1) > MAX_PIXELS)
        }
        assertEquals("captura longa fica nítida", 1, sampleSize(1080, 12_000))
    }
}
