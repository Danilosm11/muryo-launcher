package dev.muryo.launcher.icons

import java.io.IOException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

/** Chaves no formato "pacote/activity". */
data class AppFilter(
    val icons: Map<String, String>,
    /** Prefixo do ícone; o dia do mês completa o nome. */
    val calendars: Map<String, String>,
)

fun parseAppFilter(xml: XmlPullParser): AppFilter {
    val icons = HashMap<String, String>()
    val calendars = HashMap<String, String>()
    try {
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            val (target, attribute) = when (xml.name) {
                "item" -> icons to "drawable"
                "calendar" -> calendars to "prefix"
                else -> continue
            }
            val component = xml.getAttributeValue(null, "component")?.let(::componentKey) ?: continue
            val value = xml.getAttributeValue(null, attribute)?.takeIf { it.isNotBlank() } ?: continue
            target.putIfAbsent(component, value)
        }
    } catch (_: XmlPullParserException) {
        // Pack com defeito: aproveita o que já foi lido.
    } catch (_: IOException) {
    }
    return AppFilter(icons, calendars)
}

private fun componentKey(raw: String): String? {
    if (!raw.startsWith("ComponentInfo{") || !raw.endsWith("}")) return null
    val inside = raw.substring("ComponentInfo{".length, raw.length - 1)
    val packageName = inside.substringBefore('/', "").trim()
    val activity = inside.substringAfter('/', "").trim()
    if (packageName.isEmpty() || activity.isEmpty()) return null
    return "$packageName/${if (activity.startsWith('.')) packageName + activity else activity}"
}
