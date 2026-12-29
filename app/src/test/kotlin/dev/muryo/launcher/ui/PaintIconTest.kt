package dev.muryo.launcher.ui

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.apps.AppShortcut
import dev.muryo.launcher.icons.AppFilter
import dev.muryo.launcher.icons.AppIcons
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.icons.PackSource
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.IconColor
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.json
import dev.muryo.launcher.settings.paintIcon
import dev.muryo.launcher.theme.toHex
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class PaintIconTest {
    @get:Rule val rule = createComposeRule()

    private val bank = AppKey("banco", "banco.Main", 0)
    private val mail = AppKey("email", "email.Main", 0)
    private val apps = mapOf(bank to AppEntry(bank, "Banco"), mail to AppEntry(mail, "E-mail"))
    private val red = 0xFFF44336.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private var settings by mutableStateOf(
        MuryoSettings(home = HomeSettings(dockApps = listOf(bank, mail), clockEnabled = false), animation = AnimationSpeed.OFF),
    )
    private val opened = mutableListOf<String>()

    private object NoPacks : PackSource {
        override suspend fun installed() = emptyList<IconPackInfo>()
        override suspend fun load(packageName: String): AppFilter? = null
        override fun drawable(packageName: String, name: String) = null
    }

    /** Todo ícone é um quadrado branco: pintado, fica exatamente da cor escolhida. */
    private object Squares : AppIcons {
        override fun original(key: AppKey) = ColorDrawable(0xFFFFFFFF.toInt())
        override fun badge(key: AppKey, bitmap: Bitmap) = bitmap
    }

    private fun show(canPaint: Boolean = true) {
        val loader = IconLoader(NoPacks, Squares, { 2f })
        val shortcuts = ShortcutHost({ if (it == bank) listOf(AppShortcut("pix", "Pix"), AppShortcut("extrato", "Extrato")) else emptyList() }) { _, id -> opened += id }
        rule.setContent {
            CompositionLocalProvider(LocalIconLoader provides loader, LocalShortcuts provides shortcuts) {
                MuryoTheme(settings, null, null) {
                    val paint: (AppKey, Int?) -> Unit = { key, color -> settings = settings.paintIcon(key, color, apps.keys) }
                    IconPainter(settings.iconColors, apps, paint.takeIf { canPaint }) {
                        Box(Modifier.fillMaxSize().testTag("tela")) { HomeScreen(settings, apps, {}) }
                    }
                }
            }
        }
        settle()
    }

    /** Os ícones são desenhados fora da linha principal. */
    private fun settle() = repeat(15) {
        rule.waitForIdle()
        Thread.sleep(20)
    }

    private fun hold(name: String) {
        rule.onNodeWithContentDescription(name).performTouchInput { longClick() }
        rule.waitForIdle()
    }

    /** A cor no meio do ícone. */
    private fun middle(name: String): Int {
        settle()
        val at = rule.onNodeWithContentDescription(name).fetchSemanticsNode().boundsInRoot.center
        return rule.onNodeWithTag("tela").captureToImage().asAndroidBitmap().getPixel(at.x.toInt(), at.y.toInt())
    }

    /** Com folga: ao fechar a janela, o foco volta ao app e escurece um pouco o lugar dele. */
    private fun assertColor(expected: Int, name: String) {
        val got = middle(name)
        val far = listOf(16, 8, 0).maxOf { abs((expected shr it and 0xFF) - (got shr it and 0xFF)) }
        assertTrue("$name: ${toHex(got)} em vez de ${toHex(expected)}", far <= 40)
    }

    @Test
    fun pintaSoOIconeEscolhidoEDesfaz() {
        show()
        assertColor(white, "Banco")
        hold("Banco")
        rule.onNodeWithText("Pintar ícone").performClick()
        rule.onNodeWithText("Pintar Banco").assertIsDisplayed()
        // Sem cor escolhida, não há o que salvar nem tirar.
        rule.onNodeWithText("Salvar").assertIsNotEnabled()
        rule.onNodeWithText("Tirar a cor").assertDoesNotExist()
        rule.onNodeWithContentDescription("Vermelho").performClick()
        assertEquals("só muda ao salvar", emptyList<IconColor>(), settings.iconColors)
        rule.onNodeWithText("Salvar").performClick()
        assertEquals(listOf(IconColor(bank, red)), settings.iconColors)
        assertColor(red, "Banco")
        assertColor(white, "E-mail")

        hold("Banco")
        rule.onNodeWithText("Pintar ícone").performClick()
        rule.onNodeWithText("Tirar a cor").performClick()
        assertColor(white, "Banco")
    }

    /** Fora da janela: no Robolectric, um campo de texto dentro de uma nunca deixa a tela em repouso. */
    @Test
    fun aceitaQualquerCorPeloCodigo() {
        var color by mutableStateOf<Int?>(null)
        rule.setContent { MuryoTheme(settings, null, null) { PaintChoices(mail, color) { color = it } } }
        rule.onNodeWithText("Escolher outra cor").performClick()
        rule.onNodeWithTag("hex").performTextReplacement("#123456")
        rule.runOnIdle { assertEquals(0xFF123456.toInt(), color) }
        // Um código pela metade não é cor nenhuma: o Salvar fica desligado.
        rule.onNodeWithTag("hex").performTextReplacement("#12")
        rule.runOnIdle { assertEquals(null, color) }
        rule.onNodeWithContentDescription("Verde").performClick()
        rule.runOnIdle { assertEquals(0xFF4CAF50.toInt(), color) }
        rule.onNodeWithTag("hex").assertDoesNotExist()
    }

    @Test
    fun aCorSegueOAppDepoisDeUmaAtualizacao() {
        settings = settings.copy(iconColors = listOf(IconColor(bank.copy(activity = "banco.Antiga"), red)))
        show()
        assertColor(red, "Banco")
        // Pintar de novo troca a cor em vez de guardar duas.
        assertEquals(listOf(IconColor(bank, white)), settings.paintIcon(bank, white, apps.keys).iconColors)
    }

    @Test
    fun aCorFicaGuardada() {
        val painted = settings.paintIcon(bank, 0x00F44336, apps.keys)
        assertEquals("nunca transparente", red, painted.iconColors.single().color)
        assertEquals(painted, json.decodeFromString(MuryoSettings.serializer(), json.encodeToString(MuryoSettings.serializer(), painted)))
    }

    @Test
    fun corIgualAoFundoNaoEscondeODesenho() {
        // Com o desenho encolhido, sobra fundo na beirada do ícone.
        val surface = settings.activeTheme.colors.surface
        settings = settings.copy(iconColors = listOf(IconColor(bank, surface)))
        show()
        val middle = middle("Banco")
        val box = rule.onNodeWithContentDescription("Banco").fetchSemanticsNode().boundsInRoot
        val all = rule.onNodeWithTag("tela").captureToImage().asAndroidBitmap()
        assertNotEquals(middle, all.getPixel(box.center.x.toInt(), box.center.y.toInt() - 43))
    }

    @Test
    fun atalhosDoAppTemFundoDeOutraCor() {
        show()
        hold("Banco")
        val block = rule.onNodeWithTag("atalhos").assertIsDisplayed()
        val fill = block.captureToImage().asAndroidBitmap().let { it.getPixel(it.width - 40, it.height / 2) }
        assertNotEquals(settings.activeTheme.colors.surface, fill)
        val bottom = block.fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(rule.onNodeWithText("Extrato").fetchSemanticsNode().boundsInRoot.bottom <= bottom + 1)
        assertTrue("o que é do launcher fica fora", rule.onNodeWithText("Trocar").fetchSemanticsNode().boundsInRoot.top >= bottom)
        rule.onNodeWithText("Pix").performClick()
        assertEquals(listOf("pix"), opened)
        // Sem atalhos, nada de bloco vazio.
        hold("E-mail")
        rule.onNodeWithText("Trocar").assertIsDisplayed()
        rule.onNodeWithTag("atalhos").assertDoesNotExist()
    }

    @Test
    fun noModoSeguroNaoOferecePintar() {
        show(canPaint = false)
        hold("E-mail")
        rule.onNodeWithText("Trocar").assertIsDisplayed()
        rule.onNodeWithText("Pintar ícone").assertDoesNotExist()
    }
}
