package dev.muryo.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.muryo.launcher.MuryoApp
import dev.muryo.launcher.R
import dev.muryo.launcher.fonts.loadFonts
import dev.muryo.launcher.search.normalize
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.GRID_ROWS
import dev.muryo.launcher.settings.HomeSettings
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.OwnKind
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.addOwnWidget
import dev.muryo.launcher.settings.addWidget
import dev.muryo.launcher.settings.cellsFor
import dev.muryo.launcher.settings.spaced
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.darkBarIcons
import dev.muryo.launcher.ui.settings.Heading
import dev.muryo.launcher.ui.settings.Hint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PENDING = "widget"
private const val CONFIGURE = 1

/** Um número que nenhum widget tem. */
private const val NOBODY = -1
private const val PREVIEW_DP = 88

private class Choice(val info: AppWidgetProviderInfo, val app: String, val label: String, val columns: Int, val rows: Int)

/** Escolhe um widget, pede a permissão ao Android, abre a configuração dele e o põe na tela inicial. */
class WidgetActivity : ComponentActivity() {
    private val app get() = application as MuryoApp
    private val manager by lazy { AppWidgetManager.getInstance(this) }
    private val widgets by lazy { Widgets(this) }

    /** O widget em andamento. Sai da memória do Android se a pessoa desistir. */
    private var pending = AppWidgetManager.INVALID_APPWIDGET_ID

    /** Dois toques seguidos não põem dois widgets. */
    private var adding = false

