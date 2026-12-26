package dev.muryo.launcher.settings

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PastasFirmesTest {
    private fun app(n: String, act: String = "M", user: Long = 0) = AppKey(n, act, user)
    private val a = app("a"); private val b = app("b"); private val c = app("c"); private val d = app("d")
    private fun dock(i: Int) = SlotRef(Slots.DOCK, i)
    private fun grid(i: Int) = SlotRef(Slots.GRID, i)

    @Test
    fun appDesinstaladoNaoTravaOLugarParaWidgets() {
        val home = HomeSettings().put(grid(0), app("fantasma"))
        assertEquals(0, home.addWidget(7, 1, 1, setOf(a))!!.widgets.single().at)
    }

    @Test
    fun telaComFantasmasAceitaWidget() {
        val home = HomeSettings(gridApps = List(GRID_SLOTS) { app("fantasma$it") })
        assertTrue(home.pages(setOf(a)) == 1 && home.addWidget(7, 2, 2, setOf(a)) != null)
    }

    @Test
    fun appQueTrocouDeActivityNaoRepeteAoTrocarDePasta() {
        val velha = a.copy(activity = "Velha")
        val home = HomeSettings(dockApps = listOf(folderKey("p"), folderKey("q")), folders = listOf(Folder("p", "", listOf(velha, b, c)), Folder("q", "", listOf(a, d))))
        // A pasta aberta da tela inicial entrega a chave guardada.
        val have = setOf(a, b, c, d)
        val q = home.dropOn(velha, null, "p", dock(1), true, have, "x").folder("q")!!
        assertEquals(q.apps.toString(), 2, q.apps.map { have.current(it) }.toSet().size)
        assertEquals(q.apps.toString(), 2, q.apps.size)
    }

    @Test
    fun appQueTrocouDeActivityNaoRepeteNaMesmaArea() {
        val velha = a.copy(activity = "Velha")
        val have = setOf(a, b, c, d)
        val home = HomeSettings(dockApps = listOf(folderKey("p"), a), folders = listOf(Folder("p", "", listOf(velha, b, c))))
        val novo = home.dropOn(velha, null, "p", dock(3), false, have, "x")
        assertEquals(1, novo.visible(Slots.DOCK).count { it != null && have.current(it) == a })
    }

    @Test
    fun tirarDaPastaPeloMenuNaoRepeteNoDock() {
        val home = HomeSettings(dockApps = listOf(folderKey("p"), a, null, null), folders = listOf(Folder("p", "", listOf(a, b, c))))
        val out = home.takeOutToHome("p", a, setOf(a, b, c))
        assertEquals(1, out.visible(Slots.DOCK).count { it == a })
    }

    @Test
    fun aleatorioNaGaveta() {
        for (seed in 0 until 3000) {
            val r = Random(seed)
            val apps = (0 until 8).map { app("x${it / 2}", user = (it % 2).toLong()) }
            var s = DrawerSettings()
            repeat(25) { step ->
                val before = s
                val have = apps.filter { r.nextInt(8) > 0 }.toSet()
                val key = have.random(r)
                val id = s.folders.randomOrNull(r)?.id
                when (r.nextInt(5)) {
                    0 -> { val o = have.random(r); s = s.join(key, o, have, "n$step")
                        if (o != key) assertTrue("$seed", s.folders.any { key in it.apps && o in it.apps }) }
                    1 -> if (id != null) { s = s.join(key, folderKey(id), have, "n$step"); assertTrue("$seed", key in s.folders.first { it.id == id }.apps) }
                    2 -> s = s.startFolder(key, have, "n$step")
                    3 -> if (id != null) { s = s.takeOut(id, key); assertTrue(s.folders.none { it.id == id && key in it.apps }) }
                    4 -> {
                        val listed = have.filter { r.nextInt(4) > 0 }.toSet()
                        val chosen = listed.filter { r.nextBoolean() }
                        val f = s.folders.firstOrNull { it.id == id }
                        s = s.fillFolder(id ?: "n$step", "nome", chosen, listed, have)
                        val now = s.folders.firstOrNull { it.id == (id ?: "n$step") }?.apps.orEmpty()
                        assertTrue("$seed", now.containsAll(chosen))
                        // Escondidos e desinstalados continuam.
                        assertTrue("$seed", now.containsAll(f?.apps.orEmpty().filter { it !in listed }))
                    }
                }
                val all = s.folders.flatMap { it.apps }
                assertEquals("$seed/$step $before -> $s", all.distinct(), all)
                assertTrue(s.folders.none { it.apps.isEmpty() })
                assertEquals(s, MuryoSettings(drawer = s).sanitized().drawer)
            }
        }
    }

    @Test
    fun aleatorioNaTelaComPerfis() {
        for (seed in 0 until 3000) {
            val r = Random(seed)
            val apps = (0 until 10).map { app("x${it / 2}", user = (it % 2).toLong()) }
            var h = HomeSettings(dockApps = apps.take(3))
            for (i in 3 until 10) h = h.put(grid(i), apps[i])
            val have = apps.toSet()
            repeat(25) { step ->
                val before = h
                val f = h.folders.randomOrNull(r)
                fun ref() = if (r.nextBoolean()) dock(r.nextInt(4)) else grid(r.nextInt(12))
                val from = ref()
                val key = h.visible(from.slots)[from.index]
                when (r.nextInt(4)) {
                    0, 1 -> if (key != null) h = h.dropOn(key, from, null, ref(), r.nextBoolean(), have, "n$step")
                    2 -> if (f != null) h = h.dropOn(f.apps.random(r), null, f.id, ref(), r.nextBoolean(), have, "n$step")
                    3 -> if (f != null) h = h.takeOutToHome(f.id, f.apps.random(r), have)
                }
                h = MuryoSettings(home = h).sanitized().home
                val all = (h.dockApps.orEmpty() + h.gridApps).filterNotNull().filter { it.folderId == null } + h.folders.flatMap { it.apps }
                assertEquals("$seed/$step\n$before\n$h", apps.map { it.toString() }.sorted(), all.map { it.toString() }.sorted())
            }
        }
    }

    @Test
    fun tirarDaPastaDaGavetaValeDepoisDeUmaAtualizacao() {
        val old = a.copy(activity = "Velha")
        val drawer = DrawerSettings(folders = listOf(Folder("p", "", listOf(old, b, c))))
        assertEquals(listOf(b, c), drawer.takeOut("p", a, setOf(a, b, c)).folders.single().apps)
        assertEquals(listOf(b, c), drawer.takeOut("p", old, setOf(a, b, c)).folders.single().apps)
    }

    @Test
    fun widgetLimpaSoOsFantasmasDebaixoDele() {
        val home = HomeSettings(gridApps = List(GRID_SLOTS) { app("fantasma$it") }).addWidget(7, 2, 1, setOf(a))!!
        assertEquals(listOf(null, null, app("fantasma2")), home.gridApps.take(3))
        assertEquals(home, MuryoSettings(home = home).sanitized().home)
    }

    @Test
    fun pastaComTudoDesinstaladoContaComoLugarLivre() {
        val home = HomeSettings(dockApps = listOf(folderKey("p"), b), folders = listOf(Folder("p", "", listOf(a, c))))
        assertEquals(0, home.firstFree(Slots.DOCK, setOf(b)))
        assertEquals(2, home.firstFree(Slots.DOCK, setOf(a, b)))
    }

    @Test
    fun esconderUmaEntradaNaoEscondeAOutraQuandoElaSai() {
        val main = app("p", "Principal"); val extra = app("p", "Extra")
        val both = MuryoSettings().hide(extra, setOf(main, extra))
        assertEquals(setOf(extra), setOf(main, extra).allCurrent(both.hiddenApps, both.hiddenAlone))
        assertEquals(emptySet<AppKey>(), setOf(main).allCurrent(both.hiddenApps, both.hiddenAlone))
        // Com uma entrada só, a atualização que troca a activity continua escondida.
        val one = MuryoSettings().hide(main, setOf(main))
        assertEquals(setOf(extra), setOf(extra).allCurrent(one.hiddenApps, one.hiddenAlone))
    }
}
