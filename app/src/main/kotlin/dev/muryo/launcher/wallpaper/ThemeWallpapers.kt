package dev.muryo.launcher.wallpaper

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import dev.muryo.launcher.settings.AeroTheme
import dev.muryo.launcher.settings.AngelcoreTheme
import dev.muryo.launcher.settings.CatppuccinMochaTheme
import dev.muryo.launcher.settings.CybercoreTheme
import dev.muryo.launcher.settings.DreamcoreTheme
import dev.muryo.launcher.settings.FrutigerAeroTheme
import dev.muryo.launcher.settings.FrutigerMetroTheme
import dev.muryo.launcher.settings.GalaxyAeroTheme
import dev.muryo.launcher.settings.GalaxyMetroTheme
import dev.muryo.launcher.settings.RetroTheme
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * O wallpaper que acompanha um tema especial, desenhado no tamanho da tela; `null` se o tema não tem um.
 * Como o do Muryo, não pesa no app nem perde nitidez.
 */
fun themeWallpaper(themeId: String, width: Int, height: Int): Bitmap? {
    val draw: Scene.() -> Unit = when (themeId) {
        FrutigerAeroTheme.id -> Scene::meadow
        AeroTheme.id -> Scene::aurora
        FrutigerMetroTheme.id -> Scene::metro
        RetroTheme.id -> Scene::pixels
        CatppuccinMochaTheme.id -> Scene::catOnTheHill
        GalaxyAeroTheme.id -> Scene::galaxy
        GalaxyMetroTheme.id -> Scene::orbits
        AngelcoreTheme.id -> Scene::wings
        CybercoreTheme.id -> Scene::circuits
        DreamcoreTheme.id -> Scene::doorInTheSky
        else -> return null
    }
    val image = createBitmap(width, height)
    Scene(Canvas(image), width.toFloat(), height.toFloat()).draw()
    return image
}

/** Uma cor `0xRRGGBB` com a opacidade [alpha]. */
internal fun ink(rgb: Int, alpha: Float = 1f): Int = ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24) or rgb

internal const val WHITE = 0xFFFFFF

