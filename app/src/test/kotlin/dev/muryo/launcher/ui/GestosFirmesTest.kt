package dev.muryo.launcher.ui

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.widget.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
class GestosFirmesTest {
    @get:Rule val rule = createComposeRule()
    private val events = mutableListOf<HomeEvent>()
    private val drag = HomeDrag()
    private val a = AppKey("a", "a.Main", 0)
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val widgets = Widgets(context)
    private val gestos = Gestures(doubleTap = Gesture(GestureAction.LOCK), swipeRight = Gesture(GestureAction.NONE))

    private fun show(home: HomeSettings = HomeSettings(dockApps = listOf(a)), g: Gestures = gestos) {
        val s = MuryoSettings(home = home, gestures = g)
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag, LocalWidgets provides widgets) {
                MuryoTheme(s, null, null) {
                    DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(s, mapOf(a to AppEntry(a, "A")), { events += it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }
    private fun meio(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center
    private fun touch(b: TouchInjectionScope.() -> Unit) { rule.onNodeWithTag("tela").performTouchInput(b); rule.waitForIdle() }
    private fun TouchInjectionScope.anda(x: Float, y: Float, n: Int = 10, ms: Long = 16) = repeat(n) { advanceEventTime(ms); moveBy(Offset(x, y)) }
    private fun nada() = assertEquals(emptyList<HomeEvent>(), events)
    private fun menu() = rule.onAllNodesWithText("Adicionar widget").fetchSemanticsNodes().size

    @Test fun doisDeslizesDeLadoNaoSaoDoisToques() {
        show(); val p = meio("grade-9")
        touch { down(p); anda(40f, 0f); up(); advanceEventTime(120); down(p); anda(-40f, 0f); up() }
        nada()
    }
    @Test fun deslizarDevagarDeLadoNaoAbreOMenu() {
        show(); val p = meio("grade-9")
        touch { down(p); anda(20f, 0f, 20, 40); up() }
        assertEquals(0, menu())
    }
    @Test fun segurarEDescerODedoNaoFazOGesto() {
        show(); val p = meio("grade-9")
        touch { down(p); advanceEventTime(700); move() }
        assertEquals(1, menu())
        touch { anda(0f, 40f); up() }
        nada()
    }
    @Test fun segurarESubirODedoNaoAbreAGaveta() {
        show(); val p = meio("grade-9")
        touch { down(p); advanceEventTime(700); move() }
        touch { anda(0f, -40f); up() }
        nada()
    }
    @Test fun gestoTomadoPeloAndroidNaoFazNadaParaBaixo() {
        show(); val p = meio("grade-9")
        touch { down(p); anda(0f, 40f); cancel() }
        nada()
    }
    @Test fun gestoTomadoPeloAndroidNaoFazNadaParaCima() {
        show(); val p = meio("grade-9")
        touch { down(p); anda(0f, -40f); cancel() }
        nada()
    }
    @Test fun toquesEmPontosDistantesNaoSaoDoisToques() {
        show(); val p = meio("grade-0"); val q = meio("grade-19")
        touch { down(p); up(); advanceEventTime(120); down(q); up() }
        nada()
    }
    @Test fun talkBackAlcancaOsGestos() {
        show()
        val nomes = rule.onNodeWithContentDescription("Tela inicial").fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(setOf("Abrir a gaveta", "Apagar a tela", "Notificações"), nomes.toSet())
    }
    @Test fun appSumidoFazAlgumaCoisa() {
        show(g = Gestures(swipeDown = Gesture(GestureAction.APP, AppKey("sumiu", "x", 0)))); val p = meio("grade-9")
        touch { down(p); anda(0f, 40f); up() }
        assertEquals(listOf<HomeEvent>(HomeEvent.GestureAppGone), events)
    }
    private fun direto(y: Float) {
        show(); val p = meio("grade-9")
        touch { down(p); advanceEventTime(700); anda(0f, y); up() }
        assertEquals("menu", 1, menu())
        nada()
    }
    @Test fun segurarEDescerSemPausa() = direto(40f)
    @Test fun segurarESubirSemPausa() = direto(-40f)
    @Test fun canceladoAntesDaDistanciaNaoFazNada() {
        show(); val p = meio("grade-9")
        touch { down(p); anda(0f, 15f); cancel() }
        nada()
    }
    @Test fun pastaAbertaNaoFazGesto() {
        show(HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", listOf(a)))))
        rule.onNodeWithContentDescription("Jogos").performClick(); rule.waitForIdle()
        touch { down(Offset(width / 2f, height * 0.1f)); anda(0f, 40f, 20); up() }
        nada()
    }
    @Test fun iconeNaoFazDoisToquesESeguraSemGesto() {
        show(); val p = rule.onNodeWithContentDescription("A").fetchSemanticsNode().boundsInRoot.center
        touch { down(p); up(); advanceEventTime(100); down(p); up() }
        assertEquals(listOf<HomeEvent>(HomeEvent.Launch(a), HomeEvent.Launch(a)), events)
    }
    @Test fun relogioAceitaDoisToques() {
        show(); val p = meio("relogio")
        touch { down(p); up(); advanceEventTime(100); down(p); up() }
        assertEquals(listOf<HomeEvent>(HomeEvent.LockScreen), events)
    }
    @Test fun trocarDePaginaNaoFazDoisToques() {
        show(HomeSettings(dockApps = listOf(a), gridApps = List(PAGE_SLOTS) { null } + a)); val p = meio("grade-9")
        touch { down(p); anda(40f, 0f); up(); advanceEventTime(60); down(p); anda(40f, 0f); up() }
        nada()
    }
    private fun lista(rolada: Boolean) {
        val host = AppWidgetHostView(context)
        val l = ListView(context).apply { adapter = ArrayAdapter(context, android.R.layout.simple_list_item_1, (1..100).map { "item $it" }) }
        host.addView(l, FrameLayout.LayoutParams(-1, -1))
        @Suppress("UNCHECKED_CAST")
        (Widgets::class.java.getDeclaredField("views").apply { isAccessible = true }.get(widgets) as HashMap<Int, AppWidgetHostView>)[1] = host
        show(HomeSettings(widgets = listOf(HomeWidget(1, 0, 4, 5)), clockEnabled = false))
        val p = meio("widget-1")
        if (rolada) { rule.runOnIdle { l.setSelection(50) }; rule.waitForIdle() }
        touch { down(p); anda(0f, 40f, 15); up() }
        nada()
    }
    @Test fun listaDoWidgetRolada() = lista(true)
    @Test fun listaDoWidgetNoTopo() = lista(false)
    @Test fun opcoesAntigasSemOCampoEAcaoDesconhecida() {
        assertEquals(Gestures(), json.decodeFromString(MuryoSettings.serializer(), "{}").gestures)
        assertEquals(GestureAction.NONE, json.decodeFromString(MuryoSettings.serializer(), """{"gestures":{"doubleTap":{"action":"VOAR"}}}""").gestures.doubleTap.action)
        val s = MuryoSettings(gestures = Gestures(Gesture(GestureAction.APP, a)))
        assertEquals(Gestures(), s.safe().gestures)
    }
}
