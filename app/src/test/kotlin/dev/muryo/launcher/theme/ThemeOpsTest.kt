package dev.muryo.launcher.theme

import dev.muryo.launcher.settings.LightTheme
import dev.muryo.launcher.settings.BuiltInThemes
import dev.muryo.launcher.settings.addFont
import dev.muryo.launcher.settings.ImportedFont
import dev.muryo.launcher.settings.Borders
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.ThemeOrigin
import dev.muryo.launcher.settings.activeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ThemeOpsTest {
    private val base = MuryoSettings()
    private val mocha = BuiltInTheme.copy(id = "mocha", name = "Mocha", origin = ThemeOrigin.IMPORTED)

    @Test
    fun editarImportadoCriaCopia() {
        val s = base.addTheme(mocha, activate = true).editActiveTheme { it.copy(borders = Borders(0f, 1f)) }
        assertEquals("Mocha (editado)", s.activeTheme.name)
        assertEquals(ThemeOrigin.EDITED, s.activeTheme.origin)
        assertEquals(Borders(0f, 1f), s.activeTheme.borders)
        assertEquals(mocha, s.themes.single { it.id == mocha.id })

        val s2 = s.editActiveTheme { it.copy(borders = Borders(5f, 1f)) }
        assertEquals(s.themes.size, s2.themes.size)
        assertEquals(s.themeId, s2.themeId)
        assertEquals(Borders(5f, 1f), s2.activeTheme.borders)
    }

    @Test
    fun editarOEmbutidoTambemCriaCopia() {
        val s = base.editActiveTheme { it.copy(borders = Borders(1f, 1f)) }
        assertEquals("Muryo (editado)", s.activeTheme.name)
        assertEquals(Borders(1f, 1f), s.activeTheme.borders)
    }

    @Test
    fun edicaoSemMudancaNaoCriaCopia() {
        val s = base.addTheme(mocha, activate = true)
        assertEquals(s, s.editActiveTheme { it })
    }

    @Test
    fun voltarAoTemaTrazAsBordas() {
        val edited = base.editActiveTheme { it.copy(borders = Borders(3f, 3f)) }
        val back = edited.applyTheme(BuiltInTheme.id).applyTheme(edited.themeId)
        assertEquals(Borders(3f, 3f), back.activeTheme.borders)
    }

    @Test
    fun aplicarTemaInexistenteNaoMudaNada() {
        assertEquals(base, base.applyTheme("sumiu"))
    }

    @Test
    fun apagarOAtivoVoltaAoEmbutido() {
        val s = base.addTheme(mocha, activate = true).deleteTheme("mocha")
        assertEquals(base, s)
        assertEquals(base, base.deleteTheme(BuiltInTheme.id))
        assertEquals(base, base.renameTheme(BuiltInTheme.id, "Outro"))
    }

    @Test
    fun nomeVazioNaoRenomeia() {
        val s = base.addTheme(mocha, activate = false)
        assertEquals(s, s.renameTheme("mocha", "   "))
        assertEquals("Noite", s.renameTheme("mocha", " Noite ").themes.single().name)
    }

    @Test
    fun duplicarCriaCopiaIndependente() {
        val s = base.addTheme(mocha, activate = true).duplicateTheme("mocha")
        val copy = s.themes.last()
        assertEquals("Mocha (cópia)", copy.name)
        assertEquals(ThemeOrigin.EDITED, copy.origin)
        assertNotEquals("mocha", copy.id)
        assertEquals("mocha", s.themeId)
        assertEquals(1, base.duplicateTheme(BuiltInTheme.id).themes.size)
    }

    @Test
    fun nomesRepetidosGanhamNumero() {
        var s = MuryoSettings()
        repeat(3) { s = s.duplicateTheme(BuiltInTheme.id) }
        assertEquals(listOf("Muryo (cópia)", "Muryo (cópia) 2", "Muryo (cópia) 3"), s.themes.map { it.name })
        val font = ImportedFont("1", "Serifa")
        assertEquals(listOf("Serifa", "Serifa 2"), s.addFont(font).addFont(font.copy(id = "2")).fonts.map { it.name })
    }

    @Test
    fun claroEEscuroVemProntosESaoLegiveis() {
        assertEquals(listOf("Muryo", "Escuro", "Claro", "Frutiger Aero", "Aero", "Galaxy Aero", "Frutiger Metro", "Galaxy Metro", "Retrô", "Catppuccin Mocha", "Angelcore", "Cybercore", "Dreamcore"), BuiltInThemes.map { it.name })
        for (theme in BuiltInThemes) {
            val c = theme.colors
            for (behind in listOf(c.background, c.surface)) for (ink in listOf(c.text, c.accent, c.alert)) {
                org.junit.Assert.assertTrue("${theme.name} ${toHex(ink)} em ${toHex(behind)}", contrast(ink, behind) >= MIN_CONTRAST)
            }
            val used = MuryoSettings().applyTheme(theme.id)
            assertEquals(theme, used.activeTheme)
            // Mudar um tema pronto cria uma cópia; o original fica.
            val edited = used.editActiveTheme { it.copy(borders = it.borders.copy(cornerDp = 1f)) }
            assertEquals("${theme.name} (editado)", edited.activeTheme.name)
            assertEquals("${theme.name} (cópia)", MuryoSettings().duplicateTheme(theme.id).themes.single().name)
        }
        assertEquals("Claro 2", MuryoSettings().addTheme(LightTheme.copy(id = "x"), activate = false).themes.single().name)
    }
}
