package dev.muryo.launcher.theme

private val HEX = Regex("#?([0-9a-fA-F]{3}|[0-9a-fA-F]{6})")

/** Aceita `#RGB` e `#RRGGBB`, com ou sem `#`. O resultado é sempre opaco. */
fun parseHex(s: String): Int? {
    val digits = HEX.matchEntire(s.trim())?.groupValues?.get(1) ?: return null
    val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
    return full.toInt(16) or 0xFF000000.toInt()
}

fun toHex(argb: Int): String = "#%06X".format(argb and 0xFFFFFF)
