package dev.muryo.launcher.theme

import dev.muryo.launcher.settings.BORDER_WIDTH_RANGE
import dev.muryo.launcher.settings.CORNER_RANGE
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuebraRonTest {
    private fun fixture(name: String) = javaClass.getResource("/themes/$name")!!.readBytes().decodeToString()
    private val themes = listOf("mocha-blue.ron", "latte-blue.ron").map(::fixture)

    /** Devolve true se leu; qualquer exceção que não seja RonException é erro. */
    private fun reads(text: String): Boolean = try {
        parseRon(text); true
    } catch (_: RonException) {
        false
    } catch (e: Throwable) {
        throw AssertionError("${e.javaClass.name} em <${text.take(200)}>", e)
    }

    private fun checkImport(text: String): Boolean {
        val result = try { importCosmicTheme(text.toByteArray(), "x.ron") } catch (e: Throwable) {
            throw AssertionError("${e.javaClass.name} em <${text.take(300)}>", e)
        }
        val theme = (result as? ImportResult.Ok)?.theme ?: return false
        val c = theme.colors
        for (color in listOf(c.background, c.surface, c.surface2, c.text, c.accent, c.border, c.alert)) assertEquals(0xFF, color ushr 24)
        assertTrue(theme.borders.cornerDp in CORNER_RANGE && theme.borders.widthDp in BORDER_WIDTH_RANGE)
        assertTrue(theme.name.isNotBlank())
        return true
    }

    @Test
    fun pedacosAleatorios() {
        val tokens = listOf("(", ")", "[", "]", "{", "}", ",", ":", "\"", "'", "\\", "\\u{", "\\x", "r#\"", "\"#", "r", "#", "#![", "]", "/*", "*/",
            "//", "\n", " ", "-", "+", ".", "1", "0x1F", "1e999", "NaN", "inf", "-inf", "1_0", "_", "a", "a:", "Some(", "None", "\uFEFF", "\uD800", "😀", "é", "\u0000", "٣")
        val r = Random(1)
        repeat(300_000) { reads(buildString { repeat(r.nextInt(1, 14)) { append(tokens[r.nextInt(tokens.size)]) } }) }
    }

    @Test
    fun cortadoEmTodasAsPosicoes() {
        for (t in themes) {
            val end = t.trimEnd().length
            for (n in 0 until end) assertTrue("corte $n foi aceito", !reads(t.substring(0, n)))
            assertTrue(reads(t))
        }
    }

    @Test
    fun arquivoRealComDefeitosAleatorios() {
        val r = Random(2)
        val junk = "()[]{},:\"'\\/*#r-+.0159e_xNaé \n".toList()
        var ok = 0
        repeat(6_000) {
            val s = StringBuilder(themes[it % 2])
            repeat(r.nextInt(1, 5)) {
                val at = r.nextInt(s.length)
                when (r.nextInt(3)) {
                    0 -> s.setCharAt(at, junk.random(r))
                    1 -> s.insert(at, junk.random(r))
                    else -> s.delete(at, (at + r.nextInt(1, 30)).coerceAtMost(s.length))
                }
            }
            if (checkImport(s.toString())) ok++
        }
        println("QUEBRA ron mutado aceitos=$ok/6000")
    }

    @Test
    fun valoresExtremosNasCores() {
        val r = Random(3)
        val values = listOf("-1", "2", "1e308", "-1e308", "1e999", "NaN", "inf", "0", "None", "\"x\"", "Some(0.5)", "()", "0x10", "1.", ".5")
        val number = Regex("(red|green|blue|alpha): [0-9.]+")
        repeat(1_500) { checkImport(number.replace(themes[it % 2]) { m -> if (r.nextInt(20) == 0) "${m.groupValues[1]}: ${values.random(r)}" else m.value }) }
        for (v in values) {
            checkImport(themes[0].replace("active_hint: 3", "active_hint: $v"))
            checkImport(themes[0].replace(Regex("radius_m: \\([^)]*\\)"), "radius_m: ($v)"))
        }
    }

    @Test
    fun niveisNoLimite() {
        for (pair in listOf("(" to ")", "[" to "]", "Some(" to ")", "(a:" to ")", "{1:" to "}")) {
            assertTrue(reads(pair.first.repeat(60) + "1" + pair.second.repeat(60)))
            assertTrue(!reads(pair.first.repeat(100_000) + "1" + pair.second.repeat(100_000)))
        }
    }

    @Test
    fun textoLegivelParaQualquerFundo() {
        val r = Random(4)
        repeat(20_000) {
            val bg = r.nextInt() or 0xFF000000.toInt()
            val text = readableText(r.nextInt() or 0xFF000000.toInt(), listOf(bg))
            assertTrue("${toHex(text)} sobre ${toHex(bg)}", contrast(text, bg) >= MIN_CONTRAST)
        }
    }

    @Test
    fun tempoDeArquivosDeUmMega() {
        val cases = mapOf(
            "números" to "[" + "1,".repeat(499_000) + "]",
            "textos crus" to "[" + "r\"\",".repeat(249_000) + "]",
            "comentários" to "/*".repeat(249_000) + "*/".repeat(249_000) + "1",
            "cerquilhas" to "[r" + "#".repeat(990_000),
        )
        for ((name, text) in cases) {
            val start = System.nanoTime()
            reads(text)
            println("QUEBRA tempo ron $name ${text.length} letras: ${(System.nanoTime() - start) / 1_000_000} ms")
        }
    }

    @Test
    fun nomeCompridoNaoCortaEmojiNoMeio() {
        val text = themes[0].replace("Catppuccin-Mocha-Blue", "a".repeat(59) + "😀")
        val name = (importCosmicTheme(text.toByteArray(), "x") as ImportResult.Ok).theme.name
        assertEquals("nome mudou ao gravar", name, name.toByteArray().decodeToString())
    }
}
