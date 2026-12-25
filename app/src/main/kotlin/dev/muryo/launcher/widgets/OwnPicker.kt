package dev.muryo.launcher.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.OwnKind
import dev.muryo.launcher.settings.OwnWidget
import dev.muryo.launcher.settings.Stopwatch
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.LocalWallpaperInk
import dev.muryo.launcher.ui.OwnWidgetView
import dev.muryo.launcher.ui.WallpaperInk
import dev.muryo.launcher.ui.settings.ChoiceRow
import dev.muryo.launcher.ui.settings.Heading
import dev.muryo.launcher.ui.title

private const val CELL_WIDTH = 72
private const val CELL_HEIGHT = 68

/** Os widgets do Muryo, cada um já desenhado no estilo escolhido. */
@Composable
internal fun OwnPicker(onChoose: (OwnKind, WidgetLook) -> Unit) {
    var look by rememberSaveable { mutableStateOf(WidgetLook.THEME) }
    val colors = LocalColors.current
    Column {
        Heading(stringResource(R.string.own_widgets))
        ChoiceRow(stringResource(R.string.widget_look), WidgetLook.entries.map { it to stringResource(it.title) }, look) { look = it }
        // Aqui não há wallpaper atrás do estilo que escreve direto nele.
        CompositionLocalProvider(LocalWallpaperInk provides WallpaperInk(Color(colors.text), Shadow.None)) {
            for (kind in OwnKind.entries) {
                Row(
                    Modifier.fillMaxWidth().testTag("nosso-$kind").clickable { onChoose(kind, look) }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size((CELL_WIDTH * 2).dp, (CELL_HEIGHT * kind.rows).dp).clearAndSetSemantics {}, Alignment.Center) {
                        OwnWidgetView(OwnWidget(kind, look, Stopwatch(before = 83_400)), Modifier.size((CELL_WIDTH * kind.columns).dp, (CELL_HEIGHT * kind.rows).dp))
                    }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(stringResource(kind.title), color = Color(colors.text))
                        Text(
                            stringResource(R.string.widget_size, kind.columns, kind.rows),
                            color = Color(colors.text).copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
