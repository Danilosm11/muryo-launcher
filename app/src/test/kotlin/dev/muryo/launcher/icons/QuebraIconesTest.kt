package dev.muryo.launcher.icons

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.util.Xml
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.settings.AppKey
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuebraIconesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun cargaSimultaneaComInvalidateNoMeio() = runBlocking {
        val version = AtomicInteger(1)
        val packLoads = AtomicInteger()
        val source = object : PackSource {
            override suspend fun installed() = emptyList<IconPackInfo>()
            override suspend fun load(packageName: String): AppFilter {
                packLoads.incrementAndGet(); delay(1)
                return AppFilter((0 until 40).associate { "app$it/M" to "$packageName$it" }, emptyMap())
            }
            override fun drawable(packageName: String, name: String) =
                ColorDrawable(Color.rgb(version.get(), if (packageName == "p") 10 else 20, 0))
        }
        val icons = object : AppIcons {
            override fun original(key: AppKey) = ColorDrawable(Color.rgb(version.get(), 0, 0))
            override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
        }
        val loader = IconLoader(source, icons, { 1f }, { 7 })
        val style = IconStyle(null, false, Color.WHITE, Color.BLACK, 0f, 16)
        val apps = (0 until 40).map { AppKey("app$it", "M", 0) }
        var stale = 0
        withTimeout(90_000) {
            repeat(120) { round ->
                val jobs = (0 until 200).map { n ->
                    async(Dispatchers.Default) {
                        val pack = listOf(null, "p", "q")[n % 3]
                        val icon = loader.load(apps[n % 40], style.copy(pack = pack)).asAndroidBitmap().getPixel(8, 8)
                        assertEquals(when (pack) { null -> 0; "p" -> 10; else -> 20 }, Color.green(icon))
                    }
                }
                launch(Dispatchers.Default) {
                    version.set(2 + round % 200)
                    apps.forEach { loader.invalidate(it.packageName) }
                    loader.invalidate("p"); loader.invalidate("q")
                }.join()
                jobs.awaitAll()
                for (a in apps) for (p in listOf(null, "p", "q")) {
                    val c = loader.cached(a, style.copy(pack = p)) ?: continue
                    if (Color.red(c.asAndroidBitmap().getPixel(8, 8)) != version.get()) stale++
                }
            }
        }
        println("QUEBRA ícones velhos no cache depois do invalidate: $stale; leituras de pack ${packLoads.get()}")
        assertEquals(0, stale)
    }

    @Test
    fun appfilterMalformadoNuncaDerruba() {
        val good = """<?xml version="1.0" encoding="utf-8"?><resources><!-- c --><item component="ComponentInfo{com.a/.M}" drawable="a"/>
            <calendar component="ComponentInfo{com.b/com.b.M}" prefix="b_"/><item component="ComponentInfo{com.c/com.c.M}" drawable="c"/></resources>"""
        fun parse(t: String) = parseAppFilter(Xml.newPullParser().apply { setInput(t.reader()) })
        assertEquals(AppFilter(mapOf("com.a/com.a.M" to "a", "com.c/com.c.M" to "c"), mapOf("com.b/com.b.M" to "b_")), parse(good))
        for (n in good.indices) parse(good.take(n))
        val r = Random(1)
        val junk = "<>&;\"'/=!?[]-{} \u0000é😀".toList()
        repeat(20_000) {
            val s = StringBuilder(good)
            repeat(r.nextInt(1, 6)) {
                val at = r.nextInt(s.length)
                if (r.nextBoolean()) s.setCharAt(at, junk.random(r)) else s.insert(at, junk.random(r))
            }
            try { parse(s.toString()) } catch (e: Exception) { throw AssertionError("$e em $s", e) }
        }
        for (c in listOf("", "ComponentInfo{", "ComponentInfo{}", "ComponentInfo{/}", "ComponentInfo{a/}", "ComponentInfo{/b}", ":CALENDAR", "}")) {
            assertEquals(AppFilter(emptyMap(), emptyMap()), parse("""<r><item component="$c" drawable="x"/></r>"""))
        }
    }

    /** Pack instalado de mentira, com assets/appfilter.xml num zip de verdade. */
    private fun pack(name: String, content: ByteArray): IconPacks {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zip = File(folder.root, "$name.apk")
        ZipOutputStream(zip.outputStream()).use { it.putNextEntry(ZipEntry("assets/appfilter.xml")); it.write(content); it.closeEntry() }
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply { packageName = name; sourceDir = zip.path; publicSourceDir = zip.path }
        })
        val assets = context.packageManager.getResourcesForApplication(name).assets
        val cookie = assets.javaClass.getMethod("addAssetPath", String::class.java).invoke(assets, zip.path) as Int
        assertTrue("zip não entrou", cookie > 0)
        return IconPacks(context)
    }

    private val item = """<resources><item component="ComponentInfo{com.a/com.a.M}" drawable="a"/></resources>"""

    @Test
    fun packComCodificacaoCerta() = runBlocking {
        val filter = pack("bom", """<?xml version="1.0" encoding="utf-8"?>$item""".toByteArray()).load("bom")
        assertEquals(mapOf("com.a/com.a.M" to "a"), filter!!.icons)
    }

    @Test
    fun packComCodificacaoDesconhecida() = runBlocking {
        // Só não pode lançar: sem lista ou com o que deu para ler.
        val filter = pack("ruim", """<?xml version="1.0" encoding="utf8mb4"?>$item""".toByteArray()).load("ruim")
        println("QUEBRA codificação desconhecida: $filter")
    }

    @Test
    fun packComBytesAleatorios() = runBlocking {
        val r = Random(2)
        repeat(40) { i -> pack("lixo$i", r.nextBytes(r.nextInt(0, 60))).load("lixo$i") }
    }

    @Test
    fun tamanhosECantosExtremos() = runBlocking {
        val icons = object : AppIcons {
            override fun original(key: AppKey) = ColorDrawable(Color.GREEN)
            override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
        }
        val none = object : PackSource {
            override suspend fun installed() = emptyList<IconPackInfo>()
            override suspend fun load(packageName: String): AppFilter? = null
            override fun drawable(packageName: String, name: String) = null
        }
        val loader = IconLoader(none, icons, { 3f }, { 31 })
        for (size in listOf(1, 2, 3, 36, 288, 1024)) for (corner in listOf(0f, 32f, 9999f)) for (tint in listOf(true, false)) {
            assertNotNull(loader.load(AppKey("a", "b", 0), IconStyle("x", tint, Color.RED, Color.BLUE, corner, size)))
        }
    }

    /** Atualização do app exatamente entre a conferência da geração e a gravação no cache. */
    @Test
    fun invalidateEntreConferirEGravar() = runBlocking {
        lateinit var loader: IconLoader
        var color = Color.RED
        var armed = true
        val calendars = object : AbstractMap<String, String>() {
            override val entries = emptySet<Map.Entry<String, String>>()
            override fun containsKey(key: String): Boolean {
                // Chamado ao montar a chave do cache, já depois da conferência.
                if (armed && Thread.currentThread().stackTrace.any { it.methodName == "invokeSuspend" && "IconLoader" in it.className }) {
                    armed = false
                    color = Color.BLUE
                    loader.invalidate("a")
                }
                return false
            }
        }
        val source = object : PackSource {
            override suspend fun installed() = emptyList<IconPackInfo>()
            override suspend fun load(packageName: String) = AppFilter(emptyMap(), calendars)
            override fun drawable(packageName: String, name: String) = null
        }
        val icons = object : AppIcons {
            override fun original(key: AppKey) = ColorDrawable(color)
            override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
        }
        loader = IconLoader(source, icons, { 1f }, { 7 })
        val style = IconStyle("p", false, Color.WHITE, Color.BLACK, 0f, 32)
        loader.load(AppKey("a", "M", 0), style)
        assertTrue("o invalidate não caiu na janela", !armed)
        assertEquals("ícone antigo voltou", Color.BLUE, loader.load(AppKey("a", "M", 0), style).asAndroidBitmap().getPixel(16, 16))
    }
}
