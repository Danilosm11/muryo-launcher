package dev.muryo.launcher

import android.app.NotificationManager
import android.app.WallpaperManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.muryo.launcher.apps.BadgeService
import dev.muryo.launcher.apps.LockService
import dev.muryo.launcher.fonts.loadFonts
import dev.muryo.launcher.icons.IconPackInfo
import dev.muryo.launcher.settings.ImportedFont
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.MuryoTheme as MuryoThemeData
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.settings.addFont
import dev.muryo.launcher.settings.deleteFont
import dev.muryo.launcher.settings.readSettings
import dev.muryo.launcher.settings.writeSettings
import dev.muryo.launcher.theme.ImportResult
import dev.muryo.launcher.theme.MAX_THEME_BYTES
import dev.muryo.launcher.theme.importCosmicTheme
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.LocalIconLoader
import dev.muryo.launcher.ui.LocalIconVersion
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.darkBarIcons
import dev.muryo.launcher.ui.settings.AnimationSection
import dev.muryo.launcher.ui.settings.DrawerSection
import dev.muryo.launcher.ui.settings.FontSection
import dev.muryo.launcher.ui.settings.GestureSection
import dev.muryo.launcher.ui.settings.HomeSection
import dev.muryo.launcher.ui.settings.IconSection
import dev.muryo.launcher.ui.settings.Section
import dev.muryo.launcher.ui.settings.SettingsRoot
import dev.muryo.launcher.ui.settings.ThemeSection
import dev.muryo.launcher.ui.settings.WallpaperSection
import dev.muryo.launcher.wallpaper.WallpaperActivity
import dev.muryo.launcher.wallpaper.WallpaperPicker
import dev.muryo.launcher.wallpaper.WallpaperPickers
import dev.muryo.launcher.wallpaper.applyWallpaper
import dev.muryo.launcher.wallpaper.themeWallpaper
import java.io.IOException
import java.io.InputStream
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private const val INSTANT_MS = 500L
private const val THEME = "tema"

class SettingsActivity : ComponentActivity() {
    private val app get() = application as MuryoApp
    private val roles by lazy { getSystemService(RoleManager::class.java) }

    private var askedAt = 0L
    private var isDefault by mutableStateOf(true)
    private var badges by mutableStateOf(false)
    private var themeResult by mutableStateOf<ImportResult?>(null)

