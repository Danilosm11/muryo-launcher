package dev.muryo.launcher.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.Gesture
import dev.muryo.launcher.settings.GestureAction
import dev.muryo.launcher.settings.Gestures
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.current

@get:StringRes
internal val GestureAction.title: Int
    get() = when (this) {
        GestureAction.NONE -> R.string.gesture_none
        GestureAction.NOTIFICATIONS -> R.string.gesture_notifications
        GestureAction.LOCK -> R.string.gesture_lock
        GestureAction.SEARCH -> R.string.gesture_search
        GestureAction.DRAWER -> R.string.gesture_drawer
        GestureAction.SETTINGS -> R.string.gesture_settings
        GestureAction.BROWSER -> R.string.gesture_browser
        GestureAction.APP -> R.string.gesture_app
    }

/** [canLock] diz se a permissão de apagar a tela já foi dada; [onAskLock] abre a tela do Android que a dá. */
@Composable
fun GestureSection(settings: MuryoSettings, onUpdate: SettingsUpdate, apps: List<AppEntry>, canLock: Boolean, onAskLock: () -> Unit) {
    val gestures = settings.gestures
    fun change(f: (Gestures) -> Gestures) = onUpdate { it.copy(gestures = f(it.gestures)) }

    Hint(stringResource(R.string.gestures_hint))
    if (!canLock && GestureAction.LOCK in listOf(gestures.doubleTap.action, gestures.swipeDown.action, gestures.swipeRight.action)) {
        ActionRow(stringResource(R.string.allow_lock), stringResource(R.string.allow_lock_hint), onClick = onAskLock)
    }
    GestureChoice(stringResource(R.string.double_tap), gestures.doubleTap, apps) { new -> change { it.copy(doubleTap = new) } }
    GestureChoice(stringResource(R.string.swipe_down), gestures.swipeDown, apps) { new -> change { it.copy(swipeDown = new) } }
    GestureChoice(stringResource(R.string.swipe_right), gestures.swipeRight, apps) { new -> change { it.copy(swipeRight = new) } }
}

@Composable
private fun GestureChoice(title: String, gesture: Gesture, apps: List<AppEntry>, onChange: (Gesture) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val installed = remember(apps) { apps.associateBy { it.key } }
    val app = gesture.app?.let { installed.keys.current(it) }?.let(installed::get)
    ChoiceRow(title, GestureAction.entries.map { it to stringResource(it.title) }, gesture.action) { action ->
        // Só vale depois de escolher o app; senão, o gesto não faria nada.
        if (action == GestureAction.APP && app == null) choosing = true else onChange(gesture.copy(action = action))
    }
    if (gesture.action == GestureAction.APP) {
        ActionRow(stringResource(R.string.gesture_which_app), app?.spoken ?: stringResource(R.string.gesture_no_app)) { choosing = true }
    }
    if (choosing) {
        ThemedDialog(stringResource(R.string.gesture_which_app), stringResource(R.string.ok), { choosing = false }, { choosing = false }, cancel = false) {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(apps) { entry ->
                    RadioRow(entry.label, entry.key == app?.key, description = entry.spoken) {
                        choosing = false
                        onChange(Gesture(GestureAction.APP, entry.key))
                    }
                }
            }
        }
    }
}
