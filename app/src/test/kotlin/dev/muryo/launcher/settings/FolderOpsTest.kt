package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderOpsTest {
    private fun app(name: String) = AppKey(name, "$name.Main", 0)
    private val a = app("a")
    private val b = app("b")
    private val c = app("c")
    private val everyone = setOf(a, b, c)
    private fun dock(i: Int) = SlotRef(Slots.DOCK, i)
    private fun grid(i: Int) = SlotRef(Slots.GRID, i)
    private val home = HomeSettings(dockApps = listOf(a, b, null, null))
    private val withFolder = home.dropOn(b, dock(1), null, dock(0), join = true, everyone, "p")

    @Test
    fun juntarDoisAppsCriaUmaPasta() {
        assertEquals(listOf(folderKey("p"), null, null, null), withFolder.visible(Slots.DOCK))
        assertEquals(listOf(a, b), withFolder.folder("p")!!.apps)
    }

    @Test
    fun soltarNaPastaEntraSemRepetir() {
        val more = withFolder.dropOn(c, null, null, dock(0), join = false, everyone, "x")
        assertEquals(listOf(a, b, c), more.folder("p")!!.apps)
        assertEquals(more, more.dropOn(c, null, null, dock(0), join = true, everyone, "x"))
        assertEquals(1, more.folders.size)
    }

    @Test
    fun semJuntarContinuaTrocando() {
        assertEquals(home.drop(a, dock(0), dock(1), everyone), home.dropOn(a, dock(0), null, dock(1), join = false, everyone, "x"))
    }

    @Test
    fun pastaEmCimaDeAppTrocaDeLugar() {
        val both = withFolder.put(grid(5), c)
        val moved = both.dropOn(folderKey("p"), dock(0), null, grid(5), join = true, everyone, "x")
        assertEquals(folderKey("p"), moved.visible(Slots.GRID)[5])
        assertEquals(c, moved.visible(Slots.DOCK)[0])
        assertEquals(listOf(a, b), moved.folder("p")!!.apps)
    }

    @Test
    fun tirarDaPastaDesfazQuandoSobraUm() {
        val out = withFolder.dropOn(b, null, "p", grid(3), join = false, everyone, "x")
        assertEquals(b, out.visible(Slots.GRID)[3])
        assertEquals(a, out.visible(Slots.DOCK)[0])
        assertEquals(emptyList<Folder>(), out.sanitized().folders)
        // De volta em cima da própria pasta: nada muda.
        assertEquals(withFolder, withFolder.dropOn(b, null, "p", dock(0), join = true, everyone, "x"))
    }

    @Test
    fun pastaDeUmAppPeloBotaoSomeQuandoFicaVazia() {
        val one = home.makeFolder(dock(0), "q")
        assertEquals(listOf(a), one.folder("q")!!.apps)
        assertNull(one.takeOut("q", a).visible(Slots.DOCK)[0])
        assertEquals("Jogos", one.renameFolder("q", " Jogos ").folder("q")!!.name)
    }

    @Test
    fun sobrasSaoLimpas() {
        fun HomeSettings.clean() = MuryoSettings(home = this).sanitized().home
        assertEquals(emptyList<Folder>(), withFolder.put(dock(0), null).clean().folders)
        assertNull(home.put(dock(0), folderKey("não existe")).clean().visible(Slots.DOCK)[0])
        assertEquals(withFolder.clean(), withFolder.clean().clean())
        assertTrue(withFolder.clean().folders.isNotEmpty())
        assertEquals(1, withFolder.firstFree(Slots.DOCK, everyone))
    }

    private fun HomeSettings.sanitized() = MuryoSettings(home = this).sanitized().home

    @Test
    fun paginasVaoAteAUltimaUsada() {
        assertEquals(1, HomeSettings().pages(setOf(a)))
        assertEquals(3, HomeSettings().put(grid(2 * PAGE_SLOTS), a).pages(setOf(a)))
        val full = (0 until PAGE_SLOTS).fold(HomeSettings()) { h, i -> h.put(grid(i), a) }
        assertEquals(PAGE_SLOTS, full.firstFree(Slots.GRID, everyone))
        assertEquals(GRID_PAGES, HomeSettings().put(grid(GRID_SLOTS - 1), a).pages(setOf(a)))
    }
}
