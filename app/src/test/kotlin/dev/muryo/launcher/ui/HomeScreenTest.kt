package dev.muryo.launcher.ui

import dev.muryo.launcher.settings.put
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.ClockColor
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.OwnKind
import dev.muryo.launcher.settings.OwnWidget
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.settings.KnownWallpaper
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.TextShadow
import dev.muryo.launcher.settings.shownClockColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class HomeScreenTest {
    @get:Rule val rule = createComposeRule()

    private val entries = listOf("Agenda", "Câmera", "E-mail", "Galeria", "Mapas", "Notas")
        .map { AppEntry(AppKey(it, "$it.Main", 0), it) }
    private val all = entries.associateBy { it.key }
    private val base = HomeSettings(dockApps = entries.map { it.key }, rowApps = entries.take(4).map { it.key })

    private var settings by mutableStateOf(MuryoSettings(home = base))
    private var apps by mutableStateOf(all)
    private val events = mutableListOf<HomeEvent>()

    private fun show() = rule.setContent {
        MuryoTheme(settings, null, null) { HomeScreen(settings, apps, onEvent = { events += it }) }
    }

    private fun top(node: SemanticsNodeInteraction) = node.fetchSemanticsNode().boundsInRoot.top

    @Test
    fun padraoMostraRelogioDockEBusca() {
        show()
        rule.onNodeWithTag("relogio").assertIsDisplayed()
        rule.onNodeWithTag("fileira").assertDoesNotExist()
        assertTrue(top(rule.onNodeWithTag("busca")) > top(rule.onNodeWithTag("dock")))
        rule.onNodeWithText("Buscar apps").assertIsDisplayed()
        assertEquals(1, rule.onAllNodesWithContentDescription("Galeria").fetchSemanticsNodes().size)
        rule.onNodeWithContentDescription("Mapas").assertDoesNotExist()
    }

    @Test
    fun todasAsCombinacoesCabem() {
        show()
        val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
        for (search in SearchPlace.entries) for (dock in listOf(true, false)) for (row in listOf(true, false))
            for (clock in listOf(true, false)) for (count in listOf(3, 6)) {
                settings = MuryoSettings(
                    home = base.copy(search = search, dockEnabled = dock, rowEnabled = row, clockEnabled = clock, dockCount = count),
                    drawer = settings.drawer.copy(iconSizeDp = 72),
                    textScale = 1.4f,
                )
                rule.waitForIdle()
                val name = "$search dock=$dock fileira=$row relógio=$clock $count"
                val parts = listOf("busca" to (search != SearchPlace.HIDDEN), "dock" to dock, "fileira" to row, "relogio" to clock)
                    .mapNotNull { (tag, expected) ->
                        val node = rule.onNodeWithTag(tag)
                        if (!expected) { node.assertDoesNotExist(); null } else node.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    }.sortedBy { it.top }
                for (part in parts) {
                    assertTrue(name, part.left >= 0 && part.top >= 0 && part.right <= root.right && part.bottom <= root.bottom)
                }
                parts.zipWithNext { a, b -> assertTrue("$name sobreposto", a.bottom <= b.top) }
                if (dock) {
                    val icons = rule.onNodeWithTag("dock").fetchSemanticsNode().children
                    assertEquals(name, count, icons.size)
                    icons.zipWithNext { a, b -> assertTrue("$name ícones", a.boundsInRoot.right <= b.boundsInRoot.left + 1) }
                }
            }
    }

    @Test
    fun appAusenteMostraMais() {
        show()
        apps = all - entries[0].key
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Agenda").assertDoesNotExist()
        rule.onNodeWithContentDescription("Adicionar app").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.PickFor(SlotRef(Slots.DOCK, 0))), events)
        apps = all
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Agenda").assertIsDisplayed()
    }

    @Test
    fun toqueAbreAppEBusca() {
        show()
        rule.onNodeWithContentDescription("Câmera").performClick()
        rule.onNodeWithTag("busca").performClick()
        assertEquals(listOf(HomeEvent.Launch(entries[1].key), HomeEvent.OpenSearch), events)
    }

    @Test
    fun segurarOVazioAbreMenu() {
        settings = MuryoSettings(
            home = base.copy(search = SearchPlace.HIDDEN, dockEnabled = false, clockEnabled = false),
        )
        show()
        rule.onRoot().performTouchInput { longClick(center) }
        rule.onNodeWithText("Trocar wallpaper").assertIsDisplayed()
        rule.onNodeWithText("Configurações").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenSettings), events)
    }

    @Test
    fun segurarAppAbreMenu() {
        show()
        rule.onNodeWithContentDescription("Câmera").performTouchInput { longClick() }
        for (text in listOf("Trocar", "Remover", "Mover para a esquerda")) rule.onNodeWithText(text).assertIsDisplayed()
        rule.onNodeWithText("Mover para a direita").performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.Move(SlotRef(Slots.DOCK, 1), 1)), events)
    }

    @Test
    fun deslizarParaCimaAbreGaveta() {
        show()
        rule.onRoot().performTouchInput { swipeUp() }
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events)
    }

    @Test
    fun relogioEscuroEmWallpaperClaro() {
        assertEquals(Color.White, wallpaperInk(darkText = false).color)
        assertTrue(wallpaperInk(darkText = true).color.luminance() < 0.05f)
    }

    @Test
    fun corDoRelogioEscolhidaVenceOAutomatico() {
        val accent = 0xFF7FD1AE.toInt()
        val dark = wallpaperInk(darkText = true)
        val light = wallpaperInk(darkText = false)
        assertEquals(dark, clockInk(ClockColor.AUTO, wallpaperDarkText = true, accent))
        assertEquals(light, clockInk(ClockColor.AUTO, wallpaperDarkText = false, accent))
        assertEquals(light, clockInk(ClockColor.LIGHT, wallpaperDarkText = true, accent))
        assertEquals(dark, clockInk(ClockColor.DARK, wallpaperDarkText = false, accent))
        assertEquals(Color(accent), clockInk(ClockColor.THEME, wallpaperDarkText = false, accent).color)
    }

    @Test
    fun wallpaperAplicadoPeloMuryoDispensaOPalpite() {
        val known = KnownWallpaper(id = 7, light = true)
        assertTrue(knownDarkText(known, currentId = 7) == true)
        // Outro app trocou o wallpaper: o que sabíamos não vale mais.
        assertEquals(null, knownDarkText(known, currentId = 8))
        assertEquals(null, knownDarkText(null, currentId = 7))
    }

    @Test
    fun corPrincipalClaraPedeTextoEscuro() {
        // O A16 não marca o wallpaper creme do usuário como claro; a cor principal resolve.
        assertTrue(prefersDarkText(systemHint = false, primary = 0xFFF4EBD9.toInt()))
        assertTrue(prefersDarkText(systemHint = true, primary = 0xFF808080.toInt()))
        assertTrue(!prefersDarkText(systemHint = false, primary = 0xFF45375E.toInt()))
    }

    @Test
    fun iconesDasBarrasSeguemOQueEstaAtras() {
        val dark = 0xFF14161B.toInt()
        val light = 0xFFEFF1F5.toInt()
        // Gaveta fechada: vale o wallpaper. Aberta: vale o fundo do tema.
        assertTrue(darkBarIcons(drawerOpen = false, wallpaperDarkText = true, background = dark))
        assertTrue(!darkBarIcons(drawerOpen = true, wallpaperDarkText = true, background = dark))
        assertTrue(darkBarIcons(drawerOpen = true, wallpaperDarkText = false, background = light))
    }

    @Test
    fun relogioMostraHoraEData() {
        show()
        val clock = rule.onNodeWithTag("relogio").fetchSemanticsNode()
        val texts = clock.children.flatMap { it.config[SemanticsProperties.Text] }.map { it.text }
        assertTrue("$texts", Regex("\\d{1,2}:\\d{2}").matches(texts[0]))
        assertTrue("$texts", Regex("\\p{L}+\\., \\d{1,2} de \\p{L}+\\.?").matches(texts[1]))
    }

    @Test
    fun menuSegueOTamanhoDoTexto() {
        settings = settings.copy(textScale = 1.4f)
        show()
        rule.onNodeWithContentDescription("Câmera").performTouchInput { longClick() }
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText("Remover", useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(1.4f, layouts.single().layoutInput.density.fontScale, 0.01f)
    }

    @Test
    fun botaoDeInicioFechaOMenu() {
        var presses by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalHomePresses provides presses) {
                MuryoTheme(settings, null, null) { HomeScreen(settings, apps, onEvent = { events += it }) }
            }
        }
        rule.onNodeWithContentDescription("Câmera").performTouchInput { longClick() }
        rule.onNodeWithText("Remover").assertIsDisplayed()
        presses++
        rule.waitForIdle()
        rule.onNodeWithText("Remover").assertDoesNotExist()
    }

    @Test
    fun segurarOVazioFuncionaDepoisDoBotaoDeInicio() {
        settings = MuryoSettings(home = base.copy(search = SearchPlace.HIDDEN, dockEnabled = false, clockEnabled = false))
        var presses by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalHomePresses provides presses) {
                MuryoTheme(settings, null, null) { HomeScreen(settings, apps, onEvent = { events += it }) }
            }
        }
        val screen = rule.onRoot()
        screen.performTouchInput { longClick(center) }
        rule.onNodeWithText("Configurações").assertIsDisplayed()
        presses++
        rule.waitForIdle()
        rule.onNodeWithText("Configurações").assertDoesNotExist()
        rule.onRoot().performTouchInput { longClick(center) }
        rule.onNodeWithText("Configurações").assertIsDisplayed()
    }

    @Test
    fun talkBackAbreAGavetaSemGesto() {
        settings = settings.copy(home = base.copy(search = SearchPlace.HIDDEN))
        show()
        val action = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).fetchSemanticsNode()
            .config[SemanticsActions.CustomActions].single { it.label == "Abrir a gaveta" }
        rule.runOnIdle { action.action() }
        assertEquals(listOf<HomeEvent>(HomeEvent.OpenDrawer), events)
    }

    @Test
    fun nomesDaFileiraNaoDependemDaGaveta() {
        settings = settings.copy(home = base.copy(rowEnabled = true), drawer = settings.drawer.copy(showLabels = false))
        show()
        rule.onNodeWithText("Agenda", useUnmergedTree = true).assertIsDisplayed()
        settings = settings.copy(home = settings.home.copy(rowLabels = false))
        rule.waitForIdle()
        rule.onNodeWithText("Agenda", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun corDoRelogioSoValeComAlgoNaTela() {
        val dark = HomeSettings(clockColor = ClockColor.DARK)
        assertEquals(ClockColor.DARK, dark.shownClockColor)
        assertEquals(ClockColor.DARK, dark.copy(clockEnabled = false, rowEnabled = true).shownClockColor)
        assertEquals(ClockColor.AUTO, dark.copy(clockEnabled = false).shownClockColor)
    }

    @Test
    fun inicioDuranteOArrasteNaoAbreAGaveta() {
        var presses by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalHomePresses provides presses) {
                MuryoTheme(settings, null, null) { HomeScreen(settings, emptyMap(), { events += it }) }
            }
        }
        rule.onRoot().performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, -100f)) } }
        rule.runOnIdle { presses++ }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(emptyList<HomeEvent>(), events)
    }

    @Test
    fun sombraDasLetrasSegueAEscolha() {
        val ink = wallpaperInk(darkText = false)
        assertEquals(ink, ink.withShadow(TextShadow.AUTO, 0.5f))
        assertEquals(Shadow.None, ink.withShadow(TextShadow.NONE, 1f).shadow)
        assertEquals(Shadow.None, ink.withShadow(TextShadow.DARK, 0f).shadow)
        fun alpha(strength: Float) = ink.withShadow(TextShadow.LIGHT, strength).shadow.color
        assertEquals(1f, alpha(0.5f).red)
        assertTrue(alpha(0.2f).alpha < alpha(0.5f).alpha && alpha(0.5f).alpha < alpha(1f).alpha)
        // A cor das letras não muda.
        assertEquals(ink.color, ink.withShadow(TextShadow.DARK, 1f).color)
    }

    /** Distância entre os meios de dois apps, em pixels. */
    private fun gap(a: String, b: String): Offset {
        fun center(name: String) = rule.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot.center
        return center(b) - center(a)
    }

    @Test
    fun menosEspacoJuntaOsIconesSemEncostar() {
        settings = MuryoSettings(
            home = HomeSettings(dockApps = entries.take(2).map { it.key })
                .put(SlotRef(Slots.GRID, 0), entries[2].key).put(SlotRef(Slots.GRID, 7), entries[3].key),
        )
        show()
        val wideGrid = gap("E-mail", "Galeria")
        val wideDock = gap("Agenda", "Câmera")
        settings = settings.copy(iconSpacing = 0f)
        rule.waitForIdle()
        val grid = gap("E-mail", "Galeria")
        val dock = gap("Agenda", "Câmera")
        val icon = settings.drawer.iconSizeDp * 2.625f
        assertTrue("$wideGrid $grid", grid.x < wideGrid.x && grid.y < wideGrid.y && grid.x > 3 * icon && grid.y > icon)
        assertTrue("$wideDock $dock", dock.x < wideDock.x && dock.x > icon)
        // A grade continua no meio da tela.
        val first = rule.onNodeWithTag("grade-0").fetchSemanticsNode().boundsInRoot
        val last = rule.onNodeWithTag("grade-3").fetchSemanticsNode().boundsInRoot
        assertEquals(first.left, rule.onRoot().fetchSemanticsNode().size.width - last.right, 4f)
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test
    fun menosEspacoNaoEncolheOsWidgets() {
        // Um widget no alto, da largura toda, e outro mais abaixo, com um app do lado.
        val home = HomeSettings(
            widgets = listOf(HomeWidget(-1, 0, 4, 1, OwnWidget(OwnKind.CLOCK)), HomeWidget(-2, 8, 2, 2, OwnWidget(OwnKind.DATE))),
        )
        settings = MuryoSettings(home = home.put(SlotRef(Slots.GRID, 4), entries[2].key).put(SlotRef(Slots.GRID, 5), entries[3].key))
        show()
        val top = bounds("widget--1")
        val side = bounds("widget--2")
        val icons = gap("E-mail", "Galeria")
        settings = settings.copy(iconSpacing = 0f)
        rule.waitForIdle()
        assertEquals("o de cima nem se mexe", top, bounds("widget--1"))
        assertEquals(side.size, bounds("widget--2").size)
        assertTrue("os ícones se juntam", gap("E-mail", "Galeria").x < icons.x)
        // Nada fica por cima de nada.
        assertTrue(top.bottom <= bounds("grade-4").top + 1)
        assertTrue(bounds("grade-4").bottom <= bounds("widget--2").top + 1)
        assertTrue(bounds("widget--2").right <= bounds("grade-10").left + 1)
        assertTrue(bounds("widget--2").bottom <= bounds("grade-16").top + 1)
    }
}
