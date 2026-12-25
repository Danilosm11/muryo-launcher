package dev.muryo.launcher.settings

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSequenciasTest {
    private val keys = (1..6).map { AppKey("p$it", "p$it.Main", 0) }

    @Test
    fun sequenciasAleatoriasNaoPerdemWidgetNemSobrepoem() {
        repeat(3000) { seed ->
            val r = Random(seed)
            var h = HomeSettings()
            val log = mutableListOf<String>()
            val ids = mutableSetOf<Int>()
            var next = 1
            fun ref() = Slots.entries[r.nextInt(3).let { if (it == 0) 2 else it }].let { SlotRef(it, r.nextInt(if (it == Slots.GRID) 45 else 4)) }
            repeat(80) { step ->
                val before = h
                val installed = keys.toSet()
                val key = keys.random(r)
                val op = r.nextInt(12)
                h = when (op) {
                    0 -> ref().let { if (it.slots == Slots.GRID && it.index in h.covered) h else h.put(it, key) }
                    1 -> h.dropOn(key, null, null, ref(), r.nextBoolean(), installed, "f$step")
                    2 -> ref().let { from -> h.visible(from.slots).getOrNull(from.index)?.let { h.dropOn(it, from, null, ref(), r.nextBoolean(), installed, "f$step") } ?: h }
                    3 -> h.folders.randomOrNull(r)?.let { f -> h.dropOn(f.apps.random(r), null, f.id, ref(), r.nextBoolean(), installed, "f$step") } ?: h
                    4 -> h.folders.randomOrNull(r)?.let { f -> h.takeOut(f.id, f.apps.random(r)) } ?: h
                    5 -> h.makeFolder(ref(), "f$step")
                    6 -> ref().let { from -> if (h.visible(from.slots).getOrNull(from.index) == null) h else h.move(from, listOf(-1, 1, -4, 4, -20, 20).random(r)) }
                    7 -> h.addWidget(next, 1 + r.nextInt(4), 1 + r.nextInt(5))?.also { ids += next++ } ?: h
                    8 -> ids.randomOrNull(r)?.let { h.moveWidget(it, r.nextInt(GRID_SLOTS)) } ?: h
                    9 -> ids.randomOrNull(r)?.let { h.resizeWidget(it, r.nextInt(-1, 2), r.nextInt(-1, 2)) } ?: h
                    10 -> ids.randomOrNull(r)?.let { if (r.nextInt(3) == 0) { ids -= it; h.removeWidget(it) } else h } ?: h
                    else -> h.put(ref(), null)
                }
                val clean = MuryoSettings(home = h).sanitized().home
                assertEquals("seed $seed passo $step op $op antes=$before depois=$h", ids, clean.widgets.map { it.id }.toSet())
                assertEquals("apps sob widget, seed $seed passo $step op $op", emptyList<Int>(), clean.covered.filter { clean.gridApps.getOrNull(it) != null })
                h = clean
            }
        }
    }

    @Test
    fun maisLargoFuncionaNoWidgetEncostadoNaDireita() {
        val home = HomeSettings().addWidget(7, 2, 1)!!.moveWidget(7, 2)
        // Há duas colunas vazias à esquerda, e o menu oferece "Mais largo".
        assertEquals(3, home.resizeWidget(7, 1, 0).widgets.single().columns)
    }
}
