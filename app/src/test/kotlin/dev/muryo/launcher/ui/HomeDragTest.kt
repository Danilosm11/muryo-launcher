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
class HomeDragTest {
    @get:Rule val rule = createComposeRule()

    private var entries = listOf("Agenda", "Mapas", "Notas", "Zoom").map { AppEntry(AppKey(it, "$it.Main", 0), it) }
    private val agenda = entries[0].key
    private var settings by mutableStateOf(MuryoSettings(home = HomeSettings(dockApps = entries.take(2).map { it.key })))
    private val drag = HomeDrag()
    private val drawer = DrawerState()
    private val events = mutableListOf<HomeEvent>()

    private fun show() {
        val byKey = entries.associateBy { it.key }
        val index = SearchIndex(entries)
        rule.setContent {
            CompositionLocalProvider(LocalHomeDrag provides drag) {
                MuryoTheme(settings, null, null) {
                    DragLayer(drag, 48, onStart = { if (it == null) drawer.hide() }, onEvent = { events += it }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) {
                            HomeScreen(settings, byKey, { events += it })
                            DrawerHost(drawer) {
                                DrawerScreen(drawer, settings, index, byKey, emptyMap(), onEvent = {})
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

    @Test
    fun doDockParaATelaLivre() {
        show()
        val cell = center(rule.onNodeWithTag("grade-9"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        rule.onNodeWithText("Trocar").assertIsDisplayed()
        moveTo(cell)
        rule.onNodeWithText("Trocar").assertDoesNotExist()
        assertEquals(SlotRef(Slots.GRID, 9), drag.target)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.GRID, 9))), events)
        assertNull(drag.item)
    }

    @Test
    fun daGavetaBuscadaParaODock() {
        show()
        val slot = center(rule.onNodeWithTag("dock")) + Offset(100f, 0f)
        rule.runOnIdle { drawer.show() }
        rule.runOnIdle { drawer.query = "not" }
        rule.waitForIdle()
        hold(center(rule.onNodeWithText("Notas")))
        moveTo(slot)
        // A gaveta fecha e a lista muda, mas o app continua no dedo.
        assertFalse(drawer.open)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(entries[2].key, null, SlotRef(Slots.DOCK, 2))), events)
    }

    @Test
    fun segurarSemMoverSoAbreOMenu() {
        show()
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        lift()
        rule.onNodeWithText("Trocar").assertIsDisplayed()
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun soltarEmRemoverTiraDaTela() {
        show()
        val from = center(rule.onNodeWithContentDescription("Agenda"))
        hold(from)
        moveTo(from - Offset(0f, 300f))
        moveTo(center(rule.onNodeWithTag("remover")))
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Remove(SlotRef(Slots.DOCK, 0))), events)
    }

    @Test
    fun gestoCanceladoNaoMudaNada() {
        show()
        val cell = center(rule.onNodeWithTag("grade-2"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(cell)
        touch { cancel() }
        rule.waitForIdle()
        assertEquals(emptyList<HomeEvent>(), events)
        assertNull(drag.item)
    }

    @Test
    fun deslizarRapidoSobreUmIconeAindaAbreAGaveta() {
        show()
        touch { down(center(rule.onNodeWithContentDescription("Agenda"))); repeat(8) { moveBy(Offset(0f, -100f)) }; up() }
        rule.waitForIdle()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events)
    }

    private val dockWith = { items: List<AppKey?> -> settings.home.copy(dockApps = items) }

    private fun showFolder() {
        settings = settings.copy(home = dockWith(listOf(agenda)).let { it.makeFolder(SlotRef(Slots.DOCK, 0), "p").copy(folders = listOf(Folder("p", "Jogos", entries.map { e -> e.key }))) })
        show()
    }

    private val panel get() = rule.onNodeWithTag("pasta", useUnmergedTree = true)

    @Test
    fun soltarEmCimaDeOutroAppCriaPastaNaHora() {
        show()
        val mapas = center(rule.onNodeWithContentDescription("Mapas"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(mapas)
        assertTrue(drag.joining)
        rule.onNodeWithText("Solte para juntar numa pasta").assertIsDisplayed()
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.DOCK, 1), join = true)), events)
    }

