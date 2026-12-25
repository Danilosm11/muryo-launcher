package dev.muryo.launcher.icons

import android.graphics.Path
import dev.muryo.launcher.settings.IconShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

/** Se todo ícone recebe este contorno. */
val IconShape.cuts: Boolean get() = this != IconShape.AUTO && this != IconShape.NONE

private const val STEPS = 72

/** Um círculo com três lados mais cheios, o maior embaixo, à direita. Já ajustado para encher um quadrado de lado 1. */
private val PEBBLE: List<Pair<Float, Float>> by lazy {
    val round = List(STEPS * 2) { i ->
        val a = PI * i / STEPS
        val r = 1 + 0.041 * cos(a) + 0.0096 * sin(a) + 0.0029 * cos(2 * a) + 0.0296 * sin(2 * a) -
            0.028 * cos(3 * a) + 0.021 * sin(3 * a) - 0.005 * cos(4 * a) + 0.0068 * sin(4 * a)
        r * cos(a) to r * sin(a)
    }
    val left = round.minOf { it.first }
    val top = round.minOf { it.second }
    val width = round.maxOf { it.first } - left
    val height = round.maxOf { it.second } - top
    round.map { (x, y) -> ((x - left) / width).toFloat() to ((y - top) / height).toFloat() }
}

/** O contorno num quadrado de lado [size]. */
fun IconShape.path(size: Float): Path = Path().apply {
    val half = size / 2
    when (this@path) {
        IconShape.AUTO, IconShape.NONE, IconShape.SQUARE -> addRect(0f, 0f, size, size, Path.Direction.CW)
        IconShape.CIRCLE -> addCircle(half, half, half, Path.Direction.CW)
        IconShape.ROUNDED -> addRoundRect(0f, 0f, size, size, size * 0.22f, size * 0.22f, Path.Direction.CW)
        IconShape.SQUIRCLE -> polygon(STEPS) { angle ->
            fun bend(v: Double) = (half + half * sign(v) * abs(v).pow(0.5)).toFloat()
            bend(cos(angle)) to bend(sin(angle))
        }
        // Um círculo com a ponta embaixo, à direita.
        IconShape.DROP -> addRoundRect(
            0f, 0f, size, size,
            floatArrayOf(half, half, half, half, size * 0.12f, size * 0.12f, half, half), Path.Direction.CW,
        )
        IconShape.PEBBLE -> polygon(PEBBLE.size) { angle ->
            val (x, y) = PEBBLE[(angle / (2 * PI) * PEBBLE.size).roundToInt() % PEBBLE.size]
            x * size to y * size
        }
        IconShape.HEXAGON -> polygon(6) { angle -> (half + half * sin(angle)).toFloat() to (half + half * cos(angle)).toFloat() }
    }
}

private fun Path.polygon(sides: Int, point: (Double) -> Pair<Float, Float>) {
    for (i in 0 until sides) {
        val (x, y) = point(2 * PI * i / sides)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
