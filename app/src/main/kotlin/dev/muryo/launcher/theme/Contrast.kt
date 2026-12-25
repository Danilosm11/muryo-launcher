package dev.muryo.launcher.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

const val MIN_CONTRAST = 4.5

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

internal fun red(argb: Int) = argb shr 16 and 0xFF
internal fun green(argb: Int) = argb shr 8 and 0xFF
internal fun blue(argb: Int) = argb and 0xFF

private fun luminance(argb: Int): Double {
    fun channel(value: Int): Double {
        val c = value / 255.0
        return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(red(argb)) + 0.7152 * channel(green(argb)) + 0.0722 * channel(blue(argb))
}

/** Contraste WCAG entre duas cores opacas, de 1 a 21. */
fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/** Clareia ou escurece [text] o mínimo para ser lido sobre todos os [backgrounds], mantendo o tom. */
fun readableText(text: Int, backgrounds: List<Int>): Int {
    fun worst(color: Int) = backgrounds.minOf { contrast(color, it) }
    if (worst(text) >= MIN_CONTRAST) return text

    val (h, s, l) = toHsl(text)
    return (0..200)
        .map { it / 200.0 }
        .sortedBy { abs(it - l) }
        .map { fromHsl(h, s, it) }
        .firstOrNull { worst(it) >= MIN_CONTRAST }
        ?: if (worst(WHITE) >= worst(BLACK)) WHITE else BLACK
}

/** [text] mais apagado sobre [background], só até onde continua legível. */
fun softText(text: Int, background: Int): Int {
    fun mix(alpha: Double): Int {
        fun channel(of: (Int) -> Int) = (of(text) * alpha + of(background) * (1 - alpha)).roundToInt()
        return BLACK or (channel(::red) shl 16) or (channel(::green) shl 8) or channel(::blue)
    }
    return listOf(0.7, 0.8, 0.9).map(::mix).firstOrNull { contrast(it, background) >= MIN_CONTRAST } ?: text
}

private fun toHsl(argb: Int): Triple<Double, Double, Double> {
    val r = red(argb) / 255.0
    val g = green(argb) / 255.0
    val b = blue(argb) / 255.0
    val hi = maxOf(r, g, b)
    val lo = minOf(r, g, b)
    val l = (hi + lo) / 2
    val d = hi - lo
    if (d == 0.0) return Triple(0.0, 0.0, l)
    val s = d / (1 - abs(2 * l - 1))
    val h = when (hi) {
        r -> ((g - b) / d).mod(6.0)
        g -> (b - r) / d + 2
        else -> (r - g) / d + 4
    }
    return Triple(h, s, l)
}

/** [h] vai de 0 a 6. */
private fun fromHsl(h: Double, s: Double, l: Double): Int {
    val c = (1 - abs(2 * l - 1)) * s
    val x = c * (1 - abs(h.mod(2.0) - 1))
    val m = l - c / 2
    val (r, g, b) = when (h.toInt()) {
        0 -> Triple(c, x, 0.0)
        1 -> Triple(x, c, 0.0)
        2 -> Triple(0.0, c, x)
        3 -> Triple(0.0, x, c)
        4 -> Triple(x, 0.0, c)
        else -> Triple(c, 0.0, x)
    }
    fun byte(v: Double) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
    return BLACK or (byte(r) shl 16) or (byte(g) shl 8) or byte(b)
}
