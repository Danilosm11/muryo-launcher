package dev.muryo.launcher.ui

import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.settings.resizeWidget
import dev.muryo.launcher.settings.stepWidget
import dev.muryo.launcher.ui.settings.RadioRow
import dev.muryo.launcher.ui.settings.ThemedDialog
import dev.muryo.launcher.widgets.Widgets

val LocalWidgets = staticCompositionLocalOf<Widgets?> { null }

/** Um widget, de outro app ou do Muryo. Tocar é com ele; segurar abre o menu, e segurar e mover arrasta. */
@Composable
internal fun WidgetBox(home: HomeSettings, widget: HomeWidget, installed: Set<AppKey>, onEvent: (HomeEvent) -> Unit, modifier: Modifier) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val drag = LocalHomeDrag.current
    val haptic = LocalHapticFeedback.current
    val options = stringResource(R.string.widget_options)
    val widgets = LocalWidgets.current
    val own = widget.own
    val view = remember(widgets, widget.id) { if (own == null) widgets?.view(widget.id) else null }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var styling by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val name = own?.let { stringResource(it.kind.title) } ?: remember(view) { widgets?.name(widget.id) } ?: stringResource(R.string.widget)
    val context = LocalContext.current
    val locked = LocalHomeLocked.current
    val held by rememberUpdatedState { by: PointerId ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menu = true
        if (!locked) drag?.arm(DragItem(null, from = null, widget = widget), by) { menu = false }
        Unit
    }
    Box(
        modifier.testTag("widget-${widget.id}").onSizeChanged { box = it }
            .graphicsLayer { alpha = if (drag?.item?.widget?.id == widget.id) 0.3f else 1f }
            // Segurar aqui não é segurar a tela inicial, que abriria o menu dela junto.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
            .semantics {
                contentDescription = name
                customActions = listOf(CustomAccessibilityAction(options) { menu = true; true })
            }
            .pointerInput(widget.id) {
                awaitEachGesture {
                    // Antes do widget, que ficaria com todos os toques.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val left = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (true) {
                            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                        }
                    }
                    if (left != null) return@awaitEachGesture
                    held(down.id)
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        if (own == null) {
            WidgetContent(view)
        } else {
            OwnWidgetView(
                own, onToggle = { onEvent(HomeEvent.ToggleStopwatch(widget.id, momentNow(context))) },
                onReset = { onEvent(HomeEvent.ResetStopwatch(widget.id)) },
            )
        }
        ItemMenu(
            open = menu,
            onDismiss = { menu = false },
            items = if (locked) listOf(unlockItem(onEvent)) else buildList {
                add(MenuItem(stringResource(R.string.slot_remove)) { onEvent(HomeEvent.RemoveWidget(widget.id)) })
                if (own != null) add(MenuItem(stringResource(R.string.widget_look_change)) { styling = true })
                @Composable
                fun size(label: Int, columns: Int, rows: Int) {
                    // Menor do que o app do widget aceita, ele apareceria cortado.
                    val least = if (columns + rows < 0) widgets?.leastSize(widget.id) else null
                    if (least != null && columns < 0 && box.width / widget.columns * (widget.columns - 1) < least.width) return
                    if (least != null && rows < 0 && box.height / widget.rows * (widget.rows - 1) < least.height) return
                    if (home.resizeWidget(widget.id, columns, rows, installed) != home) add(MenuItem(stringResource(label)) { onEvent(HomeEvent.ResizeWidget(widget.id, columns, rows)) })
                }
                size(R.string.widget_wider, 1, 0)
                size(R.string.widget_narrower, -1, 0)
                size(R.string.widget_taller, 0, 1)
                size(R.string.widget_shorter, 0, -1)
                @Composable
                fun move(label: Int, columns: Int = 0, rows: Int = 0, pages: Int = 0) {
                    home.stepWidget(widget.id, columns, rows, pages, installed)?.let { to ->
                        add(MenuItem(stringResource(label)) { onEvent(HomeEvent.MoveWidget(widget.id, to)) })
                    }
                }
                move(R.string.slot_left, columns = -1)
                move(R.string.slot_right, columns = 1)
                move(R.string.slot_up, rows = -1)
                move(R.string.slot_down, rows = 1)
                move(R.string.slot_page_before, pages = -1)
                move(R.string.slot_page_after, pages = 1)
            },
        )
        // O estilo muda na hora, atrás da janela.
        if (styling && own != null) {
            ThemedDialog(stringResource(R.string.widget_look), stringResource(R.string.ok), { styling = false }, { styling = false }, cancel = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    for (look in WidgetLook.entries) {
                        RadioRow(stringResource(look.title), look == own.look) { onEvent(HomeEvent.StyleWidget(widget.id, look)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetContent(view: View?) {
    val widgets = LocalWidgets.current
    if (view == null) {
        Box(Modifier.fillMaxSize().padding(4.dp).themedPanel().padding(8.dp), Alignment.Center) {
            Text(stringResource(R.string.widget_gone), color = Color(LocalColors.current.text))
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth.value
        val height = maxHeight.value
        LaunchedEffect(view, width, height) { widgets?.resize(view, width, height) }
        AndroidView({ view }, Modifier.fillMaxSize())
    }
}
