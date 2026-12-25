package dev.muryo.launcher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.GRID_ROWS
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.widgets.Widgets

val LocalWidgets = staticCompositionLocalOf<Widgets?> { null }

/** Um widget de outro app. Tocar é com ele; segurar abre o menu, e segurar e mover arrasta. */
@Composable
internal fun WidgetBox(widget: HomeWidget, onEvent: (HomeEvent) -> Unit, modifier: Modifier) {
    var menu by remember(LocalHomePresses.current) { mutableStateOf(false) }
    val drag = LocalHomeDrag.current
    val haptic = LocalHapticFeedback.current
    val options = stringResource(R.string.widget_options)
    val held by rememberUpdatedState {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menu = true
        drag?.arm(DragItem(null, from = null, widget = widget)) { menu = false }
        Unit
    }
    Box(
        modifier.testTag("widget-${widget.id}")
            .graphicsLayer { alpha = if (drag?.item?.widget?.id == widget.id) 0.3f else 1f }
            .semantics { customActions = listOf(CustomAccessibilityAction(options) { menu = true; true }) }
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
                    held()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        WidgetContent(widget)
        ItemMenu(
            open = menu,
            onDismiss = { menu = false },
            items = buildList {
                add(MenuItem(stringResource(R.string.slot_remove)) { onEvent(HomeEvent.RemoveWidget(widget.id)) })
                @Composable
                fun size(label: Int, columns: Int, rows: Int, possible: Boolean) {
                    if (possible) add(MenuItem(stringResource(label)) { onEvent(HomeEvent.ResizeWidget(widget.id, columns, rows)) })
                }
                size(R.string.widget_wider, 1, 0, widget.columns < GRID_COLUMNS)
                size(R.string.widget_narrower, -1, 0, widget.columns > 1)
                size(R.string.widget_taller, 0, 1, widget.rows < GRID_ROWS)
                size(R.string.widget_shorter, 0, -1, widget.rows > 1)
            },
        )
    }
}

@Composable
private fun WidgetContent(widget: HomeWidget) {
    val widgets = LocalWidgets.current
    val view = remember(widgets, widget.id) { widgets?.view(widget.id) }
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
