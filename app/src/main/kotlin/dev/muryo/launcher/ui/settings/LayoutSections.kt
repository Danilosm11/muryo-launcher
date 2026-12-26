package dev.muryo.launcher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import dev.muryo.launcher.R
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AnimationSpeed
import dev.muryo.launcher.settings.COLUMN_RANGE
import dev.muryo.launcher.settings.ClockColor
import dev.muryo.launcher.settings.DOCK_RANGE
import dev.muryo.launcher.settings.DrawerLayout
import dev.muryo.launcher.settings.DrawerSettings
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SearchPlace
import dev.muryo.launcher.settings.allCurrent
import dev.muryo.launcher.settings.current
import dev.muryo.launcher.settings.writesOnWallpaper

@Composable
fun HomeSection(settings: MuryoSettings, onUpdate: SettingsUpdate) {
    val home = settings.home
    fun change(f: (HomeSettings) -> HomeSettings) = onUpdate { it.copy(home = f(it.home)) }

    ChoiceRow(
        stringResource(R.string.search),
        listOf(
            SearchPlace.BOTTOM to stringResource(R.string.place_bottom),
            SearchPlace.TOP to stringResource(R.string.place_top),
            SearchPlace.HIDDEN to stringResource(R.string.place_hidden),
        ),
        home.search,
    ) { place -> change { it.copy(search = place) } }
    SwitchRow(stringResource(R.string.lock_home), home.locked, stringResource(R.string.lock_home_hint)) { on -> change { it.copy(locked = on) } }
    SwitchRow(stringResource(R.string.dock), home.dockEnabled) { on -> change { it.copy(dockEnabled = on) } }
    if (home.dockEnabled) {
        ChoiceRow(stringResource(R.string.dock_count), DOCK_RANGE.map { it to "$it" }, home.dockCount) { count ->
            change { it.copy(dockCount = count) }
        }
    }
    SwitchRow(stringResource(R.string.row), home.rowEnabled) { on -> change { it.copy(rowEnabled = on) } }
    SwitchRow(stringResource(R.string.row_labels), home.rowLabels) { on -> change { it.copy(rowLabels = on) } }
    SwitchRow(stringResource(R.string.clock), home.clockEnabled) { on -> change { it.copy(clockEnabled = on) } }
    if (home.writesOnWallpaper) {
        ChoiceRow(
            stringResource(R.string.clock_color),
            listOf(
                ClockColor.AUTO to stringResource(R.string.clock_auto),
                ClockColor.LIGHT to stringResource(R.string.clock_light),
                ClockColor.DARK to stringResource(R.string.clock_dark),
                ClockColor.THEME to stringResource(R.string.clock_theme),
            ),
            home.clockColor,
            hint = stringResource(R.string.clock_color_hint),
        ) { color -> change { it.copy(clockColor = color) } }
    }
}

@Composable
fun DrawerSection(settings: MuryoSettings, onUpdate: SettingsUpdate, apps: List<AppEntry> = emptyList()) {
    val drawer = settings.drawer
    fun change(f: (DrawerSettings) -> DrawerSettings) = onUpdate { it.copy(drawer = f(it.drawer)) }

    ChoiceRow(
        stringResource(R.string.format),
        listOf(DrawerLayout.GRID to stringResource(R.string.grid), DrawerLayout.LIST to stringResource(R.string.list)),
        drawer.layout,
    ) { layout -> change { it.copy(layout = layout) } }
    ChoiceRow(
        stringResource(R.string.search),
        listOf(
            SearchPlace.BOTTOM to stringResource(R.string.place_bottom),
            SearchPlace.TOP to stringResource(R.string.place_top),
        ),
        drawer.search,
    ) { place -> change { it.copy(search = place) } }
    if (drawer.layout == DrawerLayout.GRID) {
        ChoiceRow(stringResource(R.string.columns), COLUMN_RANGE.map { it to "$it" }, drawer.columns) { count ->
            change { it.copy(columns = count) }
        }
        SwitchRow(stringResource(R.string.show_labels), drawer.showLabels) { on -> change { it.copy(showLabels = on) } }
    }
    SwitchRow(stringResource(R.string.recents), drawer.recents, stringResource(R.string.recents_hint)) { on -> change { it.copy(recents = on) } }
    SwitchRow(stringResource(R.string.letters), drawer.letters, stringResource(R.string.letters_hint)) { on -> change { it.copy(letters = on) } }

    val installed = remember(apps) { apps.mapTo(HashSet()) { it.key } }
    val hiddenKeys = installed.allCurrent(settings.hiddenApps, settings.hiddenAlone)
    val hidden = apps.filter { it.key in hiddenKeys }
    Heading(stringResource(R.string.hidden_apps))
    Hint(stringResource(if (hidden.isEmpty()) R.string.hidden_none else R.string.hidden_hint))
    for (app in hidden) ActionRow(app.spoken) {
        onUpdate { all ->
            val left = all.hiddenApps.filterTo(HashSet()) { installed.current(it) != app.key }
            all.copy(hiddenApps = left, hiddenAlone = all.hiddenAlone intersect left)
        }
    }
}

@Composable
fun AnimationSection(settings: MuryoSettings, onUpdate: SettingsUpdate) {
    ChoiceRow(
        stringResource(R.string.speed),
        listOf(
            AnimationSpeed.NORMAL to stringResource(R.string.speed_normal),
            AnimationSpeed.FAST to stringResource(R.string.speed_fast),
            AnimationSpeed.OFF to stringResource(R.string.speed_off),
        ),
        settings.animation,
    ) { speed -> onUpdate { it.copy(animation = speed) } }
}
