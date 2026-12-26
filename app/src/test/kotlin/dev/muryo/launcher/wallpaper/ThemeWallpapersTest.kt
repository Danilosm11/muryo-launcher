package dev.muryo.launcher.wallpaper

import dev.muryo.launcher.settings.BuiltInThemes
import dev.muryo.launcher.settings.SpecialThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeWallpapersTest {
    @Test
    fun soOsTemasEspeciaisTemWallpaper() {
        for (theme in BuiltInThemes) {
            val image = themeWallpaper(theme.id, 90, 195)
            if (theme in SpecialThemes) assertEquals(theme.name, 90 to 195, image!!.width to image.height) else assertNull(theme.name, image)
        }
        assertNull(themeWallpaper("não existe", 90, 195))
    }

    @Test
    fun cadaWallpaperEhOpacoEDiferenteDosOutros() {
        val seen = SpecialThemes.map { theme ->
            val pixels = IntArray(90 * 195)
            themeWallpaper(theme.id, 90, 195)!!.getPixels(pixels, 0, 90, 0, 0, 90, 195)
            assertTrue("${theme.name} tem partes transparentes", pixels.all { it ushr 24 == 0xFF })
            assertTrue("${theme.name} é liso", pixels.distinct().size > 8)
            pixels.toList()
        }
        assertEquals(seen.size, seen.distinct().size)
    }

    @Test
    fun desenhaEmQualquerTamanhoDeTela() {
        for (theme in SpecialThemes) for ((w, h) in listOf(1 to 1, 40 to 300, 300 to 300)) {
            val image = themeWallpaper(theme.id, w, h)!!
            assertEquals(theme.name, w to h, image.width to image.height)
        }
    }
}
