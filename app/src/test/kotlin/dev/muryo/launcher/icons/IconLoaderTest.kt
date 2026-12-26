package dev.muryo.launcher.icons

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.IconShape
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconLoaderTest {
    private val app = AppKey("com.a", "com.a.Main", 0)
    private val accent = 0xFF89B4FA.toInt()
    private val surface = 0xFF313244.toInt()
    private val style = IconStyle(pack = null, tint = false, accent = accent, surface = surface, cornerDp = 0f, sizePx = 96)

    private class FakePacks(private val drawables: Map<String, Drawable>) : PackSource {
        val gate = mutableMapOf<String, CompletableDeferred<Unit>>()
        var calendar = false
        @Volatile var waiting = false
        override suspend fun installed() = emptyList<IconPackInfo>()
        override suspend fun load(packageName: String): AppFilter? {
            waiting = true
            gate[packageName]?.await()
            val name = "$packageName/icone"
            return when {
                calendar -> AppFilter(emptyMap(), mapOf("com.a/com.a.Main" to "$packageName/dia_"))
                drawables.keys.any { it.startsWith("$packageName/") } -> AppFilter(mapOf("com.a/com.a.Main" to name), emptyMap())
                else -> null
            }
        }
        override fun drawable(packageName: String, name: String) = drawables[name]
    }

    private fun icons(original: Drawable) = object : AppIcons {
        override fun original(key: AppKey) = original
        override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
    }

    private fun loader(packs: PackSource = FakePacks(emptyMap()), original: Drawable = ColorDrawable(Color.GREEN), day: () -> Int = { 7 }) =
        IconLoader(packs, icons(original), density = { 1f }, dayOfMonth = day)

    private fun ImageBitmap.at(x: Int, y: Int) = asAndroidBitmap().getPixel(x, y)

    @Test
    fun usaOIconeDoPackEGuardaNoCache() = runBlocking {
        val loader = loader(FakePacks(mapOf("p/icone" to ColorDrawable(Color.RED))))
        val s = style.copy(pack = "p")
        assertNull(loader.cached(app, s))
        val icon = loader.load(app, s)
        assertEquals(Color.RED, icon.at(48, 48))
        assertEquals(96, icon.width)
        assertEquals(icon, loader.cached(app, s))
        loader.invalidate("p")
        assertNull(loader.cached(app, s))
    }

    @Test
    fun calendarioUsaODia() = runBlocking {
        val packs = FakePacks(mapOf("p/dia_7" to ColorDrawable(Color.RED), "p/dia_8" to ColorDrawable(Color.BLUE)))
        packs.calendar = true
        var today = 7
        val loader = loader(packs) { today }
        assertEquals(Color.RED, loader.load(app, style.copy(pack = "p")).at(48, 48))
        today = 8
        assertNull(loader.cached(app, style.copy(pack = "p")))
        assertEquals(Color.BLUE, loader.load(app, style.copy(pack = "p")).at(48, 48))
    }

    @Test
    fun foraDoPackFicaSobreASuperficie() = runBlocking {
        val packs = FakePacks(mapOf("p/outro" to ColorDrawable(Color.RED)))
        val icon = loader(packs).load(app, style.copy(pack = "p"))
        assertEquals(surface, icon.at(2, 48))
        assertEquals(Color.GREEN, icon.at(48, 48))
    }

    @Test
    fun pintarEmTonsNaoViraMancha() = runBlocking {
        val half = LayerDrawable(arrayOf(ColorDrawable(Color.BLACK), ColorDrawable(Color.WHITE))).apply {
            setLayerInset(1, 48, 0, 0, 0)
        }
        val icon = loader(original = half).load(app, style.copy(tint = true))
        assertEquals(accent, icon.at(70, 48))
        assertTrue("duas metades iguais", icon.at(26, 48) != icon.at(70, 48))
        assertTrue("some no fundo", icon.at(26, 48) != surface)
    }

    @Test
    fun packAdaptavelPintadoUsaSoAFrente() = runBlocking {
        val front = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ColorDrawable(Color.WHITE))).apply {
            setLayerInset(1, 60, 60, 60, 60)
        }
        val adaptive = AdaptiveIconDrawable(ColorDrawable(Color.BLACK), front)
        val icon = loader(FakePacks(mapOf("p/icone" to adaptive))).load(app, style.copy(pack = "p", tint = true))
        assertEquals(accent, icon.at(48, 48))
        assertEquals(0, Color.alpha(icon.at(8, 48)))
    }

    @Test
    fun trocaRapidaValeAUltima() = runBlocking {
        val packs = FakePacks(mapOf("a/icone" to ColorDrawable(Color.RED), "b/icone" to ColorDrawable(Color.BLUE)))
        packs.gate["a"] = CompletableDeferred()
        val loader = loader(packs)
        val slow = async { loader.load(app, style.copy(pack = "a")) }
        assertEquals(Color.BLUE, loader.load(app, style.copy(pack = "b")).at(48, 48))
        packs.gate.getValue("a").complete(Unit)
        slow.await()
        assertEquals(Color.BLUE, loader.cached(app, style.copy(pack = "b"))!!.at(48, 48))
    }

    @Test
    fun packRemovidoUsaOriginal() = runBlocking {
        assertNotNull(loader().load(app, style.copy(pack = "sumiu")))
        assertEquals(Color.GREEN, loader().load(app, style.copy(pack = "sumiu")).at(48, 48))
    }

    @Test
    fun virarODiaMantemOsOutrosIcones() = runBlocking {
        var today = 7
        val loader = loader(FakePacks(mapOf("p/icone" to ColorDrawable(Color.RED)))) { today }
        val s = style.copy(pack = "p")
        val icon = loader.load(app, s)
        today = 8
        assertEquals(icon, loader.cached(app, s))
    }

    @Test
    fun calendarioSemODiaUsaOIconeComum() = runBlocking {
        val packs = object : PackSource {
            override suspend fun installed() = emptyList<IconPackInfo>()
            override suspend fun load(packageName: String) =
                AppFilter(mapOf("com.a/com.a.Main" to "comum"), mapOf("com.a/com.a.Main" to "dia_"))
            override fun drawable(packageName: String, name: String) = if (name == "comum") ColorDrawable(Color.RED) else null
        }
        assertEquals(Color.RED, loader(packs).load(app, style.copy(pack = "p")).at(48, 48))
    }

    @Test
    fun leituraAntigaNaoVoltaDepoisDaAtualizacao() = runBlocking {
        val packs = FakePacks(mapOf("p/icone" to ColorDrawable(Color.RED)))
        packs.gate["p"] = CompletableDeferred()
        val loader = loader(packs)
        val slow = async(start = CoroutineStart.UNDISPATCHED) { loader.load(app, style.copy(pack = "p")) }
        while (!packs.waiting) delay(5)
        loader.invalidate("com.a")
        packs.gate.getValue("p").complete(Unit)
        slow.await()
        assertNull(loader.cached(app, style.copy(pack = "p")))
    }

    @Test
    fun camadaTodaLisaNaoViraMancha() = runBlocking {
        val halves = object : ColorDrawable(Color.WHITE) {
            override fun draw(canvas: android.graphics.Canvas) {
                canvas.drawColor(Color.WHITE)
                canvas.drawRect(0f, 0f, 48f, 96f, android.graphics.Paint().apply { color = Color.BLACK })
            }
        }
        // A camada de uma cor só do app é um quadrado cheio: pintada, não sobraria desenho nenhum.
        val icon = loader(original = AdaptiveIconDrawable(halves, null, ColorDrawable(Color.BLACK)))
            .load(app, style.copy(tint = true))
        assertTrue(icon.at(30, 48) != icon.at(72, 48))
    }

    @Test
    fun pinturaNaoPassaDosCantos() = runBlocking {
        // Só uma faixa embaixo, como a do Chrome Beta.
        val band = object : ColorDrawable(Color.BLACK) {
            override fun draw(canvas: android.graphics.Canvas) {
                canvas.drawRect(-96f, 80f, 192f, 192f, android.graphics.Paint().apply { color = accent })
            }
        }
        val icon = loader(original = AdaptiveIconDrawable(ColorDrawable(Color.WHITE), null, band))
            .load(app, style.copy(tint = true, cornerDp = 48f))
        assertEquals("canto", 0, Color.alpha(icon.at(2, 93)))
        assertEquals("faixa", accent, icon.at(48, 90))
    }

    @Test
    fun formatoEscolhidoCortaTodosOsIcones() = runBlocking {
        val full = AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.TRANSPARENT))
        val mark = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ColorDrawable(Color.RED))).apply { setLayerInset(1, 30, 30, 30, 30) }
        val pack = FakePacks(mapOf("p/icone" to mark))
        for (shape in IconShape.entries.filter { it.cuts }) {
            val own = loader(original = full).load(app, style.copy(shape = shape))
            // O ícone adaptável enche o formato, sem sobra do fundo.
            assertEquals("$shape", Color.RED, own.at(48, 6))
            assertEquals("$shape", Color.RED, own.at(48, 48))
            val line = loader(pack).load(app, style.copy(pack = "p", tint = true, shape = shape))
            assertEquals("$shape", surface, line.at(48, 6))
            assertEquals("$shape", accent, line.at(48, 48))
            if (shape != IconShape.SQUARE) for (icon in listOf(own, line)) assertEquals("$shape", 0, Color.alpha(icon.at(0, 0)))
        }
    }

    @Test
    fun semFundoTiraOFundoDoTema() = runBlocking {
        val small = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ColorDrawable(Color.GREEN))).apply { setLayerInset(1, 30, 30, 30, 30) }
        for (tint in listOf(false, true)) {
            val s = style.copy(pack = "p", tint = tint)
            val packs = FakePacks(mapOf("p/outro" to ColorDrawable(Color.RED)))
            assertEquals(surface, loader(packs, small).load(app, s).at(4, 48))
            assertEquals(0, Color.alpha(loader(packs, small).load(app, s.copy(shape = IconShape.NONE)).at(4, 48)))
        }
    }

    @Test
    fun pedrinhaEMaisCheiaEmbaixoADireita() = runBlocking {
        val full = AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.TRANSPARENT))
        val icon = loader(original = full).load(app, style.copy(shape = IconShape.PEBBLE)).asAndroidBitmap()
        // Quanto se anda na diagonal, de cada canto, até chegar ao ícone.
        fun gap(right: Boolean, bottom: Boolean) = (0 until 48).first { d ->
            Color.alpha(icon.getPixel(if (right) 95 - d else d, if (bottom) 95 - d else d)) > 128
        }
        val corners = listOf(gap(false, false), gap(true, false), gap(false, true))
        assertTrue("$corners ${gap(true, true)}", corners.all { it > gap(true, true) })
        // Enche o espaço do ícone de lado a lado.
        assertTrue((0 until 96).any { Color.alpha(icon.getPixel(1, it)) > 0 } && (0 until 96).any { Color.alpha(icon.getPixel(94, it)) > 0 })
    }

    private fun lines(color: Int) = LayerDrawable(arrayOf(ColorDrawable(Color.TRANSPARENT), ColorDrawable(color))).apply { setLayerInset(1, 44, 8, 44, 8) }

    private fun lineColor(color: Int, onLight: Boolean?, shape: IconShape = IconShape.AUTO) = runBlocking {
        loader(FakePacks(mapOf("p/icone" to lines(color)))).load(app, style.copy(pack = "p", onLight = onLight, shape = shape)).at(48, 48)
    }

    @Test
    fun linhasDoPackNaoSomemNoFundo() {
        val dark = 0xFF16181D.toInt()
        assertEquals(dark, lineColor(Color.WHITE, onLight = true))
        assertEquals(Color.WHITE, lineColor(Color.WHITE, onLight = false))
        assertEquals(Color.WHITE, lineColor(Color.BLACK, onLight = false))
        assertEquals(Color.BLACK, lineColor(Color.BLACK, onLight = true))
        assertEquals(dark, lineColor(Color.WHITE, onLight = true, IconShape.CIRCLE))
        assertEquals(Color.WHITE, lineColor(Color.WHITE, onLight = null))
        // Colorido ou cheio, continua como o pack fez.
        assertEquals(Color.YELLOW, lineColor(Color.YELLOW, onLight = true))
        val full = runBlocking { loader(FakePacks(mapOf("p/icone" to ColorDrawable(Color.WHITE)))).load(app, style.copy(pack = "p", onLight = true)) }
        assertEquals(Color.WHITE, full.at(48, 48))
    }
}
