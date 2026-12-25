package dev.muryo.launcher.fonts

import java.io.IOException
import java.io.InputStream
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuebraFonteTest {
    @get:Rule val folder = TemporaryFolder()
    private val good = javaClass.getResource("/fontes-de-teste/DroidSansArmenian.ttf")!!.readBytes()

    @Test
    fun cortadaEmQualquerPontoERecusada() = runBlocking {
        val store = FontStore(folder.root)
        for (n in listOf(0, 1, 4, 11, 12, 13, 100, good.size / 2, good.size - 200)) assertNull("$n", store.import(good.copyOf(n).inputStream(), "x.ttf"))
        assertEquals("sobrou arquivo", 0, folder.root.list()!!.size)
    }

    @Test
    fun cabecalhoComDefeitosAleatorios() = runBlocking {
        val store = FontStore(folder.root)
        val r = Random(1)
        var ok = 0
        repeat(150) {
            val b = good.copyOf().also { b -> repeat(3) { b[r.nextInt(300)] = r.nextInt(256).toByte() } }
            store.import(b.inputStream(), "x.ttf")?.let { f -> ok++; store.family(f.id) }
        }
        println("QUEBRA fontes defeituosas aceitas: $ok/150")
        assertEquals("sobrou arquivo recusado", ok, folder.root.list()!!.size)
    }

    @Test
    fun outroAppFalhaNoMeioDaCopia() = runBlocking {
        fun broken(e: Exception) = object : InputStream() {
            var n = 0
            override fun read() = if (n++ < 100) 0 else throw e
            override fun read(b: ByteArray, off: Int, len: Int) = if (n++ == 0) 100 else throw e
        }
        val store = FontStore(folder.root)
        try { store.import(broken(IOException("x")), "x.ttf") } catch (_: IOException) {}
        assertEquals(0, folder.root.list()!!.size)
        // A tela de Configurações trata RuntimeException do outro app; aqui o arquivo parcial não pode ficar.
        try { store.import(broken(SecurityException("x")), "x.ttf") } catch (_: SecurityException) {}
        assertEquals("cópia parcial esquecida", 0, folder.root.list()!!.size)
    }
}