    private val askRole = registerForActivityResult(StartActivityForResult()) {
        checkDefault()
        // Depois de "não perguntar de novo", o Android recusa na hora, sem mostrar nada.
        if (!isDefault && SystemClock.elapsedRealtime() - askedAt < INSTANT_MS) startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
    }
    private val pickTheme = registerForActivityResult(OpenDocument()) { uri -> uri?.let(::readTheme) }
    private val pickSettings = registerForActivityResult(OpenDocument()) { uri -> uri?.let(::importSettings) }
    private val saveSettings = registerForActivityResult(CreateDocument("application/zip")) { uri -> uri?.let(::exportSettings) }
    private val pickFont = registerForActivityResult(OpenDocument()) { uri -> uri?.let(::readFont) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        // A prévia de um tema importado volta se o Android recriar a tela.
        savedInstanceState?.getString(THEME)?.let { themeResult = ImportResult.Ok(Json.decodeFromString(it)) }
        setContent { Root() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        (themeResult as? ImportResult.Ok)?.let { outState.putString(THEME, Json.encodeToString(it.theme)) }
    }

    override fun onResume() {
        super.onResume()
        badges = getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(BadgeService.component(packageName))
        checkDefault()
    }

    private fun checkDefault() {
        isDefault = roles.isRoleHeld(RoleManager.ROLE_HOME)
    }

    @Composable
    private fun Root() {
        val settings = app.settingsStore.settings.collectAsStateWithLifecycle(null).value ?: return
        val safeMode by app.safeStart.safeMode.collectAsStateWithLifecycle()
        // No modo seguro só a aparência muda: as opções na tela são as gravadas.
        val look = app.shown(settings, safeMode)
        val fonts = loadFonts(app.fonts, look) ?: return
        val iconVersion by app.iconVersion.collectAsStateWithLifecycle()
        var section by rememberSaveable { mutableStateOf<Section?>(null) }
        val background = look.activeTheme.colors.background
        val darkIcons = darkBarIcons(drawerOpen = true, wallpaperDarkText = false, background)
        LaunchedEffect(darkIcons) {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        BackHandler(enabled = section != null) { section = null }

        CompositionLocalProvider(LocalIconLoader provides app.iconLoader, LocalIconVersion provides iconVersion) {
            MuryoTheme(look, fonts.launcher, fonts.clock) {
                Column(Modifier.fillMaxSize().background(Color(background)).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    Header(stringResource(section?.title ?: R.string.settings)) {
                        // Igual ao gesto de voltar: dentro do editor de cores, volta só um passo.
                        onBackPressedDispatcher.onBackPressed()
                    }
                    Box(Modifier.weight(1f)) { Content(section, settings, iconVersion) { section = it } }
                }
            }
        }
    }

    @Composable
    private fun Content(section: Section?, settings: MuryoSettings, iconVersion: Int, onSection: (Section) -> Unit) {
        val update = app::updateSettings
        if (section == Section.THEME) {
            ThemeSection(
                settings, update, themeResult,
                // Arquivos .ron não têm um tipo próprio no Android.
                onImport = { choose(pickTheme) },
                onImportSeen = { themeResult = null },
                onWallpaper = ::useWallpaper,
            )
            return
        }
        // Cada seção começa do topo.
        key(section) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                when (section) {
                    null -> SettingsRoot(
                        settings, update,
                        onSection = onSection,
                        onMakeDefault = if (isDefault) null else ::makeDefault,
                        onExport = { choose(saveSettings, "muryo-opcoes-${LocalDate.now()}.zip") },
                        onImport = { choose(pickSettings) },
                    )
                    Section.HOME -> HomeSection(settings, update)
                    Section.DRAWER -> {
                        val apps by app.apps.apps.collectAsStateWithLifecycle()
                        DrawerSection(settings, update, apps.orEmpty())
                    }
                    Section.ICONS -> {
                        val packs by produceState<List<IconPackInfo>?>(null, iconVersion) { value = app.iconPacks.installed() }
                        IconSection(settings, update, packs, badges, ::askBadges)
                    }
                    Section.FONT -> {
                        val families by produceState(emptyMap<String, FontFamily>(), settings.fonts) {
                            value = settings.fonts.mapNotNull { font -> app.fonts.family(font.id)?.let { font.id to it } }.toMap()
                        }
                        FontSection(
                            settings, update, families,
                            onImport = { choose(pickFont) },
                            onDelete = ::deleteFont,
                        )
                    }
                    Section.GESTURES -> {
                        val apps by app.apps.apps.collectAsStateWithLifecycle()
                        val canLock by LockService.ready.collectAsStateWithLifecycle()
                        GestureSection(settings, update, apps.orEmpty(), canLock) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    }
                    Section.ANIMATION -> AnimationSection(settings, update)
                    Section.WALLPAPER -> {
                        val pickers by produceState<List<WallpaperPicker>?>(null, iconVersion) {
                            value = WallpaperPickers(this@SettingsActivity).installed()
                        }
                        val wallpaper = Intent(this@SettingsActivity, WallpaperActivity::class.java)
                        WallpaperSection(
                            settings, update, pickers,
                            onChange = { startActivity(wallpaper) },
                            onFactory = { startActivity(Intent(wallpaper).putExtra(WallpaperActivity.EXTRA_FACTORY, true)) },
                        )
                    }
                    Section.THEME -> Unit
                }
            }
        }
    }

