package dev.muryo.launcher.theme

import java.awt.Color
import kotlin.math.abs
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val dark = 0xFF1E1E2E.toInt()

    private fun hue(argb: Int) = Color.RGBtoHSB(argb shr 16 and 255, argb shr 8 and 255, argb and 255, null)[0] * 360

    @Test
    fun contrasteConhecido() {
        assertEquals(21.0, contrast(black, white), 0.01)
        assertEquals(21.0, contrast(white, black), 0.01)
        assertEquals(1.0, contrast(dark, dark), 0.0001)
    }

    @Test
    fun textoLegivelNaoMuda() {
        assertEquals(0xFFCDD6F4.toInt(), readableText(0xFFCDD6F4.toInt(), listOf(dark)))
    }

    @Test
    fun textoIlegivelMantemOTom() {
        val before = 0xFF3A4A6A.toInt()
        val after = readableText(before, listOf(dark))
        assertTrue(contrast(after, dark) >= 4.5)
        val diff = abs(hue(before) - hue(after))
        assertTrue("diferença $diff", min(diff, 360 - diff) <= 5)
    }

    @Test
    fun fundosOpostosUsamAMelhorOpcao() {
        // Nenhuma cor alcança 4,5 contra os dois fundos: branco é a que fica menos ruim.
        val gray = 0xFF8A8A8A.toInt()
        val result = readableText(gray, listOf(black, gray))
        assertEquals(white, result)
    }

    @Test
    fun textoSuaveNuncaFicaIlegivel() {
        val white = 0xFFFFFFFF.toInt()
        val strong = 0xFF202020.toInt()
        val limit = 0xFF757575.toInt()
        assertTrue(contrast(softText(strong, white), white) in MIN_CONTRAST..contrast(strong, white) - 0.1)
        assertEquals("já no limite, não clareia", limit, softText(limit, white))
    }
}
