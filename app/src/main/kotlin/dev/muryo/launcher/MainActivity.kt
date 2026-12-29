package dev.muryo.launcher

import android.app.WallpaperManager
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.muryo.launcher.apps.BadgeService
import dev.muryo.launcher.apps.LockService
import dev.muryo.launcher.apps.copyText
import dev.muryo.launcher.apps.openBrowser
import dev.muryo.launcher.apps.openNotifications
import dev.muryo.launcher.apps.searchStore
import dev.muryo.launcher.apps.searchWeb
import dev.muryo.launcher.fonts.loadFonts
import dev.muryo.launcher.safety.HEALTHY_AFTER_MS
import dev.muryo.launcher.settings.AddPlace
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.ClockColor
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SlotRef
import dev.muryo.launcher.settings.Slots
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.dropOn
import dev.muryo.launcher.settings.fillFolder
import dev.muryo.launcher.settings.hide
import dev.muryo.launcher.settings.join
import dev.muryo.launcher.settings.makeFolder
import dev.muryo.launcher.settings.move
import dev.muryo.launcher.settings.moveWidget
import dev.muryo.launcher.settings.paintIcon
import dev.muryo.launcher.settings.placeFor
import dev.muryo.launcher.settings.put
import dev.muryo.launcher.settings.removeWidget
import dev.muryo.launcher.settings.renameFolder
import dev.muryo.launcher.settings.resetStopwatch
import dev.muryo.launcher.settings.resizeWidget
import dev.muryo.launcher.settings.shownClockColor
import dev.muryo.launcher.settings.startFolder
import dev.muryo.launcher.settings.styleWidget
import dev.muryo.launcher.settings.takeOut
import dev.muryo.launcher.settings.takeOutToHome
import dev.muryo.launcher.settings.toggleStopwatch
import dev.muryo.launcher.settings.undoFolder
import dev.muryo.launcher.ui.DragLayer
import dev.muryo.launcher.ui.DrawerEvent
import dev.muryo.launcher.ui.DrawerFolderEvent
import dev.muryo.launcher.ui.DrawerHost
import dev.muryo.launcher.ui.DrawerMode
import dev.muryo.launcher.ui.DrawerScreen
import dev.muryo.launcher.ui.DrawerState
import dev.muryo.launcher.ui.HomeDrag
import dev.muryo.launcher.ui.HomeEvent
import dev.muryo.launcher.ui.HomeScreen
import dev.muryo.launcher.ui.IconPainter
import dev.muryo.launcher.ui.LocalBadges
import dev.muryo.launcher.ui.LocalHomeCovered
import dev.muryo.launcher.ui.LocalHomeDrag
import dev.muryo.launcher.ui.LocalHomePresses
import dev.muryo.launcher.ui.LocalIconLoader
import dev.muryo.launcher.ui.LocalIconVersion
import dev.muryo.launcher.ui.LocalShortcuts
import dev.muryo.launcher.ui.LocalWallpaperInk
import dev.muryo.launcher.ui.LocalWallpaperLight
import dev.muryo.launcher.ui.LocalWidgets
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.SafeModeNotice
import dev.muryo.launcher.ui.ShortcutHost
import dev.muryo.launcher.ui.clockInk
import dev.muryo.launcher.ui.darkBarIcons
import dev.muryo.launcher.ui.wallpaperPrefersDarkText
import dev.muryo.launcher.ui.withShadow
import dev.muryo.launcher.wallpaper.WallpaperActivity
import dev.muryo.launcher.wallpaper.applyWallpaper
import dev.muryo.launcher.wallpaper.muryoWallpaper
import dev.muryo.launcher.widgets.WidgetActivity
import dev.muryo.launcher.widgets.Widgets
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val app get() = application as MuryoApp
    private val drawer = DrawerState()
    private val drag = HomeDrag()
    private val widgets by lazy { Widgets(this) }
    private var visit by mutableIntStateOf(0)
    private var homePresses by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Sem isso, o sistema pinta uma faixa atrás dos três botões.
        window.isNavigationBarContrastEnforced = false
        lifecycleScope.launch {
            // Antes do dock: é a gravação dele que marca o Muryo como já usado.
            if (withContext(Dispatchers.IO) { app.settingsStore.brandNew() }) firstWallpaper()
            // Vale na primeira abertura e depois de restaurar o padrão.
            app.settingsStore.settings.map { it.home.dockApps == null }.distinctUntilChanged()
                .collect { empty -> if (empty) fillDock() }
        }
        lifecycleScope.launch {
            // Conta só o tempo na tela, somando as visitas curtas.
            var left = HEALTHY_AFTER_MS
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (left <= 0) return@repeatOnLifecycle
                val since = SystemClock.elapsedRealtime()
                try {
                    delay(left)
                    app.safeStart.markHealthy()
                } finally {
                    left -= SystemClock.elapsedRealtime() - since
                }
            }
        }
        lifecycleScope.launch {
            // O número de um widget deixa de valer quando o app dele sai e depois de restaurar um backup.
            app.apps.apps.filterNotNull().collect {
                val saved = app.settingsStore.read()?.home?.widgets.orEmpty().filter { it.own == null }.map { it.id }
                if (saved.isEmpty()) return@collect
                val known = withContext(Dispatchers.IO) { widgets.known() } ?: return@collect
                val lost = saved - known
                if (lost.isNotEmpty()) updateHome { home -> lost.fold(home) { all, id -> all.removeWidget(id) } }
            }
        }
        lifecycleScope.launch {
            // Restaurar o padrão ou um backup também tira widgets: o Android pode esquecer os números deles.
            var before = emptySet<Int>()
            app.settingsStore.settings.map { all -> all.home.widgets.filter { it.own == null }.mapTo(HashSet()) { it.id } }.distinctUntilChanged()
                .collect { now ->
                    (before - now).forEach(widgets::delete)
                    before = now
                }
        }
        setContent { Root() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Botão ou gesto de início com o launcher já aberto.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            homePresses++
            drag.cancel()
            drawer.hide()
        }
    }

    override fun onStart() {
        super.onStart()
        visit++
        app.refreshDay()
    }

    override fun onStop() {
        super.onStop()
        drag.cancel()
        drawer.hideNow()
    }

    /** Só na tela inicial: a de bloqueio continua como a pessoa deixou. */
    private fun firstWallpaper() {
        val screen = windowManager.maximumWindowMetrics.bounds
        // Fora do ciclo da tela: girar o celular no meio não interrompe a troca.
        app.scope.launch(Dispatchers.IO) {
            val image = muryoWallpaper(minOf(screen.width(), screen.height()), maxOf(screen.width(), screen.height()))
            applyWallpaper(app, app.settingsStore, image, WallpaperManager.FLAG_SYSTEM)
        }
    }

    private suspend fun fillDock() {
        val dock = app.apps.defaultDock()
        updateHome { if (it.dockApps == null) it.copy(dockApps = dock) else it }
    }

    @Composable
    private fun Root() {
        // Nada é desenhado antes das opções chegarem, para o visual padrão não piscar.
        val saved = app.settingsStore.settings.collectAsStateWithLifecycle(null).value ?: return
        val safeMode by app.safeStart.safeMode.collectAsStateWithLifecycle()
        val settings = remember(saved, safeMode) { app.shown(saved, safeMode) }
        val index = app.apps.index.collectAsStateWithLifecycle().value ?: return
        val lastOpened by app.usage.lastOpened.collectAsStateWithLifecycle(emptyMap())
        val iconVersion by app.iconVersion.collectAsStateWithLifecycle()
        val entries = index.sortedApps
        val byKey = remember(entries) { entries.associateBy { it.key } }

        // Na tela inicial, voltar não faz nada.
        BackHandler {}
        val fonts = loadFonts(app.fonts, settings) ?: return

        // Confere o pack ao abrir e sempre que algum app muda.
        LaunchedEffect(settings.iconPack, iconVersion) {
            settings.iconPack?.let { if (app.packRemoved(it)) toast(R.string.pack_removed) }
        }
        val wallpaper by wallpaperPrefersDarkText(this, settings.knownWallpaper, visit)
        val wallpaperDarkText = wallpaper.text
        val clockColor = settings.home.shownClockColor
        val darkText = when (clockColor) {
            ClockColor.DARK -> true
            ClockColor.LIGHT -> false
            else -> wallpaperDarkText
        }
        val darkIcons = darkBarIcons(drawer.open, darkText, settings.activeTheme.colors.background)
        LaunchedEffect(darkIcons) {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        val badges = BadgeService.badges.collectAsStateWithLifecycle()
        val shortcuts = remember {
            ShortcutHost(app.apps::shortcuts) { key, id -> if (!app.apps.openShortcut(key, id)) toast(R.string.shortcut_failed) }
        }
        // Quem não usa widgets não paga por eles.
        val hasWidgets = settings.home.widgets.any { it.own == null }
        LifecycleStartEffect(hasWidgets) {
            if (hasWidgets) widgets.listen(true)
            onStopOrDispose { if (hasWidgets) widgets.listen(false) }
        }
        CompositionLocalProvider(
            LocalIconLoader provides app.iconLoader,
            LocalIconVersion provides iconVersion,
            LocalHomePresses provides homePresses,
            LocalShortcuts provides shortcuts,
            LocalWidgets provides widgets,
            LocalBadges provides badges,
            // No modo seguro, só o dock é o da pessoa: nada de mudar lugares.
            LocalHomeDrag provides drag.takeUnless { safeMode },
            LocalWallpaperLight provides wallpaper.icons,
            LocalWallpaperInk provides
                clockInk(clockColor, wallpaperDarkText, settings.activeTheme.colors.accent)
                    .withShadow(settings.textShadow, settings.shadowStrength),
        ) {
            MuryoTheme(settings, fonts.launcher, fonts.clock) {
                val paint: (AppKey, Int?) -> Unit = { key, color -> app.updateSettings { it.paintIcon(key, color, installed()) } }
                // No modo seguro as cores da pessoa não aparecem.
                IconPainter(settings.iconColors, byKey, paint.takeUnless { safeMode }) {
                    val height = remember { intArrayOf(1) }
                    DragLayer(
                        drag, settings.drawer.iconSizeDp,
                        onStart = { from -> if (from == null) drawer.hide() },
                        // Solto antes de a gaveta sair da frente, a pessoa nem viu onde caiu.
                        onEvent = { if (it is DrawerFolderEvent || drawer.progress < 0.5f) onHomeEvent(it) },
                    ) {
                        Box(
                            Modifier
                                .onSizeChanged { height[0] = it.height.coerceAtLeast(1) }
                                // Coberta pela gaveta, não é desenhada nem lida pelo TalkBack.
                                .drawWithContent { if (drawer.progress < 1f) drawContent() }
                                .then(if (drawer.open) Modifier.clearAndSetSemantics {} else Modifier),
                        ) {
                            CompositionLocalProvider(LocalHomeCovered provides drawer.open) {
                                HomeScreen(
                                    settings, byKey,
                                    onEvent = ::onHomeEvent,
                                    gridAvailable = !safeMode,
                                    onDrag = { drawer.drag(-it / height[0]) },
                                    onDragCancel = drawer::settle,
                                )
                            }
                        }
                        if (safeMode) {
                            SafeModeNotice(
                                onLeave = app.safeStart::leave,
                                onSettings = { onHomeEvent(HomeEvent.OpenSettings) },
                                Modifier.align(Alignment.Center).padding(24.dp),
                            )
                        }
                        DrawerHost(drawer) {
                            // No modo seguro a fileira não aparece, então nada pode ir para ela.
                            DrawerScreen(drawer, settings, index, byKey, lastOpened, rowAvailable = !safeMode) {
                                onDrawerEvent(it, settings, byKey.keys)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun onHomeEvent(event: HomeEvent) {
        val listed = app.installed()
        when (event) {
            HomeEvent.OpenDrawer -> drawer.show()
            is HomeEvent.Lock -> {
                updateHome { it.copy(locked = event.on) }
                toast(if (event.on) R.string.home_locked else R.string.home_unlocked)
            }
            HomeEvent.OpenSearch -> drawer.show(focusSearch = true)
            HomeEvent.OpenSettings -> startActivity(Intent(this, SettingsActivity::class.java))
            HomeEvent.ChangeWallpaper -> startActivity(Intent(this, WallpaperActivity::class.java))
            is HomeEvent.Launch -> open(event.key)
            is HomeEvent.PickFor -> drawer.show(DrawerMode.Pick(event.ref))
            is HomeEvent.Remove -> updateHome { it.put(event.ref, null) }
            is HomeEvent.Drop -> {
                val installed = installed()
                updateHome { it.dropOn(event.key, event.from, event.folder, event.to, event.join, installed, newId()) }
            }
            // A própria tela inicial abre a pasta e pergunta o nome.
            is HomeEvent.OpenFolder, is HomeEvent.AskFolderName -> Unit
            is HomeEvent.RenameFolder -> updateHome { it.renameFolder(event.id, event.name) }
            is HomeEvent.MakeFolder -> updateHome { it.makeFolder(event.ref, newId()) }
            is HomeEvent.AddInto -> drawer.show(DrawerMode.Pick(event.ref, into = true))
            is HomeEvent.TakeOut -> {
                val installed = installed()
                updateHome { if (event.keep) it.takeOutToHome(event.folder, event.key, installed) else it.takeOut(event.folder, event.key, installed) }
            }
            is HomeEvent.Move -> updateHome { it.move(event.ref, event.delta) }
            HomeEvent.OpenNotifications -> if (!openNotifications(this)) toast(R.string.notifications_failed)
            HomeEvent.LockScreen -> if (!LockService.lock()) toast(if (LockService.allowed(this)) R.string.lock_not_ready else R.string.lock_failed)
            HomeEvent.OpenBrowser -> if (!openBrowser(this)) toast(R.string.browser_failed)
            HomeEvent.GestureAppGone -> toast(R.string.gesture_app_gone)
            HomeEvent.AddWidget -> startActivity(Intent(this, WidgetActivity::class.java))
            is HomeEvent.MoveWidget -> updateHome { it.moveWidget(event.id, event.to, listed) }
            is HomeEvent.ResizeWidget -> updateHome { it.resizeWidget(event.id, event.columns, event.rows, listed) }
            is HomeEvent.StyleWidget -> updateHome { it.styleWidget(event.id, event.look) }
            is HomeEvent.ToggleStopwatch -> updateHome { it.toggleStopwatch(event.id, event.now) }
            is HomeEvent.ResetStopwatch -> updateHome { it.resetStopwatch(event.id) }
            is DrawerFolderEvent -> onDrawerFolder(event)
            is HomeEvent.RemoveWidget -> {
                updateHome { it.removeWidget(event.id) }
                // Os do Muryo não têm número no Android.
                if (event.id > 0) widgets.delete(event.id)
            }
        }
    }

    private fun onDrawerFolder(event: DrawerFolderEvent) {
        val installed = installed()
        app.updateSettings { all ->
            val drawer = all.drawer
            all.copy(
                drawer = when (event) {
                    is DrawerFolderEvent.Join -> drawer.join(event.key, event.onto, installed, newId())
                    is DrawerFolderEvent.Start -> drawer.startFolder(event.key, installed, newId())
                    is DrawerFolderEvent.Fill ->
                        drawer.fillFolder(event.folder ?: newId(), event.name, event.apps, event.listed, installed)
                    is DrawerFolderEvent.TakeOut -> drawer.takeOut(event.folder, event.key, installed)
                    is DrawerFolderEvent.Rename -> drawer.renameFolder(event.folder, event.name)
                    is DrawerFolderEvent.Undo -> drawer.undoFolder(event.folder)
                },
            )
        }
    }

    private fun installed(): Set<AppKey> = app.installed().orEmpty()

    private fun newId() = UUID.randomUUID().toString()

    private fun onDrawerEvent(event: DrawerEvent, settings: MuryoSettings, installed: Set<AppKey>) {
        when (event) {
            is DrawerEvent.Launch -> open(event.key)
            is DrawerFolderEvent -> onDrawerFolder(event)
            is DrawerEvent.Picked -> {
                val into = (drawer.mode as? DrawerMode.Pick)?.into == true
                val known = installed()
                updateHome {
                    if (into) {
                        it.dropOn(event.key, null, null, event.ref, join = true, known, newId())
                    } else {
                        it.put(event.ref, event.key).enabling(event.ref.slots)
                    }
                }
                drawer.hide()
            }
            is DrawerEvent.AddTo -> {
                when (val place = settings.home.placeFor(event.slots, event.key, installed)) {
                    AddPlace.Full -> Unit // A gaveta já pergunta qual app substituir.
                    AddPlace.Already -> {
                        toast(event.slots.message(R.string.already_in_dock, R.string.already_in_row, R.string.already_in_home))
                        updateHome { it.enabling(event.slots) }
                    }
                    is AddPlace.At -> {
                        updateHome { it.put(SlotRef(event.slots, place.index), event.key).enabling(event.slots) }
                        toast(event.slots.message(R.string.added_to_dock, R.string.added_to_row, R.string.added_to_home))
                    }
                }
            }
            is DrawerEvent.Hide -> {
                app.updateSettings { it.hide(event.key, installed) }
                toast(R.string.app_hidden)
            }
            is DrawerEvent.Home -> onHomeEvent(event.event)
            is DrawerEvent.Info -> app.apps.showInfo(event.key)
            is DrawerEvent.Copy -> copyText(this, event.text)
            is DrawerEvent.SearchWeb -> if (!searchWeb(this, event.text)) toast(R.string.search_failed)
            is DrawerEvent.SearchStore -> if (!searchStore(this, event.text)) toast(R.string.search_failed)
            is DrawerEvent.Uninstall -> app.apps.uninstall(event.key)
        }
    }

    /** Pôr um app no dock ou na fileira também mostra o lugar, se estava desligado. */
    private fun HomeSettings.enabling(slots: Slots) = when (slots) {
        Slots.DOCK -> copy(dockEnabled = true)
        Slots.ROW -> copy(rowEnabled = true)
        Slots.GRID -> this
    }

    private fun Slots.message(dock: Int, row: Int, home: Int) = when (this) {
        Slots.DOCK -> dock
        Slots.ROW -> row
        Slots.GRID -> home
    }

    private fun updateHome(change: (HomeSettings) -> HomeSettings) {
        app.updateSettings { it.copy(home = change(it.home)) }
    }

    private fun open(key: AppKey) {
        if (!app.apps.open(key, null)) toast(R.string.open_failed)
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