    @Test
    fun soltarAoLadoDoIconeTrocaDeLugar() {
        show()
        val mapas = rule.onNodeWithContentDescription("Mapas").fetchSemanticsNode().boundsInRoot
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(Offset(mapas.right - mapas.width * 0.08f, mapas.center.y))
        assertFalse(drag.joining)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.DOCK, 1))), events)
    }

    @Test
    fun pastaCresceDoIconeEVoltaParaEle() {
        showFolder()
        val icon = center(rule.onNodeWithContentDescription("Jogos"))
        rule.mainClock.autoAdvance = false
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.mainClock.advanceTimeBy(60)
        val early = panel.fetchSemanticsNode().boundsInRoot
        rule.mainClock.advanceTimeBy(1_000)
        val open = panel.fetchSemanticsNode().boundsInRoot
        assertTrue("$early $open", early.width < open.width * 0.8f)
        assertTrue("nasce perto do ícone", (early.center - icon).getDistance() < (open.center - icon).getDistance())
        // Tocar fora fecha, também aos poucos.
        touch { click(Offset(20f, 200f)) }
        rule.mainClock.advanceTimeBy(100)
        assertTrue(panel.fetchSemanticsNode().boundsInRoot.width < open.width)
        rule.mainClock.advanceTimeBy(1_000)
        panel.assertDoesNotExist()
    }

    @Test
    fun semAnimacaoAPastaAbreEFechaNaHora() {
        settings = settings.copy(animation = AnimationSpeed.OFF)
        showFolder()
        rule.onNodeWithContentDescription("Jogos").performClick()
        panel.assertIsDisplayed()
        touch { click(Offset(20f, 200f)) }
        rule.waitForIdle()
        panel.assertDoesNotExist()
    }

    @Test
    fun pastaSemNomeNaoMostraTexto() {
        settings = settings.copy(
            home = HomeSettings(dockApps = listOf(null)).put(SlotRef(Slots.GRID, 0), agenda).makeFolder(SlotRef(Slots.GRID, 0), "p"),
        )
        show()
        rule.onNodeWithText("Pasta").assertDoesNotExist()
        // Quem usa o TalkBack ainda ouve o que é.
        rule.onNodeWithContentDescription("Pasta").performClick()
        rule.onNodeWithText("Toque para dar um nome").assertIsDisplayed().assertHasClickAction()
    }

    @Test
    fun pastaAbreEOAppAbreDeDentro() {
        showFolder()
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.onNodeWithText("Notas").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.Launch(entries[2].key)), events)
    }

    @Test
    fun arrastarParaForaDaPasta() {
        showFolder()
        val cell = center(rule.onNodeWithTag("grade-1"))
        rule.onNodeWithContentDescription("Jogos").performClick()
        hold(center(rule.onNodeWithText("Notas")))
        moveTo(cell)
        panel.assertDoesNotExist()
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(entries[2].key, null, SlotRef(Slots.GRID, 1), folder = "p")), events)
    }

    @Test
    fun botoesDaPasta() {
        showFolder()
        rule.onNodeWithContentDescription("Jogos").performTouchInput { longClick() }
        rule.onNodeWithText("Renomear").assertIsDisplayed()
        rule.onNodeWithText("Adicionar app").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.AddInto(SlotRef(Slots.DOCK, 0))), events)
    }

    @Test
    fun segurarNaBordaPassaDePagina() {
        show()
        val cell = center(rule.onNodeWithTag("grade-9"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(Offset(rule.onNodeWithTag("tela").fetchSemanticsNode().size.width - 5f, cell.y))
        rule.mainClock.advanceTimeBy(1_200)
        rule.waitForIdle()
        moveTo(cell)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.GRID, PAGE_SLOTS + 9))), events)
    }

    @Test
    fun deslizarDeLadoTrocaDePagina() {
        settings = settings.copy(home = settings.home.put(SlotRef(Slots.GRID, PAGE_SLOTS), entries[3].key))
        show()
        rule.onNodeWithContentDescription("Página 1 de 2").assertIsDisplayed()
        touch { swipe(Offset(width * 0.9f, height * 0.45f), Offset(width * 0.1f, height * 0.45f), 200) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Zoom").assertIsDisplayed()
        rule.onNodeWithContentDescription("Página 2 de 2").assertIsDisplayed()
    }

    private fun showWidget() {
        settings = settings.copy(home = settings.home.addWidget(7, 2, 2)!!)
        show()
    }

    private val widget get() = rule.onNodeWithTag("widget-7")

    @Test
    fun arrastarUmWidget() {
        showWidget()
        val cell = center(rule.onNodeWithTag("grade-9"))
        // O quarto de cima, à esquerda: a parte do widget que está no lugar 0.
        hold(widget.fetchSemanticsNode().boundsInRoot.run { Offset(left + width / 4, top + height / 4) })
        rule.onNodeWithText("Mais largo").assertIsDisplayed()
        moveTo(cell)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.MoveWidget(7, 9)), events)
    }

    @Test
    fun arrastarUmWidgetComOsIconesJuntos() {
        settings = settings.copy(iconSpacing = 0f)
        showWidget()
        val from = widget.fetchSemanticsNode().boundsInRoot
        val to = rule.onNodeWithTag("grade-13").fetchSemanticsNode().boundsInRoot
        // Pela beirada esquerda: ali as linhas só com ícones, mais estreitas, não têm lugar nenhum.
        val at = Offset(from.left + 8, from.top + 8)
        hold(at)
        moveTo(at + to.topLeft - from.topLeft)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.MoveWidget(7, 13)), events)
    }

    @Test
    fun removerUmWidget() {
        showWidget()
        hold(center(widget))
        moveTo(center(widget) + Offset(0f, 200f))
        moveTo(center(rule.onNodeWithTag("remover")))
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.RemoveWidget(7)), events)
    }

    @Test
    fun botoesDoWidget() {
        showWidget()
        hold(center(widget))
        lift()
        rule.onNodeWithText("Mais alto").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.ResizeWidget(7, 0, 1)), events)
    }

    @Test
    fun menuDaTelaOfereceWidgets() {
        show()
        hold(center(rule.onNodeWithTag("grade-9")))
        lift()
        rule.onNodeWithText("Adicionar widget").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.AddWidget), events)
    }

    @Test
    fun valeOAppSobODedoAoSoltar() {
        settings = MuryoSettings(home = HomeSettings(dockApps = entries.take(3).map { it.key }))
        show()
        val notas = center(rule.onNodeWithContentDescription("Notas"))
        hold(center(rule.onNodeWithContentDescription("Agenda")))
        moveTo(center(rule.onNodeWithContentDescription("Mapas")))
        // O dedo sai já em cima de outro app.
        touch { updatePointerTo(0, notas); up() }
        rule.waitForIdle()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, SlotRef(Slots.DOCK, 0), SlotRef(Slots.DOCK, 2), join = true)), events)
    }

    private fun openDrawer(vararg folders: Folder) {
        settings = settings.copy(home = HomeSettings(dockApps = listOf(null)), drawer = settings.drawer.copy(folders = folders.toList()))
        show()
        rule.runOnIdle { drawer.show() }
        rule.waitForIdle()
    }

    @Test
    fun soltarUmAppEmOutroNaGavetaCriaPasta() {
        openDrawer()
        hold(center(rule.onNodeWithText("Agenda")))
        moveTo(center(rule.onNodeWithText("Notas")))
        assertTrue(drawer.open)
        lift()
        assertEquals(listOf<HomeEvent>(DrawerFolderEvent.Join(agenda, entries[2].key)), events)
    }

    @Test
    fun pelaAreaDaBuscaOAppVaiDaGavetaParaATela() {
        openDrawer()
        val cell = center(rule.onNodeWithTag("grade-9"))
        val from = center(rule.onNodeWithText("Agenda"))
        hold(from)
        moveTo(from + Offset(60f, 60f))
        moveTo(center(rule.onNodeWithTag("para-a-tela")))
        assertFalse(drawer.open)
        moveTo(cell)
        lift()
        assertEquals(listOf<HomeEvent>(HomeEvent.Drop(agenda, null, SlotRef(Slots.GRID, 9))), events)
    }

    @Test
    fun arrastarParaForaDaPastaDaGaveta() {
        openDrawer(Folder("p", "Jogos", entries.take(3).map { it.key }))
        rule.onNodeWithText("Agenda").assertDoesNotExist()
        rule.onNodeWithText("Jogos").performClick()
        val zoom = center(rule.onNodeWithText("Zoom"))
        hold(center(rule.onNodeWithText("Agenda")))
        moveTo(zoom + Offset(0f, 700f))
        panel.assertDoesNotExist()
        lift()
        assertEquals(listOf<HomeEvent>(DrawerFolderEvent.TakeOut("p", agenda)), events)
    }

    @Test
    fun soltarUmAppNaPastaDaGaveta() {
        openDrawer(Folder("p", "Jogos", entries.take(2).map { it.key }))
        hold(center(rule.onNodeWithText("Zoom")))
        moveTo(center(rule.onNodeWithText("Jogos")))
        lift()
        assertEquals(listOf<HomeEvent>(DrawerFolderEvent.Join(entries[3].key, dev.muryo.launcher.settings.folderKey("p"))), events)
    }

    @Test
    fun aGavetaRolaComOAppNoDedo() {
        entries = entries.take(1) + (10..99).map { AppEntry(AppKey("App$it", "M", 0), "App $it") }
        openDrawer()
        rule.onNodeWithText("App 99").assertDoesNotExist()
        hold(center(rule.onNodeWithText("Agenda")))
        val exit = rule.onNodeWithTag("tela").fetchSemanticsNode().boundsInRoot
        moveTo(exit.center)
        moveTo(Offset(exit.center.x, rule.onNodeWithTag("para-a-tela").fetchSemanticsNode().boundsInRoot.top - 60f))
        rule.mainClock.advanceTimeBy(10_000)
        rule.waitForIdle()
        assertTrue(drawer.open)
        moveTo(center(rule.onNodeWithText("App 99")))
        lift()
        assertEquals(listOf<HomeEvent>(DrawerFolderEvent.Join(agenda, entries.last().key)), events)
    }

    private fun openFolder(): Offset {
        openDrawer(Folder("p", "Jogos", entries.take(3).map { it.key }))
        rule.onNodeWithText("Jogos").performClick()
        rule.waitForIdle()
        val at = center(rule.onNodeWithText("Agenda"))
        hold(at)
        return at
    }

    @Test
    fun tremorDoDedoNaPastaNaoArrasta() {
        val at = openFolder()
        // Mais que o limite comum de arraste, menos que o da pasta.
        moveTo(at + Offset(80f, 0f))
        assertNull(drag.item)
        panel.assertExists()
        rule.onNodeWithText("Tirar da pasta").assertExists()
        lift()
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun andarDeVerdadeNaPastaArrasta() {
        val at = openFolder()
        moveTo(at + Offset(0f, 220f))
        assertEquals(agenda, drag.item?.key)
        lift()
    }

    @Test
    fun gestosDaTelaInicial() {
        val gestures = dev.muryo.launcher.settings.Gestures(
            doubleTap = dev.muryo.launcher.settings.Gesture(dev.muryo.launcher.settings.GestureAction.LOCK),
        )
        settings = settings.copy(home = HomeSettings(dockApps = listOf(null)), gestures = gestures)
        show()
        val empty = center(rule.onNodeWithTag("grade-9"))
        touch { down(empty); up(); advanceEventTime(100); down(empty); up() }
        rule.waitForIdle()
        assertEquals(listOf<HomeEvent>(HomeEvent.LockScreen), events)
        events.clear()
        fun swipe(vararg steps: Float) {
            touch { down(empty); for (y in steps) repeat(10) { advanceEventTime(16); moveBy(Offset(0f, y)) }; advanceEventTime(16); up() }
            rule.waitForIdle()
        }
        swipe(40f)
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenNotifications), events)
        events.clear()
        swipe(-40f)
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events)
        events.clear()
        // Puxou a gaveta e desistiu.
        swipe(-40f, 40f)
        assertEquals(emptyList<HomeEvent>(), events)
    }
}
