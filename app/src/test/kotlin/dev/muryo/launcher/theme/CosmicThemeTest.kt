package dev.muryo.launcher.theme

import dev.muryo.launcher.settings.Borders
import dev.muryo.launcher.settings.MuryoTheme
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.settings.ThemeOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CosmicThemeTest {
    private fun fixture(name: String) = javaClass.getResource("/themes/$name")!!.readBytes()
    private fun mocha() = fixture("mocha-blue.ron").decodeToString()
    private fun import(text: String, file: String = "x.ron"): MuryoTheme =
        (importCosmicTheme(text.toByteArray(), file) as ImportResult.Ok).theme

    private fun rgb(value: Long) = (0xFF000000 or value).toInt()
    private fun color(r: Double, g: Double, b: Double, a: Double = 1.0) =
        "(red: $r, green: $g, blue: $b, alpha: $a)"

    /** Troca o valor de um campo do nível principal, `Some((...))` no arquivo de exemplo. */
    private fun String.withField(name: String, value: String): String {
        val regex = Regex("(?m)^    $name: Some\\(\\(.*?\\)\\),", RegexOption.DOT_MATCHES_ALL)
        assertTrue("campo $name", regex.containsMatchIn(this))
        return replace(regex, Regex.escapeReplacement("    $name: $value,"))
    }

    private val optional = listOf(
        "bg_color", "primary_container_bg", "secondary_container_bg",
        "text_tint", "accent", "window_hint", "destructive",
    )

    private fun String.withoutOptional() = optional.fold(this) { s, f -> s.withField(f, "None") }

    private val mochaColors = ThemeColors(
        background = rgb(0x1E1E2E), surface = rgb(0x313244), surface2 = rgb(0x45475A), text = rgb(0xCDD6F4),
        accent = rgb(0x89B4FA), border = rgb(0x89B4FA), alert = rgb(0xF38BA8),
    )

    @Test
    fun importaMochaDeVerdade() {
        val theme = import(mocha())
        assertEquals("Catppuccin-Mocha-Blue", theme.name)
        assertEquals(ThemeOrigin.IMPORTED, theme.origin)
        assertEquals(mochaColors, theme.colors)
        assertEquals(Borders(16f, 3f), theme.borders)
    }

    @Test
    fun importaTemaClaroLegivel() {
        val c = import(fixture("latte-blue.ron").decodeToString()).colors
        assertTrue("fundo claro", contrast(c.background, rgb(0x000000)) > 10)
        assertTrue(contrast(c.text, c.background) >= 4.5)
        assertTrue(contrast(c.text, c.surface) >= 4.5)
    }

    @Test
    fun camposNoneUsamAPaleta() {
        assertEquals(
            ThemeColors(
                background = rgb(0x181825), surface = rgb(0x1E1E2E), surface2 = rgb(0x313244), text = rgb(0xBAC2DE),
                accent = rgb(0x89B4FA), border = rgb(0x89B4FA), alert = rgb(0xF38BA8),
            ),
            import(mocha().withoutOptional()).colors,
        )
    }

    @Test
    fun paletaAntigaUsaBlueERed() {
        val old = mocha().withoutOptional()
            .replace("accent_blue:", "outro_blue:").replace("accent_red:", "outro_red:")
            .replace("        blue: (\n", "        blue: ${color(0.0, 1.0, 1.0)},\n        sobra: (\n")
            .replace("        red: (\n", "        red: ${color(1.0, 0.0, 1.0)},\n        sobra2: (\n")
        val c = import(old).colors
        assertEquals(rgb(0x00FFFF), c.accent)
        assertEquals(rgb(0x00FFFF), c.border)
        assertEquals(rgb(0xFF00FF), c.alert)
    }

    @Test
    fun aceitaVariacoesDeEscrita() {
        val variant = "\uFEFF#![enable(implicit_some)]\n// tema\n/* fora /* dentro */ fim */\n" +
            mocha()
                .withField("accent", color(0.53725490, 0.70588235, 0.98039216))
                .withField("window_hint", "\"#89B4FA\"")
                .replace("    gaps: (0, 8),", "    gaps: (0, 8),\n    frosted_panel: true,\n    alpha_map: (a: [1, 2]),")
        val theme = import(variant)
        assertEquals(mochaColors, theme.colors)
        assertEquals(Borders(16f, 3f), theme.borders)
    }

    @Test
    fun aceitaAltoContraste() {
        assertEquals(mochaColors, import(mocha().replace("palette: Dark((", "palette: HighContrastDark((")).colors)
    }

    @Test
    fun transparenciaViraCorOpaca() {
        val c = import(
            mocha()
                .withField("bg_color", "Some(${color(0.0, 0.0, 0.0, 0.3)})")
                .withField("primary_container_bg", "Some(${color(1.0, 1.0, 1.0, 0.2)})"),
        ).colors
        assertEquals(rgb(0x000000), c.background)
        assertEquals(rgb(0x333333), c.surface)
    }

    @Test
    fun espessuraELimitada() {
        assertEquals(4f, import(mocha().replace("active_hint: 3", "active_hint: 20")).borders.widthDp)
    }

    @Test
    fun semNomeUsaONomeDoArquivo() {
        val text = mocha().replace("name: \"Catppuccin-Mocha-Blue\"", "name: \"\"")
        assertEquals("Meu tema.v2", import(text, "Meu tema.v2.ron").name)
    }

    @Test
    fun recusaArquivoErrado() {
        val wrong = listOf(
            ByteArray(0),
            byteArrayOf(-1, -40, -1, -32),
            "(a:".toByteArray(),
            "(x: 1)".toByteArray(),
            "(palette: Dark((name: \"vazio\")))".toByteArray(),
            "(".repeat(100_000).toByteArray(),
            ByteArray(2_000_000) { 32 },
        )
        wrong.forEachIndexed { i, bytes ->
            assertEquals("caso $i", ImportResult.Invalid, importCosmicTheme(bytes, "x.ron"))
        }
    }

    @Test
    fun arquivoPodeTrazerVidroEBrilho() {
        assertEquals(dev.muryo.launcher.settings.Finish(), import(mocha()).finish)
        fun with(extra: String) = import(mocha().replaceFirst("(", "(\n    muryo: $extra,")).finish
        assertEquals(dev.muryo.launcher.settings.Finish(0.5f, 0.9f), with("(glass: 0.5, gloss: 0.9)"))
        assertEquals(dev.muryo.launcher.settings.Finish(1f, 0f), with("(glass: 7, gloss: -2)"))
        assertEquals(dev.muryo.launcher.settings.Finish(), with("\"nada\""))
    }
}
