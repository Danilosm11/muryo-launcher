package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private val app = AppKey("com.a", "com.a.Main", 0)
    private val extra = BuiltInTheme.copy(id = "x", name = "X", origin = ThemeOrigin.IMPORTED)

    @Test
    fun atalhosPreenchemInicioEGaveta() {
        val b = MuryoSettings().withPreset(LayoutPreset.B)
        assertEquals(SearchPlace.TOP, b.home.search)
        assertTrue(b.home.rowEnabled)
        assertEquals(DrawerLayout.GRID, b.drawer.layout)
        assertEquals(SearchPlace.TOP, b.drawer.search)

        val c = b.withPreset(LayoutPreset.C)
        assertEquals(SearchPlace.HIDDEN, c.home.search)
        assertFalse(c.home.rowEnabled)
        assertTrue(c.home.dockEnabled)
        assertEquals(DrawerLayout.LIST, c.drawer.layout)
        assertEquals(SearchPlace.BOTTOM, c.drawer.search)

        assertEquals(MuryoSettings(), c.withPreset(LayoutPreset.A))
    }

    @Test
    fun atalhoPreservaAppsDoDock() {
        val home = HomeSettings(dockApps = listOf(app, null), rowApps = listOf(app, null, null, null))
        val after = MuryoSettings(home = home).withPreset(LayoutPreset.B)
        assertEquals(home.dockApps, after.home.dockApps)
        assertEquals(home.rowApps, after.home.rowApps)
    }

    @Test
    fun valoresForaDoLimiteSaoCorrigidos() {
        val wild = extra.copy(borders = Borders(cornerDp = 90f, widthDp = -2f))
        val s = MuryoSettings(
            home = HomeSettings(dockCount = 99),
            drawer = DrawerSettings(columns = 1, iconSizeDp = 500, search = SearchPlace.HIDDEN),
            themes = listOf(wild),
            textScale = 9f,
        ).sanitized()
        assertEquals(6, s.home.dockCount)
        assertEquals(3, s.drawer.columns)
        assertEquals(72, s.drawer.iconSizeDp)
        assertEquals(1f, s.copy(iconSpacing = 7f).sanitized().iconSpacing)
        assertEquals(SearchPlace.BOTTOM, s.drawer.search)
        assertEquals(1.4f, s.textScale)
        assertEquals(Borders(32f, 0f), s.themes.single().borders)
    }

    @Test
    fun temaInexistenteUsaOEmbutido() {
        assertEquals(BuiltInTheme, MuryoSettings(themeId = "sumiu").activeTheme)
        assertEquals(extra, MuryoSettings(themes = listOf(extra), themeId = "x").activeTheme)
    }

    @Test
    fun restaurarMantemTemasEFontes() {
        val fonts = listOf(ImportedFont("f", "Fonte"))
        val s = MuryoSettings(
            home = HomeSettings(dockEnabled = false),
            themes = listOf(extra), themeId = "x", iconPack = "com.pack", tintIcons = true,
            fonts = fonts, launcherFontId = "f", clockFontId = "f",
        )
        assertEquals(MuryoSettings(themes = listOf(extra), fonts = fonts), s.resetKeepingLibrary())
    }

    @Test
    fun escondidosContinuamEscondidosNoModoSeguroEAoRestaurar() {
        val hidden = setOf(AppKey("a", "a.Main", 0))
        val saved = MuryoSettings(hiddenApps = hidden)
        assertEquals(hidden, saved.safe().hiddenApps)
        assertEquals(hidden, saved.resetKeepingLibrary().hiddenApps)
    }
}
