package dev.muryo.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnWidgetsTest {
    @Test
    fun cadaUmTemUmNumeroQueOAndroidNaoUsa() {
        val home = HomeSettings().addWidget(3, 1, 1)!!.addOwnWidget(OwnKind.CLOCK, WidgetLook.AERO)!!.addOwnWidget(OwnKind.HANDS, WidgetLook.NEON)!!
        assertEquals(listOf(3, -2, -3), home.widgets.map { it.id })
        assertEquals(listOf(null, OwnKind.CLOCK, OwnKind.HANDS), home.widgets.map { it.own?.kind })
        assertEquals(home, home.withoutBadWidgets())
        // Depois de tirar um, o número do outro continua só dele.
        val again = home.removeWidget(-2).addOwnWidget(OwnKind.DATE, WidgetLook.THEME)!!
        assertEquals(again.widgets.size, again.widgets.map { it.id }.toSet().size)
    }

    @Test
    fun semEspacoNaoEntra() {
        val full = HomeSettings(gridApps = List(GRID_SLOTS) { AppKey("a", "M", 0) })
        assertNull(full.addOwnWidget(OwnKind.DATE, WidgetLook.THEME))
    }

    @Test
    fun cronometroContaPausaEZera() {
        val home = HomeSettings().addOwnWidget(OwnKind.STOPWATCH, WidgetLook.THEME)!!
        fun HomeSettings.watch() = widgets.single().own!!.stopwatch
        val on = home.toggleStopwatch(-2, 1_000)
        assertEquals(4_000, on.watch().elapsed(5_000))
        val paused = on.toggleStopwatch(-2, 5_000)
        assertEquals(4_000, paused.watch().elapsed(90_000))
        assertEquals(4_500, paused.toggleStopwatch(-2, 100_000).watch().elapsed(100_500))
        assertEquals(Stopwatch(), on.resetStopwatch(-2).watch())
        // Relógio do celular atrasado no meio da contagem.
        assertEquals(0, on.watch().elapsed(10))
    }

    @Test
    fun trocaDeEstiloGuardaOTempo() {
        val home = HomeSettings().addOwnWidget(OwnKind.STOPWATCH, WidgetLook.THEME)!!.toggleStopwatch(-2, 1)
        val own = home.styleWidget(-2, WidgetLook.RETRO).widgets.single().own!!
        assertEquals(WidgetLook.RETRO to Stopwatch(1), own.look to own.stopwatch)
        val other = HomeSettings().addWidget(3, 1, 1)!!
        assertEquals(other, other.styleWidget(3, WidgetLook.NEON))
    }

    @Test
    fun tempoEscrito() {
        assertEquals("0:00,0", stopwatchText(0))
        assertEquals("1:23,4", stopwatchText(83_456))
        assertEquals("59:59,9", stopwatchText(3_599_999))
        assertEquals("1:02:03", stopwatchText(3_723_900))
    }
}
