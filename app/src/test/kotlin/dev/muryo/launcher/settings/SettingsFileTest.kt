package dev.muryo.launcher.settings

import dev.muryo.launcher.fonts.FontStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsFileTest {
    @get:Rule val folder = TemporaryFolder()
    private val here by lazy { FontStore(File(folder.root, "um")) }
    private val otherDir by lazy { File(folder.root, "outro") }
    private val other by lazy { FontStore(otherDir) }
    private val theme = BuiltInTheme.copy(id = "meu", name = "Meu", origin = ThemeOrigin.EDITED)

    private suspend fun saved(): MuryoSettings {
        val font = javaClass.getResourceAsStream("/fontes-de-teste/Cantarell-Regular.otf")!!.use { here.import(it, "Cantarell.otf")!! }
        return MuryoSettings(
            home = HomeSettings().put(SlotRef(Slots.GRID, 3), AppKey("a", "a.Main", 0)),
            themes = listOf(theme), themeId = "meu", fonts = listOf(font), launcherFontId = font.id,
            knownWallpaper = KnownWallpaper(7, true),
        )
    }

    private suspend fun MuryoSettings.file() = ByteArrayOutputStream().also { writeSettings(this, here, it) }.toByteArray()

    private fun zip(vararg entries: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            for ((name, text) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }.toByteArray()

    @Test
    fun voltaTudoEmOutroCelular() = runTest {
        val saved = saved()
        val back = readSettings(ByteArrayInputStream(saved.file()), other)!!
        assertEquals(saved.home, back.home)
        assertEquals(theme, back.activeTheme)
        assertEquals("Cantarell", back.fonts.single().name)
        assertEquals(back.fonts.single().id, back.launcherFontId)
        assertNotNull(other.family(back.launcherFontId!!))
        // O número do wallpaper só vale no celular em que foi aplicado.
        assertNull(back.knownWallpaper)
    }

    @Test
    fun fonteQueFaltaVoltaAoPadrao() = runTest {
        val saved = saved()
        here.delete(saved.fonts.single().id)
        val back = readSettings(ByteArrayInputStream(saved.file()), other)!!
        assertEquals(emptyList<ImportedFont>(), back.fonts)
        assertNull(back.launcherFontId)
    }

    @Test
    fun recusaOutrosArquivosSemGuardarNada() = runTest {
        val whole = saved().file()
        val wrong = listOf(
            ByteArray(0), "texto".toByteArray(), "{}".toByteArray(), zip("outra.txt" to "x"),
            zip("muryo.json" to "{"), zip("muryo.json" to "[]"), whole.copyOf(60),
        )
        for (bytes in wrong) assertNull(readSettings(ByteArrayInputStream(bytes), other))
        assertEquals(emptyList<String>(), otherDir.list().orEmpty().toList())
    }

    @Test
    fun temasRepetidosOuComNomeDosProntosNaoEntram() = runTest {
        val odd = saved().copy(themes = listOf(theme, theme, theme.copy(id = LightTheme.id)))
        assertEquals(listOf(theme), readSettings(ByteArrayInputStream(odd.file()), other)!!.themes)
    }

    @Test
    fun widgetsNaoVaoParaOArquivo() = runTest {
        val saved = MuryoSettings(home = HomeSettings().addWidget(7, 2, 2)!!)
        assertEquals(emptyList<HomeWidget>(), readSettings(ByteArrayInputStream(saved.file()), other)!!.home.widgets)
    }

    @Test
    fun widgetsDoMuryoVaoParaOArquivo() = runTest {
        val saved = MuryoSettings(home = HomeSettings().addWidget(7, 2, 2)!!.addOwnWidget(OwnKind.BATTERY, WidgetLook.AERO)!!)
        val read = readSettings(ByteArrayInputStream(saved.file()), other)!!.home.widgets
        assertEquals(listOf(OwnWidget(OwnKind.BATTERY, WidgetLook.AERO)), read.map { it.own })
    }
}
