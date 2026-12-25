package dev.muryo.launcher.ui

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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class HomeDragTest {
    @get:Rule val rule = createComposeRule()

    private val entries = listOf("Agenda", "Mapas", "Notas", "Zoom").map { AppEntry(AppKey(it, "$it.Main", 0), it) }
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
}
