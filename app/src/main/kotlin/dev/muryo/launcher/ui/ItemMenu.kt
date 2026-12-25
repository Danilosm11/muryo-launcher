package dev.muryo.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.settings.AppKey

class MenuItem(val label: String, val alert: Boolean = false, val action: () -> Unit)

/** Menu com a superfície e as bordas do tema. */
@Composable
fun ItemMenu(open: Boolean, onDismiss: () -> Unit, items: List<MenuItem>, offset: DpOffset = DpOffset.Zero, app: AppKey? = null) {
    // Os atalhos do app vêm primeiro.
    val all = if (open && app != null) (shortcutItems(app) ?: return) + items else items
    val colors = LocalColors.current
    val width = LocalBorders.current.widthDp
    val scaled = keepTextScale()
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        offset = offset,
        shape = panelShape(),
        containerColor = Color(colors.surface),
        border = if (width > 0f) BorderStroke(width.dp, Color(colors.border)) else null,
    ) {
        for (item in all) {
            DropdownMenuItem(
                text = { scaled { Text(item.label, color = Color(if (item.alert) colors.alert else colors.text)) } },
                onClick = {
                    onDismiss()
                    item.action()
                },
            )
        }
    }
}
