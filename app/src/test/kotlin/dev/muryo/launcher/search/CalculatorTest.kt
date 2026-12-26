package dev.muryo.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    @Test
    fun fazAsContas() {
        val sums = mapOf(
            "2+3" to "5", "2 + 3 * 4" to "14", "(2+3)*4" to "20", "10/4" to "2,5", "10÷4" to "2,5", "12x3" to "36", "7-10" to "-3", "-5+2" to "-3",
            "1,5+1,5" to "3", "1.5*2" to "3", "1.234,50+0,50" to "1235", "0,1+0,2" to "0,3", "1/3" to "0,33333333", "2+2=" to "4",
            "200+10%" to "220", "200-10%" to "180", "200*10%" to "20", "50%" to "0,5", "5-5" to "0", "2*(3+(4-1))" to "12", "100*100" to "10000",
        )
        for ((text, expected) in sums) assertEquals(text, expected, calculate(text))
    }

    @Test
    fun oQueNaoEhContaNaoAparece() {
        val others = listOf(
            "", "5", "-5", "2024", "whatsapp", "7-zip", "2+", "+", "2++3", "(2+3", "2+3)", "5/0", "1/(2-2)", "x", "3x", "1,2,3+1", "%", "2 3", "99999999999*99999999999999",
            "(".repeat(60), "1+".repeat(40), "٣+٤", "1..2+1", "()",
        )
        for (text in others) assertNull(text, calculate(text))
    }
}
