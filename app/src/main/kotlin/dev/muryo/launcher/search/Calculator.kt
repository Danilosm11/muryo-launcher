package dev.muryo.launcher.search

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

private const val LONGEST_SUM = 60
private const val DECIMALS = 8

/** Acima disto o resultado não caberia na linha. */
private const val MOST_DIGITS = 18

/** O resultado de uma conta escrita na busca, com vírgula decimal, ou `null` se [text] não é uma conta. */
fun calculate(text: String): String? {
    val clean = text.trim().removeSuffix("=").filterNot(Char::isWhitespace)
    if (clean.length !in 3..LONGEST_SUM || clean.none(Char::isDigit)) return null
    val value = try {
        Sum(clean).whole()
    } catch (e: ArithmeticException) {
        // Dividir por zero, por exemplo.
        null
    } ?: return null
    val rounded = value.setScale(DECIMALS, RoundingMode.HALF_UP).stripTrailingZeros()
    if (rounded.precision() - rounded.scale() > MOST_DIGITS) return null
    return (if (rounded.signum() == 0) "0" else rounded.toPlainString()).replace('.', ',')
}

/** Lê a conta da esquerda para a direita. Cada função devolve `null` quando o que encontra não faz sentido. */
private class Sum(private val text: String) {
    private var at = 0
    private var operations = 0

    private class Term(val value: BigDecimal, val percent: Boolean)

    fun whole(): BigDecimal? = sum()?.takeIf { at == text.length && operations > 0 }

    private fun take(vararg options: Char): Char? = text.getOrNull(at)?.takeIf { it in options }?.also { at++ }

    private fun sum(): BigDecimal? {
        var total = product()?.value ?: return null
        while (true) {
            val sign = take('+', '-', '\u2212') ?: return total
            operations++
            val next = product() ?: return null
            // Como nas calculadoras: 200 + 10% é 220.
            val amount = if (next.percent) total.multiply(next.value, MathContext.DECIMAL64) else next.value
            total = if (sign == '+') total + amount else total - amount
        }
    }

    private fun product(): Term? {
        var term = factor() ?: return null
        while (true) {
            val sign = take('*', 'x', 'X', '×', '/', '÷', ':') ?: return term
            operations++
            val next = factor()?.value ?: return null
            term = Term(
                if (sign in "/÷:") term.value.divide(next, MathContext.DECIMAL64) else term.value.multiply(next, MathContext.DECIMAL64), percent = false,
            )
        }
    }

    private fun factor(): Term? {
        if (take('-', '\u2212') != null) return factor()?.let { Term(it.value.negate(), it.percent) }
        val value = if (take('(') != null) sum()?.takeIf { take(')') != null } else number()
        if (value == null) return null
        if (take('%') == null) return Term(value, percent = false)
        operations++
        return Term(value.movePointLeft(2), percent = true)
    }

    private fun number(): BigDecimal? {
        val from = at
        while (text.getOrNull(at)?.let { it in '0'..'9' || it == ',' || it == '.' } == true) at++
        val written = text.substring(from, at)
        // Com os dois sinais, o último é o decimal e o outro separa os milhares.
        val point = written.lastIndexOfAny(charArrayOf(',', '.'))
        if (point < 0) return written.toBigDecimalOrNull()
        val mark = written[point]
        if (written.count { it == mark } > 1) return null
        val whole = written.substring(0, point).filter(Char::isDigit)
        return "${whole.ifEmpty { "0" }}.${written.substring(point + 1).ifEmpty { "0" }}".toBigDecimalOrNull()
    }
}