internal class Scene(val canvas: Canvas, val w: Float, val h: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    // Sempre o mesmo desenho: a prévia tem de ser igual ao wallpaper.
    val random = Random(7)
    fun between(from: Float, to: Float) = from + (to - from) * random.nextFloat()

    fun fill(vararg colors: Int, from: Float = 0f, to: Float = h) {
        paint.shader = LinearGradient(0f, from, 0f, to, colors, null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    fun glow(x: Float, y: Float, radius: Float, rgb: Int, alpha: Float) {
        paint.shader = RadialGradient(
            x, y, radius, intArrayOf(ink(rgb, alpha), ink(rgb, alpha * 0.45f), ink(rgb, 0f)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(x, y, radius, paint)
    }

    fun disc(x: Float, y: Float, radius: Float, color: Int) = shape(Path().apply { addCircle(x, y, radius, Path.Direction.CW) }, color)

    fun shape(path: Path, color: Int) {
        paint.shader = null
        paint.color = color
        canvas.drawPath(path, paint)
        paint.color = ink(0)
    }

    fun ring(x: Float, y: Float, radius: Float, width: Float, color: Int) {
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.FILL
        paint.color = ink(0)
    }

    /** Altura de um morro em [x], de 0 a 1. */
    fun ridge(at: Float, wave: Float, shift: Float, x: Float) =
        h * (at + wave * (sin(2 * PI * (x * 0.8 + shift)) + 0.4 * sin(2 * PI * (x * 1.7 + shift * 2.3))).toFloat())

    fun hill(at: Float, wave: Float, shift: Float, top: Int, bottom: Int, fade: Float = 0.25f) {
        val path = Path().apply {
            moveTo(0f, h)
            for (step in 0..STEPS) lineTo(w * step / STEPS, ridge(at, wave, shift, step.toFloat() / STEPS))
            lineTo(w, h)
            close()
        }
        val start = h * (at - wave)
        paint.shader = LinearGradient(0f, start, 0f, start + h * fade, ink(top), ink(bottom), Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
    }

    // Frutiger Aero: céu limpo, campo verde, água e bolhas de vidro.

    fun meadow() {
        fill(ink(0x1277C8), ink(0x45B4EE), ink(0xBDEBFB), to = h * 0.62f)
        glow(w * 0.82f, h * 0.13f, w * 0.95f, WHITE, 0.75f)
        cloud(w * 0.24f, h * 0.27f, w * 0.30f)
        cloud(w * 0.80f, h * 0.37f, w * 0.36f)
        cloud(w * 0.18f, h * 0.47f, w * 0.24f)
        hill(0.575f, 0.020f, 0.15f, 0x9ADB5A, 0x4FAE3A)
        hill(0.625f, 0.028f, 0.55f, 0x86D63C, 0x2F9A34)
        hill(0.695f, 0.022f, 0.95f, 0xB4EC4E, 0x2C9133, fade = 0.16f)
        water(h * 0.80f)
        for ((x, y, r) in BUBBLES) bubble(x * w, y * h, r * w)
    }

    fun cloud(x: Float, y: Float, size: Float) {
        repeat(26) {
            val side = between(-1f, 1f)
            val lift = (1 - side * side) * between(0f, 0.42f)
            glow(x + side * size, y - lift * size, size * between(0.20f, 0.38f), WHITE, 0.34f)
        }
    }

    private fun water(top: Float) {
        val path = Path().apply {
            moveTo(0f, h)
            for (step in 0..STEPS) lineTo(w * step / STEPS, top + h * 0.012f * sin(2 * PI * (step.toFloat() / STEPS * 1.1 + 0.2)).toFloat())
            lineTo(w, h)
            close()
        }
        paint.shader = LinearGradient(0f, top, 0f, h, intArrayOf(ink(0x8FE6F2), ink(0x24A9D6), ink(0x07609F)), null, Shader.TileMode.CLAMP)
        canvas.drawPath(path, paint)
        repeat(16) {
            val y = top + (h - top) * between(0.10f, 0.95f)
            val x = between(0f, w)
            val long = w * between(0.08f, 0.30f)
            val thick = h * between(0.0012f, 0.0032f)
            shape(Path().apply { addOval(x - long, y - thick, x + long, y + thick, Path.Direction.CW) }, ink(WHITE, between(0.18f, 0.45f)))
        }
    }

    fun bubble(x: Float, y: Float, r: Float) {
        if (r <= 0f) return
        paint.shader = RadialGradient(
            x, y, r, intArrayOf(ink(WHITE, 0.04f), ink(0xCFF4FF, 0.14f), ink(WHITE, 0.62f)), floatArrayOf(0f, 0.72f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(x, y, r, paint)
        // O reflexo do céu em cima e a luz que atravessa embaixo.
        paint.shader = LinearGradient(0f, y - r * 0.88f, 0f, y, ink(WHITE, 0.85f), ink(WHITE, 0.05f), Shader.TileMode.CLAMP)
        canvas.drawOval(x - r * 0.64f, y - r * 0.88f, x + r * 0.64f, y - r * 0.04f, paint)
        glow(x, y + r * 0.58f, r * 0.42f, WHITE, 0.45f)
    }

    // Aero: véus de luz sobre azul profundo.

    fun aurora() {
        fill(ink(0x04101F), ink(0x0A3157), ink(0x0F5C8C), ink(0x072742))
        glow(w * 0.75f, h * 0.58f, w * 1.15f, 0x2FB4E8, 0.55f)
        glow(w * 0.10f, h * 0.76f, w * 0.85f, 0x2BD0A8, 0.32f)
        paint.blendMode = BlendMode.SCREEN
        veil(0.66f, 0.10f, 0.02f, 0.26f, 0x35C5F0, 0.50f)
        veil(0.60f, 0.13f, 0.34f, 0.20f, 0x58E0C0, 0.36f)
        veil(0.72f, 0.09f, 0.62f, 0.30f, 0x3E8BEA, 0.46f)
        veil(0.55f, 0.07f, 0.85f, 0.14f, 0xBDF3FF, 0.26f)
        paint.blendMode = null
        repeat(34) { glow(between(0f, w), h * between(0.30f, 0.95f), w * between(0.006f, 0.028f), 0xD8F6FF, between(0.15f, 0.55f)) }
    }

    /** Uma cortina de luz: nítida na borda de baixo e desfeita para cima. */
    private fun veil(at: Float, wave: Float, shift: Float, tall: Float, rgb: Int, alpha: Float) {
        fun edge(x: Float) = h * (at - 0.16f * x + wave * sin(2 * PI * (x * 0.75 + shift)).toFloat())
        val slices = 160
        for (step in 0 until slices) {
            val x = step.toFloat() / slices
            val y = edge(x)
            val up = h * tall
            paint.shader = LinearGradient(
                0f, y - up, 0f, y, intArrayOf(ink(rgb, 0f), ink(rgb, alpha * 0.35f), ink(rgb, alpha)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
            // Sem suavizar: duas fatias vizinhas somadas deixariam um risco.
            paint.isAntiAlias = false
            canvas.drawRect((w * step / slices).toInt().toFloat(), y - up, (w * (step + 1) / slices).toInt().toFloat(), y, paint)
            paint.isAntiAlias = true
        }
    }

    // Frutiger Metro: faixas, círculos e uma cidade, tudo chapado.

    fun metro() {
        fill(ink(0xFDFFF4), ink(0xE4F7B4), ink(0xB6E04A))
        for ((step, rgb) in listOf(0xD9F29A, 0xEDFBC8, 0xCBEA7C, 0xF6FDE2).withIndex()) disc(w * 0.86f, h * 0.30f, w * (0.62f - step * 0.13f), ink(rgb))
        dots(w * 0.07f, h * 0.36f, 0xE6007E)
        swoosh(0.60f, 0.050f, 0x00AEEF)
        swoosh(0.645f, 0.040f, 0xE6007E)
        swoosh(0.68f, 0.034f, 0xFF8A00)
        swoosh(0.71f, 0.030f, 0xFFFFFF)
        for ((x, y, r, rgb) in RINGS) {
            ring(x * w, y * h, r * w, r * w * 0.28f, ink(rgb))
            disc(x * w, y * h, r * w * 0.45f, ink(rgb))
        }
        city()
        hill(0.90f, 0.012f, 0.30f, 0x5FA31A, 0x3F7F12)
    }

    private fun swoosh(at: Float, thick: Float, rgb: Int) {
        val path = Path().apply {
            moveTo(-w * 0.1f, h * (at + 0.12f))
            cubicTo(w * 0.35f, h * (at + 0.17f), w * 0.45f, h * (at - 0.13f), w * 1.1f, h * (at - 0.17f))
            lineTo(w * 1.1f, h * (at - 0.17f + thick * 1.7f))
            cubicTo(w * 0.50f, h * (at - 0.10f + thick), w * 0.40f, h * (at + 0.17f + thick), -w * 0.1f, h * (at + 0.12f + thick * 0.5f))
            close()
        }
        shape(path, ink(rgb))
    }

    private fun dots(left: Float, top: Float, rgb: Int) {
        for (row in 0 until 7) for (column in 0 until 7 - row) {
            disc(left + column * w * 0.042f, top + row * w * 0.042f, w * 0.013f * (1f - (row + column) * 0.11f), ink(rgb))
        }
    }

    private fun city() {
        val dark = ink(0x2B5B12)
        val window = ink(0xD8F59A)
        var x = -w * 0.02f
        while (x < w) {
            val wide = w * between(0.07f, 0.13f)
            val top = h * between(0.79f, 0.87f)
            shape(Path().apply { addRect(x, top, x + wide, h, Path.Direction.CW) }, dark)
            val pane = w * 0.012f
            var y = top + pane * 1.6f
            while (y < h * 0.90f) {
                var at = x + pane
                while (at + pane < x + wide) {
                    if (random.nextInt(3) > 0) shape(Path().apply { addRect(at, y, at + pane, y + pane, Path.Direction.CW) }, window)
                    at += pane * 2
                }
                y += pane * 2.2f
            }
            x += wide + w * between(0.004f, 0.02f)
        }
    }

    // Retrô: uma paisagem de poucos pixels e poucas cores.

    fun pixels() {
        val columns = minOf(RETRO_COLUMNS, w.toInt())
        val rows = (columns * h / w).toInt().coerceAtLeast(1)
        val small = createBitmap(columns, rows)
        val sunX = columns * 0.68f
        val sunY = rows * 0.40f
        val sun = columns * 0.19f
        for (y in 0 until rows) for (x in 0 until columns) {
            val fx = x.toFloat() / columns
            val fy = y.toFloat() / rows
            // O pontilhado mistura duas cores vizinhas, como nas telas de 256 cores.
            val dither = (BAYER[y % 4][x % 4] + 0.5f) / 16f
            val far = 0.60f + 0.030f * sin(fx * 7f + 0.6f) + 0.018f * sin(fx * 17f)
            val near = 0.70f + 0.035f * sin(fx * 5f + 3.2f)
            val fromSun = (x - sunX) * (x - sunX) + (y - sunY) * (y - sunY)
            val color = when {
                fy > near -> shade(GRASS, (fy - near) / (1f - near), dither)
                fy > far -> shade(HILLS_FAR, (fy - far) / 0.14f, dither)
                PIXEL_CLOUDS.any { (cx, cy, size) -> inCloud(x - (cx * columns).toInt(), y - (cy * rows).toInt(), (size * columns).toInt()) } -> ink(WHITE)
                fromSun < sun * sun -> shade(SUN, (y - sunY + sun) / (2 * sun), dither)
                else -> shade(SKY, fy / 0.62f, dither)
            }
            small.setPixel(x, y, color)
        }
        paint.shader = null
        paint.isFilterBitmap = false
        canvas.drawBitmap(small, null, android.graphics.RectF(0f, 0f, w, h), paint)
    }

    private fun shade(colors: IntArray, at: Float, dither: Float): Int =
        ink(colors[(at.coerceIn(0f, 1f) * (colors.size - 1) + dither).toInt().coerceIn(0, colors.lastIndex)])

    /** Três degraus, um em cima do outro. */
    private fun inCloud(x: Int, y: Int, size: Int): Boolean {
        val step = (size / 6).coerceAtLeast(1)
        return when (y.floorDiv(step)) {
            0 -> x in 0 until size
            -1 -> x in step until size - step
            -2 -> x in step * 2 until size - step * 2
            else -> false
        }
    }

    // Catppuccin Mocha: um gato olhando a lua.

    fun catOnTheHill() {
        fill(ink(0x11111B), ink(0x1E1E2E), ink(0x45405F), ink(0x6E5F8C), to = h * 0.80f)
        repeat(70) {
            val rgb = STARS[random.nextInt(STARS.size)]
            disc(between(0f, w), h * between(0.02f, 0.58f), w * between(0.0015f, 0.0045f), ink(rgb, between(0.35f, 0.95f)))
        }
        val moonX = w * 0.64f
        val moonY = h * 0.50f
        val moon = w * 0.27f
        glow(moonX, moonY, moon * 2.3f, 0xCBA6F7, 0.42f)
        disc(moonX, moonY, moon, ink(0xF5E0DC))
        for ((x, y, r) in CRATERS) disc(moonX + x * moon, moonY + y * moon, r * moon, ink(0xF2CDCD))
        hill(0.655f, 0.018f, 0.40f, 0x585B70, 0x313244)
        val seat = 0.64f
        val ground = ridge(HILL_AT, HILL_WAVE, HILL_SHIFT, seat)
        cat(w * seat, ground + h * 0.006f, w * 0.20f)
        hill(HILL_AT, HILL_WAVE, HILL_SHIFT, 0x313244, 0x1E1E2E)
        hill(0.82f, 0.022f, 0.85f, 0x1E1E2E, 0x11111B)
    }

    /** Sentado, de costas; [ground] é o chão e [size], a altura. */
    private fun cat(x: Float, ground: Float, size: Float) {
        val color = ink(0x181825)
        val body = Path().apply {
            moveTo(x - size * 0.27f, ground)
            cubicTo(x - size * 0.36f, ground - size * 0.34f, x - size * 0.16f, ground - size * 0.50f, x - size * 0.13f, ground - size * 0.66f)
            lineTo(x + size * 0.13f, ground - size * 0.66f)
            cubicTo(x + size * 0.16f, ground - size * 0.50f, x + size * 0.36f, ground - size * 0.34f, x + size * 0.27f, ground)
            close()
        }
        shape(body, color)
        val headY = ground - size * 0.74f
        shape(Path().apply { addOval(x - size * 0.21f, headY - size * 0.17f, x + size * 0.21f, headY + size * 0.17f, Path.Direction.CW) }, color)
        for (side in listOf(-1f, 1f)) {
            val ear = Path().apply {
                moveTo(x + side * size * 0.205f, headY - size * 0.03f)
                lineTo(x + side * size * 0.185f, headY - size * 0.30f)
                lineTo(x + side * size * 0.03f, headY - size * 0.15f)
                close()
            }
            shape(ear, color)
        }
        paint.shader = null
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = size * 0.075f
        val tail = Path().apply {
            moveTo(x + size * 0.20f, ground - size * 0.05f)
            cubicTo(x + size * 0.62f, ground - size * 0.02f, x + size * 0.58f, ground - size * 0.38f, x + size * 0.44f, ground - size * 0.40f)
        }
        canvas.drawPath(tail, paint)
        paint.style = Paint.Style.FILL
        paint.color = ink(0)
    }

    private companion object {
        const val STEPS = 240
        const val RETRO_COLUMNS = 120
        const val HILL_AT = 0.735f
        const val HILL_WAVE = 0.022f
        const val HILL_SHIFT = 0.70f

        val BUBBLES = listOf(
            Triple(0.80f, 0.52f, 0.105f), Triple(0.60f, 0.61f, 0.050f), Triple(0.17f, 0.66f, 0.085f),
            Triple(0.90f, 0.68f, 0.040f), Triple(0.38f, 0.74f, 0.034f), Triple(0.72f, 0.78f, 0.062f), Triple(0.08f, 0.55f, 0.028f),
        )
        val CRATERS = listOf(Triple(-0.42f, -0.30f, 0.17f), Triple(0.38f, -0.48f, 0.11f), Triple(-0.62f, 0.18f, 0.09f), Triple(0.60f, 0.05f, 0.14f))
        val STARS = intArrayOf(0xCDD6F4, 0xF5C2E7, 0x89DCEB, 0xF9E2AF, 0xB4BEFE)

        class Ring(val x: Float, val y: Float, val r: Float, val rgb: Int) {
            operator fun component1() = x
            operator fun component2() = y
            operator fun component3() = r
            operator fun component4() = rgb
        }

        val RINGS = listOf(
            Ring(0.20f, 0.56f, 0.085f, 0x00AEEF), Ring(0.38f, 0.49f, 0.045f, 0xFF8A00),
            Ring(0.84f, 0.67f, 0.070f, 0xE6007E), Ring(0.66f, 0.73f, 0.040f, 0x00AEEF),
        )

        val SKY = intArrayOf(0x006C8C, 0x008C9C, 0x2CB4B4, 0x84DCD0, 0xF4ECC0)
        val SUN = intArrayOf(0xFFF07C, 0xFFC84C, 0xFF8C3C)
        val HILLS_FAR = intArrayOf(0x4C9C8C, 0x2C7470)
        val GRASS = intArrayOf(0x5CBC4C, 0x2C8C3C, 0x145C34, 0x0C3C2C)
        val PIXEL_CLOUDS = listOf(Triple(0.10f, 0.26f, 0.30f), Triple(0.62f, 0.31f, 0.26f), Triple(0.24f, 0.47f, 0.22f))
        val BAYER = arrayOf(intArrayOf(0, 8, 2, 10), intArrayOf(12, 4, 14, 6), intArrayOf(3, 11, 1, 9), intArrayOf(15, 7, 13, 5))
    }
}
