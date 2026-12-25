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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.icons.PackWatch
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.IconShape
import dev.muryo.launcher.settings.ImportedFont
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.TextShadow
import dev.muryo.launcher.settings.addFont
import dev.muryo.launcher.settings.deleteFont
import dev.muryo.launcher.theme.addTheme
import dev.muryo.launcher.ui.MuryoTheme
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
class IconFontSectionTest {
    @get:Rule val rule = createComposeRule()

    private val delta = IconPackInfo("com.delta", "Delta")
    private val arcticons = IconPackInfo("com.arcticons", "Arcticons")
    private val serif = ImportedFont("1", "Serifa")
    private val mono = ImportedFont("2", "Mono")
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
    fun escolhePackEPintura() {
        show { IconSection(settings, update, listOf(arcticons, delta)) }
        tap("Delta")
        assertEquals("com.delta", settings.iconPack)
        tap("Pintar com a cor do tema")
        assertEquals(true, settings.tintIcons)
        tap("Ícones originais")
        assertNull(settings.iconPack)
    }

    @Test
    fun semPacksExplicaOQueFazer() {
        show { IconSection(settings, update, emptyList()) }
        rule.onNodeWithText("Nenhum icon pack instalado.", substring = true).assertExists()
    }

    @Test
    fun packQueFaltaContinuaEscolhidoEApareceNaLista() {
        settings = settings.copy(iconPack = "com.delta")
        show { IconSection(settings, update, listOf(arcticons)) }
        rule.onNodeWithText("com.delta").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Não está instalado", substring = true).assertExists()
        assertEquals("com.delta", settings.iconPack)
    }

    @Test
    fun avisoDePackSoQuandoSomeDuranteOUso() {
        val watch = PackWatch()
        assertFalse("nunca foi visto: backup restaurado", watch.removed("com.delta", emptySet()))
        assertFalse(watch.removed("com.delta", setOf("com.delta")))
        assertTrue(watch.removed("com.delta", emptySet()))
        assertFalse("só avisa uma vez", watch.removed("com.delta", emptySet()))
    }

    @Test
    fun escolheFontesETamanho() {
        settings = settings.addFont(serif).addFont(mono)
        show { FontSection(settings, update, emptyMap(), onImport = {}, onDelete = {}) }
        rule.onNodeWithContentDescription("Usar Serifa no launcher").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("1", settings.launcherFontId)
        rule.onNodeWithContentDescription("Usar Mono no relógio").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("2", settings.clockFontId)
        rule.onNodeWithContentDescription("Tamanho do texto").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.2f) }
        rule.waitForIdle()
        assertEquals(1.2f, settings.textScale, 0.001f)
    }

    @Test
    fun apagarFontePedeConfirmacao() {
        settings = settings.addFont(serif)
        val deleted = mutableListOf<String>()
        show { FontSection(settings, update, emptyMap(), onImport = {}, onDelete = { deleted += it }) }
        rule.onNodeWithContentDescription("Apagar Serifa").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(emptyList<String>(), deleted)
        rule.onNode(hasText("Apagar") and hasAnyAncestor(isDialog())).performClick()
        rule.waitForIdle()
        assertEquals(listOf("1"), deleted)
    }

    @Test
    fun apagarFonteEmUsoVoltaAoSistema() {
        val used = settings.addFont(serif).addFont(mono).copy(launcherFontId = "1", clockFontId = "1")
        val after = used.deleteFont("1")
        assertNull(after.launcherFontId)
        assertNull(after.clockFontId)
        assertEquals(listOf(mono), after.fonts)
        assertEquals("1", used.deleteFont("2").launcherFontId)
    }

    @Test
    fun trocarTemaNaoTrocaFonte() {
        val used = settings.addFont(serif).copy(launcherFontId = "1", clockFontId = "1")
        val after = used.addTheme(BuiltInTheme.copy(id = "x"), activate = true)
        assertEquals("1", after.launcherFontId)
        assertEquals("1", after.clockFontId)
    }

    @Test
    fun escolheFormatoESombra() {
        show { IconSection(settings, update, listOf(delta)) }
        tap("Hexágono")
        assertEquals(IconShape.HEXAGON, settings.iconShape)
        tap("Sombra escura")
        assertEquals(TextShadow.DARK, settings.textShadow)
        rule.onNodeWithText("Força").assertExists()
        tap("Nenhuma")
        assertEquals(TextShadow.NONE, settings.textShadow)
        // Sem sombra, não há força para escolher.
        rule.onNodeWithText("Força").assertDoesNotExist()
    }
}
