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

    @Test
    fun appQueTrocaDeActivityContinuaNoLugar() {
        val old = AppKey("a", "a.Antiga", 0)
        val new = AppKey("a", "a.Nova", 0)
        assertEquals(new, setOf(new, AppKey("a", "a.Nova", 10)).current(old))
        assertEquals(old, setOf(old, new).current(old))
        assertNull("duas entradas: não dá para saber qual", setOf(new, AppKey("a", "a.Outra", 0)).current(old))
        assertNull(setOf(AppKey("b", "b.Main", 0)).current(old))
        val home = HomeSettings(dockApps = List(4) { old })
        assertNull("o lugar está ocupado", home.firstFree(Slots.DOCK, setOf(new)))
    }

    @Test
    fun adicionarAvisaEmVezDeRepetir() {
        val a = AppKey("a", "a.Main", 0)
        val b = AppKey("b", "b.Main", 0)
        val installed = setOf(a, b)
        val home = HomeSettings(dockApps = listOf(a, null, null, null))
        assertEquals(AddPlace.Already, home.placeFor(Slots.DOCK, a, installed))
        assertEquals(AddPlace.At(1), home.placeFor(Slots.DOCK, b, installed))
        assertEquals(AddPlace.Full, HomeSettings(dockApps = List(4) { b }).placeFor(Slots.DOCK, a, installed))
        assertEquals(AddPlace.Already, HomeSettings(dockApps = listOf(AppKey("a", "a.Antiga", 0))).placeFor(Slots.DOCK, a, installed))
    }

    private fun app(name: String) = AppKey(name, "$name.Main", 0)
    private val everyone = listOf("a", "b", "c", "d", "e", "f").map(::app).toSet()

    @Test
    fun soltarNumLugarVazioMove() {
        val home = HomeSettings(dockApps = listOf(app("a"), app("b"), null, null))
        val moved = home.drop(app("a"), SlotRef(Slots.DOCK, 0), SlotRef(Slots.GRID, 7), everyone)
        assertEquals(listOf(null, app("b"), null, null), moved.visible(Slots.DOCK))
        assertEquals(app("a"), moved.visible(Slots.GRID)[7])
        assertEquals(home, home.drop(app("a"), SlotRef(Slots.DOCK, 0), SlotRef(Slots.DOCK, 0), everyone))
    }

    @Test
    fun soltarSobreOutroAppTrocaOsDois() {
        val home = HomeSettings(dockApps = listOf(app("a"), app("b"), null, null))
        val swapped = home.drop(app("a"), SlotRef(Slots.DOCK, 0), SlotRef(Slots.DOCK, 1), everyone)
        assertEquals(listOf(app("b"), app("a"), null, null), swapped.visible(Slots.DOCK))
    }

    @Test
    fun soltarDaGavetaEmpurraQuemEstavaLa() {
        val home = HomeSettings(dockApps = listOf(app("a"), app("b"), null, null))
        assertEquals(
            listOf(app("c"), app("b"), app("a"), null),
            home.drop(app("c"), null, SlotRef(Slots.DOCK, 0), everyone).visible(Slots.DOCK),
        )
        // Sem lugar para empurrar, substitui.
        val full = HomeSettings(dockApps = listOf("a", "b", "c", "d").map(::app))
        assertEquals(
            listOf("e", "b", "c", "d").map(::app),
            full.drop(app("e"), null, SlotRef(Slots.DOCK, 0), everyone).visible(Slots.DOCK),
        )
        // Já estava no dock: só muda de lugar.
        assertEquals(
            listOf(app("b"), app("a"), null, null),
            home.drop(app("b"), null, SlotRef(Slots.DOCK, 0), everyone).visible(Slots.DOCK),
        )
    }

    @Test
    fun appDesinstaladoNaoEEmpurrado() {
        val home = HomeSettings(dockApps = listOf(app("sumiu"), null, null, null))
        assertEquals(
            listOf(app("a"), null, null, null),
            home.drop(app("a"), null, SlotRef(Slots.DOCK, 0), everyone).visible(Slots.DOCK),
        )
    }
}
