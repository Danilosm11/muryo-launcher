package dev.muryo.launcher.theme

import dev.muryo.launcher.settings.BORDER_WIDTH_RANGE
import dev.muryo.launcher.settings.Borders
import dev.muryo.launcher.settings.CORNER_RANGE
import dev.muryo.launcher.settings.Finish
import dev.muryo.launcher.settings.MuryoTheme
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.settings.ThemeOrigin
import java.util.UUID
import kotlin.math.roundToInt

const val MAX_THEME_BYTES = 1_000_000

private const val MAX_NAME = 60

/** O contraste que o WCAG pede para o que não é texto corrido. */
private const val VISIBLE = 3.0

sealed interface ImportResult {
    data class Ok(val theme: MuryoTheme) : ImportResult
    data object Invalid : ImportResult
}

fun importCosmicTheme(bytes: ByteArray, fileName: String): ImportResult {
    if (bytes.size > MAX_THEME_BYTES) return ImportResult.Invalid
    val root = try {
        parseRon(bytes.decodeToString())
    } catch (_: RonException) {
        return ImportResult.Invalid
    }
    return convert(root, fileName)?.let { ImportResult.Ok(it) } ?: ImportResult.Invalid
}

private fun convert(root: Ron, fileName: String): MuryoTheme? {
    val fields = (root as? Ron.Struct)?.fields ?: return null
    val palette = (fields["palette"]?.unwrapped() as? Ron.Struct)?.fields ?: return null

    /** O campo do tema ou, na falta dele, a primeira cor encontrada na paleta. */
    fun color(field: String, vararg fallback: String): Rgba? =
        fields[field]?.toColor() ?: fallback.firstNotNullOfOrNull { palette[it]?.toColor() }

    val background = color("bg_color", "gray_1")?.copy(a = 1.0)?.over(0) ?: return null
    fun opaque(field: String, vararg fallback: String) = color(field, *fallback)?.over(background)

    val surface = opaque("primary_container_bg", "gray_2") ?: return null
    val text = opaque("text_tint", "neutral_10") ?: return null
    val accent = opaque("accent", "accent_blue", "blue") ?: return null
    // Só muda uma cor que quase some no fundo do próprio tema.
    fun visible(color: Int): Int {
        val behind = listOf(background, surface)
        return if (behind.all { contrast(color, it) >= VISIBLE }) color else readableText(color, behind)
    }
    val colors = ThemeColors(
        background = background,
        surface = surface,
        surface2 = opaque("secondary_container_bg", "neutral_3") ?: return null,
        text = readableText(text, listOf(background, surface)),
        accent = visible(accent),
        border = opaque("window_hint") ?: accent,
        alert = visible(opaque("destructive", "accent_red", "red") ?: return null),
    )

    val default = Borders()
    val radii = (fields["corner_radii"] as? Ron.Struct)?.fields?.get("radius_m") as? Ron.Tuple
    val borders = Borders(
        cornerDp = (radii?.items?.firstOrNull().toNumber() ?: default.cornerDp).coerceIn(CORNER_RANGE),
        widthDp = (fields["active_hint"].toNumber() ?: default.widthDp).coerceIn(BORDER_WIDTH_RANGE),
    )

    // Campo só do Muryo, que o COSMIC ignora: `muryo: (glass: 0.5, gloss: 0.9)`.
    val extra = (fields["muryo"]?.unwrapped() as? Ron.Struct)?.fields.orEmpty()
    fun part(field: String) = (extra[field].toNumber()?.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 1f)

    val name = (palette["name"] as? Ron.Str)?.value?.trim().orEmpty()
        .ifEmpty { fileName.substringBeforeLast('.').trim() }
        .ifEmpty { "Tema" }
    return MuryoTheme(UUID.randomUUID().toString(), name.take(MAX_NAME).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }, colors, borders, ThemeOrigin.IMPORTED, Finish(part("glass"), part("gloss")))
}

private data class Rgba(val r: Double, val g: Double, val b: Double, val a: Double) {
    /** Mistura sobre um fundo opaco. */
    fun over(background: Int): Int {
        fun mix(top: Double, bottom: Int) = (top * 255 * a + bottom * (1 - a)).roundToInt().coerceIn(0, 255)
        return 0xFF000000.toInt() or
            (mix(r, red(background)) shl 16) or (mix(g, green(background)) shl 8) or mix(b, blue(background))
    }
}

/** Tira os invólucros de um item só: `Some(x)`, `Dark(x)`, `(x)`. */
private tailrec fun Ron.unwrapped(): Ron =
    if (this is Ron.Tuple && items.size == 1) items[0].unwrapped() else this

private fun Ron?.toNumber(): Float? = (this?.unwrapped() as? Ron.Num)?.value?.toFloat()

private fun Ron.toColor(): Rgba? = when (val value = unwrapped()) {
    is Ron.Struct -> {
        fun channel(name: String) = (value.fields[name] as? Ron.Num)?.value?.coerceIn(0.0, 1.0)
        val r = channel("red")
        val g = channel("green")
        val b = channel("blue")
        if (r == null || g == null || b == null) null else Rgba(r, g, b, channel("alpha") ?: 1.0)
    }
    // Versões novas do COSMIC gravam "#RRGGBBAA".
    is Ron.Str -> value.value.removePrefix("#").takeIf { it.length == 6 || it.length == 8 }
        ?.chunked(2)?.map { it.toIntOrNull(16) ?: return null }
        ?.let { Rgba(it[0] / 255.0, it[1] / 255.0, it[2] / 255.0, (it.getOrNull(3) ?: 255) / 255.0) }
    else -> null
}
