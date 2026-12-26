package dev.muryo.launcher.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.ClockColor
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.LayoutPreset
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.withPreset
import dev.muryo.launcher.ui.MuryoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class LayoutSettingsTest {
    @get:Rule val rule = createComposeRule()

    private var settings by mutableStateOf(MuryoSettings())
    private val update: ((MuryoSettings) -> MuryoSettings) -> Unit = { settings = it(settings) }

    private fun show(content: @Composable () -> Unit) = rule.setContent {
        MuryoTheme(settings, null, null) { Column(Modifier.verticalScroll(rememberScrollState())) { content() } }
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun atalhoBPreencheTudo() {
        val before = settings
        show { SettingsRoot(settings, update, onSection = {}) }
        tap("B")
        assertEquals(before.withPreset(LayoutPreset.B), settings)
    }

    @Test
    fun raizAbreCadaSecao() {
        val opened = mutableListOf<Section>()
        show { SettingsRoot(settings, update, onSection = { opened += it }) }
        listOf("Tela inicial", "Gaveta", "Tema e bordas", "Ícones", "Fonte", "Wallpaper", "Animações", "Gestos").forEach(::tap)
        assertEquals(Section.entries.toList(), opened)
    }

    @Test
    fun opcoesDaTelaInicialGravam() {
        show { HomeSection(settings, update) }
        tap("Em cima")
        assertEquals(SearchPlace.TOP, settings.home.search)
        tap("6")
        assertEquals(6, settings.home.dockCount)
        tap("Dock")
        assertEquals(false, settings.home.dockEnabled)
        rule.onNodeWithText("Apps no dock").assertDoesNotExist()
        tap("Fileira de apps")
        assertEquals(true, settings.home.rowEnabled)
        tap("Escura")
        assertEquals(ClockColor.DARK, settings.home.clockColor)
        tap("Relógio e data")
        assertEquals(false, settings.home.clockEnabled)
    }

    @Test
    fun opcoesDaGavetaGravam() {
        show { DrawerSection(settings, update) }
        tap("Em cima")
        assertEquals(SearchPlace.TOP, settings.drawer.search)
        tap("5")
        assertEquals(5, settings.drawer.columns)
        tap("Mostrar nomes")
        assertEquals(false, settings.drawer.showLabels)
        tap("Lista por letra")
        assertEquals(DrawerLayout.LIST, settings.drawer.layout)
    }

    @Test
    fun animacaoGrava() {
        show { AnimationSection(settings, update) }
        tap("Desligada")
        assertEquals(AnimationSpeed.OFF, settings.animation)
    }

    @Test
    fun opcoesSoDaGradeSomemNaLista() {
        settings = settings.withPreset(LayoutPreset.C)
        show { DrawerSection(settings, update) }
        rule.onNodeWithText("Colunas").assertDoesNotExist()
        rule.onNodeWithText("Mostrar nomes").assertDoesNotExist()
        rule.onNodeWithText("Formato").assertExists()
    }

    @Test
    fun restaurarPedeConfirmacao() {
        settings = settings.withPreset(LayoutPreset.B)
        val changed = settings
        show { SettingsRoot(settings, update, onSection = {}) }
        tap("Restaurar padrão")
        assertEquals(changed, settings)
        rule.onNodeWithText("Cancelar").performClick()
        rule.waitForIdle()
        assertEquals(changed, settings)
        tap("Restaurar padrão")
        rule.onNodeWithText("Restaurar").performClick()
        rule.waitForIdle()
        assertEquals(MuryoSettings(), settings)
    }

    @Test
    fun definirComoPadraoSomeQuandoJaE() {
        var asked = 0
        var action by mutableStateOf<(() -> Unit)?>({ asked++ })
        show { SettingsRoot(settings, update, onSection = {}, onMakeDefault = action) }
        tap("Definir como launcher padrão")
        assertEquals(1, asked)
        action = null
        rule.waitForIdle()
        rule.onNodeWithText("Definir como launcher padrão").assertDoesNotExist()
        assertTrue(settings == MuryoSettings())
    }

    @Test
    fun tamanhoEEspacoDosIconesGravam() {
        show { IconSection(settings, update, emptyList()) }
        fun slide(name: String, to: Float) {
            rule.onNodeWithContentDescription(name).performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(to) }
            rule.waitForIdle()
        }
        slide("Tamanho do ícone", 60f)
        assertEquals(60, settings.drawer.iconSizeDp)
        slide("Espaço entre os ícones", 0.25f)
        assertEquals(0.25f, settings.iconSpacing, 0.01f)
    }

    @Test
    fun gestosGravamEPedemAPermissaoSoSeFalta() {
        var asked = 0
        var allowed by mutableStateOf(false)
        val app = dev.muryo.launcher.search.AppEntry(dev.muryo.launcher.settings.AppKey("a", "M", 0), "Zebra")
        show { GestureSection(settings, update, listOf(app), allowed) { asked++ } }
        rule.onNodeWithText("Permitir apagar a tela").assertDoesNotExist()
        rule.onAllNodes(androidx.compose.ui.test.hasText("Apagar a tela"))[0].performClick()
        rule.waitForIdle()
        assertEquals(dev.muryo.launcher.settings.GestureAction.LOCK, settings.gestures.doubleTap.action)
        tap("Permitir apagar a tela")
        assertEquals(1, asked)
        allowed = true
        rule.waitForIdle()
        rule.onNodeWithText("Permitir apagar a tela").assertDoesNotExist()
        rule.onAllNodes(androidx.compose.ui.test.hasText("Abrir um app"))[0].performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("sem app escolhido, nada muda", dev.muryo.launcher.settings.GestureAction.LOCK, settings.gestures.doubleTap.action)
        rule.onNodeWithText("Zebra").performClick()
        assertEquals(dev.muryo.launcher.settings.Gesture(dev.muryo.launcher.settings.GestureAction.APP, app.key), settings.gestures.doubleTap)
    }
}