    private val askBind = registerForActivityResult(StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) configure() else giveUp()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        pending = savedInstanceState?.getInt(PENDING) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (savedInstanceState == null) lifecycleScope.launch { forgetLeftovers() }
        setContent { Root() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PENDING, pending)
    }

    /** Números de widgets já removidos, ou de uma escolha interrompida. */
    private suspend fun forgetLeftovers() {
        val saved = app.settingsStore.read() ?: return
        val used = saved.home.widgets.mapTo(HashSet()) { it.id }
        for (id in widgets.known().orEmpty()) if (id !in used && id != pending) widgets.delete(id)
    }

    @Composable
    private fun Root() {
        val settings = app.settingsStore.settings.collectAsStateWithLifecycle(null).value ?: return
        val fonts = loadFonts(app.fonts, settings) ?: return
        val background = settings.activeTheme.colors.background
        val darkIcons = darkBarIcons(drawerOpen = true, wallpaperDarkText = false, background)
        LaunchedEffect(darkIcons) {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        val choices by produceState<List<Choice>?>(null) { value = withContext(Dispatchers.IO) { choices(settings) } }
        MuryoTheme(settings, fonts.launcher, fonts.clock) {
            Column(Modifier.fillMaxSize().background(Color(background)).windowInsetsPadding(WindowInsets.safeDrawing)) {
                val ink = Color(LocalColors.current.text)
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(::finish) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = ink) }
                    Text(
                        stringResource(R.string.add_widget), Modifier.padding(start = 4.dp).semantics { heading() },
                        color = ink, style = MaterialTheme.typography.titleLarge,
                    )
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    item { OwnPicker(::addOwn) }
                    if (choices?.isEmpty() == true) item { Hint(stringResource(R.string.no_widgets)) }
                    for ((name, group) in choices.orEmpty().groupBy { it.app }) {
                        item { Heading(name) }
                        items(group) { ChoiceRow(it, settings.home) }
                    }
                }
            }
        }
    }

    @Composable
    private fun ChoiceRow(choice: Choice, home: HomeSettings) {
        val colors = LocalColors.current
        val preview by produceState<ImageBitmap?>(null, choice) { value = withContext(Dispatchers.IO) { preview(choice.info) } }
        Row(
            Modifier.fillMaxWidth().clickable { choose(choice, home) }.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(PREVIEW_DP.dp), Alignment.Center) { preview?.let { Image(it, contentDescription = null) } }
            Column(Modifier.padding(start = 16.dp)) {
                Text(choice.label, color = Color(colors.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    stringResource(R.string.widget_size, choice.columns, choice.rows),
                    color = Color(colors.text).copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    private fun choices(settings: MuryoSettings): List<Choice> {
        val icon = settings.drawer.iconSizeDp + 10f
        val screen = resources.configuration
        val cellWidth = settings.spaced(icon, (screen.screenWidthDp - 32f) / GRID_COLUMNS)
        // O espaço entre o relógio e o dock é pouco mais da metade da tela.
        val cellHeight = settings.spaced(icon + if (settings.home.rowLabels) 24 else 0, screen.screenHeightDp * 0.55f / GRID_ROWS)
        val density = resources.displayMetrics.density
        return getSystemService(UserManager::class.java).userProfiles.flatMap { user ->
            try {
                manager.getInstalledProvidersForProfile(user)
            } catch (e: RuntimeException) {
                Log.w("Muryo", "Widgets não lidos", e)
                emptyList()
            }
        }.filter {
            it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                it.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0
        }.map { info ->
            Choice(
                info, info.activityInfo.applicationInfo.loadLabel(packageManager).toString(), info.loadLabel(packageManager).orEmpty(),
                cellsFor(info.targetCellWidth, (info.minWidth / density).toInt(), cellWidth, GRID_COLUMNS),
                cellsFor(info.targetCellHeight, (info.minHeight / density).toInt(), cellHeight, GRID_ROWS),
            )
        }.sortedWith(compareBy({ normalize(it.app) }, { normalize(it.label) }))
    }

    private fun preview(info: AppWidgetProviderInfo): ImageBitmap? = try {
        val image = info.loadPreviewImage(this, 0) ?: info.activityInfo.applicationInfo.loadIcon(packageManager)
        val side = PREVIEW_DP * resources.displayMetrics.density
        val width = image.intrinsicWidth.coerceAtLeast(1)
        val height = image.intrinsicHeight.coerceAtLeast(1)
        val scale = minOf(side / width, side / height)
        image.toBitmap((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1)).asImageBitmap()
    } catch (e: RuntimeException) {
        Log.w("Muryo", "Prévia não lida", e)
        null
    }

    private fun choose(choice: Choice, home: HomeSettings) {
        if (pending != AppWidgetManager.INVALID_APPWIDGET_ID) return
        // Melhor saber antes de permitir e configurar.
        if (home.addWidget(NOBODY, choice.columns, choice.rows, app.installed()) == null) return toast(R.string.widget_no_room)
        try {
            pending = widgets.host.allocateAppWidgetId()
            val info = choice.info
            if (manager.bindAppWidgetIdIfAllowed(pending, info.profile, info.provider, null)) return configure()
            askBind.launch(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile),
            )
        } catch (e: RuntimeException) {
            // Inclui não haver tela para pedir a permissão.
            fail(e)
        }
    }

    private fun configure() {
        val info = manager.getAppWidgetInfo(pending) ?: return fail(null)
        val optional = AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL or AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE
        if (info.configure == null || info.widgetFeatures and optional == optional) return add()
        try {
            widgets.host.startAppWidgetConfigureActivityForResult(this, pending, 0, CONFIGURE, null)
        } catch (e: RuntimeException) {
            fail(e)
        }
    }

    @Deprecated("O Android só oferece a configuração de widgets por este caminho.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == CONFIGURE) if (resultCode == Activity.RESULT_OK) add() else giveUp()
    }

    private fun add() {
        val id = pending
        lifecycleScope.launch {
            val settings = app.settingsStore.settings.first()
            val choice = withContext(Dispatchers.IO) { choices(settings) }.let { all ->
                val info = manager.getAppWidgetInfo(id)
                all.firstOrNull { it.info.provider == info?.provider && it.info.profile == info?.profile }
            } ?: return@launch fail(null)
            var placed = false
            val saved = app.settingsStore.update { all ->
                val home = all.home.addWidget(id, choice.columns, choice.rows, app.installed())
                placed = home != null
                if (home != null) all.copy(home = home) else all
            }
            if (saved && placed) {
                pending = AppWidgetManager.INVALID_APPWIDGET_ID
                finish()
            } else {
                giveUp()
                toast(if (saved) R.string.widget_no_room else R.string.save_failed)
            }
        }
    }

    private fun addOwn(kind: OwnKind, look: WidgetLook) {
        if (pending != AppWidgetManager.INVALID_APPWIDGET_ID || adding) return
        adding = true
        lifecycleScope.launch {
            var placed = false
            val saved = app.settingsStore.update { all ->
                val home = all.home.addOwnWidget(kind, look, app.installed())
                placed = home != null
                if (home != null) all.copy(home = home) else all
            }
            adding = false
            if (saved && placed) finish() else toast(if (saved) R.string.widget_no_room else R.string.save_failed)
        }
    }

    private fun giveUp() {
        if (pending != AppWidgetManager.INVALID_APPWIDGET_ID) widgets.delete(pending)
        pending = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun fail(cause: Exception?) {
        Log.w("Muryo", "Widget não adicionado", cause)
        giveUp()
        toast(R.string.widget_failed)
    }

    private fun toast(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}
