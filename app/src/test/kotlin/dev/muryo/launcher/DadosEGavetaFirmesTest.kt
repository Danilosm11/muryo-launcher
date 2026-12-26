package dev.muryo.launcher

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.apps.SystemAppSource
import dev.muryo.launcher.fonts.FontStore
import dev.muryo.launcher.icons.*
import dev.muryo.launcher.search.*
import dev.muryo.launcher.settings.*
import dev.muryo.launcher.ui.*
import java.io.*
import java.util.zip.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w384dp-h832dp-450dpi")
class DadosEGavetaFirmesTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val folder = TemporaryFolder()
    private val fonts by lazy { FontStore(File(folder.root, "f")) }
    private fun app(l: String, a: String = "M") = AppEntry(AppKey("p.$l", a, 0), l)
    private fun zip(vararg e: Pair<String, ByteArray>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> e.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b) } } }.toByteArray()
    private fun ler(json: String) = runBlocking { readSettings(zip("muryo.json" to json.toByteArray()).inputStream(), fonts) }

    private val laco = """{"home":{"dockApps":[{"packageName":"muryo:pasta","activity":"x","userSerial":0}],"folders":[{"id":"x","name":"","apps":[{"packageName":"muryo:pasta","activity":"x","userSerial":0}]}]}}"""

    @Test fun pastaDentroDelaMesmaNaoDerruba() {
        val s = ler(laco)!!
        rule.setContent { MuryoTheme(s, null, null) { HomeScreen(s, emptyMap(), {}) } }
        rule.waitForIdle()
    }
    @Test fun pastaDentroDelaMesmaNaoDerrubaOModoSeguro() {
        val s = ler(laco)!!.safe()
        rule.setContent { MuryoTheme(s, null, null) { HomeScreen(s, emptyMap(), {}, gridAvailable = false) } }
        rule.waitForIdle()
    }

    private val futuro = """{"iconPack":"p","home":{"dockCount":6},"themes":[{"id":"t","name":"T","colors":{"background":1,"surface":2,"surface2":3,"text":4,"accent":5,"border":6,"alert":7},"borders":{},"origin":"DA_LOJA"}]}"""
    @Test fun temaDeOrigemNovaNaoImpedeImportar() = assertNotNull(ler(futuro))
    @Test fun temaDeOrigemNovaNaoApagaAsOpcoes() = runBlocking {
        val f = File(folder.root, "o.json").apply { writeText(futuro) }
        val job = Job()
        val s = SettingsStore(f, CoroutineScope(Dispatchers.IO + job)).settings.first(); job.cancelAndJoin()
        assertEquals("p", s.iconPack)
    }
    @Test fun aninhadoDemaisNaoDerruba() { ler("{\"futuro\":" + "[".repeat(1_500_000) + "]".repeat(1_500_000) + "}") }

    @Test fun trocarOIdiomaReleOsNomes() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        var n = 0
        SystemAppSource(c).listen { n++ }
        c.sendBroadcast(Intent(Intent.ACTION_MANAGED_PROFILE_ADDED)); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("controle", 1, n)
        c.sendBroadcast(Intent(Intent.ACTION_LOCALE_CHANGED)); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, n)
    }

    @Test fun gravacoesSeguidasFicamNaOrdem() = runBlocking {
        val job = Job(); val scope = CoroutineScope(job + Dispatchers.Default)
        val store = SettingsStore(File(folder.root, "ordem.json"), scope)
        store.settings.first()
        var trocas = 0
        repeat(300) { r ->
            val seen = java.util.Collections.synchronizedList(mutableListOf<Int>())
            // Igual a MuryoApp.updateSettings.
            val jobs = List(2) { i -> scope.launch(start = CoroutineStart.UNDISPATCHED) { store.update { seen += i; it.copy(iconPack = "$r-$i") } } }
            jobs.joinAll()
            if (seen != listOf(0, 1)) trocas++
        }
        job.cancelAndJoin()
        assertEquals(0, trocas)
    }

    @Test fun tocarNumResultadoNaoMudaAOrdem() {
        val list = listOf(app("Agenda"), app("Alarme"), app("Avisos"))
        val state = DrawerState().apply { show(); query = "a" }
        var opened by mutableStateOf(emptyMap<AppKey, Long>())
        val index = SearchIndex(list)
        rule.setContent { MuryoTheme(MuryoSettings(), null, null) { DrawerScreen(state, MuryoSettings(), index, list.associateBy { it.key }, opened) { if (it is DrawerEvent.Launch) opened = opened + (it.key to 9L) } } }
        val before = rule.onNodeWithText("Avisos").fetchSemanticsNode().boundsInRoot
        rule.onNodeWithText("Avisos").performClick(); rule.waitForIdle()
        assertEquals(before, rule.onNodeWithText("Avisos").fetchSemanticsNode().boundsInRoot)
    }

    @Test fun apagarATelaNaoPerdeOsAppsMarcados() {
        val list = listOf(app("Agenda"), app("Alarme"), app("Avisos"))
        val state = DrawerState().apply { show() }
        val index = SearchIndex(list)
        rule.setContent { MuryoTheme(MuryoSettings(), null, null) { DrawerScreen(state, MuryoSettings(), index, list.associateBy { it.key }, emptyMap()) {} } }
        rule.onNodeWithContentDescription("Nova pasta").performClick()
        rule.onAllNodesWithTag("marcar")[0].performClick()
        rule.onNodeWithTag("escolher-apps").assertExists()
        rule.runOnIdle { state.hideNow(); state.show() }
        rule.onNodeWithTag("escolher-apps").assertExists()
    }

    private fun acha(label: String, q: String) = SearchIndex(listOf(app(label))).query(q, emptyMap()).size == 1
    @Test fun buscaComVariacoes() {
        val r = listOf("Google Maps" to "google  maps", "Google\u00A0Maps" to "google maps", "WhatsApp" to "whats app", "McDonald's" to "mcdonalds", "McDonald’s" to "mcdonald's", "Wi-Fi" to "wifi", "Google Maps" to "maps google")
        assertTrue(r.all { acha(it.first, it.second) })
    }

    @Test fun zipPequenoNaoEncheOArmazenamento() = runBlocking {
        val otf = javaClass.getResourceAsStream("/fontes-de-teste/Cantarell-Regular.otf")!!.readBytes()
        val big = otf.copyOf(29 * 1024 * 1024)
        val ids = List(6) { "f$it" }
        val json = """{"fonts":[${ids.joinToString(",") { """{"id":"$it","name":"$it"}""" }}]}"""
        val z = zip("muryo.json" to json.toByteArray(), *ids.map { "fonts/$it" to big }.toTypedArray())
        val s = readSettings(z.inputStream(), fonts)
        val disk = File(folder.root, "f").listFiles().orEmpty().sumOf { it.length() }
        assertTrue(disk < 100L * 1024 * 1024)
    }

    @Test fun segundaPerdaNaoApagaACopiaDaPrimeira() = runBlocking {
        val f = File(folder.root, "c.json")
        for (t in listOf("{\"iconPack\":\"meu\",", "")) {
            f.writeText(t); val job = Job()
            SettingsStore(f, CoroutineScope(Dispatchers.IO + job)).settings.first(); job.cancelAndJoin()
        }
        assertTrue(File(f.path + ".bak").readText().contains("meu"))
    }
}
