package dev.muryo.launcher.ui

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import dev.muryo.launcher.apps.AppShortcut
import dev.muryo.launcher.apps.AppOwner
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.click
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.sortApps
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.DrawerSettings
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LONG = "Aplicativo com um nome realmente muito comprido"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DrawerScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun entry(label: String) = AppEntry(AppKey(label, "$label.Main", 0), label)
    private var entries = listOf("Agenda", "Água", "Calculadora", "Câmera", "Mapas", "Notas", "Zoom").map(::entry)
    private var settings by mutableStateOf(MuryoSettings())
    private val state = DrawerState()
    private val events = mutableListOf<DrawerEvent>()

    private fun show(mode: DrawerMode = DrawerMode.Browse) {
        state.show(mode)
        val index = SearchIndex(sortApps(entries))
        val apps = entries.associateBy { it.key }
        rule.setContent {
            MuryoTheme(settings, null, null) {
                DrawerScreen(state, settings, index, apps, emptyMap(), onEvent = { events += it })
            }
        }
    }

    private fun type(text: String) = rule.onNode(hasSetTextAction()).performTextInput(text)
    private fun shown(label: String) = rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun filtraACadaLetra() {
        show()
        type("c")
        assertTrue(shown("Calculadora") && shown("Câmera") && !shown("Zoom"))
        type("am")
        assertTrue(shown("Câmera") && !shown("Calculadora"))
    }

    @Test
    fun irAbreOPrimeiro() {
        show()
        type("cam")
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Launch(entry("Câmera").key)), events)
    }

    @Test
    fun semResultadoMostraAviso() {
        show()
        type("xyz")
        rule.onNodeWithText("Nenhum app encontrado").assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(emptyList<DrawerEvent>(), events)
    }

    @Test
    fun fecharApagaOTexto() {
        show()
        type("cam")
        rule.runOnIdle { state.hide() }
        rule.runOnIdle { state.show() }
        assertEquals("", state.query)
        assertTrue(shown("Zoom"))
    }

    @Test
    fun listaMostraLetras() {
        settings = MuryoSettings(drawer = DrawerSettings(layout = DrawerLayout.LIST))
        show()
        rule.onAllNodesWithText("A").assertCountEquals(1)
        rule.onAllNodesWithText("Z").assertCountEquals(1)
        type("a")
        rule.onAllNodesWithText("A").assertCountEquals(0)
    }

    @Test
    fun gradeRespeitaOpcoes() {
        show()
        for (columns in listOf(3, 6)) {
            settings = MuryoSettings(drawer = DrawerSettings(columns = columns))
            rule.waitForIdle()
            val cells = rule.onAllNodesWithTag("app").fetchSemanticsNodes().map { it.boundsInRoot }
            assertEquals(columns, cells.count { it.top == cells.first().top })
        }
        settings = MuryoSettings(drawer = DrawerSettings(showLabels = false))
        rule.waitForIdle()
        assertTrue(!shown("Zoom"))
    }

    @Test
    fun nomeCompridoECortado() {
        entries = entries + entry(LONG)
        settings = MuryoSettings(drawer = DrawerSettings(columns = 6), textScale = 1.4f)
        show()
        val heights = rule.onAllNodesWithTag("app").fetchSemanticsNodes().map { it.size.height }.toSet()
        assertEquals("alturas $heights", 1, heights.size)
        rule.onNodeWithText(LONG).assertIsDisplayed()
    }

    @Test
    fun segurarMostraMenu() {
        show()
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        for (text in listOf("Adicionar ao dock", "Adicionar à fileira", "Informações do app")) {
            rule.onNodeWithText(text).assertIsDisplayed()
        }
        rule.onNodeWithText("Desinstalar").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Uninstall(entry("Mapas").key)), events)
    }

    @Test
    fun dockComEspacoAdiciona() {
        show()
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar ao dock").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.AddTo(Slots.DOCK, entry("Mapas").key)), events)
    }

    @Test
    fun dockCheioPerguntaQualTrocar() {
        settings = MuryoSettings(home = HomeSettings(dockApps = entries.take(4).map { it.key }))
        show()
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar ao dock").performClick()
        rule.onNodeWithText("Qual app substituir?").assertIsDisplayed()
        rule.onAllNodesWithTag("substituir")[1].performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Picked(SlotRef(Slots.DOCK, 1), entry("Mapas").key)), events)
    }

    @Test
    fun modoEscolhaDevolveOApp() {
        val ref = SlotRef(Slots.ROW, 2)
        show(DrawerMode.Pick(ref))
        rule.onNodeWithText("Escolha um app").assertIsDisplayed()
        rule.onNodeWithText("Notas").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Picked(ref, entry("Notas").key)), events)
    }

    /** A gaveta sobre um fundo que conta os toques que chegam nele. */
    private fun showHosted(behind: () -> Unit = {}) {
        val index = SearchIndex(sortApps(entries))
        rule.setContent {
            MuryoTheme(settings, null, null) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable(onClick = behind))
                    DrawerHost(state) {
                        DrawerScreen(state, settings, index, entries.associateBy { it.key }, emptyMap(), onEvent = { events += it })
                    }
                }
            }
        }
    }

    @Test
    fun irComBuscaVaziaNaoAbreNada() {
        show()
        rule.onNode(hasSetTextAction()).performImeAction()
        assertEquals(emptyList<DrawerEvent>(), events)
    }

    @Test
    fun toqueNoVazioNaoAtravessaAGaveta() {
        var behind = 0
        showHosted { behind++ }
        rule.runOnIdle { state.show() }
        type("xyz")
        rule.onNodeWithText("Nenhum app encontrado").performTouchInput { click(Offset(centerX, -200f)) }
        rule.waitForIdle()
        assertEquals(0, behind)
    }

    @Test
    fun fecharSoLimpaDepoisDaAnimacao() {
        showHosted()
        rule.runOnIdle { state.show(DrawerMode.Pick(SlotRef(Slots.DOCK, 0))) }
        type("cam")
        rule.runOnIdle {
            state.hide()
            assertEquals("a lista não pode mudar enquanto desce", "cam", state.query)
        }
        rule.runOnIdle {
            assertEquals("", state.query)
            assertEquals(DrawerMode.Browse, state.mode)
        }
    }

    @Test
    fun tecladoSoAbreUmaVez() {
        showHosted()
        rule.runOnIdle { state.show(focusSearch = true) }
        rule.runOnIdle { assertFalse(state.wantsKeyboard) }
    }

    @Test
    fun rolagemSemDedoNaoDeixaAGavetaNoMeio() {
        showHosted()
        rule.runOnIdle { state.show() }
        rule.waitForIdle()
        rule.onNode(hasScrollAction() and !hasSetTextAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -300f) }
        rule.runOnIdle { assertEquals(1f, state.progress) }
    }

    @Test
    fun trocarABuscaVoltaAoTopo() {
        entries = (1..90).map { entry("App %02d".format(it)) }
        show()
        rule.onNode(hasScrollAction() and !hasSetTextAction()).performScrollToIndex(80)
        assertFalse(shown("App 01"))
        type("a")
        rule.waitForIdle()
        assertTrue(shown("App 01"))
    }

    @Test
    fun appJaNoDockCheioNaoPedeTroca() {
        settings = MuryoSettings(home = HomeSettings(dockApps = entries.take(4).map { it.key }))
        show()
        rule.onNodeWithText("Calculadora").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar ao dock").performClick()
        rule.onNodeWithText("Qual app substituir?").assertDoesNotExist()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.AddTo(Slots.DOCK, entry("Calculadora").key)), events)
    }

    @Test
    fun appDeOutroPerfilTemNomeProprioNoTalkBack() {
        entries = entries + AppEntry(AppKey("Mapas", "Mapas.Main", 10), "Mapas", spoken = "Mapas do trabalho")
        for (layout in DrawerLayout.entries) {
            settings = MuryoSettings(drawer = DrawerSettings(layout = layout))
            if (layout == DrawerLayout.entries.first()) show()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Mapas do trabalho").assertIsDisplayed()
        }
    }

    @Test
    fun modoSeguroNaoOfereceAFileiraEscondida() {
        state.show()
        rule.setContent {
            MuryoTheme(settings, null, null) {
                DrawerScreen(
                    state, settings, SearchIndex(entries), entries.associateBy { it.key }, emptyMap(),
                    rowAvailable = false, onEvent = { events += it },
                )
            }
        }
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar ao dock").assertIsDisplayed()
        rule.onNodeWithText("Adicionar à fileira").assertDoesNotExist()
    }

    @Test
    fun iconeGrandeEncolheParaCaberNaColuna() {
        assertEquals(48, fittingIcon(size = 48, width = 384, columns = 4))
        assertEquals(50, fittingIcon(size = 72, width = 384, columns = 6))
        assertEquals(72, fittingIcon(size = 72, width = 436, columns = 4))
    }

    @Test
    fun gavetaFechadaNaoPrendeOTeclado() {
        show()
        rule.onNode(hasSetTextAction()).requestFocus().assertIsFocused()
        rule.runOnIdle { state.hide() }
        rule.waitForIdle()
        // Uma tecla física faz o Android procurar onde pôr o foco.
        rule.onNode(hasSetTextAction()).requestFocus().assertIsNotFocused()
    }

    @Test
    fun nomesCompridosNaoEncostam() {
        entries = listOf("$LONG A", "$LONG B").map(::entry)
        show()
        val (a, b) = rule.onAllNodesWithText(LONG, substring = true, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("${b.left - a.right}", b.left - a.right >= 4 * 3)
    }

    @Test
    fun botaoTambemPoeNaTelaInicial() {
        show()
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar à tela inicial").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.AddTo(Slots.GRID, entry("Mapas").key)), events)
    }

    private fun hold(label: String) = rule.onNodeWithText(label).performTouchInput { longClick() }

    @Test
    fun appEscondidoSomeDaListaEDaBusca() {
        settings = settings.copy(hiddenApps = setOf(entry("Mapas").key))
        show()
        assertTrue(shown("Notas") && !shown("Mapas"))
        type("map")
        rule.onNodeWithText("Nenhum app encontrado").assertIsDisplayed()
    }

    @Test
    fun escolhendoParaUmLugarOsEscondidosAparecem() {
        settings = settings.copy(hiddenApps = setOf(entry("Mapas").key))
        show(DrawerMode.Pick(SlotRef(Slots.DOCK, 0)))
        assertTrue(shown("Mapas"))
    }

    @Test
    fun menuEscondeOApp() {
        show()
        hold("Mapas")
        rule.onNodeWithText("Esconder da gaveta").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Hide(entry("Mapas").key)), events)
    }

    private fun showWith(host: ShortcutHost) {
        state.show()
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalShortcuts provides host) {
                MuryoTheme(settings, null, null) {
                    DrawerScreen(state, settings, SearchIndex(sortApps(entries)), entries.associateBy { it.key }, emptyMap(), onEvent = { events += it })
                }
            }
        }
    }

    @Test
    fun menuMostraEAbreOsAtalhosDoApp() {
        val opened = mutableListOf<Pair<AppKey, String>>()
        showWith(ShortcutHost({ List(9) { AppShortcut("id$it", "Atalho $it") } }) { key, id -> opened += key to id })
        hold("Mapas")
        rule.onNodeWithText("Atalho 3").assertExists()
        // Só os primeiros: o menu ainda precisa caber na tela.
        rule.onNodeWithText("Atalho 4").assertDoesNotExist()
        rule.onNodeWithText("Atalho 1").performClick()
        assertEquals(listOf(entry("Mapas").key to "id1"), opened)
    }

    @Test
    fun atalhosQueDemoramNaoSeguramOMenu() {
        showWith(ShortcutHost({ kotlinx.coroutines.awaitCancellation() }) { _, _ -> })
        hold("Mapas")
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Informações do app").assertIsDisplayed()
    }

    @Test
    fun talkBackDizQueHaNotificacao() {
        val badges = mutableStateOf(setOf(AppOwner("Mapas", 0)))
        rule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalBadges provides badges) {
                MuryoTheme(settings, null, null) {
                    DrawerScreen(state, settings, SearchIndex(sortApps(entries)), entries.associateBy { it.key }, emptyMap(), onEvent = {})
                }
            }
        }
        val told = androidx.compose.ui.test.hasStateDescription("Com notificação")
        rule.onNode(told and androidx.compose.ui.test.hasText("Mapas")).assertExists()
        rule.runOnIdle { badges.value = emptySet() }
        rule.onNode(told).assertDoesNotExist()
    }

    @Test
    fun menosEspacoJuntaOsAppsDaGaveta() {
        fun left(name: String) = rule.onNodeWithText(name).fetchSemanticsNode().boundsInRoot.center.x
        fun gap() = left("Câmera") - left("Calculadora")
        show()
        val wide = gap()
        settings = settings.copy(iconSpacing = 0f)
        rule.waitForIdle()
        assertTrue("$wide ${gap()}", gap() < wide && gap() > 0)
    }

    private val folder get() = dev.muryo.launcher.settings.Folder("p", "", entries.filter { it.label in setOf("Calculadora", "Câmera") }.map { it.key })

    @Test
    fun appDentroDaPastaPodeIrParaATelaInicial() {
        settings = settings.copy(drawer = settings.drawer.copy(folders = listOf(folder)))
        show()
        rule.onNodeWithTag("pasta-da-gaveta").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Câmera").performTouchInput { longClick() }
        rule.onNodeWithText("Adicionar à tela inicial").performClick()
        rule.waitForIdle()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.AddTo(Slots.GRID, entries.first { it.label == "Câmera" }.key)), events)
    }

    @Test
    fun pastaSemNomeGuardaOsAppsEABuscaAchaTodos() {
        settings = settings.copy(drawer = settings.drawer.copy(folders = listOf(folder)))
        show()
        assertTrue(!shown("Calculadora") && !shown("Câmera") && !shown("Pasta") && shown("Zoom"))
        rule.onNodeWithTag("pasta-da-gaveta").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Câmera").performClick()
        assertEquals(listOf<DrawerEvent>(DrawerEvent.Launch(folder.apps.first { it in entries.filter { e -> e.label == "Câmera" }.map { e -> e.key } })), events)
        type("cam")
        assertTrue(shown("Câmera"))
    }

    @Test
    fun pastaPorBotoes() {
        settings = settings.copy(drawer = settings.drawer.copy(folders = listOf(folder)))
        show()
        val zoom = entries.first { it.label == "Zoom" }.key
        rule.onNodeWithText("Zoom").performTouchInput { longClick() }
        rule.onNodeWithText("Pôr numa pasta").performClick()
        rule.onNodeWithTag("escolher-pasta").performClick()
        rule.onNodeWithText("Zoom").performTouchInput { longClick() }
        rule.onNodeWithText("Pôr numa pasta").performClick()
        rule.onNodeWithText("Nova pasta").performClick()
        rule.onNodeWithTag("pasta-da-gaveta").performTouchInput { longClick() }
        rule.onNodeWithText("Desfazer a pasta").performClick()
        assertEquals(
            listOf<DrawerEvent>(
                DrawerFolderEvent.Join(zoom, dev.muryo.launcher.settings.folderKey("p")), DrawerFolderEvent.Start(zoom), DrawerFolderEvent.Undo("p"),
            ),
            events,
        )
    }

    @Test
    fun criaPastaMarcandoOsApps() {
        show()
        rule.onNodeWithContentDescription("Nova pasta").performClick()
        rule.onNodeWithText("Salvar").assertIsNotEnabled()
        fun mark(label: String) = rule.onNode(hasTestTag("marcar") and hasText(label)).performClick()
        mark("Câmera")
        mark("Calculadora")
        mark("Zoom")
        mark("Zoom")
        rule.onNodeWithText("2 apps marcados").assertExists()
        rule.onNodeWithContentDescription("Nome da pasta (opcional)").performTextInput("Úteis")
        rule.onNodeWithText("Salvar").performClick()
        val fill = events.single() as DrawerFolderEvent.Fill
        assertEquals(null to "Úteis", fill.folder to fill.name)
        assertEquals(folder.apps.toSet(), fill.apps.toSet())
        rule.onNodeWithTag("escolher-apps").assertDoesNotExist()
    }

    @Test
    fun adicionaAppsPelaPastaAberta() {
        settings = settings.copy(drawer = settings.drawer.copy(folders = listOf(folder)))
        show()
        rule.onNodeWithTag("pasta-da-gaveta").performClick()
        rule.onNodeWithText("Adicionar apps").performClick()
        // Os que já são da pasta vêm marcados.
        rule.onNode(hasTestTag("marcar") and hasText("Câmera")).assertIsOn()
        rule.onNodeWithContentDescription("Buscar apps").performTextInput("zoo")
        rule.onNode(hasTestTag("marcar") and hasText("Câmera")).assertDoesNotExist()
        rule.onNode(hasTestTag("marcar") and hasText("Zoom")).assertIsOff().performClick()
        rule.onNodeWithText("Salvar").performClick()
        val fill = events.single() as DrawerFolderEvent.Fill
        assertEquals("p", fill.folder)
        assertEquals(folder.apps.toSet() + entries.first { it.label == "Zoom" }.key, fill.apps.toSet())
    }

    @Test
    fun appsDeOutraPastaVaoParaOFimDaLista() {
        settings = settings.copy(drawer = settings.drawer.copy(folders = listOf(folder)))
        show()
        fun top(label: String) = rule.onNode(hasTestTag("marcar") and hasText(label)).fetchSemanticsNode().boundsInRoot.top
        rule.onNodeWithContentDescription("Nova pasta").performClick()
        assertTrue(top("Zoom") < top("Calculadora") && top("Calculadora") < top("Câmera"))
        rule.onNode(hasTestTag("marcar") and hasText("Câmera") and hasText("Já está em: Pasta")).assertExists()
        rule.onNodeWithText("Cancelar").performClick()
        // Na própria pasta, os apps dela ficam na ordem de sempre.
        rule.onNodeWithTag("pasta-da-gaveta").performClick()
        rule.onNodeWithText("Adicionar apps").performClick()
        assertTrue(top("Calculadora") < top("Zoom"))
    }
}
