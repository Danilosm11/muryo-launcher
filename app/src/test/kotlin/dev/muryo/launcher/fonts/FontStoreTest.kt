package dev.muryo.launcher.fonts

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val dir by lazy { File(folder.root, "fonts") }
    private val store by lazy { FontStore(dir) }
    private val ttf = resource("DroidSansArmenian.ttf")
    private val otf = resource("Cantarell-Regular.otf")

    private fun resource(name: String) = javaClass.getResourceAsStream("/fontes-de-teste/$name")!!.use { it.readBytes() }

    private fun files() = dir.list().orEmpty().toList()

    @Test
    fun importaTtfEOtf() = runTest {
        for ((name, bytes) in listOf("Armênia.ttf" to ttf, "Cantarell.otf" to otf)) {
            val original = folder.newFile(name).apply { writeBytes(bytes) }
            val font = original.inputStream().use { store.import(it, name) }!!
            assertEquals(name.substringBefore('.'), font.name)
            original.delete()
            // Um FontStore novo lê do disco, sem nada em memória.
            assertNotNull(FontStore(dir).family(font.id))
        }
        assertEquals(2, files().size)
    }

    @Test
    fun recusaOutrosArquivos() = runTest {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(200)
        val collection = "ttcf".toByteArray() + ttf.drop(4)
        val cut = ttf.copyOf(ttf.size / 2)
        val header = ttf.copyOf(8)
        for (bytes in listOf(ByteArray(0), png, collection, cut, header)) {
            assertNull(store.import(ByteArrayInputStream(bytes), "x.ttf"))
        }
        assertNull(store.import(Endless(ttf), "grande.ttf"))
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun leituraInterrompidaNaoDeixaArquivo() = runTest {
        val broken = object : InputStream() {
            private var left = 100
            override fun read() = if (left-- > 0) 0 else throw IOException("cabo solto")
        }
        // Falha de leitura não é "fonte inválida": quem chama mostra outro aviso.
        assertTrue(runCatching { store.import(broken, "x.ttf") }.exceptionOrNull() is IOException)
        assertEquals(emptyList<String>(), files())
    }

    @Test
    fun fonteSumidaUsaADoSistema() = runTest {
        assertNull(store.family("inexistente"))
        assertNull(store.family("../opcoes.json"))
    }

    @Test
    fun fonteEstragadaUsaADoSistema() = runTest {
        val font = store.import(ByteArrayInputStream(ttf), "a.ttf")!!
        File(dir, font.id).writeBytes(ByteArray(8))
        assertNull(FontStore(dir).family(font.id))
    }

    @Test
    fun apagarRemoveOArquivo() = runTest {
        val font = store.import(ByteArrayInputStream(ttf), "a.ttf")!!
        assertNotNull(store.family(font.id))
        store.delete(font.id)
        assertNull(store.family(font.id))
        assertEquals(emptyList<String>(), files())
    }

    /** Começa como uma fonte de verdade e nunca acaba. */
    private class Endless(private val start: ByteArray) : InputStream() {
        private var at = 0
        override fun read() = if (at < start.size) start[at++].toInt() and 0xFF else 0
    }

    @Test
    fun limpaArquivosForaDaLista() = runTest {
        val kept = store.import(ByteArrayInputStream(ttf), "a.ttf")!!
        val lost = store.import(ByteArrayInputStream(ttf), "b.ttf")!!
        store.keepOnly(setOf(kept.id), before = 0)
        assertEquals("os novos ainda podem estar sendo importados", 2, files().size)
        store.keepOnly(setOf(kept.id), before = Long.MAX_VALUE)
        assertEquals(listOf(kept.id), files())
        assertNull(store.family(lost.id))
    }

    @Test
    fun dizQuaisFontesPerderamOArquivo() = runTest {
        val kept = store.import(ByteArrayInputStream(ttf), "a.ttf")!!
        assertEquals(setOf("sumiu"), store.missing(setOf(kept.id, "sumiu")))
    }
}
