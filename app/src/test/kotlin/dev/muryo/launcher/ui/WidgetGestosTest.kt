package dev.muryo.launcher.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ListView
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.*
import dev.muryo.launcher.widgets.Widgets
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetGestosTest {
    @get:Rule val rule = createComposeRule()
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val widgets = Widgets(context)
    private val drag = HomeDrag()
    private val events = mutableListOf<HomeEvent>()
    private var clicks = 0
    private var list: ListView? = null

    @Suppress("UNCHECKED_CAST")
    private fun fake(id: Int, kind: String) {
        val host = AppWidgetHostView(context)
        val child = when (kind) {
            "clicavel" -> TextView(context).apply { text = "w"; setOnClickListener { clicks++ } }
            "lista" -> ListView(context).apply {
                adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, (1..100).map { "item $it" })
                list = this
            }
            else -> TextView(context).apply { text = "w" }
        }
        host.addView(child, FrameLayout.LayoutParams(-1, -1))
        val f = Widgets::class.java.getDeclaredField("views").apply { isAccessible = true }
        (f.get(widgets) as HashMap<Int, AppWidgetHostView>)[id] = host
    }

    private fun show(kind: String, gridApps: List<AppKey?> = emptyList()) {
        fake(1, kind)
        val settings = MuryoSettings(home = HomeSettings(widgets = listOf(HomeWidget(1, 0, 4, 5)), gridApps = gridApps, clockEnabled = false))
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag, LocalWidgets provides widgets) {
                MuryoTheme(settings, null, null) {
                    DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(settings, gridApps.filterNotNull().associateWith { AppEntry(it, "A") }, { events += it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun center() = rule.onNodeWithTag("widget-1").fetchSemanticsNode().boundsInRoot.center
    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("tela").performTouchInput(block)
        rule.waitForIdle()
    }
    private fun swipeUp() {
        val c = center()
        touch { down(c); repeat(15) { advanceEventTime(16); moveBy(Offset(0f, -60f)) }; advanceEventTime(16); up() }
    }
    private fun count(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().size

    @Test fun puxarSobreWidgetParadoAbreAGaveta() { show("parado"); swipeUp(); assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events) }

    @Test fun puxarSobreWidgetClicavelAbreAGaveta() { show("clicavel"); swipeUp(); assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events) }

    @Test fun puxarSobreListaDoWidgetRolaALista() {
        show("lista"); swipeUp()
        assertEquals(emptyList<HomeEvent>(), events)
        assert(list!!.firstVisiblePosition > 0)
    }

    private fun deLado(kind: String) {
        // Segunda página com um app: tem que dar para passar o dedo até lá.
        show(kind, List(PAGE_SLOTS) { null } + AppKey("a", "a.Main", 0))
        val c = center()
        touch { down(c); repeat(15) { advanceEventTime(16); moveBy(Offset(-60f, 0f)) }; advanceEventTime(16); up() }
        val left = rule.onAllNodesWithText("w").fetchSemanticsNodes().size
        rule.onNodeWithTag("grade-$PAGE_SLOTS").assertExists()
        val x = rule.onNodeWithTag("grade-$PAGE_SLOTS").fetchSemanticsNode().positionInRoot.x
        assert(x >= 0 && x < c.x) { "não passou de página: x=$x" }
    }
    @Test fun passarDePaginaSobreWidgetParado() = deLado("parado")
    @Test fun passarDePaginaSobreWidgetClicavel() = deLado("clicavel")

    private fun segurar(kind: String) {
        show(kind)
        val c = center()
        touch { down(c); advanceEventTime(900); move() }
        touch { up() }
        assertEquals(0, clicks)
        assertEquals("menu da tela inicial abriu junto", 0, count("Adicionar widget"))
    }
    @Test fun segurarWidgetParadoSoAbreOMenuDele() = segurar("parado")
    @Test fun segurarWidgetClicavelSoAbreOMenuDele() = segurar("clicavel")

    @Test fun arrastarWidgetParadoNaoDeixaMenuAberto() {
        show("parado"); val c = center()
        touch { down(c); advanceEventTime(900); move() }
        touch { repeat(10) { advanceEventTime(16); moveBy(Offset(0f, 30f)) } }
        val during = count("Adicionar widget")
        touch { up() }
        assertEquals(0, count("Adicionar widget"))
    }

    @Test fun tocarNoWidgetClicavelClica() {
        show("clicavel"); val c = center()
        touch { down(c); advanceEventTime(50); up() }
        assertEquals(1, clicks)
    }

    @Test
    fun widgetNoCantoDizOsPassosPossiveis() {
        show("parado")
        rule.runOnIdle { rule.onNodeWithTag("widget-1").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions].single().action() }
        rule.waitForIdle()
        // Ocupa a página inteira: só dá para ir à página seguinte.
        assertEquals(0, count("Mover para a direita") + count("Mover para baixo") + count("Mais largo") + count("Mover para a página anterior"))
        assertEquals(1, count("Mover para a página seguinte"))
    }

    private var own by androidx.compose.runtime.mutableStateOf(HomeSettings(clockEnabled = false))

    private fun showOwn(kind: OwnKind) {
        own = own.addOwnWidget(kind, WidgetLook.THEME)!!
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag) {
                val settings = MuryoSettings(home = own)
                MuryoTheme(settings, null, null) {
                    DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(settings, emptyMap(), { events += it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun cronometroIniciaPausaEZera() {
        showOwn(OwnKind.STOPWATCH)
        rule.onNodeWithContentDescription("Iniciar").performClick()
        val toggle = events.single() as HomeEvent.ToggleStopwatch
        assertEquals(-2, toggle.id)
        own = own.toggleStopwatch(-2, toggle.now)
        rule.onNodeWithContentDescription("Pausar").performClick()
        rule.onNodeWithContentDescription("Zerar").performClick()
        assertEquals(HomeEvent.ResetStopwatch(-2), events.last())
        assertEquals(3, events.size)
    }

    @Test fun mudaOEstiloPeloMenu() {
        showOwn(OwnKind.CLOCK)
        val at = rule.onNodeWithTag("widget--2").fetchSemanticsNode().boundsInRoot.center
        touch { down(at); advanceEventTime(700); move() }
        touch { up() }
        rule.onNodeWithText("Mudar o estilo").performClick()
        rule.onNodeWithText("Aero").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.StyleWidget(-2, WidgetLook.AERO)), events)
    }

    @Test fun segurarNoBotaoDoCronometroNaoInicia() {
        showOwn(OwnKind.STOPWATCH)
        val at = rule.onNodeWithContentDescription("Iniciar").fetchSemanticsNode().boundsInRoot.center
        touch { down(at); advanceEventTime(700); move() }
        touch { up() }
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test fun lerABateria() {
        fun intent(level: Int, scale: Int, plugged: Int) = android.content.Intent().putExtra("level", level).putExtra("scale", scale).putExtra("plugged", plugged)
        assertEquals(Battery(43, false), readBattery(intent(43, 100, 0)))
        assertEquals(Battery(50, true), readBattery(intent(100, 200, 2)))
        assertEquals(null, readBattery(intent(-1, 100, 0)))
        assertEquals(null, readBattery(null))
    }
}
