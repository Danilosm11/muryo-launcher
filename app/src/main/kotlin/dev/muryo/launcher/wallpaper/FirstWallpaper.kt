package dev.muryo.launcher.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import dev.muryo.launcher.icons.path
import dev.muryo.launcher.settings.IconShape
import kotlin.math.PI
import kotlin.math.sin

/** Uma camada de morro: altura na tela, tamanho da onda, em que ponto ela começa e as cores de cima e de baixo. */
private class Hill(val at: Float, val wave: Float, val shift: Float, val top: Int, val bottom: Int)

private val HILLS = listOf(
    Hill(0.56f, 0.030f, 0.10f, 0xFF3E7F72.toInt(), 0xFF1E4A47.toInt()),
    Hill(0.65f, 0.036f, 0.62f, 0xFF28594F.toInt(), 0xFF15332F.toInt()),
    Hill(0.75f, 0.032f, 0.28f, 0xFF193B38.toInt(), 0xFF0E2120.toInt()),
    Hill(0.86f, 0.026f, 0.80f, 0xFF102524.toInt(), 0xFF0A1314.toInt()),
)

/**
 * O wallpaper do Muryo: uma lua em forma de Pedrinha sobre morros, nas cores do tema que vem no app.
 * Desenhado no tamanho da tela, então não pesa no app nem perde nitidez. Escuro em cima e embaixo, onde ficam as letras.
 */
fun muryoWallpaper(width: Int, height: Int): Bitmap {
    val image = createBitmap(width, height)
    val canvas = Canvas(image)
    val w = width.toFloat()
    val h = height.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    paint.shader = LinearGradient(
        0f, 0f, 0f, h * 0.68f,
        intArrayOf(0xFF0B1217.toInt(), 0xFF10242A.toInt(), 0xFF2B6560.toInt()), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, w, h, paint)

    val moon = w * 0.40f
    val moonX = w * 0.66f
    val moonY = h * 0.43f
    paint.shader = RadialGradient(moonX, moonY, moon * 1.7f, 0x557FD1AE, 0x007FD1AE, Shader.TileMode.CLAMP)
    canvas.drawRect(0f, 0f, w, h, paint)
    canvas.withTranslation(moonX - moon / 2, moonY - moon / 2) {
        paint.shader = LinearGradient(0f, 0f, moon * 0.4f, moon, 0xFFD6F5E6.toInt(), 0xFF6FC4A1.toInt(), Shader.TileMode.CLAMP)
        drawPath(IconShape.PEBBLE.path(moon), paint)
    }

    for (hill in HILLS) {
        val shape = Path().apply {
            moveTo(0f, h)
            for (step in 0..STEPS) {
                val x = step.toFloat() / STEPS
                // Duas ondas de tamanhos diferentes, para os morros não parecerem repetidos.
                val wave = sin(2 * PI * (x * 0.9 + hill.shift)) + 0.45 * sin(2 * PI * (x * 1.7 + hill.shift * 2.3))
                lineTo(x * w, h * (hill.at + hill.wave * wave.toFloat()))
            }
            lineTo(w, h)
            close()
        }
        val top = h * (hill.at - hill.wave)
        paint.shader = LinearGradient(0f, top, 0f, top + h * 0.2f, hill.top, hill.bottom, Shader.TileMode.CLAMP)
        canvas.drawPath(shape, paint)
    }
    return image
}

private const val STEPS = 240
