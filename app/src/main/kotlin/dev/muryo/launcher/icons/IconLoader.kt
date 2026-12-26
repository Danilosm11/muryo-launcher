package dev.muryo.launcher.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.IconShape
import dev.muryo.launcher.theme.blue
import dev.muryo.launcher.theme.contrast
import dev.muryo.launcher.theme.green
import dev.muryo.launcher.theme.red
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class IconRecipe { PACK, PACK_TINTED, ORIGINAL, ORIGINAL_ON_SURFACE, MONOCHROME_ON_SURFACE, TONED_ON_SURFACE }

fun iconRecipe(packSelected: Boolean, inPack: Boolean, tint: Boolean, hasMonochrome: Boolean): IconRecipe = when {
    inPack && tint -> IconRecipe.PACK_TINTED
    inPack -> IconRecipe.PACK
    tint && hasMonochrome -> IconRecipe.MONOCHROME_ON_SURFACE
    tint -> IconRecipe.TONED_ON_SURFACE
    packSelected -> IconRecipe.ORIGINAL_ON_SURFACE
    else -> IconRecipe.ORIGINAL
}

data class IconStyle(
    val pack: String?,
    val tint: Boolean,
    val accent: Int,
    val surface: Int,
    val cornerDp: Float,
    val sizePx: Int,
    val shape: IconShape = IconShape.AUTO,
    /** Se há uma cor clara atrás do ícone; `null` deixa os desenhos do pack como são. */
    val onLight: Boolean? = null,
)

private const val MB = 1024 * 1024
private const val BLOT_STEPS = 16

/** Telas mais densas pedem ícones maiores, e os aparelhos que as têm também dão mais memória. */
private fun cacheBytes() = (Runtime.getRuntime().maxMemory() / 8).coerceIn(32L * MB, 64L * MB).toInt()

/** Tamanho do ícone original dentro do fundo na cor do tema. */
private const val INNER_SCALE = 0.72f

/** Desenhos soltos ficam menores nos formatos escolhidos, para os cantos não serem cortados. */
private const val SHAPED_SCALE = 0.66f

/** Ícones adaptáveis são desenhados maiores que a área visível: 108 dp para 72 dp. */
private const val ADAPTIVE_SCALE = 1.5f

/** Luz mínima ao pintar em tons, para partes pretas não sumirem no fundo. */
private const val TONE_FLOOR = 0.35f

/** Um desenho só de linhas cobre pouco do quadro. */
private const val LINE_COVER = 0.4f
/** Que parte do desenho precisa sumir no fundo para ele ser repintado. */
private const val MOSTLY = 0.9f
private const val FAINT = 1.5
private const val DARK_LINE = 0xFF16181D.toInt()

