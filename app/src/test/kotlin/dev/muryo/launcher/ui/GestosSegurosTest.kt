package dev.muryo.launcher.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.icons.AppIcons
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.icons.PackSource
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class GestosSegurosTest {
    @get:Rule val rule = createComposeRule()

    private fun app(n: String) = AppKey(n, "$n.Main", 0)
    private val apps = listOf("a", "b", "c", "d", "e", "f", "g", "h").map(::app)
    private val installed = apps.toSet()
    private val events = mutableListOf<HomeEvent>()
    private fun dock(i: Int) = SlotRef(Slots.DOCK, i)
    private fun grid(i: Int) = SlotRef(Slots.GRID, i)

    private fun HomeSettings.everything() =
        (Slots.entries.flatMap { visible(it) }.filterNotNull().filter { it.folderId == null } + folders.flatMap { it.apps }).toSet()

    private fun show(home: HomeSettings, have: List<AppKey> = apps) {
        val settings = MuryoSettings(home = home)
        val byKey = have.associateWith { AppEntry(it, it.packageName.uppercase()) }
        rule.setContent { MuryoTheme(settings, null, null) { HomeScreen(settings, byKey, { events += it }) } }
    }

    @Test
    fun aleatorioArrastarNuncaPerdeApp() {
        val losses = LinkedHashMap<String, String>()
        repeat(3000) { seed ->
            val r = Random(seed)
            var h = HomeSettings(dockCount = 4, dockApps = apps.take(3) + null, rowApps = listOf(apps[3], apps[4], null, null))
            var n = 0
            repeat(40) {
                fun ref() = Slots.entries.random(r).let { s -> SlotRef(s, r.nextInt(if (s == Slots.GRID) 6 else 4)) }
                val before = h
                val from = ref()
                val to = ref()
                val key = h.visible(from.slots)[from.index]
                val folder = h.folders.randomOrNull(r)
                val op: String
                h = when (r.nextInt(4)) {
                    0 -> { op = "makeFolder"; h.makeFolder(from, "f${n++}") }
                    1 -> { op = "move"; h.move(from, listOf(-24, -4, -1, 1, 4, 24).random(r)) }
                    2 -> { op = "arrastar do lugar"; if (key == null) h else h.dropOn(key, from, null, to, r.nextBoolean(), installed, "f${n++}") }
                    else -> { op = "arrastar da pasta"; if (folder == null) h else h.dropOn(folder.apps.random(r), null, folder.id, to, r.nextBoolean(), installed, "f${n++}") }
                }
                val lost = before.everything() - h.everything()
                if (lost.isNotEmpty()) losses.putIfAbsent(op, "seed=$seed perdeu=${lost.map { it.packageName }}")
                for (s in Slots.entries) {
                    val shown = h.visible(s).filterNotNull().flatMap { k -> k.folderId?.let { id -> h.folder(id)!!.apps } ?: listOf(k) }
                    if (shown.size != shown.toSet().size) losses.putIfAbsent("duplicado $op", "seed=$seed")
                }
            }
        }
        assertEquals(emptyMap<String, String>(), losses)
    }

    @Test
    fun tirarDaPastaEmCimaDeAppComDockCheioNaoSomeComEle() {
        val (a, b, c, d) = apps
        val e = apps[4]; val f = apps[5]
        val home = HomeSettings(dockCount = 4, dockApps = listOf(folderKey("p"), b, c, d), folders = listOf(Folder("p", "", listOf(a, e, f))))
        val after = home.dropOn(a, null, "p", dock(1), false, installed, "x")
        assertTrue("b sumiu: ${after.visible(Slots.DOCK)}", b in after.everything())
    }

    @Test
    fun pastaNaoRepeteAppQueTrocouDeActivity() {
        val old = AppKey("a", "a.Antiga", 0)
        val home = HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "", listOf(old, apps[1]))))
        val after = home.dropOn(apps[0], null, null, dock(0), false, installed, "x")
        assertEquals(1, after.folder("p")!!.apps.count { installed.current(it) == apps[0] })
    }

    @Test
    fun appDaGavetaEmPastaDaMesmaAreaNaoDuplica() {
        val home = HomeSettings(dockApps = listOf(apps[0], folderKey("p")), folders = listOf(Folder("p", "", listOf(apps[1], apps[2]))))
        val after = home.dropOn(apps[0], null, null, dock(1), false, installed, "x")
        assertNull(after.visible(Slots.DOCK)[0])
    }

    @Test
    fun appDesinstaladoNaoDeixaPaginaEmBranco() {
        show(HomeSettings(dockApps = apps.take(3)).put(grid(2 * PAGE_SLOTS), app("sumiu")))
        rule.onNodeWithContentDescription("Página 1 de 3").assertDoesNotExist()
    }

    @Test
    fun miniaturaDaPastaSoMostraInstalados() {
        val gone = app("sumiu")
        val old = AppKey("b", "b.Antiga", 0)
        val folder = Folder("p", "Jogos", listOf(gone, old, apps[2], apps[3]))
        val asked = mutableSetOf<AppKey>()
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val source = object : PackSource {
            override suspend fun installed() = emptyList<IconPackInfo>()
            override suspend fun load(packageName: String) = null
            override fun drawable(packageName: String, name: String) = null
        }
        val loader = IconLoader(source, object : AppIcons {
            override fun original(key: AppKey): android.graphics.drawable.Drawable { asked += key; return context.packageManager.defaultActivityIcon }
            override fun badge(key: AppKey, bitmap: android.graphics.Bitmap) = bitmap
        }, { 3f }, { 1 })
        val settings = MuryoSettings(home = HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(folder)))
        val byKey = apps.associateWith { AppEntry(it, it.packageName) }
        rule.setContent {
            MuryoTheme(settings, null, null) {
                CompositionLocalProvider(LocalIconLoader provides loader) { HomeScreen(settings, byKey, {}) }
            }
        }
        rule.waitUntil(5_000) { asked.size >= 3 }
        assertEquals("pediu ícone de app que não existe", emptyList<String>(), asked.filter { it !in installed }.map { it.activity })
    }

    @Test
    fun menuMoverNaoOfereceIrParaBaixoDoWidget() {
        val home = HomeSettings(dockApps = emptyList(), widgets = listOf(HomeWidget(7, 1, 2, 2))).put(grid(0), apps[0])
        show(home)
        rule.onNodeWithContentDescription("A").performTouchInput { longClick() }
        rule.onNodeWithText("Mover para a direita").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    fun deitadoAPastaMostraAdicionarApp() {
        show(HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", apps))))
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.onNodeWithText("Adicionar app").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-xhdpi", fontScale = 2f)
    fun telaPequenaFonteGrandeAPastaMostraAdicionarApp() {
        show(HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", apps + apps.map { app(it.packageName + "2") }))), apps + apps.map { app(it.packageName + "2") })
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.onNodeWithText("Adicionar app").assertIsDisplayed()
    }

    private fun pastaCheia() {
        show(HomeSettings(dockApps = listOf(folderKey("p")), folders = listOf(Folder("p", "Jogos", apps + apps.map { app(it.packageName + "2") }))), apps + apps.map { app(it.packageName + "2") })
        rule.onNodeWithContentDescription("Jogos").performClick()
        rule.onNodeWithText("Adicionar app").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    fun telaComumFonteUmPontoTres() = pastaCheia()

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun telaComumFonteDois() = pastaCheia()

    @Test @Config(qualifiers = "w891dp-h411dp-xxhdpi", fontScale = 1.3f)
    fun deitadoFonteUmPontoTres() = pastaCheia()

    @Test @Config(qualifiers = "w640dp-h360dp-xhdpi")
    fun deitadoPequeno() = pastaCheia()

    @Test
    fun tirarDaPastaPeloMenuPoeNumLugarLivre() {
        val home = HomeSettings(dockApps = listOf(folderKey("p"), apps[2]), folders = listOf(Folder("p", "", apps.take(2))))
        val after = home.takeOutToHome("p", apps[0], installed)
        assertEquals(listOf(apps[1], apps[2], apps[0]), after.visible(Slots.DOCK).take(3))
    }

    @Test
    fun semLugarNoDockVaiParaATela() {
        val full = listOf(folderKey("p"), apps[3], apps[4], apps[5])
        val home = HomeSettings(dockCount = 4, dockApps = full, folders = listOf(Folder("p", "", apps.take(3))))
        assertEquals(apps[0], home.takeOutToHome("p", apps[0], installed).visible(Slots.GRID)[0])
    }
}
