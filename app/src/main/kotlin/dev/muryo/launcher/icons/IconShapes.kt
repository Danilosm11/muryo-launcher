package dev.muryo.launcher.icons

import android.graphics.Path
import dev.muryo.launcher.settings.IconShape
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/** Se todo ícone recebe este contorno. */
val IconShape.cuts: Boolean get() = this != IconShape.AUTO && this != IconShape.NONE

private const val STEPS = 72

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
