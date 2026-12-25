package dev.muryo.launcher.wallpaper

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

const val MAX_ZOOM = 5f

/** Quanto dividir a imagem para nenhum lado passar de [maxSide]. */
fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
    val side = maxOf(width, height)
    return ((side + maxSide - 1) / maxSide).coerceAtLeast(1)
}

/** Parte da imagem que aparece na tela, em pixels da imagem. Com zoom 1, a imagem só cobre a tela. */
fun visibleRect(image: Size, screen: Size, zoom: Float, center: Offset): Rect {
    val scale = minOf(image.width / screen.width, image.height / screen.height) / zoom.coerceIn(1f, MAX_ZOOM)
    val width = screen.width * scale
    val height = screen.height * scale
    val left = (center.x - width / 2).coerceIn(0f, (image.width - width).coerceAtLeast(0f))
    val top = (center.y - height / 2).coerceIn(0f, (image.height - height).coerceAtLeast(0f))
    return Rect(Offset(left, top), Size(width, height))
}
