package dev.muryo.launcher.fonts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.font.FontFamily
import dev.muryo.launcher.settings.MuryoSettings

data class LoadedFonts(val launcher: FontFamily?, val clock: FontFamily?)

/** `null` só até a primeira leitura; ao trocar, a fonte antiga fica até a nova estar pronta. */
@Composable
fun loadFonts(store: FontStore, settings: MuryoSettings): LoadedFonts? {
    val launcherId = settings.launcherFontId
    val clockId = settings.clockFontId
    val system = LoadedFonts(null, null).takeIf { launcherId == null && clockId == null }
    val fonts by produceState(system, launcherId, clockId) {
        value = LoadedFonts(launcherId?.let { store.family(it) }, clockId?.let { store.family(it) })
    }
    return fonts
}
