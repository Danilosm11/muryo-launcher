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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.sortApps
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.DrawerSettings
import dev.muryo.launcher.settings.Folder
import dev.muryo.launcher.settings.GRID_SLOTS
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.OwnKind
import dev.muryo.launcher.settings.OwnWidget
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.settings.folderKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class FuncoesNovasTest {
    @get:Rule val rule = createComposeRule()

    private val names = ('A'..'Z').flatMap { letter -> listOf("um", "dois", "três").map { "$letter$it" } }
    private val entries = sortApps(names.map { AppEntry(AppKey(it, "m", 0), it) })
    private val apps = entries.associateBy { it.key }
    private fun key(name: String) = AppKey(name, "m", 0)
    private var settings by mutableStateOf(MuryoSettings())
    private var opened by mutableStateOf(emptyMap<AppKey, Long>())
    private val drag = HomeDrag()
    private val drawer = DrawerState()
    private val events = mutableListOf<Any>()

    private fun show(home: Boolean) = rule.setContent {
        CompositionLocalProvider(LocalHomeDrag provides drag) {
            MuryoTheme(settings, null, null) {
                DragLayer(drag, 48, onStart = {}, onEvent = { events += it }) {
                    Box(Modifier.fillMaxSize().testTag("tela")) {
                        if (home) HomeScreen(settings, apps, { events += it }) else DrawerScreen(drawer, settings, SearchIndex(entries), apps, opened) { events += it }
                    }
                }
            }
        }
    }

    private fun search(text: String) {
        rule.onNode(hasSetTextAction()).performTextReplacement(text)
        rule.waitForIdle()
    }

    private val home = HomeSettings(
        locked = true, dockApps = listOf(key("Aum")), folders = listOf(Folder("f", "Jogos", listOf(key("Bum"), key("Cum")))),
        gridApps = List(GRID_SLOTS) { if (it == 0) folderKey("f") else null },
        widgets = listOf(HomeWidget(-1, 8, 2, 1, own = OwnWidget(OwnKind.CLOCK, WidgetLook.THEME))),
    )

    private fun holdAndMove(at: Offset) {
        rule.onNodeWithTag("tela").performTouchInput { down(at); advanceEventTime(700); move() }
        rule.waitForIdle()
        rule.onNodeWithTag("tela").performTouchInput { repeat(10) { moveBy(Offset(0f, -40f)) } }
        rule.waitForIdle()
        assertNull("saiu do lugar", drag.item)
        rule.onNodeWithTag("tela").performTouchInput { up() }
        rule.waitForIdle()
    }

    @Test
    fun bloqueadaNadaSaiDoLugar() {
        settings = MuryoSettings(home = home)
        show(home = true)
        for (what in listOf("Aum", "Jogos", "widget")) {
            val node = if (what == "widget") rule.onNodeWithTag("widget--1") else rule.onNodeWithContentDescription(what)
            holdAndMove(node.fetchSemanticsNode().boundsInRoot.center)
            rule.onAllNodesWithText("Remover").assertCountEquals(0)
            rule.onNodeWithText("Desbloquear a tela inicial").performClick()
            rule.waitForIdle()
            assertEquals(what, listOf<Any>(HomeEvent.Lock(false)), events)
            events.clear()
        }
        rule.onNodeWithContentDescription("Aum").performClick()
        assertEquals(listOf<Any>(HomeEvent.Launch(key("Aum"))), events)
    }

    @Test
    fun bloqueadaAPastaSoAbreOsApps() {
        settings = MuryoSettings(home = home)
        show(home = true)
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.waitForIdle()
        rule.onAllNodesWithText("Adicionar app").assertCountEquals(0)
        holdAndMove(rule.onNodeWithText("Bum").fetchSemanticsNode().boundsInRoot.center)
        rule.onAllNodesWithText("Tirar da pasta").assertCountEquals(0)
        rule.onNodeWithText("Desbloquear a tela inicial").assertIsDisplayed()
    }

    @Test
    fun oMenuDaTelaBloqueiaEDesbloqueia() {
        settings = MuryoSettings(home = home.copy(locked = false))
        show(home = true)
        fun menu() {
            rule.onNodeWithTag("tela").performTouchInput { longClick(Offset(width * 0.8f, height * 0.6f)) }
            rule.waitForIdle()
        }
        menu()
        rule.onNodeWithText("Adicionar widget").assertIsDisplayed()
        rule.onNodeWithText("Bloquear a tela inicial").performClick()
        assertEquals(listOf<Any>(HomeEvent.Lock(true)), events)
        settings = MuryoSettings(home = home)
        rule.waitForIdle()
        menu()
        rule.onAllNodesWithText("Adicionar widget").assertCountEquals(0)
        rule.onNodeWithText("Desbloquear a tela inicial").assertIsDisplayed()
    }

    @Test
    fun usadosPorUltimoNaOrdemESoQuandoLigado() {
        opened = mapOf(key("Zum") to 5L, key("Mum") to 9L, key("sumiu") to 20L, key("Kum") to 7L)
        drawer.show()
        show(home = false)
        rule.onNodeWithTag("recentes").assertDoesNotExist()
        for (layout in DrawerLayout.entries) {
            settings = MuryoSettings(drawer = DrawerSettings(recents = true, layout = layout), hiddenApps = setOf(key("Kum")))
            rule.waitForIdle()
            fun left(name: String) = rule.onNode(hasText(name) and hasAnyAncestor(hasTestTag("recentes"))).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.left
            assertTrue("$layout", left("Mum") < left("Zum"))
            rule.onNode(hasText("Kum") and hasAnyAncestor(hasTestTag("recentes"))).assertDoesNotExist()
        }
        // Abrir um app não muda a fila embaixo do dedo.
        opened = opened + (key("Zum") to 30L)
        rule.waitForIdle()
        rule.onNode(hasText("Mum") and hasAnyAncestor(hasTestTag("recentes"))).performClick()
        assertEquals(listOf<Any>(DrawerEvent.Launch(key("Mum"))), events)
        search("zu")
        rule.onNodeWithTag("recentes").assertDoesNotExist()
    }

    @Test
    fun asLetrasPulamNaLista() {
        drawer.show()
        show(home = false)
        rule.onNodeWithTag("letras", useUnmergedTree = true).assertDoesNotExist()
        opened = mapOf(key("Aum") to 1L)
        for (layout in DrawerLayout.entries) for (recents in listOf(false, true)) {
            settings = MuryoSettings(drawer = DrawerSettings(letters = true, recents = recents, layout = layout))
            rule.waitForIdle()
            rule.onNodeWithTag("letras", useUnmergedTree = true).performTouchInput { down(Offset(centerX, 5f)); moveTo(Offset(centerX, height * 12.5f / 26)) }
            rule.waitForIdle()
            rule.onNodeWithText("Mum").assertIsDisplayed()
            rule.onAllNodesWithText("Aum").assertCountEquals(0)
            rule.onNodeWithTag("letras", useUnmergedTree = true).performTouchInput { moveTo(Offset(centerX, 5f)); up() }
            rule.waitForIdle()
            rule.onAllNodesWithTag("app").fetchSemanticsNodes().let { assertTrue("$layout", it.isNotEmpty()) }
        }
        assertEquals("tocar numa letra não abre app", emptyList<Any>(), events)
        search("mu")
        rule.onNodeWithTag("letras", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun contaNaBuscaCopiaOResultado() {
        drawer.show()
        show(home = false)
        search("200+10%")
        rule.onNodeWithText("= 220").assertIsDisplayed().performClick()
        assertEquals(listOf<Any>(DrawerEvent.Copy("220")), events)
        rule.onAllNodesWithText("Nenhum app encontrado").assertCountEquals(0)
        search("200")
        rule.onNodeWithTag("conta").assertDoesNotExist()
    }

    @Test
    fun semAppOfereceProcurarFora() {
        drawer.show()
        show(home = false)
        search("mum")
        rule.onAllNodesWithText("Procurar na internet").assertCountEquals(0)
        search("previsão do tempo ")
        rule.onNodeWithText("Procurar na internet").performClick()
        rule.onNodeWithText("Procurar na Play Store").performClick()
        assertEquals(listOf<Any>(DrawerEvent.SearchWeb("previsão do tempo"), DrawerEvent.SearchStore("previsão do tempo")), events)
    }
}