class IconLoader(
    private val packs: PackSource,
    private val icons: AppIcons,
    private val density: () -> Float,
    private val dayOfMonth: () -> Int = { LocalDate.now().dayOfMonth },
) {
    // O estilo faz parte da chave: uma leitura atrasada de outro pack nunca aparece no lugar errado.
    private data class CacheKey(val app: AppKey, val style: IconStyle, val day: Int)

    private val cache = object : LruCache<CacheKey, ImageBitmap>(cacheBytes()) {
        override fun sizeOf(key: CacheKey, value: ImageBitmap) = value.width * value.height * 4
    }

    /** Quantos ícones de [sizePx] cabem na memória, com uma folga para os da tela inicial. */
    fun capacity(sizePx: Int): Int = cache.maxSize() / (sizePx * sizePx * 4).coerceAtLeast(1) * 9 / 10

    /** Só o que muda o desenho: trocar o tema não refaz os ícones que não usam as cores dele. */
    private fun IconStyle.essential(): IconStyle {
        val plate = pack != null || tint || shape.cuts
        return copy(
            accent = if (tint) accent else 0,
            surface = if (plate) surface else 0,
            cornerDp = if (plate && shape == IconShape.AUTO) cornerDp else 0f,
        )
    }

    private class LoadedPack(val packageName: String, val filter: AppFilter?)

    @Volatile private var loadedPack: LoadedPack? = null
    private val worker = Dispatchers.Default.limitedParallelism(4)

    /** Aumenta a cada [invalidate], para uma leitura que começou antes não gravar o ícone antigo. */
    private val generation = AtomicInteger()

    fun cached(key: AppKey, style: IconStyle): ImageBitmap? {
        val filter = loadedPack?.takeIf { it.packageName == style.pack }?.filter
        return cache.get(CacheKey(key, style.essential(), filter.dayFor(key, dayOfMonth())))
    }

    /** O dia só faz parte da chave dos ícones de calendário; os outros valem para sempre. */
    private fun AppFilter?.dayFor(key: AppKey, day: Int) = if (this != null && key.component() in calendars) day else 0

    private fun AppKey.component() = "$packageName/$activity"

    suspend fun load(key: AppKey, style: IconStyle): ImageBitmap {
        cached(key, style)?.let { return it }
        val day = dayOfMonth()
        val started = generation.get()
        return withContext(worker) {
            val filter = style.pack?.let { filterFor(it) }
            val fromPack = filter?.let { f ->
                f.calendars[key.component()]?.let { packs.drawable(style.pack, it + day) }
                    ?: f.icons[key.component()]?.let { packs.drawable(style.pack, it) }
            }
            val bitmap = draw(key, style, packSelected = filter != null, fromPack)
            // Envia à placa de vídeo aqui, e não no quadro em que o ícone aparece.
            bitmap.prepareToDraw()
            bitmap.asImageBitmap().also {
                val cacheKey = CacheKey(key, style.essential(), filter.dayFor(key, day))
                synchronized(generation) { if (started == generation.get()) cache.put(cacheKey, it) }
            }
        }
    }

    /** Esquece os ícones de um app ou de um pack que mudou. */
    fun invalidate(packageName: String) {
        synchronized(generation) {
            generation.incrementAndGet()
            if (loadedPack?.packageName == packageName) loadedPack = null
            cache.snapshot().keys
                .filter { it.app.packageName == packageName || it.style.pack == packageName }
                .forEach { cache.remove(it) }
        }
    }

    private suspend fun filterFor(packageName: String): AppFilter? {
        loadedPack?.let { if (it.packageName == packageName) return it.filter }
        // Sem trava durante a leitura de outro pack: a escolha mais nova não espera a antiga.
        val lock = synchronized(locks) { locks.getOrPut(packageName) { Mutex() } }
        return lock.withLock {
            loadedPack?.let { if (it.packageName == packageName) return it.filter }
            val started = generation.get()
            packs.load(packageName).also {
                synchronized(generation) { if (started == generation.get()) loadedPack = LoadedPack(packageName, it) }
            }
        }
    }

    private val locks = HashMap<String, Mutex>()

    /** Um ícone que falha ao desenhar vira o original do app ou, no pior caso, um espaço vazio. */
    private fun draw(key: AppKey, style: IconStyle, packSelected: Boolean, fromPack: Drawable?): Bitmap {
        for (source in listOf(fromPack, null).distinct()) {
            try {
                return icons.badge(key, render(key, style, packSelected, source))
            } catch (e: RuntimeException) {
                Log.w("Muryo", "Ícone não desenhado: ${key.packageName}", e)
            }
        }
        return createBitmap(style.sizePx, style.sizePx)
    }

    private fun render(key: AppKey, style: IconStyle, packSelected: Boolean, fromPack: Drawable?): Bitmap {
        val size = style.sizePx
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val original = if (fromPack == null) icons.original(key) else null
        val monochrome = (original as? AdaptiveIconDrawable)?.monochrome
        val recipe = iconRecipe(packSelected, fromPack != null, style.tint, monochrome != null)
        if (style.shape.cuts) {
            canvas.drawPath(style.shape.path(size.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.surface })
            val inside = layer(size) { it.drawInside(recipe, fromPack ?: original!!, monochrome, style) }
            canvas.drawBitmap(inside, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) })
            return bitmap
        }
        val bare = style.shape == IconShape.NONE
        val inner = if (bare) 1f else INNER_SCALE
        when (recipe) {
            IconRecipe.PACK -> {
                val art = layer(size) { fromPack!!.drawCentered(it, size, 1f) }
                canvas.drawBitmap(art, 0f, 0f, Paint().apply { colorFilter = art.lineFilter(style.onLight) })
            }
            IconRecipe.PACK_TINTED -> {
                val adaptive = fromPack as? AdaptiveIconDrawable
                val layer = adaptive?.let { it.monochrome ?: it.foreground }
                val painted = layer(size) {
                    if (layer != null) {
                        layer.drawTinted(it, size, ADAPTIVE_SCALE, style.accent)
                    } else {
                        fromPack!!.drawTinted(it, size, 1f, style.accent)
                    }
                }
                if (painted.isBlot()) canvas.drawToned(fromPack!!, size, 1f, style.accent) else canvas.drawBitmap(painted, 0f, 0f, null)
            }
            IconRecipe.ORIGINAL -> original!!.drawCentered(canvas, size, 1f)
            IconRecipe.ORIGINAL_ON_SURFACE -> {
                if (!bare) canvas.drawSurface(style)
                original!!.drawCentered(canvas, size, inner)
            }
            IconRecipe.MONOCHROME_ON_SURFACE -> {
                if (!bare) canvas.drawSurface(style)
                val painted = layer(size) { monochrome!!.drawTinted(it, size, ADAPTIVE_SCALE, style.accent) }
                if (painted.isBlot()) {
                    canvas.drawToned(original!!, size, inner, style.accent)
                } else if (bare) {
                    canvas.drawBitmap(painted, 0f, 0f, null)
                } else {
                    // Só dentro do fundo: a camada é maior que ele e passaria dos cantos.
                    canvas.drawBitmap(painted, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) })
                }
            }
            IconRecipe.TONED_ON_SURFACE -> {
                if (!bare) canvas.drawSurface(style)
                canvas.drawToned(original!!, size, inner, style.accent)
            }
        }
        return bitmap
    }

    /** O que vai dentro de um formato escolhido. Um ícone adaptável enche o formato; os outros ficam no meio. */
    private fun Canvas.drawInside(recipe: IconRecipe, icon: Drawable, monochrome: Drawable?, style: IconStyle) {
        val size = style.sizePx
        val adaptive = icon as? AdaptiveIconDrawable
        when (recipe) {
            IconRecipe.PACK -> {
                val art = layer(size) { it.drawWhole(icon, size, null) }
                drawBitmap(art, 0f, 0f, Paint().apply { colorFilter = art.lineFilter(style.onLight) })
            }
            IconRecipe.ORIGINAL, IconRecipe.ORIGINAL_ON_SURFACE -> drawWhole(icon, size, null)
            IconRecipe.TONED_ON_SURFACE -> drawWhole(icon, size, tones(style.accent))
            IconRecipe.PACK_TINTED, IconRecipe.MONOCHROME_ON_SURFACE -> {
                val front = monochrome ?: adaptive?.let { it.monochrome ?: it.foreground }
                val painted = layer(size) { (front ?: icon).drawTinted(it, size, if (front != null) ADAPTIVE_SCALE else SHAPED_SCALE, style.accent) }
                if (painted.isBlot()) drawWhole(icon, size, tones(style.accent)) else drawBitmap(painted, 0f, 0f, null)
            }
        }
    }

    private fun Canvas.drawWhole(icon: Drawable, size: Int, filter: ColorMatrixColorFilter?) {
        val plain = layer(size) { canvas ->
            val parts = if (icon is AdaptiveIconDrawable) listOfNotNull(icon.background, icon.foreground) else listOf(icon)
            for (part in parts) {
                // A mesma imagem pode ter sido pintada de uma cor só antes.
                part.colorFilter = null
                part.drawCentered(canvas, size, if (icon is AdaptiveIconDrawable) ADAPTIVE_SCALE else SHAPED_SCALE)
            }
        }
        drawBitmap(plain, 0f, 0f, Paint().apply { colorFilter = filter })
    }

    private fun layer(size: Int, draw: (Canvas) -> Unit): Bitmap = createBitmap(size, size).also { draw(Canvas(it)) }

    private fun Canvas.drawToned(icon: Drawable, size: Int, scale: Float, color: Int) {
        val plain = layer(size) {
            // A mesma imagem pode ter sido pintada de uma cor só na tentativa anterior.
            icon.colorFilter = null
            icon.drawCentered(it, size, scale)
        }
        drawBitmap(plain, 0f, 0f, Paint().apply { colorFilter = tones(color) })
    }

    /** Pintado de uma cor só, o meio ficou todo cheio: não sobrou desenho para reconhecer. */
    private fun Bitmap.isBlot(): Boolean {
        val steps = (0..BLOT_STEPS).map { ((0.2f + 0.6f * it / BLOT_STEPS) * (width - 1)).roundToInt() }
        return steps.all { x -> steps.all { y -> Color.alpha(getPixel(x, y)) > 250 } }
    }

    /** Linhas brancas somem num fundo claro, e pretas num escuro: nesses casos, a tinta que aparece. */
    private fun Bitmap.lineFilter(onLight: Boolean?): PorterDuffColorFilter? {
        if (onLight == null) return null
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        var solid = 0
        var lost = 0
        var left = width
        var right = -1
        var top = height
        var bottom = -1
        pixels.forEachIndexed { i, pixel ->
            if (Color.alpha(pixel) < 128) return@forEachIndexed
            solid++
            if (vanishes(pixel, onLight)) lost++
            left = minOf(left, i % width)
            right = maxOf(right, i % width)
            top = minOf(top, i / width)
            bottom = i / width
        }
        if (solid == 0) return null
        // Desenhos cheios se destacam sozinhos. A conta é sobre o tamanho do desenho, que pode estar encolhido num formato.
        val side = maxOf(right - left, bottom - top) + 1
        if (solid > side * side * LINE_COVER) return null
        // Com duas cores, uma só apagaria os detalhes: só vale se quase tudo sumiria.
        if (lost < solid * MOSTLY) return null
        return PorterDuffColorFilter(if (onLight) DARK_LINE else Color.WHITE, PorterDuff.Mode.SRC_IN)
    }

    private fun vanishes(pixel: Int, onLight: Boolean): Boolean {
        val r = red(pixel)
        val g = green(pixel)
        val b = blue(pixel)
        val light = (r * 2 + g * 7 + b) / 10
        val grey = maxOf(r, g, b) - minOf(r, g, b) <= 40
        if (onLight) return grey && light > 150
        // Um azul bem escuro some no escuro como o preto; uma cor viva, não.
        return grey && light < 90 || contrast(pixel or 0xFF000000.toInt(), DARK_LINE) < FAINT
    }

    private fun Canvas.drawSurface(style: IconStyle) {
        val size = style.sizePx.toFloat()
        val corner = (style.cornerDp * density()).coerceAtMost(size / 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = style.surface }
        drawRoundRect(0f, 0f, size, size, corner, corner, paint)
    }

    private fun Drawable.drawCentered(canvas: Canvas, size: Int, scale: Float) {
        val side = (size * scale).roundToInt()
        // Um desenho que não é quadrado cabe inteiro, sem esticar.
        val longest = maxOf(intrinsicWidth, intrinsicHeight)
        val even = this is AdaptiveIconDrawable || intrinsicWidth <= 0 || intrinsicHeight <= 0
        val wide = if (even) side else (side.toFloat() * intrinsicWidth / longest).roundToInt().coerceAtLeast(1)
        val tall = if (even) side else (side.toFloat() * intrinsicHeight / longest).roundToInt().coerceAtLeast(1)
        setBounds((size - wide) / 2, (size - tall) / 2, (size + wide) / 2, (size + tall) / 2)
        draw(canvas)
    }

    private fun Drawable.drawTinted(canvas: Canvas, size: Int, scale: Float, color: Int) {
        val own = mutate()
        own.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        own.drawCentered(canvas, size, scale)
    }

    /** Claro vira a cor pura; escuro vira a mesma cor mais fechada. */
    private fun tones(color: Int): ColorMatrixColorFilter {
        val range = 1 - TONE_FLOOR
        fun row(channel: Int): List<Float> {
            val c = channel / 255f
            return listOf(0.2126f * range * c, 0.7152f * range * c, 0.0722f * range * c, 0f, TONE_FLOOR * channel)
        }
        val matrix = row(red(color)) + row(green(color)) + row(blue(color)) + listOf(0f, 0f, 0f, 1f, 0f)
        return ColorMatrixColorFilter(ColorMatrix(matrix.toFloatArray()))
    }
}
