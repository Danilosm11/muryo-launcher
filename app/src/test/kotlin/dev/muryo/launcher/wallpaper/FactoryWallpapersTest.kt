package dev.muryo.launcher.wallpaper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager.NameNotFoundException
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.settings.WallpaperSection
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.lang.reflect.Proxy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser

private const val SAMSUNG = "com.samsung.android.wallpaper.res"

private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }.compress(Bitmap.CompressFormat.PNG, 100, it)
}.toByteArray()

/** Os recursos de outro app: [names] liga "tipo/nome" a um número, e [files] o número ao conteúdo. */
@Suppress("DEPRECATION")
private class Foreign(
    base: Resources,
    private val names: Map<String, Int>,
    private val files: Map<Int, ByteArray> = emptyMap(),
    private val list: List<String> = emptyList(),
    private val xml: List<Int> = emptyList(),
) : Resources(base.assets, base.displayMetrics, base.configuration) {
    override fun getIdentifier(name: String, defType: String?, defPackage: String?) = names["$defType/$name"] ?: 0
    override fun openRawResource(id: Int): InputStream = files.getValue(id).inputStream()
    override fun getStringArray(id: Int): Array<String> = list.toTypedArray()

    /** Um `<wallpapers>` com um `<static-wallpaper src>` por número de [xml]. */
    override fun getXml(id: Int): XmlResourceParser {
        var at = -1
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(XmlResourceParser::class.java)) { _, method, args ->
            when (method.name) {
                "next" -> if (++at < xml.size) XmlPullParser.START_TAG else XmlPullParser.END_DOCUMENT
                "getEventType" -> if (at < xml.size) XmlPullParser.START_TAG else XmlPullParser.END_DOCUMENT
                "getName" -> "static-wallpaper"
                "getAttributeResourceValue" -> if (args!![0] == null) xml[at] else args[2]
                else -> null
            }
        } as XmlResourceParser
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class FactoryWallpapersTest {
    @get:Rule val rule = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val base get() = context.resources
    private val packages = mutableMapOf<String, Resources>()
    private fun source(builtIn: Bitmap? = null) = FactoryWallpapers(
        context, { packages[it] ?: throw NameNotFoundException(it) }, { builtIn?.let { BitmapDrawable(base, it) } },
    )

    private fun samsung(vararg files: String): Resources {
        val json = """{"version":"1","phone":[${files.joinToString { """{"filename":"$it.png","index":0}""" }}],"dex":[]}"""
        return Foreign(
            base,
            mapOf("raw/resources_info" to 1, "drawable/wallpaper_001" to 2, "drawable/wallpaper_002" to 3, "drawable/estragado" to 4),
            mapOf(1 to json.toByteArray(), 2 to png(90, 200), 3 to png(90, 200), 4 to "não é imagem".toByteArray()),
        )
    }

    private fun app(name: String, label: String, action: String, system: Boolean, receiver: Boolean = false) {
        val info = ApplicationInfo().apply {
            packageName = name
            nonLocalizedLabel = label
            flags = if (system) ApplicationInfo.FLAG_SYSTEM else 0
        }
        val activity = ActivityInfo().apply { packageName = name; this.name = "$name.Main"; exported = true; applicationInfo = info }
        val component = ComponentName(name, activity.name)
        val manager = shadowOf(context.packageManager)
        val filter = IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT) }
        if (receiver) {
            manager.addOrUpdateReceiver(activity)
            manager.addIntentFilterForReceiver(component, filter)
        } else {
            manager.addOrUpdateActivity(activity)
            manager.addIntentFilterForActivity(component, filter)
        }
    }

    @Test
    fun celularSemNadaNaoFalha() = runTest {
        assertEquals(emptyList<FactoryWallpaper>(), source().all())
        assertEquals(emptyList<WallpaperPicker>(), source().systemApps())
    }

    @Test
    fun oPadraoDoAndroidAparece() = runTest {
        val image = source(Bitmap.createBitmap(40, 80, Bitmap.Config.ARGB_8888)).all().single()
        assertEquals(Maker.ANDROID, image.maker)
        assertEquals(40, image.thumbnail(40)!!.width)
    }

    @Test
    fun samsungSegueAListaDelaESoMostraImagemQueAbre() = runTest {
        packages[SAMSUNG] = samsung("wallpaper_001", "sumiu", "estragado", "wallpaper_002")
        val found = source().all()
        assertEquals(listOf("$SAMSUNG:2", "$SAMSUNG:3"), found.map { it.id })
        assertEquals(setOf(Maker.SAMSUNG), found.map { it.maker }.toSet())
        assertEquals(30, found[0].thumbnail(30)!!.width)
    }

    @Test
    fun listaDaSamsungEstragadaNaoEscondeOResto() = runTest {
        packages[SAMSUNG] = Foreign(base, mapOf("raw/resources_info" to 1), mapOf(1 to "{".toByteArray()))
        assertEquals(listOf(Maker.ANDROID), source(Bitmap.createBitmap(4, 8, Bitmap.Config.ARGB_8888)).all().map { it.maker })
    }

    @Test
    fun fabricanteDoJeitoDoAndroidSoSeVeioNoCelular() = runTest {
        app("com.moto", "Moto", "com.android.launcher3.action.PARTNER_CUSTOMIZATION", system = true, receiver = true)
        app("com.intruso", "Intruso", "com.android.launcher3.action.PARTNER_CUSTOMIZATION", system = false, receiver = true)
        packages["com.moto"] = Foreign(
            base, mapOf("xml/wallpapers" to 9, "array/partner_wallpapers" to 8, "drawable/b" to 3),
            mapOf(2 to png(10, 20), 3 to png(10, 20)), list = listOf("b", "nao_existe"), xml = listOf(2, 3),
        )
        packages["com.intruso"] = Foreign(base, mapOf("array/partner_wallpapers" to 8, "drawable/b" to 3), mapOf(3 to png(10, 20)), list = listOf("b"))
        val found = source().all()
        assertEquals(listOf("com.moto:2", "com.moto:3"), found.map { it.id })
        assertEquals(setOf(Maker.PHONE), found.map { it.maker }.toSet())
    }

    @Test
    fun soOsAppsDeWallpaperDoCelular() = runTest {
        app("com.moto.wall", "Papéis de parede", Intent.ACTION_SET_WALLPAPER, system = true)
        app("com.android.wallpaper.livepicker", "Animados", Intent.ACTION_SET_WALLPAPER, system = true)
        app("com.baixado", "Baixado", Intent.ACTION_SET_WALLPAPER, system = false)
        assertEquals(listOf("Papéis de parede"), source().systemApps().map { it.label })
    }

    @Test
    fun aTelaMostraPorFabricanteEEscolhe() {
        val images = listOf(
            FactoryWallpaper("a", Maker.ANDROID) { png(20, 40).inputStream() },
            FactoryWallpaper("s1", Maker.SAMSUNG) { png(20, 40).inputStream() },
            FactoryWallpaper("s2", Maker.SAMSUNG) { png(20, 40).inputStream() },
        )
        val component = ComponentName("com.moto.wall", "com.moto.wall.Main")
        val apps = listOf(WallpaperPicker("x", "Papéis", Intent.ACTION_SET_WALLPAPER, component))
        val picked = mutableListOf<String>()
        rule.setContent {
            MuryoTheme(MuryoSettings(), null, null) { FactoryScreen(images, apps, { picked += it.id }, { picked += it.label }) }
        }
        for (text in listOf("Padrão do Android", "Da Samsung", "Abrir Papéis")) rule.onNodeWithText(text).assertIsDisplayed()
        rule.onNodeWithContentDescription("Wallpaper 3").performClick()
        rule.onNodeWithContentDescription("Wallpaper 1").performClick()
        rule.onNodeWithText("Abrir Papéis").performClick()
        assertEquals(listOf("s2", "a", "Papéis"), picked)
    }

    @Test
    fun aMiniaturaDeImagemDeitadaNaoFicaBaixa() {
        val image = FactoryWallpaper("d", Maker.PHONE) { png(2000, 900).inputStream() }
        assertEquals(true, image.thumbnail(90)!!.height >= 195)
    }

    @Test
    fun aLinhaDasConfiguracoesAbreOsDoCelular() {
        var opened = 0
        rule.setContent {
            MuryoTheme(MuryoSettings(), null, null) {
                Column { WallpaperSection(MuryoSettings(), {}, emptyList(), onChange = {}, onFactory = { opened++ }) }
            }
        }
        rule.onNodeWithText("Wallpapers do celular").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun semNadaAvisa() {
        rule.setContent { MuryoTheme(MuryoSettings(), null, null) { FactoryScreen(emptyList(), emptyList(), {}, {}) } }
        rule.onNodeWithText("Este celular não entrega os wallpapers dele para outros apps.").assertIsDisplayed()
        assertEquals(0, rule.onAllNodesWithText("Padrão do Android").fetchSemanticsNodes().size)
    }
}
