package dev.muryo.launcher.search

import dev.muryo.launcher.settings.AppKey
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** [spoken] é o nome lido pelo TalkBack, que diz também o perfil quando não é o pessoal. */
data class AppEntry(val key: AppKey, val label: String, val spoken: String = label)

private val marks = Regex("[\\p{M}\\p{Cf}]+")
private val spaces = Regex("[\\s\\p{Z}]+")
private val quotes = Regex("[\u2018\u2019\u02BC`´]")

/** Texto sem acentos nem marcas invisíveis, em minúsculas, com um espaço só entre as palavras. */
fun normalize(s: String): String =
    Normalizer.normalize(s.replace(quotes, "'"), Normalizer.Form.NFD).replace(marks, "").replace(spaces, " ")
        .lowercase(Locale.ROOT).replace('ı', 'i').trim()

fun sortApps(apps: List<AppEntry>): List<AppEntry> {
    val collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply { strength = Collator.PRIMARY }
    return apps.sortedWith(
        Comparator<AppEntry> { a, b -> collator.compare(a.label, b.label) }
            .thenBy { it.label }
            .thenBy { it.key.packageName }
            .thenBy { it.key.userSerial },
    )
}

fun sectionLetter(label: String): Char = letterOf(normalize(label))

private fun letterOf(normalized: String): Char =
    normalized.firstOrNull()?.takeIf { it in 'a'..'z' }?.uppercaseChar() ?: '#'

/** Com menos letras que isto, ignorar espaços e sinais acharia apps demais. */
private const val LOOSE = 3

/** Nenhum nome de app é maior: o resto de um texto colado só gastaria tempo. */
private const val LONGEST = 1_000

/** Tudo que a busca precisa é preparado aqui; [query] só percorre a memória. */
class SearchIndex(val sortedApps: List<AppEntry>) {
    val apps: List<AppKey> = sortedApps.map { it.key }

    private class Prepared(val app: AppEntry, val text: String) {
        val joined = text.filter(Char::isLetterOrDigit)
    }

    private val prepared = sortedApps.map { Prepared(it, normalize(it.label)) }

    /** A letra da lista alfabética em que cada app fica. */
    val letters: Map<AppKey, Char> = prepared.associate { it.app.key to letterOf(it.text) }

    fun query(text: String, lastOpened: Map<AppKey, Long>): List<AppEntry> {
        val wanted = normalize(text.take(LONGEST))
        if (text.isBlank()) return sortedApps
        // Só sinais invisíveis: é uma busca, mas não acha nada.
        if (wanted.isEmpty()) return emptyList()
        // Uma lista por tipo de encontro, do melhor para o pior.
        val ranked = List(4) { mutableListOf<AppEntry>() }
        val joined = wanted.filter(Char::isLetterOrDigit)
        val words = wanted.split(' ')
        for (item in prepared) {
            // Por último, "wifi" para "Wi-Fi" e "maps google" para "Google Maps".
            val at = rank(item.text, wanted) ?: 3.takeIf { (joined.length >= LOOSE && joined in item.joined) || (words.size > 1 && words.all { it in item.text }) }
            if (at != null) ranked[at] += item.app
        }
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
