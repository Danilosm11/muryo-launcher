package dev.muryo.launcher.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.sortApps
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class QuebraGavetaTest {
    @get:Rule val rule = createComposeRule()
    private val state = DrawerState()
    private var settings by mutableStateOf(MuryoSettings())
    private var presses by mutableIntStateOf(0)
    private val entries = sortApps((1..90).map { AppEntry(AppKey("p$it", "M", 0), "App %02d".format(it)) })

    /** A mesma ligação da MainActivity. */
    private fun show() = rule.setContent {
        val byKey = entries.associateBy { it.key }
        val index = SearchIndex(entries)
        val height = intArrayOf(2400)
        CompositionLocalProvider(LocalHomePresses provides presses) {
            MuryoTheme(settings, null, null) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        settings, byKey,
                        onEvent = {
                            when (it) {
                                HomeEvent.OpenDrawer -> state.show()
                                HomeEvent.OpenSearch -> state.show(focusSearch = true)
                                is HomeEvent.PickFor -> state.show(DrawerMode.Pick(it.ref))
                                else -> Unit
                            }
                        },
                        onDrag = { state.drag(-it / height[0]) }, onDragCancel = state::settle,
                    )
                    DrawerHost(state) { DrawerScreen(state, settings, index, byKey, emptyMap()) {} }
                }
            }
        }
    }

    /** As páginas da tela inicial também rolam, mas de lado. */
    private val drawerList = hasScrollAction() and !hasSetTextAction() and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun settled(case: String) {
        rule.waitForIdle()
        assertFalse("$case: arrastando sem dedo", state.dragging)
        assertEquals("$case: parou no meio", if (state.open) 1f else 0f, state.progress, 0f)
        if (!state.open) {
            assertEquals(case, "", state.query)
            assertEquals(case, DrawerMode.Browse, state.mode)
        }
    }

    @Test
    fun comandosAleatorios() {
        show()
        for (speed in AnimationSpeed.entries) {
            settings = settings.copy(animation = speed)
            val r = Random(speed.ordinal)
            repeat(80) { n ->
                val log = mutableListOf<String>()
                repeat(r.nextInt(1, 9)) {
                    rule.mainClock.autoAdvance = false
                    rule.runOnUiThread {
                        when (r.nextInt(6)) {
                            0 -> { state.show(); log += "show" }
                            1 -> { state.show(DrawerMode.Pick(SlotRef(Slots.DOCK, 1)), focusSearch = r.nextBoolean()); log += "pick" }
                            2 -> { state.hide(); log += "hide" }
                            3 -> { state.hideNow(); log += "hideNow" }
                            4 -> { val f = r.nextFloat() * 2 - 1; state.drag(f); log += "drag $f" }
                            else -> { state.settle(); log += "settle" }
                        }
                    }
                    rule.mainClock.advanceTimeBy(r.nextLong(0, 300))
                }
                rule.runOnUiThread { if (state.dragging) state.settle() }
                rule.mainClock.autoAdvance = true
                settled("$speed $n $log")
            }
        }
    }

    @Test
    fun dedosAleatorios() {
        show()
        val r = Random(7)
        repeat(120) { n ->
            val log = mutableListOf("aberta=${state.open}")
            val x = r.nextInt(50, 1100).toFloat()
            rule.onRoot().performTouchInput {
                val y = r.nextInt(300, 2200).toFloat()
                log += "desce $y"
                down(0, Offset(x, y))
                repeat(r.nextInt(1, 12)) {
                    val dy = r.nextInt(-400, 400).toFloat()
                    log += "$dy"
                    moveBy(0, Offset(0f, dy), r.nextLong(8, 60))
                }
            }
            when (r.nextInt(5)) {
                0 -> { rule.runOnUiThread { presses++; state.hide() }; log += "início" }
                1 -> { rule.runOnUiThread { state.hideNow() }; log += "saiu" }
                2 -> {
                    log += "2º dedo"
                    rule.onRoot().performTouchInput { down(1, Offset(600f, 1200f)); moveBy(1, Offset(0f, 300f)); up(1) }
                }
            }
            val cancel = r.nextInt(3) == 0
            rule.onRoot().performTouchInput { if (cancel) cancel() else up(0) }
            settled("$n $log cancelado=$cancel")
            if (r.nextInt(3) == 0) rule.runOnUiThread { if (state.open) state.hide() else state.show() }
            rule.waitForIdle()
        }
    }

    /** Dedo puxando a gaveta para baixo enquanto a lista some (busca sem resultado). */
    @Test
    fun listaSomeDuranteOArraste() {
        show()
        rule.runOnIdle { state.show() }
        rule.waitForIdle()
        val list = rule.onNode(drawerList)
        list.performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, 100f)) } }
        rule.waitForIdle()
        assertTrue("o arraste não começou ${state.progress}", state.dragging)
        rule.runOnUiThread { state.query = "xyz" }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { up() }
        settled("lista sumiu, progresso ${state.progress}")
    }

    /** O mesmo, trocando grade por lista durante o arraste. */
    @Test
    fun listaTrocaDuranteOArraste() {
        show()
        rule.runOnIdle { state.show() }
        rule.waitForIdle()
        rule.onNode(drawerList)
            .performTouchInput { down(center); repeat(6) { moveBy(Offset(0f, 100f)) } }
        rule.waitForIdle()
        rule.runOnUiThread { state.query = "App 0" }
        rule.waitForIdle()
        rule.onRoot().performTouchInput { up() }
        settled("lista mudou")
    }
}
