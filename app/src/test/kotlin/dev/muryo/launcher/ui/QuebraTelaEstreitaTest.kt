package dev.muryo.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.BuiltInTheme
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.ImportedFont
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.ThemeOrigin
import dev.muryo.launcher.ui.settings.AnimationSection
import dev.muryo.launcher.ui.settings.ColorEditor
import dev.muryo.launcher.ui.settings.DrawerSection
import dev.muryo.launcher.ui.settings.FontSection
import dev.muryo.launcher.ui.settings.HomeSection
import dev.muryo.launcher.ui.settings.IconSection
import dev.muryo.launcher.ui.settings.SettingsRoot
import dev.muryo.launcher.ui.settings.ThemeSection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuebraTelaEstreitaTest {
    @get:Rule val rule = createComposeRule()
    private var screen by mutableStateOf<@Composable () -> Unit>({})
    private var systemScale by mutableStateOf(1f)

    private fun start() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        android.provider.Settings.System.putString(context.contentResolver, "time_12_24", "24")
        compose()
    }

    private fun compose() = rule.setContent {
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, systemScale)) { key(screen) { screen() } }
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)

    /** Textos cortados, palavras partidas e nós que saem pela lateral ou se achatam. */
    private fun problems(vertical: Boolean): List<String> {
        rule.waitForIdle()
        val root = rule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val out = mutableListOf<String>()
        for (n in all(root)) {
            val b = n.positionInRoot
            if (b.x < -1 || b.x + n.size.width > root.size.width + 1) out += "sai pela lateral: ${n.config.toString().take(90)}"
            if (vertical && (b.y < -1 || b.y + n.size.height > root.size.height + 1)) out += "sai por baixo: ${n.config.toString().take(90)}"
            val layouts = mutableListOf<TextLayoutResult>()
            rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) }
            for (l in layouts) {
                val t = l.layoutInput.text.text
                // hasVisualOverflow vem sempre verdadeiro por aqui; vale comparar com o tamanho do nó.
                val wide = l.layoutInput.maxLines == 1 && l.multiParagraph.intrinsics.maxIntrinsicWidth > n.size.width + 2
                if (wide || l.multiParagraph.height > n.size.height + 2 || l.didOverflowHeight && l.multiParagraph.didExceedMaxLines) {
                    out += "cortado: '$t' pede ${l.multiParagraph.intrinsics.maxIntrinsicWidth.toInt()}x${l.multiParagraph.height.toInt()} tem ${n.size}"
                }
                for (i in 0 until l.lineCount - 1) {
                    val end = l.getLineEnd(i)
                    if (end in 1 until t.length && t[end - 1].isLetterOrDigit() && t[end].isLetterOrDigit()) out += "palavra partida: '$t' em $end"
                }
            }
        }
        return out.distinct()
    }

    private val entries = listOf("Agenda", "Câmera", "E-mail", "Galeria", "Mapas", "Notas").map { AppEntry(AppKey(it, "M", 0), it) }
    private val home = HomeSettings(dockApps = entries.map { it.key }, rowApps = entries.take(4).map { it.key }, rowEnabled = true, dockCount = 6)

    @Test
    @Config(qualifiers = "w436dp-h970dp-440dpi")
    fun telaInicialNoEdge60Neo() = telaInicial()

    @Test
    @Config(qualifiers = "w436dp-h970dp-440dpi")
    fun configuracoesNoEdge60Neo() = configuracoes()

    @Test
    fun telaInicial() {
        start()
        val found = mutableListOf<String>()
        for (system in listOf(0.8f, 1f, 1.3f, 2f)) for (scale in listOf(0.8f, 1f, 1.4f)) for (search in SearchPlace.entries) {
            systemScale = system
            val s = MuryoSettings(home = home.copy(search = search), textScale = scale)
            screen = { MuryoTheme(s, null, null) { HomeScreen(s, entries.associateBy { it.key }, {}) } }
            problems(vertical = true).filter { p -> entries.none { "'${it.label}'" in p } }.forEach { found += "sistema=$system muryo=$scale busca=$search $it" }
        }
        found.forEach { println("QUEBRA inicial $it") }
        assertEquals("com o texto do sistema em 100%", emptyList<String>(), found.filter { "sistema=1.0" in it })
    }

    @Test
    fun configuracoes() {
        start()
        val theme = BuiltInTheme.copy(id = "t", name = "Catppuccin-Mocha-Blue com um nome bem comprido mesmo", origin = ThemeOrigin.IMPORTED)
        val found = mutableListOf<String>()
        for (system in listOf(1f, 1.3f)) for (scale in listOf(0.8f, 1.4f)) {
            systemScale = system
            val s = MuryoSettings(home = home, textScale = scale, themes = listOf(theme), themeId = "t", fonts = listOf(ImportedFont("f", "Uma fonte com nome muito comprido Regular")))
            val sections: Map<String, @Composable () -> Unit> = mapOf(
                "raiz" to { SettingsRoot(s, {}, {}, {}) }, "inicial" to { HomeSection(s, {}) }, "gaveta" to { DrawerSection(s, {}) },
                "ícones" to { IconSection(s, {}, listOf(IconPackInfo("p", "Pacote de ícones com nome comprido"))) },
                "fonte" to { FontSection(s, {}, emptyMap(), {}, {}) }, "animação" to { AnimationSection(s, {}) },
            )
            for ((name, content) in sections) {
                screen = { MuryoTheme(s, null, null) { Column(Modifier.verticalScroll(rememberScrollState())) { content() } } }
                problems(vertical = false).forEach { found += "$name sistema=$system muryo=$scale $it" }
            }
            screen = { MuryoTheme(s, null, null) { ThemeSection(s, {}, null, {}, {}) } }
            // Um nome importado pode ter uma palavra maior que a linha: quebrar é o certo.
            problems(vertical = false).filterNot { "palavra partida: '${theme.name}'" in it }.forEach { found += "tema sistema=$system muryo=$scale $it" }
            screen = { MuryoTheme(s, null, null) { ColorEditor("Texto", 0, { true }, {}, {}, {}) } }
            problems(vertical = false).forEach { found += "cor sistema=$system muryo=$scale $it" }
        }
        found.forEach { println("QUEBRA config $it") }
        assertEquals(emptyList<String>(), found.filter { "sistema=1.0" in it })
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun relogioNaLarguraDoA16() = clock()

    /** Edge 60 Neo: 1200×2670. */
    @Test
    @Config(qualifiers = "w436dp-h970dp-440dpi")
    fun relogioNaLarguraDoEdge60Neo() = clock()

    private fun clock() {
        start()
        val found = mutableListOf<String>()
        for (system in listOf(1f, 1.3f, 1.5f, 1.7f, 2f)) for (scale in listOf(1f, 1.2f, 1.4f)) {
            systemScale = system
            val s = MuryoSettings(home = home, textScale = scale)
            screen = { MuryoTheme(s, null, null) { HomeScreen(s, entries.associateBy { it.key }, {}) } }
            // Nomes de app compridos demais terminam em reticências de propósito.
            problems(vertical = true).filter { p -> entries.none { "'${it.label}'" in p } }.forEach { found += "sistema=$system muryo=$scale $it" }
        }
        found.forEach { println("QUEBRA A16 $it") }
        assertEquals(emptyList<String>(), found)
    }
}
