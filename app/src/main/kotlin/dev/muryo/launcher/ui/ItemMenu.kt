package dev.muryo.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.theme.readableText

/** Quanto da cor de destaque entra no fundo dos atalhos. */
private const val SHORTCUT_TINT = 0.28f

class MenuItem(val label: String, val alert: Boolean = false, val action: () -> Unit)

/** Menu com a superfície e as bordas do tema. */
@Composable
fun ItemMenu(open: Boolean, onDismiss: () -> Unit, items: List<MenuItem>, offset: DpOffset = DpOffset.Zero, app: AppKey? = null) {
    val shortcuts = if (open && app != null) shortcutItems(app) ?: return else emptyList()
    val paint = LocalPaintIcon.current.takeIf { app != null }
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
        @Composable
        fun line(item: MenuItem, ink: Int) = DropdownMenuItem(
            text = { scaled { Text(item.label, color = Color(ink)) } },
            onClick = {
                onDismiss()
                item.action()
            },
        )
        // Os atalhos do próprio app vêm primeiro, num fundo de outra cor: não se confundem com o que é do launcher.
        if (shortcuts.isNotEmpty()) {
            val fill = lerp(Color(colors.surface), Color(colors.accent), SHORTCUT_TINT)
            val ink = readableText(colors.text, listOf(fill.toArgb()))
            Column(
                Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(LocalBorders.current.cornerDp.coerceAtMost(16f).dp)).background(fill).testTag("atalhos"),
            ) { for (item in shortcuts) line(item, ink) }
        }
        if (app != null && paint != null) line(MenuItem(stringResource(R.string.paint_icon)) { paint(app) }, colors.text)
        for (item in items) line(item, if (item.alert) colors.alert else colors.text)
    }
}
