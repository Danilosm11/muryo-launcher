package dev.muryo.launcher.ui

import dev.muryo.launcher.settings.addWidget
import dev.muryo.launcher.settings.put
import dev.muryo.launcher.settings.makeFolder
import dev.muryo.launcher.settings.PAGE_SLOTS
import dev.muryo.launcher.settings.Folder
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import dev.muryo.launcher.settings.AnimationSpeed
import androidx.compose.ui.test.longClick
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import org.junit.Assert.assertEquals
import dev.muryo.launcher.settings.*
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ArrasteFirmeTest {
    @get:Rule val rule = createComposeRule()

    private var entries = listOf("Agenda", "Mapas", "Notas", "Zoom").map { AppEntry(AppKey(it, "$it.Main", 0), it) }
    private val agenda = entries[0].key
    private var settings by mutableStateOf(MuryoSettings(home = HomeSettings(dockApps = entries.take(2).map { it.key })))
    private val drag = HomeDrag()
    private val drawer = DrawerState()
    private val events = mutableListOf<HomeEvent>()

    private var row = true
    private var n = 0
    private fun apply(e: HomeEvent) {
        events += e
        val have = entries.mapTo(HashSet()) { it.key }
        settings = when (e) {
            is DrawerFolderEvent.Join -> settings.copy(drawer = settings.drawer.join(e.key, e.onto, have, "n${n++}"))
            is DrawerFolderEvent.Start -> settings.copy(drawer = settings.drawer.startFolder(e.key, have, "n${n++}"))
            is DrawerFolderEvent.TakeOut -> settings.copy(drawer = settings.drawer.takeOut(e.folder, e.key, have))
            is HomeEvent.Drop -> settings.copy(home = settings.home.dropOn(e.key, e.from, e.folder, e.to, e.join, have, "n${n++}"))
            is HomeEvent.TakeOut -> settings.copy(home = if (e.keep) settings.home.takeOutToHome(e.folder, e.key, have) else settings.home.takeOut(e.folder, e.key, have))
            else -> settings
        }.sanitized()
    }

    private fun show() {
        val byKey = entries.associateBy { it.key }
        val index = SearchIndex(entries)
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag) {
                MuryoTheme(settings, null, null) {
                    DragLayer(drag, 48, onStart = { if (it == null) drawer.hide() }, onEvent = { apply(it) }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) {
                            HomeScreen(settings, byKey, { apply(it) })
                            DrawerHost(drawer) {
                                DrawerScreen(drawer, settings, index, byKey, emptyMap(), onEvent = { if (it is HomeEvent) apply(it) }, rowAvailable = row)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun center(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot.center
    private fun touch(block: TouchInjectionScope.() -> Unit) = rule.onNodeWithTag("tela").performTouchInput(block)

    private fun hold(at: Offset) {
        touch { down(at); advanceEventTime(700); move() }
        rule.waitForIdle()
    }

    private fun moveTo(to: Offset) {
        touch { repeat(10) { moveBy((to - currentPosition()!!) / (10f - it)) } }
        rule.waitForIdle()
    }

    private fun lift() {
        touch { up() }
        rule.waitForIdle()
    }


    private fun gaveta(vararg folders: Folder) {
        settings = settings.copy(home = HomeSettings(dockApps = listOf(null)), drawer = settings.drawer.copy(folders = folders.toList()))
        show()
        rule.runOnIdle { drawer.show() }
        rule.waitForIdle()
    }

    @Test
    fun tirarDaPastaDaGavetaFuncionaDepoisDeOAppTrocarDeActivity() {
        val antiga = agenda.copy(activity = "Velha")
        gaveta(Folder("p", "Jogos", listOf(antiga, entries[1].key, entries[2].key)))
        rule.onNodeWithText("Jogos").performClick()
        hold(center(rule.onNodeWithText("Agenda")))
        lift()
        rule.onNodeWithText("Tirar da pasta").performClick()
        rule.waitForIdle()
        assertEquals(entries.subList(1, 3).map { it.key }, settings.drawer.folders.single().apps)
    }

    @Test
    fun voltarNoMeioDoArrasteNaGavetaNaoTiraDaPasta() {
        gaveta(Folder("p", "Jogos", entries.take(3).map { it.key }))
        rule.onNodeWithText("Jogos").performClick()
        val at = center(rule.onNodeWithText("Agenda"))
        hold(at)
        moveTo(at + Offset(0f, 220f))
        rule.runOnIdle { drawer.hide() } // o que o BackHandler da gaveta faz
        rule.waitForIdle()
        lift()
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun arrastarNaGavetaNaoViraAPaginaDaTelaAtras() {
        gaveta()
        val at = center(rule.onNodeWithText("Agenda"))
        hold(at)
        moveTo(at + Offset(0f, 300f))
        moveTo(Offset(rule.onNodeWithTag("tela").fetchSemanticsNode().size.width - 60f, at.y + 300f))
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        assertTrue(drawer.open)
        val cells = (0 until 40).filter { rule.onAllNodesWithTag("grade-$it", true).fetchSemanticsNodes().any { n -> n.boundsInRoot.width > 0 } }
        assertTrue("à mostra atrás da gaveta: $cells", 0 in cells)
    }

    @Test
    fun segundoDedoSeguraOIconeEArrasta() {
        show()
        val icon = center(rule.onNodeWithContentDescription("Agenda"))
        val vazio = center(rule.onNodeWithTag("grade-1"))
        val cell = center(rule.onNodeWithTag("grade-9"))
        touch { down(0, vazio); advanceEventTime(50); down(1, icon); advanceEventTime(700); move() }
        rule.waitForIdle()
        touch { repeat(10) { updatePointerBy(1, (cell - icon) / 10f); move() } }
        rule.waitForIdle()
        touch { up(1); up(0) }
        rule.waitForIdle()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.GRID, 9))), events)
    }

    @Test
    fun modoSeguroNaoOferecePastaDaGaveta() {
        row = false
        gaveta()
        hold(center(rule.onNodeWithText("Agenda")))
        lift()
        rule.onNodeWithText("Pôr numa pasta").assertDoesNotExist()
    }

    @Test
    fun soltarLogoAbaixoDoIconeAindaVale() {
        settings = settings.copy(home = settings.home.put(SlotRef(Slots.GRID, 5), entries[2].key))
        show()
        val cell = rule.onNodeWithTag("grade-5").fetchSemanticsNode().boundsInRoot
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(Offset(cell.center.x, cell.bottom - cell.height * 0.1f))
        lift()
        assertEquals(1, events.size)
    }

    @Test
    fun soltarAntesDeAPastaFecharNaoJuntaComQuemEstaEscondidoAtras() {
        settings = settings.copy(home = HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", entries.take(3).map { it.key })),
            gridApps = List(GRID_SLOTS) { if (it < PAGE_SLOTS) entries[3].key else null }))
        show()
        rule.onNodeWithContentDescription("Jogos").performClick()
        val at = center(rule.onNodeWithText("Agenda"))
        hold(at)
        rule.mainClock.autoAdvance = false
        touch { repeat(5) { moveBy(Offset(0f, 44f)) }; up() }
        rule.mainClock.advanceTimeBy(32)
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun inicioNoMeioDoArrasteDesiste() {
        show()
        val cell = center(rule.onNodeWithTag("grade-9"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(cell)
        rule.runOnIdle { drag.cancel(); drawer.hide() }
        moveTo(cell + Offset(200f, 100f))
        lift()
        assertEquals(emptyList<HomeEvent>(), events)
        assertNull(drag.item)
    }

    @Test
    fun doisArrastesSeguidosEOutroDedoNoMeio() {
        show()
        val cell = center(rule.onNodeWithTag("grade-9"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(cell)
        touch { down(1, Offset(500f, 900f)); updatePointerBy(1, Offset(0f, -200f)); move(); up(1) }
        lift()
        assertEquals(agenda, settings.home.gridApps[9])
        hold(center(rule.onNodeWithContentDescription("Mapas")))
        moveTo(center(rule.onNodeWithContentDescription("Agenda")) )
        lift()
        assertEquals(setOf(agenda, entries[1].key), settings.home.folders.single().apps.toSet())
    }

    @Test
    fun soltarForaDaTelaNaoPerde() {
        show()
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(Offset(-300f, 1200f))
        lift()
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun nomesEnormesEmojiERepetidos() {
        val nome = "👩‍👩‍👧‍👦 pasta ".repeat(200)
        gaveta(Folder("p", nome, entries.take(1).map { it.key }), Folder("q", nome, entries.subList(1, 2).map { it.key }))
        rule.onAllNodesWithText(nome)[1].performClick()
        rule.onNodeWithText("Mapas").assertIsDisplayed()
    }

    @Test
    fun pastaDaTelaComTudoDesinstaladoNaoFicaVazia() {
        settings = settings.copy(home = HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", listOf(AppKey("x", "x", 0), AppKey("y", "y", 0))))))
        show()
        rule.onNodeWithContentDescription("Jogos").assertDoesNotExist()
    }

    @Test
    fun perfilDeTrabalhoNaPasta() {
        val t = agenda.copy(userSerial = 10)
        entries = entries + AppEntry(t, "Agenda", "Agenda do trabalho")
        gaveta(Folder("p", "Jogos", listOf(agenda, t, entries[1].key)))
        rule.onNodeWithText("Jogos").performClick()
        hold(center(rule.onNodeWithContentDescription("Agenda do trabalho")))
        lift()
        rule.onNodeWithText("Tirar da pasta").performClick()
        rule.waitForIdle()
        assertEquals(listOf(agenda, entries[1].key), settings.drawer.folders.single().apps)
    }
}
