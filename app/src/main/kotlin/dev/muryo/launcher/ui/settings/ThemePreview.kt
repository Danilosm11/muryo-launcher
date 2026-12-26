package dev.muryo.launcher.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.MuryoTheme
import dev.muryo.launcher.settings.ThemeColors
import dev.muryo.launcher.ui.LocalBorders
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.LocalFinish
import dev.muryo.launcher.ui.themedBackground
import dev.muryo.launcher.ui.themedPanel
import dev.muryo.launcher.wallpaper.themeWallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Uma tela inicial em miniatura com as cores e bordas de [theme]. */
@Composable
fun ThemePreview(theme: MuryoTheme, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalColors provides theme.colors, LocalBorders provides theme.borders, LocalFinish provides theme.finish) {
        val colors = theme.colors
        Column(
            modifier.fillMaxWidth().themedBackground().padding(16.dp).clearAndSetSemantics {},
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth().themedPanel().padding(12.dp), Arrangement.SpaceEvenly) {
                for (color in listOf(colors.accent, colors.surface2, colors.text, colors.alert)) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Color(color)))
                }
            }
            Box(Modifier.fillMaxWidth().themedPanel().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(stringResource(R.string.search_apps), color = Color(colors.text), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

private const val PREVIEW_WIDTH = 270
private const val PREVIEW_HEIGHT = 480

/** O wallpaper do tema especial com um dock de exemplo por cima. */
@Composable
fun SpecialPreview(theme: MuryoTheme, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, theme.id) {
        value = withContext(Dispatchers.Default) { themeWallpaper(theme.id, PREVIEW_WIDTH, PREVIEW_HEIGHT)?.asImageBitmap() }
    }
    val colors = theme.colors
    CompositionLocalProvider(LocalColors provides colors, LocalBorders provides theme.borders, LocalFinish provides theme.finish) {
        Box(
            modifier.heightIn(max = 340.dp).aspectRatio(PREVIEW_WIDTH / PREVIEW_HEIGHT.toFloat()).clip(RoundedCornerShape(16.dp))
                .background(Color(colors.background)).testTag("prévia").clearAndSetSemantics {},
            Alignment.BottomCenter,
        ) {
            image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Row(Modifier.padding(10.dp).fillMaxWidth().themedPanel().padding(8.dp), Arrangement.SpaceEvenly) {
                for (color in listOf(colors.accent, colors.surface2, colors.text, colors.alert)) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(Color(color)))
                }
            }
        }
    }
}

/** As cores principais do tema, em bolinhas. */
@Composable
fun Swatches(colors: ThemeColors) {
    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp), verticalAlignment = Alignment.CenterVertically) {
        for (color in listOf(colors.background, colors.surface, colors.accent, colors.text)) Swatch(color, 22)
    }
}
