package dev.muryo.launcher.wallpaper

import android.graphics.BlendMode
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// O meio de cada desenho é calmo: é ali que ficam os ícones e os nomes.

/** Galaxy Aero: nebulosa, um planeta lustroso com anel, bolhas de vidro e o brilho de outro planeta no horizonte. */
internal fun Scene.galaxy() {
    fill(ink(0x07051A), ink(0x1A0F42), ink(0x2D1660), ink(0x0E0A2E))
    paint.blendMode = BlendMode.SCREEN
    val clouds = intArrayOf(0xB43CC8, 0x6A4BFF, 0x2FA8E8, 0xE8559B)
    repeat(46) {
        val along = between(0f, 1f)
        glow(
            w * (along * 1.3f - 0.15f), h * (0.56f - 0.40f * along + between(-0.06f, 0.06f)),
            w * between(0.14f, 0.34f), clouds[random.nextInt(clouds.size)], between(0.07f, 0.19f),
        )
    }
    paint.blendMode = null
    stars(230, 0.86f, intArrayOf(0xFFFFFF, 0xCDE4FF, 0xF3D0FF))
    for ((x, y, size) in listOf(Triple(0.16f, 0.14f, 0.035f), Triple(0.58f, 0.09f, 0.022f), Triple(0.90f, 0.48f, 0.026f))) flare(w * x, h * y, w * size, WHITE)

    val x = w * 0.76f
    val y = h * 0.23f
    val r = w * 0.17f
    ringAround(x, y, r, behind = true)
    glow(x, y, r * 1.9f, 0x9A7BFF, 0.45f)
    sphere(x, y, r, 0xE9DCFF, 0x8B5CF0, 0x22104F)
    paint.shader = LinearGradient(0f, y - r, 0f, y, ink(WHITE, 0.75f), ink(WHITE, 0.02f), Shader.TileMode.CLAMP)
    canvas.drawOval(x - r * 0.66f, y - r * 0.92f, x + r * 0.66f, y - r * 0.10f, paint)
    ringAround(x, y, r, behind = false)

    // O horizonte: um planeta enorme, do qual só se vê o alto.
    val radius = w * 1.7f
    val centre = h + radius - w * 0.30f
    paint.shader = RadialGradient(
        w / 2, centre, radius * 1.09f, intArrayOf(ink(0x4FD8FF, 0f), ink(0x4FD8FF, 0.75f), ink(0x9A6BFF, 0.30f), ink(0x9A6BFF, 0f)),
        floatArrayOf(0.90f, 0.918f, 0.95f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(w / 2, centre, radius * 1.09f, paint)
    paint.shader = LinearGradient(0f, centre - radius, 0f, h, intArrayOf(ink(0x2A6FB8), ink(0x1A2F72), ink(0x0B0A2A)), null, Shader.TileMode.CLAMP)
    canvas.drawCircle(w / 2, centre, radius, paint)
    ring(w / 2, centre, radius, w * 0.006f, ink(0xBDF3FF, 0.85f))

    for ((bx, by, size) in listOf(Triple(0.12f, 0.36f, 0.070f), Triple(0.90f, 0.70f, 0.052f), Triple(0.07f, 0.77f, 0.034f), Triple(0.30f, 0.20f, 0.028f))) {
        bubble(w * bx, h * by, w * size)
    }
}

/** Galaxy Metro: o espaço chapado, com planetas, órbitas e um foguete. */
internal fun Scene.orbits() {
    fill(ink(0x1C1344), ink(0x211752), ink(0x140E36))
    listOf(0x2B1F68, 0x221958, 0x32257A, 0x271C60).forEachIndexed { i, rgb -> disc(w * 0.93f, h * 0.17f, w * (0.60f - i * 0.13f), ink(rgb)) }
    for ((tilt, size) in listOf(-24f to 0.92f, -24f to 1.22f)) {
        canvas.withRotation(tilt, w * 0.93f, h * 0.17f) { oval(w * 0.93f, h * 0.17f, w * size, w * size * 0.36f, w * 0.004f, ink(0x6E58D8, 0.7f)) }
    }
    val spots = intArrayOf(0xFFFFFF, 0xFFD23F, 0x27C4F5)
    repeat(46) {
        val x = between(0f, w)
        val y = h * between(0.02f, 0.84f)
        val arm = w * between(0.004f, 0.012f)
        val color = ink(spots[random.nextInt(spots.size)], 0.8f)
        rect(x - arm, y - arm * 0.22f, x + arm, y + arm * 0.22f, color)
        rect(x - arm * 0.22f, y - arm, x + arm * 0.22f, y + arm, color)
    }
    // Planeta com anel, na beirada.
    disc(w * 0.03f, h * 0.55f, w * 0.17f, ink(0xE0318C))
    disc(w * 0.00f, h * 0.535f, w * 0.10f, ink(0xF0519F))
    canvas.withRotation(-18f, w * 0.03f, h * 0.55f) { oval(w * 0.03f, h * 0.55f, w * 0.27f, w * 0.07f, w * 0.022f, ink(0xFFD23F)) }
    for ((x, y, r, rgb) in listOf(Dot(0.99f, 0.56f, 0.060f, 0x27C4F5), Dot(0.82f, 0.74f, 0.032f, 0xFF8A00), Dot(0.11f, 0.19f, 0.040f, 0x27C4F5))) {
        ring(x * w, y * h, r * w, r * w * 0.28f, ink(rgb))
        disc(x * w, y * h, r * w * 0.45f, ink(rgb))
    }
    // As faixas passam só embaixo, atrás do dock.
    stripe(0.800f, 0x27C4F5)
    stripe(0.824f, 0xE0318C)
    stripe(0.848f, 0xFFD23F)
    rocket(w * 0.74f, h * 0.855f, w * 0.17f)
    hill(0.905f, 0.012f, 0.30f, 0x6C53D6, 0x432F9C, fade = 0.09f)
    for ((x, y, r) in listOf(Triple(0.12f, 0.945f, 0.06f), Triple(0.46f, 0.970f, 0.035f), Triple(0.84f, 0.950f, 0.08f))) {
        fillOval(w * x, h * y, w * r, w * r * 0.34f, ink(0x3A2886))
    }
}

/** Angelcore: luz dourada, uma auréola, asas e um mar de nuvens. */
internal fun Scene.wings() {
    fill(ink(0xBCD1F4), ink(0xE6DAF3), ink(0xFFE9D4), ink(0xFFF5E4))
    val x = w * 0.5f
    val y = h * 0.34f
    glow(x, y, w * 1.05f, 0xFFF0BE, 0.95f)
    repeat(16) { ray ->
        val from = (ray * 22.5f - 7f) * PI.toFloat() / 180
        val to = from + 0.13f
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + cos(from) * h, y + sin(from) * h)
            lineTo(x + cos(to) * h, y + sin(to) * h)
            close()
        }
        paint.shader = RadialGradient(x, y, h * 0.62f, ink(WHITE, 0.34f), ink(WHITE, 0f), Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
    }
    for (side in listOf(-1f, 1f)) {
        canvas.withSave {
            scale(side, 1f, x, 0f)
            feathers(x + w * 0.045f, h * 0.36f, 11, w * 0.47f, -52f, 9f, ink(WHITE, 0.82f))
            feathers(x + w * 0.035f, h * 0.362f, 8, w * 0.30f, -42f, 11f, ink(0xFFFBF0, 0.96f))
        }
    }
    oval(x, h * 0.245f, w * 0.15f, w * 0.045f, w * 0.034f, ink(0xFFE9A8, 0.45f))
    oval(x, h * 0.245f, w * 0.15f, w * 0.045f, w * 0.013f, ink(0xE0AE3C))
    for ((sx, sy, size) in listOf(Triple(0.14f, 0.16f, 0.034f), Triple(0.85f, 0.13f, 0.026f), Triple(0.80f, 0.50f, 0.030f), Triple(0.17f, 0.54f, 0.020f), Triple(0.62f, 0.60f, 0.016f))) {
        star(w * sx, h * sy, w * size, ink(0xE7B84C, 0.9f))
    }
    for ((cx, cy, size) in listOf(Triple(0.10f, 0.86f, 0.34f), Triple(0.62f, 0.88f, 0.40f), Triple(0.98f, 0.82f, 0.30f), Triple(0.34f, 0.97f, 0.46f), Triple(0.85f, 0.99f, 0.40f))) {
        cloud(w * cx, h * cy, w * size)
    }
}

/** Cybercore: trilhas de circuito nas beiradas, um visor apagado e uma grade em perspectiva. */
internal fun Scene.circuits() {
    fill(ink(0x02050A), ink(0x061422), ink(0x03070D))
    val x = w * 0.5f
    val y = h * 0.34f
    glow(x, y, w * 0.85f, 0x0B5A78, 0.42f)
    for ((size, alpha) in listOf(0.20f to 0.34f, 0.29f to 0.22f, 0.40f to 0.13f)) ring(x, y, w * size, w * 0.003f, ink(0x19F0D0, alpha))
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = w * 0.014f
    paint.color = ink(0x0FB5D6, 0.35f)
    for ((start, sweep) in listOf(15f to 68f, 135f to 40f, 232f to 82f)) {
        val r = w * 0.345f
        canvas.drawArc(x - r, y - r, x + r, y + r, start, sweep, false, paint)
    }
    paint.style = Paint.Style.FILL
    paint.color = ink(0)

    // Trilhas: saem de um lado, fazem uma quina de 45 graus e terminam num ponto.
    for (row in 0 until 18) {
        val left = row % 2 == 0
        val top = h * (0.04f + row * 0.040f) + h * between(-0.008f, 0.008f)
        val first = w * between(0.02f, 0.09f)
        val bend = w * between(0.02f, 0.05f) * if (random.nextBoolean()) 1 else -1
        val last = w * between(0.01f, 0.05f)
        val end = first + kotlin.math.abs(bend) + last
        fun at(distance: Float) = if (left) distance else w - distance
        val rgb = if (row % 5 == 3) 0xFF4FA8 else 0x19F0D0
        val path = Path().apply {
            moveTo(at(0f), top)
            lineTo(at(first), top)
            lineTo(at(first + kotlin.math.abs(bend)), top + bend)
            lineTo(at(end), top + bend)
        }
        line(path, w * 0.004f, ink(rgb, 0.45f))
        glow(at(end), top + bend, w * 0.025f, rgb, 0.40f)
        ring(at(end), top + bend, w * 0.009f, w * 0.004f, ink(rgb, 0.7f))
    }

    val horizon = h * 0.80f
    glow(x, horizon, w * 0.75f, 0x0FB5D6, 0.40f)
    var gap = h * 0.006f
    var down = horizon
    while (down < h) {
        rect(0f, down, w, down + w * 0.003f, ink(0x19F0D0, 0.38f))
        down += gap
        gap *= 1.34f
    }
    for (i in -9..9) {
        val path = Path().apply {
            moveTo(x + i * w * 0.045f, horizon)
            lineTo(x + i * w * 0.30f, h)
        }
        line(path, w * 0.003f, ink(0x19F0D0, 0.32f))
    }
    rect(0f, horizon - w * 0.004f, w, horizon + w * 0.003f, ink(0x9CFFF0, 0.85f))
}

/** Dreamcore: um céu lilás, uma porta aberta para outro céu, degraus soltos no ar e um chão de xadrez. */
internal fun Scene.doorInTheSky() {
    fill(ink(0x86A2F0), ink(0xC3AFF4), ink(0xF6C3E2), ink(0xFFD9D2), to = h * 0.72f)
    // Uma lua em forma de foice.
    val moon = Path().apply { addCircle(w * 0.24f, h * 0.17f, w * 0.14f, Path.Direction.CW) }
    moon.op(Path().apply { addCircle(w * 0.31f, h * 0.145f, w * 0.125f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
    glow(w * 0.20f, h * 0.18f, w * 0.30f, 0xFFFBEA, 0.55f)
    shape(moon, ink(0xFFF8E1))
    cloud(w * 0.82f, h * 0.20f, w * 0.26f)
    cloud(w * 0.14f, h * 0.42f, w * 0.24f)
    cloud(w * 0.95f, h * 0.50f, w * 0.22f)
    stars(40, 0.30f, intArrayOf(0xFFFFFF))

    val horizon = h * 0.72f
    checkerboard(horizon)

    // Os degraus sobem do chão até lugar nenhum.
    repeat(6) { step ->
        val left = w * (0.03f + step * 0.052f)
        val top = horizon - h * (0.020f + step * 0.030f)
        rect(left, top, left + w * 0.13f, top + h * 0.008f, ink(0xFFF6FF))
        rect(left, top + h * 0.008f, left + w * 0.13f, top + h * 0.019f, ink(0x9C7FD0))
    }

    val left = w * 0.63f
    val right = w * 0.83f
    val top = horizon - h * 0.19f
    val bottom = horizon + h * 0.012f
    val frame = w * 0.016f
    glow((left + right) / 2, (top + bottom) / 2, w * 0.34f, 0xFFF3C4, 0.55f)
    rect(left - frame, top - frame, right + frame, bottom, ink(0xFFFDF8))
    paint.shader = LinearGradient(0f, top, 0f, bottom, ink(0x8FD3FF), ink(0xFFF3C4), Shader.TileMode.CLAMP)
    canvas.drawRect(left, top, right, bottom, paint)
    canvas.withSave {
        clipRect(left, top, right, bottom)
        cloud(left + (right - left) * 0.35f, top + (bottom - top) * 0.30f, w * 0.13f)
        cloud(left + (right - left) * 0.75f, top + (bottom - top) * 0.72f, w * 0.15f)
    }
    // A folha da porta, aberta para fora.
    val leaf = Path().apply {
        moveTo(right, top)
        lineTo(right + w * 0.085f, top + h * 0.022f)
        lineTo(right + w * 0.085f, bottom + h * 0.020f)
        lineTo(right, bottom)
        close()
    }
    shape(leaf, ink(0xE7D6F8))
    disc(right + w * 0.062f, (top + bottom) / 2 + h * 0.012f, w * 0.010f, ink(0xD8A53C))

    for ((x, y, size) in listOf(Triple(0.46f, 0.30f, 0.040f), Triple(0.90f, 0.38f, 0.026f), Triple(0.40f, 0.58f, 0.020f))) bubble(w * x, h * y, w * size)
}

private data class Dot(val x: Float, val y: Float, val r: Float, val rgb: Int)

private fun Scene.stars(count: Int, down: Float, colors: IntArray) = repeat(count) {
    disc(between(0f, w), h * between(0.01f, down), w * between(0.0010f, 0.0038f), ink(colors[random.nextInt(colors.size)], between(0.3f, 0.95f)))
}

/** Estrela de quatro pontas. */
private fun Scene.star(x: Float, y: Float, r: Float, color: Int) {
    val path = Path().apply {
        moveTo(x, y - r)
        quadTo(x, y, x + r, y)
        quadTo(x, y, x, y + r)
        quadTo(x, y, x - r, y)
        quadTo(x, y, x, y - r)
        close()
    }
    shape(path, color)
}

private fun Scene.flare(x: Float, y: Float, r: Float, rgb: Int) {
    glow(x, y, r, rgb, 0.6f)
    star(x, y, r, ink(rgb, 0.95f))
}

private fun Scene.sphere(x: Float, y: Float, r: Float, light: Int, middle: Int, dark: Int) {
    paint.shader = RadialGradient(
        x - r * 0.35f, y - r * 0.40f, r * 1.6f, intArrayOf(ink(light), ink(middle), ink(dark)), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(x, y, r, paint)
}

/** O anel inclinado de um planeta, em duas metades: a de trás vem antes dele. */
private fun Scene.ringAround(x: Float, y: Float, r: Float, behind: Boolean) = canvas.withRotation(-20f, x, y) {
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = r * 0.16f
    paint.color = ink(0xD9C6FF, if (behind) 0.45f else 0.85f)
    drawArc(x - r * 1.75f, y - r * 0.42f, x + r * 1.75f, y + r * 0.42f, if (behind) 180f else 0f, 180f, false, paint)
    paint.style = Paint.Style.FILL
    paint.color = ink(0)
}

private fun Scene.line(path: Path, width: Float, color: Int) {
    paint.shader = null
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = width
    paint.color = color
    canvas.drawPath(path, paint)
    paint.style = Paint.Style.FILL
    paint.color = ink(0)
}

private fun Scene.oval(x: Float, y: Float, across: Float, tall: Float, width: Float, color: Int) =
    line(Path().apply { addOval(x - across, y - tall, x + across, y + tall, Path.Direction.CW) }, width, color)

private fun Scene.fillOval(x: Float, y: Float, across: Float, tall: Float, color: Int) =
    shape(Path().apply { addOval(x - across, y - tall, x + across, y + tall, Path.Direction.CW) }, color)

private fun Scene.rect(left: Float, top: Float, right: Float, bottom: Float, color: Int) =
    shape(Path().apply { addRect(left, top, right, bottom, Path.Direction.CW) }, color)

/** Uma faixa chapada em curva, de um lado ao outro. */
private fun Scene.stripe(at: Float, rgb: Int) {
    val thick = h * 0.015f
    val path = Path().apply {
        moveTo(-w * 0.05f, h * (at + 0.035f))
        cubicTo(w * 0.35f, h * (at + 0.075f), w * 0.60f, h * (at - 0.060f), w * 1.05f, h * (at - 0.020f))
        lineTo(w * 1.05f, h * (at - 0.020f) + thick)
        cubicTo(w * 0.60f, h * (at - 0.060f) + thick, w * 0.35f, h * (at + 0.075f) + thick, -w * 0.05f, h * (at + 0.035f) + thick)
        close()
    }
    shape(path, ink(rgb))
}

/** Em pé, um pouco inclinado; [size] é a altura. */
private fun Scene.rocket(x: Float, y: Float, size: Float) = canvas.withRotation(24f, x, y) {
    val half = size * 0.17f
    val flame = Path().apply {
        moveTo(x - half * 0.6f, y + size * 0.30f)
        lineTo(x, y + size * 0.68f)
        lineTo(x + half * 0.6f, y + size * 0.30f)
        close()
    }
    shape(flame, ink(0xFF8A00))
    for (side in listOf(-1f, 1f)) {
        val fin = Path().apply {
            moveTo(x + side * half * 0.8f, y + size * 0.02f)
            lineTo(x + side * half * 2.0f, y + size * 0.36f)
            lineTo(x + side * half * 0.6f, y + size * 0.30f)
            close()
        }
        shape(fin, ink(0xE0318C))
    }
    val body = Path().apply {
        moveTo(x, y - size * 0.50f)
        cubicTo(x + half * 1.45f, y - size * 0.25f, x + half * 1.15f, y + size * 0.15f, x + half * 0.7f, y + size * 0.32f)
        lineTo(x - half * 0.7f, y + size * 0.32f)
        cubicTo(x - half * 1.15f, y + size * 0.15f, x - half * 1.45f, y - size * 0.25f, x, y - size * 0.50f)
        close()
    }
    shape(body, ink(0xFFFFFF))
    disc(x, y - size * 0.14f, half * 0.55f, ink(0x1C1344))
    disc(x, y - size * 0.14f, half * 0.40f, ink(0x27C4F5))
}

/** Um leque de penas a partir de um ombro, para a direita; [first] é o ângulo da mais alta e [step], o passo até a seguinte. */
private fun Scene.feathers(x: Float, y: Float, count: Int, longest: Float, first: Float, step: Float, color: Int) {
    for (i in 0 until count) {
        val length = longest * (1f - 0.055f * i)
        canvas.withRotation(first + step * i, x, y) {
            val thick = longest * 0.075f
            val feather = Path().apply {
                moveTo(x, y)
                cubicTo(x + length * 0.35f, y - thick, x + length * 0.90f, y - thick, x + length, y + thick * 0.15f)
                cubicTo(x + length * 0.80f, y + thick * 0.95f, x + length * 0.30f, y + thick * 0.70f, x, y)
                close()
            }
            shape(feather, color)
            line(feather, longest * 0.006f, ink(0xD6B46A, 0.55f))
        }
    }
}

/** Ladrilhos em perspectiva de [horizon] até o fim da tela. */
private fun Scene.checkerboard(horizon: Float) {
    rect(0f, horizon, w, h, ink(0xF0E2F6))
    var top = horizon
    var tall = h * 0.010f
    var row = 0
    while (top < h) {
        val bottom = top + tall
        // Quanto mais perto, mais largo o ladrilho.
        val near = w * 0.05f + (top - horizon) * 0.9f
        val far = w * 0.05f + (bottom - horizon) * 0.9f
        var column = -(w / near).toInt() - 2
        while (column * near < w) {
            if ((column + row) % 2 == 0) {
                val tile = Path().apply {
                    moveTo(w / 2 + column * near, top)
                    lineTo(w / 2 + (column + 1) * near, top)
                    lineTo(w / 2 + (column + 1) * far, bottom)
                    lineTo(w / 2 + column * far, bottom)
                    close()
                }
                shape(tile, ink(0xB294DD))
            }
            column++
        }
        top = bottom
        tall *= 1.28f
        row++
    }
    // A distância desmancha o xadrez.
    paint.shader = LinearGradient(0f, horizon, 0f, horizon + h * 0.07f, ink(0xFFD9D2), ink(0xFFD9D2, 0f), Shader.TileMode.CLAMP)
    canvas.drawRect(0f, horizon, w, horizon + h * 0.07f, paint)
}
