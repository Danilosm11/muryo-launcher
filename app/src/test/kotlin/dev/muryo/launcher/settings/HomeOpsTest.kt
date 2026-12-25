package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeOpsTest {
    private fun key(name: String) = AppKey(name, "$name.Main", 0)
    private val keys = "abcdef".map { key(it.toString()) }

    @Test
    fun moverTrocaComOVizinho() {
        val home = HomeSettings(dockApps = keys.take(4))
        val moved = home.move(SlotRef(Slots.DOCK, 1), 1)
        assertEquals(listOf(keys[0], keys[2], keys[1], keys[3]), moved.dockApps)
        assertEquals(home, home.move(SlotRef(Slots.DOCK, 0), -1))
        assertEquals(home, home.move(SlotRef(Slots.DOCK, 3), 1))
    }

    @Test
    fun diminuirODockGuardaOsExcedentes() {
        val small = HomeSettings(dockCount = 4, dockApps = keys)
        assertEquals(keys.take(4), small.visible(Slots.DOCK))
        val edited = small.put(SlotRef(Slots.DOCK, 0), keys[1]).move(SlotRef(Slots.DOCK, 3), 1)
        assertEquals(listOf(keys[1]) + keys.drop(1), edited.copy(dockCount = 6).visible(Slots.DOCK))
    }

    @Test
    fun colocarCompletaAsPosicoesVazias() {
        val home = HomeSettings(dockApps = null).put(SlotRef(Slots.DOCK, 2), keys[0])
        assertEquals(listOf(null, null, keys[0], null), home.visible(Slots.DOCK))
        assertEquals(keys[0], home.put(SlotRef(Slots.ROW, 3), keys[0]).rowApps[3])
    }

    @Test
    fun primeiraPosicaoLivreContaAppAusente() {
        val home = HomeSettings(dockApps = keys.take(4))
        assertNull(home.firstFree(Slots.DOCK, keys.toSet()))
        assertEquals(2, home.firstFree(Slots.DOCK, keys.toSet() - keys[2]))
        assertEquals(0, home.firstFree(Slots.ROW, keys.toSet()))
    }
}
