package dev.muryo.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexTest {
    @Test
    fun hexValidoEInvalido() {
        assertEquals(0xFF89B4FA.toInt(), parseHex("89b4fa"))
        assertEquals(0xFF89B4FA.toInt(), parseHex(" #89B4FA "))
        assertEquals(0xFFFFFFFF.toInt(), parseHex("#fff"))
        for (bad in listOf("xyz", "", "#", "#12345", "#1234567", "+12345", "-1f")) assertNull(bad, parseHex(bad))
        assertEquals("#89B4FA", toHex(0xFF89B4FA.toInt()))
        assertEquals("#00000A", toHex(0xFF00000A.toInt()))
    }
}
