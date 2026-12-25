package dev.muryo.launcher

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.fonts.FontStore
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.Folder
import dev.muryo.launcher.settings.GRID_SLOTS
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.JsonSerializer
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.folderKey
import dev.muryo.launcher.settings.put
import dev.muryo.launcher.settings.readSettings
import dev.muryo.launcher.settings.safe
import dev.muryo.launcher.settings.sanitized
import dev.muryo.launcher.settings.writeSettings
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class DadosSegurosTest {
    @get:Rule val folder = TemporaryFolder()
    private val here by lazy { FontStore(File(folder.root, "um")) }
    private val otherDir by lazy { File(folder.root, "outro") }
    private val other by lazy { FontStore(otherDir) }

    private suspend fun font(store: FontStore, name: String) =
        javaClass.getResourceAsStream("/fontes-de-teste/Cantarell-Regular.otf")!!.use { store.import(it, name)!! }

    private suspend fun comDuasFontes(): MuryoSettings {
        val a = font(here, "Um.otf")
        val b = font(here, "Dois.otf")
        return MuryoSettings(fonts = listOf(a, b), launcherFontId = a.id, clockFontId = b.id)
    }

    private suspend fun bytes(s: MuryoSettings) = ByteArrayOutputStream().also { writeSettings(s, here, it) }.toByteArray()

    private fun inicios(b: ByteArray) = (0..b.size - 4).filter {
        b[it] == 'P'.code.toByte() && b[it + 1] == 'K'.code.toByte() && b[it + 2] == 3.toByte() && b[it + 3] == 4.toByte()
    }

    @Test
    fun arquivoCortadoEntreEntradasERecusado() = runBlocking<Unit> {
        val whole = bytes(comDuasFontes())
        val cut = whole.copyOf(inicios(whole)[2])
        val back = readSettings(ByteArrayInputStream(cut), other)
        assertNull(back)
    }

    @Test
    fun importacaoQueFalhaNaoDeixaFontes() = runBlocking<Unit> {
        val whole = bytes(comDuasFontes())
        val cut = whole.copyOf(inicios(whole)[2] + 2000)
        assertNull(readSettings(ByteArrayInputStream(cut), other))
        assertEquals(0, otherDir.list()?.size ?: 0)
    }

    @Test
    fun opcoesIlegiveisNaoApagamAsFontes() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = FontStore(File(context.filesDir, "fonts"))
        val a = font(store, "Minha.otf")
        val file = File(context.filesDir, "fonts/${a.id}")
        file.setLastModified(System.currentTimeMillis() - 60_000)
        File(context.filesDir, "opcoes.json").writeText("{\"fonts\":[{\"id\":\"${a.id}\",\"name\":\"Minha\"}], \"themeId\":")
        val app = MuryoApp()
        ReflectionHelpers.callInstanceMethod<Any>(Application::class.java, app, "attach", ClassParameter.from(Context::class.java, context))
        app.onCreate()
        repeat(100) { if (file.exists()) Thread.sleep(50) }
        assertTrue(file.exists())
        assertTrue(File(context.filesDir, "opcoes.json.bak").readText().contains(a.id))
    }

    @Test
    fun opcoesDasVersoesAntigasSaoLidas() = runBlocking<Unit> {
        val serializer = JsonSerializer(MuryoSettings.serializer(), MuryoSettings())
        val grid = List(20) { if (it == 19) """{"packageName":"z","activity":"z.M","userSerial":0}""" else "null" }.joinToString(",")
        val old = """{"home":{"dockApps":[null],"rowEnabled":true,"gridApps":[$grid]},"themes":[{"id":"u","name":"Escuro","colors":{"background":1,"surface":2,"surface2":3,"text":4,"accent":5,"border":6,"alert":7},"borders":{},"origin":"IMPORTED"}],"themeId":"u"}"""
        val s = serializer.readFrom(ByteArrayInputStream(old.toByteArray())).sanitized()
        assertEquals("z", s.home.gridApps[19]?.packageName)
        assertEquals(GRID_SLOTS, s.home.gridApps.size)
        assertEquals("u", s.activeTheme.id)
    }

    @Test
    fun modoSeguroNaoPerdePastasAoMexerNoDock() {
        val a = AppKey("a", "a", 0); val b = AppKey("b", "b", 0)
        val saved = MuryoSettings(home = HomeSettings(gridApps = listOf(folderKey("p")), folders = listOf(Folder("p", "x", listOf(a, b))))).sanitized()
        assertTrue(saved.safe().home.folders.isEmpty())
        val after = saved.copy(home = saved.home.put(SlotRef(Slots.DOCK, 0), a)).sanitized()
        assertEquals(saved.home.folders, after.home.folders)
    }
}
