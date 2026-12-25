package dev.muryo.launcher.ui.settings

import dev.muryo.launcher.settings.spaced
import dev.muryo.launcher.settings.ICON_SIZE_RANGE
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.settings.IconShape
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.TextShadow
import dev.muryo.launcher.settings.folderId
import dev.muryo.launcher.ui.AppIcon
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.clockInk
import dev.muryo.launcher.ui.panelShape
import dev.muryo.launcher.ui.themedPanel
import dev.muryo.launcher.ui.withShadow
import kotlin.math.roundToInt

private const val SAMPLE = 5

/** [packs] é `null` enquanto a lista é lida. */
@Composable
fun IconSection(settings: MuryoSettings, onUpdate: SettingsUpdate, packs: List<IconPackInfo>?, badges: Boolean = false, onBadges: () -> Unit = {}) {
    IconSizes(settings, onUpdate)

    ChoiceRow(
        stringResource(R.string.icon_shape),
        listOf(
            IconShape.AUTO to stringResource(R.string.shape_auto),
            IconShape.CIRCLE to stringResource(R.string.shape_circle),
            IconShape.PEBBLE to stringResource(R.string.shape_pebble),
            IconShape.SQUIRCLE to stringResource(R.string.shape_squircle),
            IconShape.ROUNDED to stringResource(R.string.shape_rounded),
            IconShape.SQUARE to stringResource(R.string.shape_square),
            IconShape.DROP to stringResource(R.string.shape_drop),
            IconShape.HEXAGON to stringResource(R.string.shape_hexagon),
            IconShape.NONE to stringResource(R.string.shape_none),
        ),
        settings.iconShape,
        hint = stringResource(R.string.icon_shape_hint),
    ) { shape -> onUpdate { it.copy(iconShape = shape) } }

    ShadowOptions(settings, onUpdate)

    SwitchRow(
        stringResource(R.string.tint_icons), settings.tintIcons, stringResource(R.string.tint_icons_hint),
    ) { on -> onUpdate { it.copy(tintIcons = on) } }

    // Quem liga e desliga é o Android, na tela dele.
    SwitchRow(stringResource(R.string.badges), badges, stringResource(R.string.badges_hint)) { onBadges() }

    Heading(stringResource(R.string.icon_pack))
    RadioRow(stringResource(R.string.icons_original), settings.iconPack == null) { onUpdate { it.copy(iconPack = null) } }
    for (pack in packs.orEmpty()) {
        RadioRow(pack.label, settings.iconPack == pack.packageName) { onUpdate { it.copy(iconPack = pack.packageName) } }
    }
    val missing = settings.iconPack?.takeIf { chosen -> packs != null && packs.none { it.packageName == chosen } }
    if (missing != null) RadioRow(missing, selected = true, hint = stringResource(R.string.pack_missing)) {}
    if (packs?.isEmpty() == true) Hint(stringResource(R.string.no_packs))
}

/** Tamanho e espaço, com uma amostra que acompanha o dedo. */
@Composable
private fun IconSizes(settings: MuryoSettings, onUpdate: SettingsUpdate) {
    var size by remember(settings.drawer.iconSizeDp) { mutableFloatStateOf(settings.drawer.iconSizeDp.toFloat()) }
    var spacing by remember(settings.iconSpacing) { mutableFloatStateOf(settings.iconSpacing) }
    val sample = (settings.home.dockApps.orEmpty() + settings.home.rowApps).filterNotNull().filter { it.folderId == null }.distinct().take(SAMPLE)
    if (sample.isNotEmpty()) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).themedPanel()
                .padding(vertical = 12.dp).clearAndSetSemantics {},
        ) {
            val full = maxWidth.value / sample.size
            val icon = size.coerceAtMost(full - 4)
            val place = settings.copy(iconSpacing = spacing).spaced(icon + 10, full)
            Row(Modifier.fillMaxWidth(), Arrangement.Center) {
                for (key in sample) Box(Modifier.width(place.dp), Alignment.Center) { AppIcon(key, icon.roundToInt()) }
            }
        }
    }
    SliderRow(
        stringResource(R.string.icon_size), settings.drawer.iconSizeDp.toFloat(),
        ICON_SIZE_RANGE.first.toFloat()..ICON_SIZE_RANGE.last.toFloat(),
        format = { "${it.roundToInt()} dp" },
        onPreview = { size = it },
    ) { chosen -> onUpdate { it.copy(drawer = it.drawer.copy(iconSizeDp = chosen.roundToInt())) } }
    SliderRow(
        stringResource(R.string.icon_spacing), settings.iconSpacing, 0f..1f,
        format = { "${(it * 100).roundToInt()}%" },
        onPreview = { spacing = it },
    ) { chosen -> onUpdate { it.copy(iconSpacing = chosen) } }
    Hint(stringResource(R.string.icon_spacing_hint))
}

private val PALE = Color(0xFFEFE3C8)
private val DEEP = Color(0xFF12382F)

/** O que fica atrás das letras da tela inicial, com uma amostra sobre claro e sobre escuro. */
@Composable
private fun ShadowOptions(settings: MuryoSettings, onUpdate: SettingsUpdate) {
    ChoiceRow(
        stringResource(R.string.text_shadow),
        listOf(
            TextShadow.AUTO to stringResource(R.string.shadow_auto),
            TextShadow.DARK to stringResource(R.string.shadow_dark),
            TextShadow.LIGHT to stringResource(R.string.shadow_light),
            TextShadow.NONE to stringResource(R.string.shadow_none),
        ),
        settings.textShadow,
        hint = stringResource(R.string.text_shadow_hint),
    ) { shadow -> onUpdate { it.copy(textShadow = shadow) } }
    var strength by remember(settings.shadowStrength) { mutableFloatStateOf(settings.shadowStrength) }
    if (settings.textShadow != TextShadow.NONE) {
        SliderRow(
            stringResource(R.string.shadow_strength), settings.shadowStrength, 0f..1f,
            format = { "${(it * 100).roundToInt()}%" },
            onPreview = { strength = it },
        ) { chosen -> onUpdate { it.copy(shadowStrength = chosen) } }
    }
    val ink = clockInk(settings.home.clockColor, settings.knownWallpaper?.light == true, LocalColors.current.accent)
        .withShadow(settings.textShadow, strength)
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).clip(panelShape()).clearAndSetSemantics {}) {
        for (back in listOf(PALE, DEEP)) {
            Text(
                stringResource(R.string.shadow_sample), Modifier.weight(1f).background(back).padding(vertical = 18.dp),
                color = ink.color, textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.labelMedium.copy(shadow = ink.shadow),
            )
        }
    }
}
