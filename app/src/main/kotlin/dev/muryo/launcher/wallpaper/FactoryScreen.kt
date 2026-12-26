package dev.muryo.launcher.wallpaper

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.settings.ActionRow
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val COLUMNS = 3
private const val THUMBNAIL_WIDTH = 360

// Duas por vez: as imagens são grandes e o celular pode ser fraco.
private val decoding = Dispatchers.IO.limitedParallelism(2)

/** As imagens de fábrica, separadas por quem as fez, e os apps de wallpaper do próprio celular. */
@Composable
fun FactoryScreen(
    images: List<FactoryWallpaper>,
    apps: List<WallpaperPicker>,
    onImage: (FactoryWallpaper) -> Unit,
    onApp: (WallpaperPicker) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnails = remember(images) { mutableStateMapOf<String, ImageBitmap>() }
    val colors = LocalColors.current
    val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.titlecase(Locale.ROOT) }
    LazyVerticalGrid(
        GridCells.Fixed(COLUMNS), modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                stringResource(R.string.factory_wallpapers), Modifier.padding(8.dp).semantics { heading() },
                color = Color(colors.text), style = MaterialTheme.typography.titleLarge,
            )
        }
        var number = 0
        for ((maker, group) in images.groupBy { it.maker }) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    when (maker) {
                        Maker.ANDROID -> stringResource(R.string.factory_android)
                        Maker.SAMSUNG -> stringResource(R.string.factory_from, "Samsung")
                        Maker.PHONE -> stringResource(R.string.factory_from, manufacturer)
                    },
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp).semantics { heading() },
                    color = Color(colors.accent), style = MaterialTheme.typography.labelLarge,
                )
            }
            val first = number
            number += group.size
            items(group, key = { it.id }) { image ->
                val name = stringResource(R.string.factory_number, first + group.indexOf(image) + 1)
                LaunchedEffect(image.id) {
                    if (image.id !in thumbnails) {
                        withContext(decoding) { image.thumbnail(THUMBNAIL_WIDTH) }?.let { thumbnails[image.id] = it.asImageBitmap() }
                    }
                }
                Box(
                    Modifier.aspectRatio(9f / 19.5f).clip(RoundedCornerShape(12.dp)).background(Color(colors.surface2))
                        .clickable { onImage(image) }.semantics { contentDescription = name },
                ) {
                    thumbnails[image.id]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
        }
        for (app in apps) {
            item(span = { GridItemSpan(maxLineSpan) }) { ActionRow(stringResource(R.string.factory_open, app.label)) { onApp(app) } }
        }
        if (images.isEmpty() && apps.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(stringResource(R.string.factory_none), Modifier.padding(8.dp), color = Color(colors.text))
            }
        }
    }
}
