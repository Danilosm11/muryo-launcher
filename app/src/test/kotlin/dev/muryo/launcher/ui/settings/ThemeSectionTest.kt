package dev.muryo.launcher.ui.settings

import dev.muryo.launcher.theme.duplicateTheme
import androidx.compose.ui.test.performImeAction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SpecialThemes
import dev.muryo.launcher.settings.ThemeOrigin
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.theme.ImportResult
import dev.muryo.launcher.theme.addTheme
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
class ThemeSectionTest {
    @get:Rule val rule = createComposeRule()

    private val imported = BuiltInTheme.copy(id = "mocha", name = "Mocha", origin = ThemeOrigin.IMPORTED)
    private var settings by mutableStateOf(MuryoSettings())
    private var result by mutableStateOf<ImportResult?>(null)

    private val wallpapers = mutableListOf<String>()

    private fun show() = rule.setContent {
        MuryoTheme(settings, null, null) {
            ThemeSection(settings, { settings = it(settings) }, result, onImport = {}, onImportSeen = { result = null }, onWallpaper = { wallpapers += it.name })
        }
    }

    private fun tap(text: String) {
        rule.onNodeWithText(text).performClick()
        rule.waitForIdle()
    }

    private fun scrollTap(text: String) {
        rule.onNodeWithText(text).performScrollTo()
        tap(text)
    }

    @Test
    fun importarMostraPreviaAntes() {
        show()
        result = ImportResult.Ok(imported)
        rule.waitForIdle()
        rule.onNodeWithText("Aplicar").assertIsDisplayed()
        assertEquals(MuryoSettings(), settings)
        tap("Cancelar")
        assertEquals(MuryoSettings(), settings)
        rule.onNodeWithText("Aplicar").assertDoesNotExist()

        result = ImportResult.Ok(imported)
        rule.waitForIdle()
        tap("Aplicar")
        assertEquals(listOf(imported), settings.themes)
        assertEquals(imported, settings.activeTheme)
    }

    @Test
    fun temaEspecialPerguntaPeloWallpaper() {
        show()
        for (theme in SpecialThemes) {
            settings = MuryoSettings()
            rule.waitForIdle()
            scrollTap(theme.name)
            assertEquals("ainda não mudou", MuryoSettings(), settings)
            tap("Só as cores")
            assertEquals(theme, settings.activeTheme)
            assertEquals(emptyList<String>(), wallpapers)
            // Já em uso, ainda dá para pôr o wallpaper depois.
            scrollTap(theme.name)
            tap("Com o wallpaper")
            assertEquals(theme, settings.activeTheme)
            assertEquals(listOf(theme.name), wallpapers)
            wallpapers.clear()
        }
    }

    @Test
    fun arquivoInvalidoMostraMensagem() {
        show()
        result = ImportResult.Invalid
        rule.waitForIdle()
        rule.onNodeWithText("Este arquivo não é um tema do COSMIC.").assertIsDisplayed()
        tap("OK")
        rule.onNodeWithText("Este arquivo não é um tema do COSMIC.").assertDoesNotExist()
        assertEquals(MuryoSettings(), settings)
    }

    @Test
    fun corNaMaoAvisaBaixoContraste() {
        show()
        scrollTap("Texto")
        rule.onNodeWithText(LOW_CONTRAST).assertDoesNotExist()
        rule.onNodeWithTag("hex").performTextReplacement("#20242D")
        rule.waitForIdle()
        rule.onNodeWithText(LOW_CONTRAST).assertExists()
        tap("Salvar")
        assertEquals(0xFF20242D.toInt(), settings.activeTheme.colors.text)
    }

    @Test
    fun corInvalidaNaoSalva() {
        show()
        scrollTap("Destaque")
        rule.onNodeWithTag("hex").performTextReplacement("#12")
        rule.waitForIdle()
        rule.onNodeWithText("Salvar").assertIsNotEnabled()
        tap("Cancelar")
        assertEquals(MuryoSettings(), settings)
    }

    @Test
    fun bordasEditamACopia() {
        settings = settings.addTheme(imported, activate = true)
        show()
        rule.onNodeWithContentDescription("Cantos").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        rule.waitForIdle()
        assertEquals(ThemeOrigin.EDITED, settings.activeTheme.origin)
        assertEquals(30f, settings.activeTheme.borders.cornerDp)
        assertTrue(imported in settings.themes)
    }

    @Test
    fun meusTemasAplicaRenomeiaDuplicaEApaga() {
        settings = settings.addTheme(imported, activate = false)
        show()
        scrollTap("Mocha")
        assertEquals("mocha", settings.themeId)

        fun menu(name: String, item: String) {
            rule.onNodeWithContentDescription("Opções de $name").performScrollTo().performClick()
            rule.waitForIdle()
            tap(item)
        }
        menu("Mocha", "Renomear")
        rule.onNodeWithTag("nome").performTextReplacement("Café")
        tap("Salvar")
        assertEquals("Café", settings.themes.single().name)
        menu("Café", "Duplicar")
        assertEquals(listOf("Café", "Café (cópia)"), settings.themes.map { it.name })
        menu("Café", "Apagar")
        // Apagar não tem volta, então pergunta antes.
        assertEquals(2, settings.themes.size)
        tap("Apagar")
        assertEquals(listOf("Café (cópia)"), settings.themes.map { it.name })
        assertEquals(BuiltInTheme.id, settings.themeId)
    }

    private companion object {
        const val LOW_CONTRAST = "O texto vai ficar difícil de ler com essa cor."
    }

    @Test
    fun apagarOutroTemaNaoTrocaOQueEstaSendoRenomeado() {
        for (name in listOf("A", "B", "C")) settings = settings.addTheme(imported.copy(id = name, name = name), activate = false)
        show()
        fun menu(name: String, item: String) {
            rule.onNodeWithContentDescription("Opções de $name").performScrollTo().performClick()
            rule.waitForIdle()
            tap(item)
        }
        menu("B", "Renomear")
        menu("A", "Apagar")
        tap("Apagar")
        rule.onNodeWithTag("nome").performScrollTo().performTextReplacement("Novo")
        rule.waitForIdle()
        scrollTap("Salvar")
        assertEquals(listOf("Novo", "C"), settings.themes.map { it.name })
    }

    @Test
    fun destaqueParecidoComOFundoAvisa() {
        show()
        scrollTap("Destaque")
        rule.onNodeWithText(LOW_CONTRAST).assertDoesNotExist()
        rule.onNodeWithTag("hex").performTextReplacement("#20242D")
        rule.waitForIdle()
        rule.onNodeWithText(LOW_CONTRAST).assertExists()
    }

    @Test
    fun okDoTecladoSalvaONome() {
        settings = settings.duplicateTheme(BuiltInTheme.id)
        show()
        rule.onNodeWithContentDescription("Opções de Muryo (cópia)").performClick()
        rule.onNodeWithText("Renomear").performClick()
        rule.onNodeWithTag("nome").performTextReplacement("Meu")
        rule.onNodeWithTag("nome").performImeAction()
        assertEquals("Meu", settings.themes.single().name)
    }
}
