package dev.muryo.launcher.safety

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.safe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SafeStartTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun start(crashed: Boolean) = SafeStart(context) { crashed }

    @Test
    fun duasFalhasSeguidasAtivam() {
        var record = nextStart(StartRecord(), lastExitWasCrash = true)
        assertEquals(StartRecord(healthy = false, failures = 0), record)
        record = nextStart(record, lastExitWasCrash = true)
        assertEquals(1, record.failures)
        assertEquals(2, nextStart(record, lastExitWasCrash = true).failures)

        assertFalse(start(crashed = false).safeMode.value)
        assertFalse(start(crashed = true).safeMode.value)
        assertTrue(start(crashed = true).safeMode.value)
    }

    @Test
    fun fechadoPeloSistemaNaoConta() {
        assertEquals(0, nextStart(StartRecord(healthy = false, failures = 1), lastExitWasCrash = false).failures)
    }

    @Test
    fun aberturaSaudavelZera() {
        start(crashed = false)
        start(crashed = true).markHealthy()
        // Uma falha depois de dez segundos de uso não é uma falha ao abrir.
        assertFalse(start(crashed = true).safeMode.value)
        assertFalse(start(crashed = true).safeMode.value)
        assertTrue(start(crashed = true).safeMode.value)
    }

    @Test
    fun sairDoModoSeguroRecomecaAConta() {
        repeat(2) { start(crashed = true) }
        val safe = start(crashed = true)
        assertTrue(safe.safeMode.value)
        safe.leave()
        assertFalse(safe.safeMode.value)
        assertFalse(start(crashed = true).safeMode.value)
        assertTrue(start(crashed = true).safeMode.value)
    }

    @Test
    fun modoSeguroMantemODockENadaMais() {
        val dock = listOf(AppKey("a", "a.Main", 0), null)
        val mine = MuryoSettings(
            home = HomeSettings(dockApps = dock, dockCount = 6), iconPack = "p", launcherFontId = "f",
            animation = AnimationSpeed.OFF,
        )
        val before = mine.copy()
        assertEquals(MuryoSettings(home = HomeSettings(dockApps = dock)), mine.safe())
        assertEquals(before, mine)
    }

    @Test
    fun modoSeguroSoSaiQuandoAPessoaPede() {
        repeat(2) { start(crashed = true) }
        start(crashed = true).markHealthy()
        // Dez segundos sem falhar não consertam a opção que derrubava o launcher.
        val later = start(crashed = false)
        assertTrue(later.safeMode.value)
        later.leave()
        assertFalse(start(crashed = false).safeMode.value)
    }

    @Test
    fun falhasSeguidasNoHistoricoTambemAtivam() {
        // Com o armazenamento cheio a contagem não é gravada; o histórico do Android continua valendo.
        assertTrue(crashLoop(listOf(Exit(true, 100_000), Exit(true, 70_000)), now = 101_000))
        assertFalse("falha antiga", crashLoop(listOf(Exit(true, 100_000), Exit(true, 70_000)), now = 900_000))
        assertFalse("espaçadas", crashLoop(listOf(Exit(true, 900_000), Exit(true, 70_000)), now = 901_000))
        assertFalse("fechado pelo sistema", crashLoop(listOf(Exit(false, 100_000), Exit(true, 70_000)), now = 101_000))
        assertFalse(crashLoop(listOf(Exit(true, 100_000)), now = 101_000))
    }
}
