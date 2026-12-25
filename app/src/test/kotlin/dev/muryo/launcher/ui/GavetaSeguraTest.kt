package dev.muryo.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.apps.*
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.settings.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GavetaSeguraTest {
    @get:Rule val rule = createComposeRule()

    private fun drawer(entries: List<AppEntry>, settings: MuryoSettings, host: ShortcutHost? = null) {
        val state = DrawerState().apply { show() }
        rule.setContent {
            CompositionLocalProvider(LocalShortcuts provides host) {
                MuryoTheme(settings, null, null) {
                    DrawerScreen(state, settings, SearchIndex(entries), entries.associateBy { it.key }, emptyMap()) {}
                }
            }
        }
    }

    private fun count(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().size

    @Test
    fun atalhoLentoNaoPodeSegurarOMenu() {
        val release = CountDownLatch(1)
        val source = object : AppSource {
            override fun installed() = emptyList<AppEntry>()
            override fun listen(onChange: (String) -> Unit) = Unit
            override fun start(key: AppKey, options: android.os.Bundle?) = Unit
            override fun showInfo(key: AppKey) = Unit
            override fun uninstall(key: AppKey) = Unit
            override fun defaultPackage(role: DockRole): String? = null
            override fun shortcuts(key: AppKey): List<AppShortcut> {
                release.await(20, TimeUnit.SECONDS)
                return emptyList()
            }
        }
        val scope = CoroutineScope(Dispatchers.Default)
        val repo = AppRepository(source, "eu", UsageStore(File.createTempFile("uso", "json"), scope), scope)
        drawer(listOf(AppEntry(AppKey("m", "M", 0), "Mapas")), MuryoSettings(), ShortcutHost(repo::shortcuts) { _, _ -> })
        rule.onNodeWithText("Mapas").performTouchInput { longClick() }
        repeat(10) {
            rule.mainClock.advanceTimeBy(500)
            Thread.sleep(150)
            rule.waitForIdle()
        }
        val shown = count("Informações do app")
        release.countDown()
        // Controle: liberada a leitura, o menu aparece.
        repeat(10) { Thread.sleep(100); rule.mainClock.advanceTimeBy(100); rule.waitForIdle() }
        assertEquals("controle: o menu aparece depois", 1, count("Informações do app"))
        assertEquals("menu ausente após >1 s, o limite é 200 ms", 1, shown)
    }

    @Test
    fun appEscondidoContinuaEscondidoDepoisDeAtualizar() {
        val now = AppEntry(AppKey("m", "m.NovaActivity", 0), "Mapas")
        drawer(listOf(now), MuryoSettings(hiddenApps = setOf(AppKey("m", "m.Antiga", 0))))
        assertEquals("app escondido voltou", 0, count("Mapas"))
    }

    @Test
    fun todosEscondidosTemAviso() {
        val a = AppEntry(AppKey("m", "M", 0), "Mapas")
        drawer(listOf(a), MuryoSettings(hiddenApps = setOf(a.key)))
        val texts = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.Text] }.map { it.text }.filter { it.isNotBlank() }
        assertTrue("gaveta em branco, só há $texts", texts.any { it != "Buscar apps" })
    }

    private val personal = AppEntry(AppKey("c", "M", 0), "Chrome")
    private val work = AppEntry(AppKey("c", "M", 10), "Chrome", "Chrome de trabalho")

    @Test
    fun pastaDizOPerfilDeTrabalho() {
        val folder = Folder("f", "Web", listOf(work.key))
        rule.setContent {
            CompositionLocalProvider(LocalFolders provides listOf(folder)) {
                MuryoTheme(MuryoSettings(), null, null) {
                    FolderPanel(folder, 48, mapOf(work.key to work), {}, {}, {}, {}, {})
                }
            }
        }
        rule.onNodeWithContentDescription("Chrome de trabalho").assertExists()
    }

    @Test
    fun pastaComNotificacaoEFalada() {
        val folder = Folder("f", "Web", listOf(personal.key))
        val settings = MuryoSettings(home = HomeSettings(dockApps = listOf(folderKey("f"), null, null, null), folders = listOf(folder)))
        rule.setContent {
            CompositionLocalProvider(LocalBadges provides mutableStateOf(setOf(AppOwner("c", 0)))) {
                MuryoTheme(settings, null, null) { HomeScreen(settings, mapOf(personal.key to personal), {}) }
            }
        }
        val node = rule.onNodeWithContentDescription("Web").fetchSemanticsNode()
        assertNotNull("a pasta não diz que há notificação", node.config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun notificacaoDeOutroAppNaoRecompoeACelula() {
        val badges = mutableStateOf(emptySet<AppOwner>())
        var compositions = 0
        rule.setContent {
            CompositionLocalProvider(LocalBadges provides badges) {
                MuryoTheme(MuryoSettings(), null, null) {
                    SideEffect { compositions++ }
                    Box(Modifier.size(10.dp).spokenBadge(personal.key))
                }
            }
        }
        rule.waitForIdle()
        val before = compositions
        repeat(5) { n ->
            rule.runOnIdle { badges.value = setOf(AppOwner("outro$n", 0)) }
            rule.waitForIdle()
        }
        assertEquals("recomposições por notificações alheias", before, compositions)
    }

    @Test
    fun widgetPodeSerMovidoSemArrastar() {
        val settings = MuryoSettings(home = HomeSettings(widgets = listOf(HomeWidget(7, 0, 2, 2))))
        rule.setContent { MuryoTheme(settings, null, null) { HomeScreen(settings, emptyMap(), {}) } }
        val node = rule.onNodeWithTag("widget-7").fetchSemanticsNode()
        rule.runOnIdle { node.config[SemanticsActions.CustomActions].single().action() }
        rule.waitForIdle()
        assertEquals("menu aberto", 1, count("Remover"))
        assertTrue("sem 'Mover para…' no menu do widget", count("Mover para a direita") + count("Mover para baixo") > 0)
    }

    @Test
    @Config(qualifiers = "w320dp-h533dp-xhdpi")
    fun pastaCheiaEmTelaBaixaMostraAdicionar() {
        val apps = (1..16).map { AppEntry(AppKey("p$it", "M", 0), "App $it") }
        val folder = Folder("f", "Web", apps.map { it.key })
        androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        org.robolectric.RuntimeEnvironment.setFontScale(1.4f)
        rule.setContent {
            MuryoTheme(MuryoSettings(), null, null) {
                FolderPanel(folder, 48, apps.associateBy { it.key }, {}, {}, {}, {}, {})
            }
        }
        val bounds = rule.onNodeWithText("Adicionar app").getUnclippedBoundsInRoot()
        val height = bounds.bottom - bounds.top
        assertTrue("botão 'Adicionar app' com altura $height", height >= 40.dp)
    }

    @Test
    fun listaDeEscondidosDistingueOPerfil() {
        val settings = MuryoSettings(hiddenApps = setOf(personal.key, work.key))
        rule.setContent {
            MuryoTheme(settings, null, null) {
                androidx.compose.foundation.layout.Column {
                    dev.muryo.launcher.ui.settings.DrawerSection(settings, {}, listOf(personal, work))
                }
            }
        }
        assertEquals("duas linhas iguais 'Chrome'", 1, count("Chrome"))
    }

    private fun reabreNoTopo(layout: dev.muryo.launcher.settings.DrawerLayout) {
        val many = (10..99).map { AppEntry(AppKey("p$it", "M", 0), "App $it") }
        val base = MuryoSettings()
        val settings = base.copy(drawer = base.drawer.copy(layout = layout))
        val state = DrawerState().apply { show() }
        rule.setContent {
            MuryoTheme(settings, null, null) { DrawerScreen(state, settings, SearchIndex(many), many.associateBy { it.key }, emptyMap()) {} }
        }
        rule.onNode(androidx.compose.ui.test.hasScrollToIndexAction()).performTouchInput { repeat(3) { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -700f)); up() } }
        rule.waitForIdle()
        assertEquals("controle: rolou", 0, count("App 10"))
        rule.runOnIdle { state.hideNow() }
        rule.runOnIdle { state.show() }
        rule.waitForIdle()
        assertEquals(1, count("App 10"))
    }

    @Test
    fun gradeReabreNoTopo() = reabreNoTopo(dev.muryo.launcher.settings.DrawerLayout.GRID)

    @Test
    fun listaReabreNoTopo() = reabreNoTopo(dev.muryo.launcher.settings.DrawerLayout.LIST)

    @Test
    fun campoDeNomeJaVemComOCursorNoFim() {
        var name by mutableStateOf("Web")
        rule.setContent {
            MuryoTheme(MuryoSettings(), null, null) {
                dev.muryo.launcher.ui.settings.TextInput(name, "Nome", Modifier.testTag("nome"), focus = true) { name = it }
            }
        }
        val field = rule.onNodeWithTag("nome").fetchSemanticsNode().config
        assertTrue(field[SemanticsProperties.Focused])
        assertEquals(androidx.compose.ui.text.TextRange(3), field[SemanticsProperties.TextSelectionRange])
        rule.onNodeWithTag("nome").performTextInput("s")
        assertEquals("Webs", name)
    }
}
