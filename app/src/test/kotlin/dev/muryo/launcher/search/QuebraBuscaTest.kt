package dev.muryo.launcher.search

import dev.muryo.launcher.settings.AppKey
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuebraBuscaTest {
    private fun app(label: String, id: Int = 0) = AppEntry(AppKey("p$id.$label", "M", 0), label)
    private fun find(label: String, query: String) = SearchIndex(listOf(app(label))).query(query, emptyMap()).size == 1

    @Test
    fun outrosAlfabetos() {
        assertTrue(find("İstanbul", "istanbul"))
        assertTrue(find("مَرْحَبًا", "مرحبا"))
        assertTrue(find("한글", "한"))
        assertTrue(find("Fotos 😀", "😀"))
        assertTrue(find("❤️ Saúde", "❤"))
        assertTrue(find("ΟΔΟΣ", "οδος"))
    }

    @Test
    fun iSemPingo() = assertTrue(find("Işık", "isik"))

    @Test
    fun nomeComMarcaInvisivelDeDirecao() {
        assertEquals('W', sectionLetter("\u200EWhatsApp"))
    }

    @Test
    fun soSinaisNaoContamComoBuscaVazia() {
        // Só um acento combinante: a tela acha que há busca (não é vazio), mas o índice devolve tudo.
        assertEquals(0, SearchIndex(listOf(app("Zoom"))).query("\u0301", emptyMap()).size)
    }

    @Test
    fun aleatorioContraReferencia() {
        val r = Random(1)
        val alphabet = "aáAbcçC1 -.😀ıİ".codePoints().toArray()
        fun word(max: Int) = buildString { repeat(r.nextInt(max)) { appendCodePoint(alphabet[r.nextInt(alphabet.size)]) } }
        repeat(400) {
            val apps = sortApps(List(40) { app(word(9), it) })
            val used = apps.filter { r.nextBoolean() }.associate { it.key to r.nextLong(1, 99) }
            val index = SearchIndex(apps)
            repeat(20) {
                val q = word(4)
                val got = index.query(q, used)
                assertEquals(got.size, got.toSet().size)
                val n = normalize(q)
                // Os encontros sem contar espaços e sinais vêm depois de todos os exatos.
                val exact = got.takeWhile { normalize(it.label).contains(n) }
                assertEquals(apps.filter { normalize(it.label).contains(n) }.toSet(), exact.toSet())
                if (n.isNotEmpty()) {
                    val starts = got.map { normalize(it.label).startsWith(n) }
                    assertEquals(starts.sortedDescending(), starts)
                }
            }
        }
    }

    @Test
    fun tempoComDoisMilApps() {
        val r = Random(2)
        val apps = sortApps(List(2_000) { i -> app(List(3) { listOf("Câmera", "Banco", "Notas", "Mapas", "São", "Vídeo").random(r) }.joinToString(" ") + " $i", i) })
        val build = System.nanoTime()
        val index = SearchIndex(apps)
        println("QUEBRA índice de 2000: ${(System.nanoTime() - build) / 1000} us")
        val used = apps.associate { it.key to r.nextLong() }
        repeat(200) { index.query("a", used) }
        for (q in listOf("a", "câmera", "zzz", "a".repeat(100_000), "😀".repeat(1000), "")) {
            val times = List(50) { val t = System.nanoTime(); index.query(q, used); (System.nanoTime() - t) / 1000 }.sorted()
            println("QUEBRA busca '${q.take(8)}' (${q.length}) mediana ${times[25]} us, pior ${times.last()} us")
            assertTrue("$q", times[25] < 8_000)
        }
    }

    @Test
    fun letrasNaoSeRepetemComMarcaInvisivel() {
        val letters = sortApps(listOf(app("Waze"), app("\u200EWhatsApp"), app("Wish"))).map { sectionLetter(it.label) }
        assertEquals(listOf('W', 'W', 'W'), letters)
    }
}
