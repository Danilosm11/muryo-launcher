package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetOpsTest {
    private val a = AppKey("a", "a.Main", 0)
    private fun grid(i: Int) = SlotRef(Slots.GRID, i)
    private fun HomeSettings.clean() = MuryoSettings(home = this).sanitized().home

    @Test
    fun entraNoPrimeiroEspacoQueCabe() {
        val home = HomeSettings().put(grid(1), a)
        // 3 × 2 não cabe na primeira linha, por causa do app na coluna 1.
        assertEquals(HomeWidget(7, 4, 3, 2), home.addWidget(7, 3, 2)!!.widgets.single())
        assertEquals(2, home.addWidget(7, 2, 1)!!.widgets.single().at)
        // Largo demais para o que sobrou na página: vai para a seguinte.
        val busy = (0 until GRID_ROWS).fold(HomeSettings()) { h, row -> h.put(grid(row * GRID_COLUMNS), a) }
        assertEquals(PAGE_SLOTS, busy.addWidget(7, 4, 1)!!.widgets.single().at)
        assertEquals(2, busy.addWidget(7, 4, 1)!!.pages(emptySet()))
        val full = (0 until GRID_SLOTS).fold(HomeSettings()) { h, i -> h.put(grid(i), a) }
        assertNull(full.addWidget(7, 1, 1))
    }

    @Test
    fun appsNaoCaemEmbaixoDoWidget() {
        val home = HomeSettings().addWidget(7, 4, 2)!!
        assertEquals(8, home.firstFree(Slots.GRID, setOf(a)))
        val below = home.put(grid(8), a)
        assertEquals(below, below.move(grid(8), -4))
        assertEquals(below, below.drop(a, grid(8), grid(3), setOf(a)))
    }

    @Test
    fun moverFicaDentroDaPaginaENaoCobreNada() {
        val home = HomeSettings().addWidget(7, 2, 2)!!
        assertEquals(GRID_COLUMNS - 2, home.moveWidget(7, 3).widgets.single().at)
        assertEquals(PAGE_SLOTS - 2 - GRID_COLUMNS, home.moveWidget(7, PAGE_SLOTS - 1).widgets.single().at)
        // Um passo para o lado, por cima de si mesmo, vale.
        assertEquals(1, home.moveWidget(7, 1).widgets.single().at)
        val busy = home.put(grid(10), a)
        assertEquals(busy, busy.moveWidget(7, 9))
    }

    @Test
    fun mudarOTamanhoRespeitaOsVizinhos() {
        val home = HomeSettings().addWidget(7, 2, 1)!!.put(grid(3), a)
        assertEquals(3, home.resizeWidget(7, 1, 0).widgets.single().columns)
        assertEquals(3, home.resizeWidget(7, 1, 0).resizeWidget(7, 1, 0).widgets.single().columns)
        assertEquals(1, home.resizeWidget(7, 0, -1).widgets.single().rows)
        assertEquals(2, home.resizeWidget(7, 0, 1).widgets.single().rows)
        assertEquals(emptyList<HomeWidget>(), home.removeWidget(7).widgets)
    }

    @Test
    fun widgetsImpossiveisSaoLimpos() {
        val odd = HomeSettings(
            widgets = listOf(
                HomeWidget(1, 3, 2, 1), HomeWidget(2, -1, 1, 1), HomeWidget(3, Int.MAX_VALUE, 1, 1), HomeWidget(4, 0, 0, 1),
                HomeWidget(5, 0, 2, 2), HomeWidget(6, 5, 1, 1), HomeWidget(5, 10, 1, 1), HomeWidget(8, 0, Int.MAX_VALUE, Int.MAX_VALUE),
            ),
        ).clean()
        assertEquals(listOf(HomeWidget(5, 0, 2, 2)), odd.widgets)
        assertEquals(odd, odd.clean())
        assertEquals(emptyList<HomeWidget>(), MuryoSettings(home = odd).safe().home.widgets)
    }

    @Test
    fun tamanhoPedidoPeloWidget() {
        assertEquals(3, cellsFor(target = 3, minDp = 40, cellDp = 90f, max = 4))
        assertEquals(2, cellsFor(target = 0, minDp = 100, cellDp = 90f, max = 4))
        assertEquals(1, cellsFor(target = 0, minDp = 0, cellDp = 90f, max = 4))
        assertEquals(4, cellsFor(target = 9, minDp = 40, cellDp = 90f, max = 4))
    }
}
