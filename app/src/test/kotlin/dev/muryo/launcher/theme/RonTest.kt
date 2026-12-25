package dev.muryo.launcher.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RonTest {
    @Test
    fun leCadaTipoDeValor() {
        assertEquals(
            Ron.Struct(
                null,
                mapOf(
                    "nome" to Ron.Str("a\"b\nç"),
                    "bruto" to Ron.Str("c:\\x"),
                    "n" to Ron.Num(-1.5),
                    "grande" to Ron.Num(1000.0),
                    "vazio" to Ron.Ident("None"),
                    "talvez" to Ron.Tuple("Some", listOf(Ron.Num(3.0))),
                    "lista" to Ron.Items(listOf(Ron.Ident("true"), Ron.Ident("false"))),
                    "mapa" to Ron.Entries(listOf(Ron.Str("k") to Ron.Num(1.0))),
                    "ponto" to Ron.Struct("P", mapOf("x" to Ron.Num(1.0))),
                    "unidade" to Ron.Tuple(null, emptyList()),
                ),
            ),
            parseRon(
                """(nome: "a\"b\n\u{e7}", bruto: r"c:\x", n: -1.5, grande: 1_000, vazio: None, talvez: Some(3),
                   lista: [true, false,], mapa: {"k": 1}, ponto: P(x: 1), unidade: ())""",
            ),
        )
    }

    @Test
    fun recusaTextoSobrandoOuIncompleto() {
        for (text in listOf("", "(", "(a: 1", "(a: 1) x", "\"abc", "[1 2]", "/* sem fim", "@")) {
            assertThrows(text, RonException::class.java) { parseRon(text) }
        }
    }

    @Test
    fun recusaNumeroSemValor() {
        for (text in listOf("+NaN", "-Infinity", "1e999")) {
            assertThrows(text, RonException::class.java) { parseRon("(a: $text)") }
        }
    }
}
