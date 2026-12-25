package dev.muryo.launcher.search

import dev.muryo.launcher.settings.AppKey
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchIndexTest {
    private fun entry(label: String) = AppEntry(AppKey(label, "Main", 0), label)
    private fun index(vararg labels: String) = SearchIndex(sortApps(labels.map(::entry)))
    private fun SearchIndex.names(text: String, opened: Map<AppKey, Long> = emptyMap()) =
        query(text, opened).map { it.label }

    @Test
    fun ignoraAcento() {
        val apps = index("Câmera", "Relógio")
        assertEquals(listOf("Câmera"), apps.names("camera"))
        assertEquals(listOf("Câmera"), apps.names(" CÂM "))
    }

    @Test
    fun ordemPorTipoDeEncontro() {
        assertEquals(listOf("Mapas", "Google Maps", "Bitmap"), index("Bitmap", "Google Maps", "Mapas").names("map"))
    }

    @Test
    fun empateVaiParaOMaisRecente() {
        val apps = index("Mapa A", "Mapa B")
        val b = entry("Mapa B").key
        assertEquals(listOf("Mapa B", "Mapa A"), apps.names("mapa", mapOf(b to 10L)))
        assertEquals(listOf("Mapa A", "Mapa B"), apps.names("mapa"))
    }

    @Test
    fun vazioDevolveTudo() {
        val apps = index("B", "A")
        assertEquals(listOf("A", "B"), apps.names(""))
        assertEquals(listOf("A", "B"), apps.names("   "))
    }

    @Test
    fun textoEstranhoNaoQuebra() {
        val apps = index("Agenda")
        for (text in listOf("😀", "[a", "\\", "a".repeat(5000))) assertEquals(emptyList<String>(), apps.names(text))
    }

    @Test
    fun ordemEmPortugues() {
        assertEquals(
            listOf("agenda", "Água", "Ótimo", "Zoom"),
            sortApps(listOf("Zoom", "Água", "agenda", "Ótimo").map(::entry)).map { it.label },
        )
    }

    @Test
    fun letraDaSecao() {
        assertEquals('A', sectionLetter("Água"))
        assertEquals('Z', sectionLetter("zoom"))
        for (label in listOf("9GAG", "微信", "", " ")) assertEquals('#', sectionLetter(label))
    }
}
