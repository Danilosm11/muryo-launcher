package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class DrawerOpsTest {
    private fun app(name: String) = AppKey(name, "M", 0)
    private val a = app("a")
    private val b = app("b")
    private val c = app("c")
    private val d = app("d")
    private val everyone = setOf(a, b, c, d)
    private val pair = DrawerSettings().join(b, a, everyone, "p")

    @Test
    fun doisAppsFormamUmaPastaSemNome() = assertEquals(listOf(Folder("p", "", listOf(a, b))), pair.folders)

    @Test
    fun umAppFicaNumaPastaSo() {
        val three = pair.join(c, folderKey("p"), everyone, "x")
        assertEquals(listOf(a, b, c), three.folders.single().apps)
        assertEquals(three, three.join(c, folderKey("p"), everyone, "x"))
        val moved = three.join(c, d, everyone, "q")
        assertEquals(listOf(Folder("p", "", listOf(a, b)), Folder("q", "", listOf(d, c))), moved.folders)
        // A que fica com um app só se desfaz.
        assertEquals(listOf("q"), pair.join(d, c, everyone, "q").join(b, folderKey("q"), everyone, "x").folders.map { it.id })
    }

    @Test
    fun tirarRenomearEDesfazer() {
        val three = pair.join(c, folderKey("p"), everyone, "x").renameFolder("p", " Jogos ")
        assertEquals("Jogos", three.folders.single().name)
        assertEquals("", three.renameFolder("p", " ").folders.single().name)
        assertEquals(listOf(a, c), three.takeOut("p", b).folders.single().apps)
        assertEquals(emptyList<Folder>(), pair.takeOut("p", b).folders)
        assertEquals(emptyList<Folder>(), three.undoFolder("p").folders)
        assertEquals(listOf(d), pair.startFolder(d, everyone, "q").folders.last().apps)
    }

    @Test
    fun arquivoEstragadoNaoRepeteApps() {
        val bad = DrawerSettings(folders = listOf(Folder("p", "", listOf(a, a, folderKey("z"))), Folder("p", "", listOf(b)), Folder("q", "", listOf(a))))
        assertEquals(listOf(Folder("p", "", listOf(a))), MuryoSettings(drawer = bad).sanitized().drawer.folders)
    }

    @Test
    fun marcarVariosDeUmaVez() {
        val new = DrawerSettings().fillFolder("n", " Jogos ", listOf(a, b, c), everyone, everyone)
        assertEquals(listOf(Folder("n", "Jogos", listOf(a, b, c))), new.folders)
        // Desmarcar tira; marcar o que estava em outra pasta muda de lugar.
        assertEquals(listOf(a, d), new.fillFolder("n", "", listOf(a, d), everyone, everyone).folders.single().apps)
        val two = new.fillFolder("m", "", listOf(c, d), everyone, everyone)
        assertEquals(listOf(Folder("n", "Jogos", listOf(a, b)), Folder("m", "", listOf(c, d))), two.folders)
        assertEquals(listOf("m"), two.fillFolder("n", "", emptyList(), everyone, everyone).folders.map { it.id })
    }

    @Test
    fun appEscondidoContinuaNaPasta() {
        val after = pair.fillFolder("p", "", listOf(c), everyone - b, everyone)
        assertEquals(listOf(b, c), after.folders.single().apps)
    }
}
