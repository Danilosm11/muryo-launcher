package dev.muryo.launcher.theme

/** Valores do formato RON (Rusty Object Notation), usado pelos temas do COSMIC. */
sealed interface Ron {
    data class Struct(val name: String?, val fields: Map<String, Ron>) : Ron

    /** Também representa `Some(x)` e `Dark(x)`, com o nome preenchido. */
    data class Tuple(val name: String?, val items: List<Ron>) : Ron
    data class Items(val items: List<Ron>) : Ron
    data class Entries(val entries: List<Pair<Ron, Ron>>) : Ron
    data class Str(val value: String) : Ron
    data class Num(val value: Double) : Ron

    /** Palavra solta: `None`, `true`, `false`. */
    data class Ident(val name: String) : Ron
}

class RonException(message: String) : Exception(message)

fun parseRon(text: String): Ron = RonParser(text).parse()

private const val MAX_DEPTH = 64

private class RonParser(private val text: String) {
    private var pos = 0

    fun parse(): Ron {
        if (text.startsWith('\uFEFF')) pos++
        skipBlank()
        while (text.startsWith("#!", pos)) {
            val end = text.indexOf(']', pos)
            if (end < 0) fail("atributo sem fim")
            pos = end + 1
            skipBlank()
        }
        val value = value(0)
        skipBlank()
        if (pos != text.length) fail("texto depois do fim")
        return value
    }

    private fun value(depth: Int): Ron {
        if (depth > MAX_DEPTH) fail("níveis demais")
        skipBlank()
        val c = peek()
        return when {
            c == '(' -> parenthesized(null, depth)
            c == '[' -> Ron.Items(sequence('[', ']') { value(depth + 1) })
            c == '{' -> Ron.Entries(
                sequence('{', '}') {
                    val key = value(depth + 1)
                    expect(':')
                    key to value(depth + 1)
                },
            )
            c == '"' -> Ron.Str(quoted('"'))
            c == '\'' -> Ron.Str(quoted('\''))
            c == 'r' && rawStringAhead() -> Ron.Str(rawString())
            c.isDigit() || c == '-' || c == '+' || c == '.' -> number()
            isIdentStart(c) -> {
                val name = ident()
                skipBlank()
                if (pos < text.length && text[pos] == '(') parenthesized(name, depth) else Ron.Ident(name)
            }
            else -> fail("caractere inesperado '$c'")
        }
    }

    private fun parenthesized(name: String?, depth: Int): Ron {
        val start = pos
        pos++
        skipBlank()
        val isStruct = pos < text.length && isIdentStart(text[pos]) && run {
            ident()
            skipBlank()
            pos < text.length && text[pos] == ':'
        }
        pos = start
        if (!isStruct) return Ron.Tuple(name, sequence('(', ')') { value(depth + 1) })
        val fields = sequence('(', ')') {
            val field = ident()
            expect(':')
            field to value(depth + 1)
        }
        return Ron.Struct(name, fields.toMap())
    }

    private fun <T> sequence(open: Char, close: Char, item: () -> T): List<T> {
        expect(open)
        val out = mutableListOf<T>()
        while (true) {
            skipBlank()
            if (peek() == close) break
            out += item()
            skipBlank()
            if (peek() == ',') pos++ else if (peek() != close) fail("esperava ',' ou '$close'")
        }
        pos++
        return out
    }

    private fun number(): Ron.Num {
        val start = pos
        while (pos < text.length && (text[pos].isLetterOrDigit() || text[pos] in "+-._")) pos++
        val raw = text.substring(start, pos).replace("_", "")
        return Ron.Num(raw.toDoubleOrNull()?.takeIf { it.isFinite() } ?: fail("número inválido '$raw'"))
    }

    private fun quoted(quote: Char): String {
        pos++
        val out = StringBuilder()
        while (true) {
            val c = peek()
            pos++
            when (c) {
                quote -> return out.toString()
                '\\' -> escape(out)
                else -> out.append(c)
            }
        }
    }

    private fun escape(out: StringBuilder) {
        val c = peek()
        pos++
        when (c) {
            'n' -> out.append('\n')
            't' -> out.append('\t')
            'r' -> out.append('\r')
            '0' -> out.append('\u0000')
            '\\', '"', '\'' -> out.append(c)
            'x' -> out.appendCode(take(2))
            'u' -> {
                expect('{')
                val end = text.indexOf('}', pos)
                if (end < 0 || end - pos > 6) fail("escape inválido")
                out.appendCode(take(end - pos))
                pos++
            }
            else -> fail("escape inválido '\\$c'")
        }
    }

    private fun StringBuilder.appendCode(hex: String) {
        val code = hex.toIntOrNull(16)
        if (code == null || !Character.isValidCodePoint(code)) fail("escape inválido")
        appendCodePoint(code)
    }

    private fun take(count: Int): String {
        if (pos + count > text.length) fail("fim inesperado")
        return text.substring(pos, pos + count).also { pos += count }
    }

    private fun rawStringAhead(): Boolean {
        var i = pos + 1
        while (i < text.length && text[i] == '#') i++
        return i < text.length && text[i] == '"'
    }

    private fun rawString(): String {
        pos++
        val start = pos
        while (pos < text.length && text[pos] == '#') pos++
        val hashes = text.substring(start, pos)
        pos++
        val end = text.indexOf("\"$hashes", pos)
        if (end < 0) fail("texto sem fim")
        return text.substring(pos, end).also { pos = end + 1 + hashes.length }
    }

    private fun isIdentStart(c: Char) = c.isLetter() || c == '_'

    private fun ident(): String {
        val start = pos
        if (!isIdentStart(peek())) fail("esperava um nome")
        while (pos < text.length && (text[pos].isLetterOrDigit() || text[pos] == '_')) pos++
        return text.substring(start, pos)
    }

    private fun expect(c: Char) {
        skipBlank()
        if (peek() != c) fail("esperava '$c'")
        pos++
    }

    private fun peek(): Char = if (pos < text.length) text[pos] else fail("fim inesperado")

    private fun skipBlank() {
        while (pos < text.length) {
            when {
                text[pos].isWhitespace() -> pos++
                text.startsWith("//", pos) -> while (pos < text.length && text[pos] != '\n') pos++
                text.startsWith("/*", pos) -> blockComment()
                else -> return
            }
        }
    }

    private fun blockComment() {
        var open = 0
        do {
            when {
                text.startsWith("/*", pos) -> { open++; pos += 2 }
                text.startsWith("*/", pos) -> { open--; pos += 2 }
                pos >= text.length -> fail("comentário sem fim")
                else -> pos++
            }
        } while (open > 0)
    }

    private fun fail(message: String): Nothing = throw RonException("$message (posição $pos)")
}
