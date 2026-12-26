package dev.muryo.launcher.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class WidgetsFirmesTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val drag = HomeDrag()
    private val events = mutableListOf<HomeEvent>()
    private val app = AppKey("a", "a.Main", 0)

    private fun tela(home: HomeSettings, apps: Map<AppKey, AppEntry> = emptyMap()) {
        val settings = MuryoSettings(home = home)
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag) {
                MuryoTheme(settings, null, null) {
                    DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(settings, apps, { events += it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun mudarAHoraDoCelularNaoMudaOCronometro() {
        val started = Stopwatch().toggled(Moment(wall = 36_000_000, ticks = 5_000, boot = 3))
        // Uma hora para trás e uma para a frente, dez minutos depois.
        assertEquals(600_000, started.toggled(Moment(33_000_000, 605_000, 3)).before)
        assertEquals(600_000, started.elapsed(Moment(40_200_000, 605_000, 3)))
    }
    @Test fun religarOCelularContinuaPelaHora() {
        val started = Stopwatch().toggled(Moment(wall = 36_000_000, ticks = 900_000, boot = 3))
        assertEquals(600_000, started.elapsed(Moment(36_600_000, 20_000, 4)))
    }
    @Test fun cronometroGravadoAntesDaAtualizacaoContinua() {
        assertEquals(600_000, Stopwatch(startedAt = 36_000_000).elapsed(Moment(36_600_000, 20_000, 4)))
    }

    @Test fun corDasLetrasValeComWidgetSoLetras() {
        val home = HomeSettings(clockEnabled = false, clockColor = ClockColor.DARK).addOwnWidget(OwnKind.CLOCK, WidgetLook.MINIMAL)!!
        assertEquals(ClockColor.DARK, home.shownClockColor)
    }

    @Test fun lugarDeAppDesinstaladoRecebeWidget() {
        val home = HomeSettings(gridApps = List(GRID_SLOTS) { app })
        assertEquals("para apps o lugar está livre", 0, home.firstFree(Slots.GRID, emptySet()))
        assertNotNull("para widgets também devia", home.addOwnWidget(OwnKind.CLOCK, WidgetLook.THEME, emptySet()))
    }
    @Test fun arrastarParaLugarDeAppDesinstalado() {
        val home = HomeSettings(clockEnabled = false).addOwnWidget(OwnKind.DATE, WidgetLook.THEME)!!
            .copy(gridApps = List(GRID_SLOTS) { if (it == 5) app else null })
        tela(home)
        val de = rule.onNodeWithTag("widget--2").fetchSemanticsNode().boundsInRoot.center
        val para = rule.onNodeWithTag("grade-5").fetchSemanticsNode().boundsInRoot.center
        rule.onNodeWithTag("tela").performTouchInput { down(de); advanceEventTime(900); move() }
        rule.waitForIdle()
        rule.onNodeWithTag("tela").performTouchInput { repeat(10) { advanceEventTime(16); moveBy((para - de) / 10f) }; advanceEventTime(16); up() }
        rule.waitForIdle()
        val move = events.single() as HomeEvent.MoveWidget
        assertEquals(5, home.moveWidget(move.id, move.to, emptySet()).widgets.single().at)
    }

    private fun tremer(fracX: Float, dx: Float) {
        val home = HomeSettings(clockEnabled = false).addOwnWidget(OwnKind.CLOCK, WidgetLook.THEME)!!.moveWidget(-2, 8)
        tela(home)
        val b = rule.onNodeWithTag("widget--2").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithTag("tela").performTouchInput { down(Offset(b.left + b.width * fracX, b.center.y)); advanceEventTime(900); move() }
        rule.waitForIdle()
        rule.onNodeWithTag("tela").performTouchInput { repeat(4) { advanceEventTime(16); moveBy(Offset((viewConfiguration.touchSlop + dx) / 4, 0f)) } }
        rule.waitForIdle()
        rule.onNodeWithTag("tela").performTouchInput { advanceEventTime(16); up() }
        rule.waitForIdle()
        assertEquals(emptyList<HomeEvent>(), events)
    }
    @Test fun tremerNaMetadeDireitaNaoMoveOWidget() = tremer(0.7f, 4f)
    @Test fun tremerNoMeioNaoMoveOWidget() = tremer(0.5f, 4f)
    @Test fun tremerParaAEsquerdaNoMeioNaoMoveOWidget() = tremer(0.5f, -40f)
    @Test fun tremerNaMetadeEsquerdaNaoMoveOWidget() = tremer(0.25f, 4f)

    private fun bateria(level: Int, plugged: Int) {
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra("level", level).putExtra("scale", 100).putExtra("plugged", plugged))
    }

    /** célula em dp × escala da letra; escreve no log os textos que não couberam. */
    @Test fun textosCabemEmTodosOsTamanhos() {
        bateria(100, 1)
        var caso by mutableStateOf(Triple(OwnWidget(), DpSize(90.dp, 90.dp), 1f))
        rule.setContent {
            MuryoTheme(MuryoSettings(), null, null) {
                CompositionLocalProvider(LocalDensity provides Density(2f, caso.third)) {
                    key(caso) { Box(Modifier.size(caso.second)) { OwnWidgetView(caso.first) } }
                }
            }
        }
        val out = StringBuilder()
        var ruins = 0
        for ((nome, cell) in listOf("411x891" to DpSize(95.dp, 100.dp), "360x640" to DpSize(82.dp, 57.dp), "juntos" to DpSize(58.dp, 82.dp)))
            for (escala in listOf(1f, 1.3f, 2f, 2.8f)) for (look in listOf(WidgetLook.THEME, WidgetLook.RETRO)) for (kind in OwnKind.entries)
                for ((c, r) in listOf(1 to 1, 2 to 1, 1 to 2, 2 to 2, 4 to 1, 4 to 5)) {
                    caso = Triple(OwnWidget(kind, look, Stopwatch(before = 360_000_000L + 3_723_000)), DpSize(cell.width * c, cell.height * r), escala)
                    rule.waitForIdle()
                    for (n in rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)).fetchSemanticsNodes()) {
                        val l = mutableListOf<TextLayoutResult>()
                        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(l)
                        val t = l.firstOrNull() ?: continue
                        val largura = t.getLineRight(0) - t.getLineLeft(0)
                        if (t.didOverflowWidth || t.didOverflowHeight || largura > t.size.width + 1) {
                            ruins++
                            out.appendLine("$nome x$escala $look $kind ${c}x$r '${t.layoutInput.text}' letra=${t.layoutInput.style.fontSize} texto=${largura.toInt()}x${t.multiParagraph.height.toInt()} cabe=${t.size}")
                        }
                    }
                }
        assertEquals(out.toString(), 0, ruins)
    }
}
