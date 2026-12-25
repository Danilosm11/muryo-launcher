package dev.muryo.launcher.settings

import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.async
import org.junit.Assert.assertFalse
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private fun <T> withStore(file: File, block: suspend CoroutineScope.(SettingsStore) -> T): T = runBlocking {
        val job = Job()
        try {
            block(SettingsStore(file, CoroutineScope(Dispatchers.IO + job)))
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun gravaELeDeNovo() {
        val file = File(folder.root, "opcoes.json")
        withStore(file) { store -> store.update { it.copy(tintIcons = true, iconPack = "com.pack") } }
        assertEquals(
            MuryoSettings(tintIcons = true, iconPack = "com.pack"),
            withStore(file) { it.settings.first() },
        )
    }

    @Test
    fun gravaValoresCorrigidos() {
        val file = File(folder.root, "opcoes.json")
        val saved = withStore(file) { store ->
            store.update { it.copy(textScale = 9f) }
            store.settings.first()
        }
        assertEquals(1.4f, saved.textScale)
    }

    @Test
    fun arquivoCorrompidoVoltaAoPadrao() {
        val file = folder.newFile("opcoes.json").apply { writeText("{{{") }
        assertEquals(MuryoSettings(), withStore(file) { it.settings.first() })
    }

    @Test
    fun campoDesconhecidoEhIgnorado() {
        val file = folder.newFile("opcoes.json").apply { writeText("""{"futuro":1}""") }
        assertEquals(MuryoSettings(), withStore(file) { it.settings.first() })
    }

    @Test
    fun falhaAoGravarNaoDerruba() {
        // Uma pasta no lugar do arquivo temporário faz a gravação falhar, como o armazenamento cheio.
        val file = File(folder.newFile("nao-e-pasta"), "opcoes.json")
        assertFalse(withStore(file) { store -> store.update { it.copy(tintIcons = true) } })
    }

    @Test
    fun falhaAoLerMostraOPadraoEContinuaTentando() {
        val path = File(folder.root, "opcoes.json").apply { mkdir() }
        withStore(path) { store ->
            withTimeout(10_000) {
                assertEquals(MuryoSettings(), store.settings.first())
                val later = async { store.settings.first { it.tintIcons } }
                path.delete()
                store.update { it.copy(tintIcons = true) }
                assertEquals(true, later.await().tintIcons)
            }
        }
    }
}
