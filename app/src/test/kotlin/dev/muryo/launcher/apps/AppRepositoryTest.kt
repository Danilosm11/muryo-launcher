package dev.muryo.launcher.apps

import android.content.ActivityNotFoundException
import android.os.Bundle
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val OWN = "dev.muryo.launcher"

@RunWith(RobolectricTestRunner::class)
class AppRepositoryTest {
    @get:Rule val folder = TemporaryFolder()

    private fun app(pkg: String, label: String, user: Long = 0) = AppEntry(AppKey(pkg, "$pkg.Main", user), label)

    private class FakeSource(@Volatile var list: List<AppEntry>) : AppSource {
        var failure: RuntimeException? = null
        var roles = emptyMap<DockRole, String>()
        private var listener: (String) -> Unit = {}
        @Volatile var failedReads = 0
        override fun installed(): List<AppEntry> {
            if (failedReads-- > 0) throw IllegalStateException("sistema ocupado")
            return list
        }
        override fun listen(onChange: (String) -> Unit) { listener = onChange }
        override fun start(key: AppKey, options: Bundle?) { failure?.let { throw it } }
        override fun showInfo(key: AppKey) = Unit
        override fun uninstall(key: AppKey) = Unit
        override fun defaultPackage(role: DockRole) = roles[role]
        fun change(newList: List<AppEntry>, pkg: String) { list = newList; listener(pkg) }
    }

    private fun test(source: FakeSource, block: suspend (AppRepository, UsageStore) -> Unit) = runBlocking {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        try {
            val usage = UsageStore(File(folder.root, "uso.json"), scope)
            withTimeout(10_000) { block(AppRepository(source, OWN, usage, scope), usage) }
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun AppRepository.waitFor(vararg labels: String) =
        apps.first { list -> list?.map { it.label } == labels.toList() }

    @Test
    fun listaOrdenadaSemOProprioMuryo() =
        test(FakeSource(listOf(app("z", "Zoom"), app(OWN, "Muryo Launcher"), app("a", "Água")))) { repo, _ ->
            repo.waitFor("Água", "Zoom")
        }

    @Test
    fun instalarERemoverAtualizaALista() {
        val source = FakeSource(listOf(app("a", "A")))
        test(source) { repo, _ ->
            repo.waitFor("A")
            source.change(listOf(app("a", "A"), app("b", "B")), "b")
            repo.waitFor("A", "B")
            source.change(listOf(app("b", "B")), "a")
            repo.waitFor("B")
        }
    }

    @Test
    fun abrirMarcaUso() = test(FakeSource(listOf(app("a", "A")))) { repo, usage ->
        val key = app("a", "A").key
        assertTrue(repo.open(key, null))
        assertTrue(usage.lastOpened.first { it.isNotEmpty() }.getValue(key) > 0)
    }

    @Test
    fun appQueFalhaDevolveFalse() {
        val source = FakeSource(emptyList())
        test(source) { repo, usage ->
            for (e in listOf(SecurityException(), ActivityNotFoundException(), IllegalStateException())) {
                source.failure = e
                assertFalse(repo.open(app("a", "A").key, null))
            }
            assertEquals(emptyMap<AppKey, Long>(), usage.lastOpened.first())
        }
    }

    @Test
    fun dockPadraoComAppFaltando() {
        val phone = app("tel", "Telefone")
        val source = FakeSource(listOf(app("tel", "Telefone", user = 10), phone, app("web", "Navegador"), app("cam", "Câmera")))
        source.roles = mapOf(
            DockRole.PHONE to "tel", DockRole.BROWSER to "web", DockRole.CAMERA to "cam", DockRole.GALLERY to "sumiu",
        )
        test(source) { repo, _ ->
            assertEquals(listOf(phone.key, app("web", "").key, app("cam", "").key, null), repo.defaultDock())
        }
    }

    @Test
    fun primeiraLeituraQueFalhaETentadaDeNovo() {
        val source = FakeSource(listOf(app("a", "A")))
        source.failedReads = 1
        test(source) { repo, _ -> repo.waitFor("A") }
    }
}