    @Composable
    private fun Header(title: String, onBack: () -> Unit) {
        val ink = Color(LocalColors.current.text)
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = ink) }
            Text(
                title, Modifier.padding(start = 4.dp).semantics { heading() },
                color = ink, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }

    /** Só na tela inicial: a de bloqueio continua como a pessoa deixou. */
    private fun useWallpaper(theme: MuryoThemeData) {
        val screen = windowManager.maximumWindowMetrics.bounds
        // Fora do ciclo da tela: o Android pode recriá-la quando o wallpaper muda.
        app.scope.launch {
            val done = withContext(Dispatchers.IO) {
                val image = themeWallpaper(theme.id, minOf(screen.width(), screen.height()), maxOf(screen.width(), screen.height()))
                image != null && applyWallpaper(app, app.settingsStore, image, WallpaperManager.FLAG_SYSTEM)
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(app, if (done) R.string.wallpaper_done else R.string.wallpaper_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun askBadges() = try {
        startActivity(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, BadgeService.component(packageName).flattenToString()),
        )
    } catch (e: ActivityNotFoundException) {
        Log.w("Muryo", "Sem a tela do app; abre a lista", e)
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun makeDefault() {
        askedAt = SystemClock.elapsedRealtime()
        askRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    private fun choose(picker: ActivityResultLauncher<Array<String>>) = choose(picker, arrayOf("*/*"))

    private fun <T> choose(picker: ActivityResultLauncher<T>, input: T) = try {
        picker.launch(input)
    } catch (e: ActivityNotFoundException) {
        Log.w("Muryo", "Sem app de arquivos", e)
        toast(R.string.no_file_app)
    }

    private fun readTheme(uri: Uri) {
        lifecycleScope.launch {
            val bytes = read(uri) { it.readNBytes(MAX_THEME_BYTES + 1) } ?: return@launch toast(R.string.file_failed)
            themeResult = withContext(Dispatchers.Default) { importCosmicTheme(bytes, displayName(uri)) }
        }
    }

    private fun readFont(uri: Uri) {
        // Continua mesmo se a pessoa sair da tela no meio.
        app.scope.launch {
            val name = displayName(uri)
            val read = read(uri) { listOfNotNull(app.fonts.import(it, name)) }
            val font = read?.firstOrNull()
            when {
                read == null -> toastLater(R.string.font_failed)
                font == null -> toastLater(R.string.font_invalid)
                else -> app.updateSettings { it.addFont(font) }
            }
        }
    }

    private fun exportSettings(uri: Uri) {
        app.scope.launch {
            val saved = app.settingsStore.read()
            val done = saved != null && withContext(Dispatchers.IO) {
                try {
                    // "wt" apaga o que havia: por cima de um arquivo maior, sobraria o fim dele.
                    contentResolver.openOutputStream(uri, "wt")?.use { writeSettings(saved, app.fonts, it) } != null
                } catch (e: IOException) {
                    Log.w("Muryo", "Opções não exportadas", e)
                    false
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RuntimeException) {
                    Log.w("Muryo", "O app de arquivos falhou", e)
                    false
                }
            }
            toastLater(if (done) R.string.export_done else R.string.export_failed)
        }
    }

    private fun importSettings(uri: Uri) {
        app.scope.launch {
            val read = read(uri) { listOfNotNull(readSettings(it, app.fonts)) }
            val found = read?.firstOrNull()
            when {
                read == null -> toastLater(R.string.file_failed)
                found == null -> toastLater(R.string.import_settings_invalid)
                else -> {
                    var old = emptyList<ImportedFont>()
                    val saved = app.settingsStore.update {
                        old = it.fonts
                        found.copy(knownWallpaper = it.knownWallpaper)
                    }
                    // Só ficam as fontes das opções que valeram.
                    (if (saved) old else found.fonts).forEach { app.fonts.delete(it.id) }
                    toastLater(if (saved) R.string.import_settings_done else R.string.save_failed)
                }
            }
        }
    }

    private fun deleteFont(id: String) {
        // Primeiro ninguém mais usa a fonte; só depois o arquivo some.
        app.scope.launch {
            if (app.settingsStore.update { it.deleteFont(id) }) app.fonts.delete(id)
        }
    }

    /** O arquivo vem de outro app, que pode negar o acesso ou falhar no meio. */
    private suspend fun <T> read(uri: Uri, block: suspend (InputStream) -> T): T? = withContext(Dispatchers.IO) {
        try {
            contentResolver.openInputStream(uri)?.use { block(it) }
        } catch (e: IOException) {
            Log.w("Muryo", "Arquivo não lido", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            Log.w("Muryo", "O app de arquivos falhou", e)
            null
        }
    }

    private suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        val name = try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        } catch (e: RuntimeException) {
            Log.w("Muryo", "Nome do arquivo não lido", e)
            null
        }
        name ?: uri.lastPathSegment.orEmpty()
    }

    private suspend fun toastLater(message: Int) = withContext(Dispatchers.Main) { toast(message) }

    private fun toast(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
}
