package dev.muryo.launcher.search

import dev.muryo.launcher.settings.AppKey
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** [spoken] é o nome lido pelo TalkBack, que diz também o perfil quando não é o pessoal. */
data class AppEntry(val key: AppKey, val label: String, val spoken: String = label)

private val marks = Regex("[\\p{M}\\p{Cf}]+")

/** Texto sem acentos nem marcas invisíveis, em minúsculas e sem espaços nas pontas. */
fun normalize(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "").lowercase(Locale.ROOT).replace('ı', 'i').trim()

fun sortApps(apps: List<AppEntry>): List<AppEntry> {
    val collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply { strength = Collator.PRIMARY }
    return apps.sortedWith(
        Comparator<AppEntry> { a, b -> collator.compare(a.label, b.label) }
            .thenBy { it.label }
            .thenBy { it.key.packageName }
            .thenBy { it.key.userSerial },
    )
}

fun sectionLetter(label: String): Char =
    normalize(label).firstOrNull()?.takeIf { it in 'a'..'z' }?.uppercaseChar() ?: '#'

/** Tudo que a busca precisa é preparado aqui; [query] só percorre a memória. */
class SearchIndex(private val sortedApps: List<AppEntry>) {
    val apps: List<AppKey> = sortedApps.map { it.key }

    private class Prepared(val app: AppEntry, val text: String)

    private val prepared = sortedApps.map { Prepared(it, normalize(it.label)) }

    fun query(text: String, lastOpened: Map<AppKey, Long>): List<AppEntry> {
        val wanted = normalize(text)
        if (text.isBlank()) return sortedApps
        // Só sinais invisíveis: é uma busca, mas não acha nada.
        if (wanted.isEmpty()) return emptyList()
        // Uma lista por tipo de encontro, do melhor para o pior.
        val ranked = List(3) { mutableListOf<AppEntry>() }
        for (item in prepared) rank(item.text, wanted)?.let { ranked[it] += item.app }
        return ranked.flatMap { group -> group.sortedByDescending { lastOpened[it.key] ?: 0L } }
    }

    private fun rank(label: String, wanted: String): Int? {
        var at = label.indexOf(wanted)
        if (at < 0) return null
        if (at == 0) return 0
        while (at > 0) {
            if (!label[at - 1].isLetterOrDigit()) return 1
            at = label.indexOf(wanted, at + 1)
        }
        return 2
    }
}
