package dev.muryo.launcher.ui

import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.Color as C
import android.graphics.Paint
import android.graphics.ColorFilter
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import dev.muryo.launcher.icons.*
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.*
import dev.muryo.launcher.theme.*
import dev.muryo.launcher.wallpaper.isLightBehindClock
import dev.muryo.launcher.wallpaper.isLightBehindIcons
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Desenha em coordenadas 0..100. */
private class Art(val art: ACanvas.(Paint) -> Unit) : Drawable() {
    override fun draw(c: ACanvas) {
        c.save(); c.translate(bounds.left.toFloat(), bounds.top.toFloat()); c.scale(bounds.width() / 100f, bounds.height() / 100f)
        c.art(Paint(Paint.ANTI_ALIAS_FLAG)); c.restore()
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = -3
}
private class Pack(val d: Drawable) : PackSource {
    override suspend fun installed() = emptyList<IconPackInfo>()
    override suspend fun load(packageName: String) = AppFilter(mapOf("X/X.Main" to "i"), emptyMap())
    override fun drawable(packageName: String, name: String) = d
}
private class Own(val d: Drawable) : AppIcons {
    override fun original(key: AppKey) = d
    override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
}
private val X = AppKey("X", "X.Main", 0)
private val whiteLine = Art { p -> p.color = C.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = 12f; drawCircle(50f, 50f, 38f, p); drawLine(20f, 50f, 80f, 50f, p) }
/** Disco preto com um X branco e outro branco com um G colorido. */
private val blackDisc = Art { p -> p.color = C.BLACK; drawCircle(50f, 50f, 50f, p); p.color = C.WHITE; p.strokeWidth = 9f; drawLine(30f, 28f, 70f, 72f, p); drawLine(70f, 28f, 30f, 72f, p) }
private val whiteDisc = Art { p -> p.color = C.WHITE; drawCircle(50f, 50f, 50f, p); p.color = C.RED; p.strokeWidth = 7f; drawLine(28f, 34f, 50f, 54f, p); drawLine(72f, 34f, 50f, 54f, p) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AparenciaFirmeTest {
    @get:Rule val rule = createComposeRule()
    private val s = IconStyle("p", false, BuiltInTheme.colors.accent, BuiltInTheme.colors.surface2, 14f, 144)
    private fun draw(d: Drawable, st: IconStyle) = runBlocking {
        IconLoader(Pack(d), Own(ColorDrawable(C.GREEN)), { 3f }).load(X, st).asAndroidBitmap()
    }
    private fun Bitmap.colors() = (0 until width step 2).flatMap { x -> (0 until height step 2).map { getPixel(x, it) } }

    @Test fun discoPretoComFormatoMantemOX() {
        val b = draw(blackDisc, s.copy(shape = IconShape.CIRCLE, onLight = false))
        assertTrue("o disco preto sumiu", b.colors().any { it == C.BLACK })
    }
    @Test fun discoBrancoComFormatoMantemODesenho() {
        val b = draw(whiteDisc, s.copy(shape = IconShape.CIRCLE, surface = LightTheme.colors.surface2, onLight = true))
        assertTrue("o vermelho sumiu", b.colors().any { it == C.RED })
    }
    @Test fun desenhoPequenoDeDuasCoresMantemOsDetalhes() {
        val balloon = Art { p -> p.color = C.WHITE; drawCircle(50f, 50f, 34f, p); p.color = C.BLACK; for (x in listOf(35f, 50f, 65f)) drawCircle(x, 50f, 5f, p) }
        val b = draw(balloon, s.copy(onLight = true))
        val center = b.getPixel(72, 72); val body = b.getPixel(72, 40)
        assertTrue("pontos e balão da mesma cor", contrast(center, body) > 2)
    }
    @Test fun linhaPretaEmFundoMedioFicaComAMelhorTinta() {
        val gray = 0xFFA0A0A0.toInt()
        val line = Art { p -> p.color = C.BLACK; p.strokeWidth = 12f; drawLine(10f, 50f, 90f, 50f, p) }
        val got = draw(line, s.copy(onLight = isLight(gray))).getPixel(72, 72)
        assertTrue("preto ${contrast(C.BLACK, gray)} virou ${contrast(got, gray)}", contrast(got, gray) >= contrast(C.BLACK, gray))
    }
    @Test fun linhaAzulEscuraNoEscuroAparece() {
        val navy = 0xFF00004D.toInt()
        val line = Art { p -> p.color = navy; p.strokeWidth = 12f; drawLine(10f, 50f, 90f, 50f, p) }
        val got = draw(line, s.copy(onLight = false)).getPixel(72, 72)
        assertTrue("contraste ${contrast(got, BuiltInTheme.colors.surface)}", contrast(got, BuiltInTheme.colors.surface) >= 1.5)
    }
    @Test fun wallpaperClaroSoNoAltoNaoContaParaAGrade() {
        val w = Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(C.BLACK); for (y in 0 until 90) for (x in 0 until 200) setPixel(x, y, C.WHITE) }
        assertTrue("atrás do relógio", isLightBehindClock(w))
        assertFalse("atrás dos ícones", isLightBehindIcons(w))
    }

    private fun home(theme: MuryoTheme, clock: ClockColor, wall: Int, drag: HomeDrag? = null) {
        val grid = List<AppKey?>(GRID_SLOTS) { if (it == 5) X else null }
        val st = MuryoSettings(home = HomeSettings(dockApps = emptyList(), gridApps = grid, clockColor = clock), themeId = theme.id, iconPack = "p", animation = AnimationSpeed.OFF)
        val loader = IconLoader(Pack(whiteLine), Own(ColorDrawable(C.GREEN)), { 2f })
        rule.setContent {
            CompositionLocalProvider(LocalIconLoader provides loader, LocalHomeDrag provides drag, LocalWallpaperLight provides isLight(wall),
                LocalWallpaperInk provides clockInk(clock, contrast(wall, C.BLACK) > 10, theme.colors.accent)) {
                MuryoTheme(st, null, null) {
                    Box(Modifier.fillMaxSize().background(Color(wall)).testTag("tela")) {
                        DragLayer(drag ?: HomeDrag(), 48, {}, {}) { HomeScreen(st, mapOf(X to AppEntry(X, "Xis")), {}) }
                    }
                }
            }
        }
        repeat(20) { rule.waitForIdle(); Thread.sleep(20) }
    }
    private fun maxContrast(b: Bitmap, wall: Int) = b.colors().maxOf { contrast(it, wall) }
    private fun iconArea(): Bitmap {
        val all = rule.onNodeWithTag("tela").captureToImage().asAndroidBitmap()
        val r = rule.onNodeWithContentDescription("Xis").fetchSemanticsNode().boundsInRoot
        return Bitmap.createBitmap(all, (r.center.x - 40).toInt(), r.top.toInt(), 80, 80)
    }

    @Test fun relogioNaCorDoTemaNaoEscondeIcones() {
        home(LightTheme, ClockColor.THEME, C.BLACK)
        assertTrue("contraste ${maxContrast(iconArea(), C.BLACK)}", maxContrast(iconArea(), C.BLACK) > 3)
    }
    @Test fun relogioAutomaticoControle() {
        home(LightTheme, ClockColor.AUTO, C.BLACK)
        assertTrue(maxContrast(iconArea(), C.BLACK) > 3)
    }
    @Test fun arrastarNaoEscondeOIcone() {
        val drag = HomeDrag()
        home(LightTheme, ClockColor.AUTO, C.BLACK, drag)
        val at = rule.onNodeWithContentDescription("Xis").fetchSemanticsNode().boundsInRoot.center
        rule.onNodeWithTag("tela").performTouchInput { down(at); advanceEventTime(700); move() }
        rule.waitForIdle()
        rule.onNodeWithTag("tela").performTouchInput { repeat(10) { moveBy(Offset(0f, 40f)) } }
        repeat(20) { rule.waitForIdle(); Thread.sleep(20) }
        assertNotNull(drag.item)
        val all = rule.onNodeWithTag("tela").captureToImage().asAndroidBitmap()
        val f = drag.finger
        // Só o meio do ícone: o lugar marcado embaixo é claro.
        val b = Bitmap.createBitmap(all, f.x.toInt() - 58, f.y.toInt() - 58, 116, 116)
        val back = all.getPixel(f.x.toInt() - 70, f.y.toInt())
        val lightest = b.colors().maxOf { contrast(it, C.BLACK) }
        assertTrue("mais claro no dedo $lightest; fundo ${toHex(back)}", lightest > 10)
    }

    @Test fun vidroEBrilhoNoMaximoSaoLegiveis() {
        val bad = mutableListOf<String>()
        for (t in BuiltInThemes) for (wall in listOf(Color.White, Color.Black)) for ((g, l) in listOf(1f to 0f, 1f to 1f, 0f to 1f, t.finish.glass to t.finish.gloss)) {
            val c = t.colors; val base = Color(c.surface)
            val img = ImageBitmap(760, 104)
            CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(img), Size(760f, 104f)) {
                drawRect(wall)
                val glow = if (base.luminance() > 0.5f) lerp(Color(c.accent), Color.White, 0.45f) else Color(c.accent)
                val below = lerp(base, Color(c.surface2), l)
                drawFinish(base, glow, readableFinish(Finish(g, l), c.text, base, below, glow), below)
            }
            val b = img.asAndroidBitmap()
            // Só a faixa das letras.
            val rows = (32..72).map { b.getPixel(40, it) }
            val text = rows.minOf { contrast(c.text, it) }
            if (text < 4.5) bad += "${t.name}/$wall/$g/$l=$text"
        }
        assertTrue("$bad", bad.isEmpty())
    }
    @Test fun preparaSoOsIconesQueCabemNaMemoria() = runBlocking {
        val loader = IconLoader(Pack(whiteLine), Own(whiteLine), { 2f })
        val st = s.copy(sizePx = 400)
        val keys = List(loader.capacity(400)) { AppKey("a$it", "m", 0) }
        assertTrue("${keys.size}", keys.size in 20..200)
        for (key in keys) loader.load(key, st)
        assertEquals(keys.size, keys.count { loader.cached(it, st) != null })
    }
    @Test fun trocarSoOTemaAproveitaIconesOriginais() = runBlocking {
        val loader = IconLoader(Pack(whiteLine), Own(ColorDrawable(C.GREEN)), { 2f })
        val a = IconStyle(null, false, DarkTheme.colors.accent, DarkTheme.colors.surface, 18f, 96)
        loader.load(X, a)
        assertNotNull(loader.cached(X, a.copy(accent = LightTheme.colors.accent, surface = LightTheme.colors.surface)))
    }
    @Test fun iconeNaoQuadradoNaoEstica() = runBlocking {
        val bmp = Bitmap.createBitmap(50, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(C.RED) }
        val d = android.graphics.drawable.BitmapDrawable(null as android.content.res.Resources?, bmp)
        val got = IconLoader(Pack(d), Own(d), { 1f }).load(X, s.copy(pack = null)).asAndroidBitmap()
        assertEquals("lado vazio", 0, C.alpha(got.getPixel(5, 72)))
    }
    @Test fun temaImportadoComDestaqueIlegivel() {
        val ron = """(palette: Dark((name: "T", gray_1: (red:0.07,green:0.07,blue:0.07), gray_2: (red:0.1,green:0.1,blue:0.1), neutral_3: (red:0.2,green:0.2,blue:0.2), neutral_10: (red:1.0,green:1.0,blue:1.0), accent_blue: (red:0.1,green:0.1,blue:0.4), accent_red: (red:0.4,green:0.0,blue:0.0))))"""
        val c = (importCosmicTheme(ron.toByteArray(), "t.ron") as ImportResult.Ok).theme.colors
        assertTrue("destaque ${contrast(c.accent, c.background)} alerta ${contrast(c.alert, c.surface)}", contrast(c.accent, c.background) >= 3 && contrast(c.alert, c.surface) >= 3)
    }
    @Test fun vidroDoTemaNaoSomePorInteiro() {
        for (t in BuiltInThemes.filter { it.finish.glass > 0f }) {
            val base = Color(t.colors.surface)
            val got = readableFinish(t.finish, t.colors.text, base, lerp(base, Color(t.colors.surface2), t.finish.gloss), Color(t.colors.accent))
            assertTrue("${t.name}: ${t.finish} virou $got", got.glass > 0.1f && got.gloss == t.finish.gloss)
        }
    }
}
