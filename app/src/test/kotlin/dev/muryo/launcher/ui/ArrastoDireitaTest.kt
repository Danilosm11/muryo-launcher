package dev.muryo.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.sortApps
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.DrawerSettings
import dev.muryo.launcher.settings.GRID_SLOTS
import dev.muryo.launcher.settings.Gesture
import dev.muryo.launcher.settings.GestureAction
import dev.muryo.launcher.settings.Gestures
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.PAGE_SLOTS
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Arrastar para a direita abre o navegador, na tela inicial e na gaveta. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ArrastoDireitaTest {
    @get:Rule val rule = createComposeRule()
    private val events = mutableListOf<HomeEvent>()
    private val drawerEvents = mutableListOf<DrawerEvent>()
    private val drag = HomeDrag()
    private val a = AppKey("a", "a.Main", 0)
    private val b = AppKey("b", "b.Main", 0)
    private val apps = mapOf(a to AppEntry(a, "Agenda"), b to AppEntry(b, "Mapas"))
    private val umaPagina = HomeSettings(dockApps = listOf(a))
    private val duasPaginas = HomeSettings(
        dockApps = listOf(a),
        gridApps = List(GRID_SLOTS) { if (it == 0) a else if (it == PAGE_SLOTS) b else null },
    )

    private fun home(home: HomeSettings = umaPagina, gestures: Gestures = Gestures()) {
        val s = MuryoSettings(home = home, gestures = gestures)
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag) {
                MuryoTheme(s, null, null) {
                    DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(s, apps, { events += it }) }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun drawer(mode: DrawerMode = DrawerMode.Browse, gestures: Gestures = Gestures(), layout: DrawerLayout = DrawerLayout.LIST) {
        val state = DrawerState().apply { show(mode) }
        val s = MuryoSettings(drawer = DrawerSettings(layout = layout), gestures = gestures)
        rule.setContent {
            MuryoTheme(s, null, null) {
                Box(Modifier.fillMaxSize().testTag("tela")) {
                    DrawerScreen(state, s, SearchIndex(sortApps(apps.values.toList())), apps, emptyMap(), onEvent = { drawerEvents += it })
                }
            }
        }
        rule.waitForIdle()
    }

    private fun app() = rule.onNodeWithContentDescription("Agenda").fetchSemanticsNode().boundsInRoot.center
    private fun meio(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center
    private fun touch(b: TouchInjectionScope.() -> Unit) { rule.onNodeWithTag("tela").performTouchInput(b); rule.waitForIdle() }
    private fun TouchInjectionScope.anda(x: Float, y: Float, n: Int = 10) = repeat(n) { advanceEventTime(16); moveBy(Offset(x, y)) }
    private fun direita(de: Offset) = touch { down(de); anda(50f, 2f); up() }
    private val navegador = listOf<HomeEvent>(HomeEvent.OpenBrowser)

    @Test fun abreNoLugarVazio() { home(); direita(meio("grade-9")); assertEquals(navegador, events) }

    @Test fun comecandoNumAppAbreONavegadorENaoOApp() { home(); direita(app()); assertEquals(navegador, events) }

    @Test fun naPrimeiraDeDuasPaginasAbre() { home(duasPaginas); direita(meio("grade-9")); assertEquals(navegador, events) }

    @Test fun naSegundaPaginaSoVoltaDePagina() {
        home(duasPaginas)
        val p = meio("grade-9")
        touch { down(p); anda(-60f, 0f); up() }
        rule.waitForIdle()
        direita(p)
        assertEquals(emptyList<HomeEvent>(), events)
        direita(p)
        assertEquals(navegador, events)
    }

    /** Rápido, mas curto: 60 px (20 dp) não são um arrasto. */
    @Test fun toqueTortoNumAppAbreOAppENaoONavegador() {
        home(); val p = app()
        touch { down(p); anda(30f, 0f, 2); up() }
        assertEquals(listOf<HomeEvent>(HomeEvent.Launch(a)), events)
    }

    @Test fun paraAEsquerdaNaoAbre() {
        home(); val p = meio("grade-9")
        touch { down(p); anda(-50f, 0f); up() }
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test fun gestoTomadoPeloAndroidNaoAbre() {
        home(); val p = meio("grade-9")
        touch { down(p); anda(50f, 0f); cancel() }
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test fun segurarEDepoisMoverNaoAbre() {
        home(); val p = meio("grade-9")
        touch { down(p); advanceEventTime(700); move() }
        touch { anda(50f, 0f); up() }
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test fun paraCimaContinuaAbrindoAGaveta() {
        home(); val p = meio("grade-9")
        touch { down(p); anda(10f, -60f); up() }
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events)
    }

    @Test fun desligadoNaoFazNada() {
        home(gestures = Gestures(swipeRight = Gesture(GestureAction.NONE))); direita(meio("grade-9"))
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test fun talkBackTemONavegador() {
        home()
        val nomes = rule.onNodeWithContentDescription("Tela inicial").fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(true, "Navegador" in nomes)
    }

    @Test fun naGavetaEmListaAbreONavegadorENaoOApp() {
        drawer()
        direita(rule.onNodeWithText("Mapas").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Home(HomeEvent.OpenBrowser)), drawerEvents)
    }

    @Test fun naGavetaEmGradeAbre() {
        drawer(layout = DrawerLayout.GRID)
        direita(rule.onNodeWithText("Mapas").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Home(HomeEvent.OpenBrowser)), drawerEvents)
    }

    @Test fun escolhendoUmAppNaoAbre() {
        drawer(DrawerMode.Pick(SlotRef(Slots.DOCK, 0)))
        direita(rule.onNodeWithText("Mapas").fetchSemanticsNode().boundsInRoot.center)
        assertEquals(false, drawerEvents.any { it is DrawerEvent.Home })
    }
}
