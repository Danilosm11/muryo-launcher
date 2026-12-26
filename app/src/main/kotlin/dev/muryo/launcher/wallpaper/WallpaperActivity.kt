package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.muryo.launcher.MuryoApp
import dev.muryo.launcher.R
import dev.muryo.launcher.fonts.loadFonts
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.darkBarIcons
import dev.muryo.launcher.ui.settings.ActionRow
import dev.muryo.launcher.ui.settings.PickerList
import dev.muryo.launcher.ui.themedPanel
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Escolhe o app, recebe a imagem, mostra a prévia e aplica. Sair em qualquer ponto não muda nada. */
class WallpaperActivity : ComponentActivity() {
    private sealed interface Step {
        data object Waiting : Step
        data class Choose(val pickers: List<WallpaperPicker>) : Step
        class Frame(val image: Bitmap, val light: Boolean) : Step
        data class Factory(val images: List<FactoryWallpaper>, val apps: List<WallpaperPicker>) : Step
    }

    private val app get() = application as MuryoApp
    private val pickers by lazy { WallpaperPickers(this) }
    private var step by mutableStateOf<Step>(Step.Waiting)

    /** Cópia da imagem escolhida: sobrevive se o sistema fechar o launcher. */
    private var copy: File? = null

    /** Imagem ainda sendo copiada. */
    private var source: Uri? = null
    private var pickerOpen = false

    /** Se a pessoa está nos wallpapers do celular. */
    private var factory = false
    private val factoryWallpapers by lazy { FactoryWallpapers(this) }

    private val pick = registerForActivityResult(StartActivityForResult()) { result ->
        pickerOpen = false
        val data = result.data
        // Alguns apps respondem só pela área de transferência do intent.
        val uri = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        when {
            result.resultCode != RESULT_OK -> finish()
            uri != null -> receive(uri)
            else -> fail()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        pickerOpen = savedInstanceState?.getBoolean(PICKER_OPEN) == true
        copy = savedInstanceState?.getString(COPY)?.let { File(cacheDir, it) }
        val unfinished = savedInstanceState?.getString(SOURCE)?.let(Uri::parse)
        factory = savedInstanceState?.getBoolean(FACTORY) ?: intent.getBooleanExtra(EXTRA_FACTORY, false)
        setContent { Root() }
        when {
            copy != null -> lifecycleScope.launch { showCopy() }
            unfinished != null -> receive(unfinished)
            factory -> showFactory()
            !pickerOpen -> lifecycleScope.launch { start() }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(PICKER_OPEN, pickerOpen)
        outState.putString(COPY, copy?.name)
        outState.putString(SOURCE, source?.toString())
        outState.putBoolean(FACTORY, factory)
    }

    override fun onDestroy() {
        super.onDestroy()
        val done = copy ?: return
        if (isFinishing) app.scope.launch(Dispatchers.IO) { done.delete() }
    }

    private suspend fun start() {
        withContext(Dispatchers.IO) {
            val old = System.currentTimeMillis() - FORGOTTEN_MS
            cacheDir.listFiles().orEmpty().filter { it.name.startsWith("wallpaper") && it.lastModified() < old }.forEach { it.delete() }
        }
        val installed = pickers.installed()
        val chosen = chosenPicker(app.settingsStore.settings.first().wallpaperPicker, installed)
        if (chosen != null) open(chosen) else step = Step.Choose(installed)
    }

    private fun open(picker: WallpaperPicker) {
        step = Step.Waiting
        try {
            pick.launch(pickers.intent(picker))
            pickerOpen = true
        } catch (e: ActivityNotFoundException) {
            refused(e)
        } catch (e: SecurityException) {
            refused(e)
        }
    }

    /** O app escolhido não abre: volta à lista. */
    private fun refused(e: Exception) {
        Log.w(TAG, "App de imagens não abriu", e)
        toast(R.string.open_failed)
        lifecycleScope.launch { step = Step.Choose(pickers.installed()) }
    }

    private fun showFactory() {
        factory = true
        step = Step.Waiting
        lifecycleScope.launch { step = Step.Factory(factoryWallpapers.all(), factoryWallpapers.systemApps()) }
    }

    /** O app do celular aplica o wallpaper sozinho: o Muryo sai da frente. */
    private fun openSystemApp(picker: WallpaperPicker) {
        try {
            startActivity(Intent(picker.action).setComponent(picker.component))
            finish()
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "App de wallpaper não abriu", e)
            toast(R.string.open_failed)
        } catch (e: SecurityException) {
            Log.w(TAG, "App de wallpaper recusou", e)
            toast(R.string.open_failed)
        }
    }

    private fun receive(uri: Uri) {
        source = uri
        keep { contentResolver.openInputStream(uri) }
    }

    /** Copia a imagem de [open] e mostra a prévia. */
    private fun keep(open: () -> InputStream?) {
        step = Step.Waiting
        lifecycleScope.launch {
            // Um arquivo por escolha: uma cópia interrompida não estraga a seguinte.
            val target = File(cacheDir, "$PREFIX${UUID.randomUUID()}")
            var done = false
            try {
                done = copyTo(target, open)
            } finally {
                if (!done) target.delete()
            }
            source = null
            if (!done) return@launch fail()
            copy = target
            showCopy()
        }
    }

    private suspend fun copyTo(target: File, open: () -> InputStream?): Boolean = withContext(Dispatchers.IO) {
        try {
            val input = open() ?: throw IOException("Sem conteúdo")
            input.use { from -> target.outputStream().use { from.copyTo(it) } }
            true
        } catch (e: IOException) {
            Log.w(TAG, "Imagem não copiada", e)
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            // Sem permissão, ou um defeito do outro app, que chega aqui com qualquer tipo.
            Log.w(TAG, "O app de imagens falhou", e)
            false
        }
    }

    private suspend fun showCopy() {
        val file = copy ?: return fail()
        val frame = withContext(Dispatchers.IO) {
            try {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    decoder.setTargetSampleSize(sampleSize(info.size.width, info.size.height))
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }.let {
                    // Imagens de 16 bits ocupam o dobro e passam do limite do que a tela desenha.
                    if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false)
                }.let { Step.Frame(it, isLightBehindClock(it)) }
            } catch (e: IOException) {
                Log.w(TAG, "Imagem não abriu", e)
                null
            }
        }
        if (frame != null) step = frame else fail()
    }

    private fun fail() {
        toast(R.string.image_failed)
        finish()
    }

    private fun apply(image: Bitmap, area: Rect, which: Int) {
        step = Step.Waiting
        val screen = windowManager.maximumWindowMetrics.bounds
        // Fora do ciclo da tela: sair no meio não interrompe a troca.
        app.scope.launch {
            val done = withContext(Dispatchers.IO) { setWallpaper(image, area, screen.width(), screen.height(), which) }
            withContext(Dispatchers.Main) {
                toast(if (done) R.string.wallpaper_done else R.string.image_failed)
                finish()
            }
        }
    }

    private suspend fun setWallpaper(image: Bitmap, area: Rect, width: Int, height: Int, which: Int): Boolean = try {
        val framed = createBitmap(width, height)
        // Numa imagem minúscula o arredondamento daria um recorte vazio, e o wallpaper sairia preto.
        val left = area.left.roundToInt().coerceAtMost(image.width - 1)
        val top = area.top.roundToInt().coerceAtMost(image.height - 1)
        val source = android.graphics.Rect(
            left, top, area.right.roundToInt().coerceAtLeast(left + 1), area.bottom.roundToInt().coerceAtLeast(top + 1),
        )
        val canvas = Canvas(framed)
        // O mesmo fundo da prévia, para imagens com partes transparentes.
        canvas.drawColor(android.graphics.Color.BLACK)
        canvas.drawBitmap(image, source, RectF(0f, 0f, width.toFloat(), height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        applyWallpaper(this, app.settingsStore, framed, which)
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        Log.w(TAG, "Recorte não feito", e)
        false
    }

    private fun toast(message: Int) = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()

    @Composable
    private fun Root() {
        val saved = app.settingsStore.settings.collectAsStateWithLifecycle(null).value ?: return
        val safeMode by app.safeStart.safeMode.collectAsStateWithLifecycle()
        val settings = app.shown(saved, safeMode)
        val fonts = loadFonts(app.fonts, settings) ?: return
        val frame = step as? Step.Frame
        val darkIcons = darkBarIcons(frame == null, frame?.light == true, settings.activeTheme.colors.background)
        LaunchedEffect(darkIcons) {
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
        }
        MuryoTheme(settings, fonts.launcher, fonts.clock) {
            Box(Modifier.fillMaxSize().background(Color(LocalColors.current.background)), Alignment.Center) {
                when (val now = step) {
                    Step.Waiting -> CircularProgressIndicator()
                    is Step.Choose -> Choose(now.pickers)
                    is Step.Frame -> {
                        // Dos wallpapers do celular, voltar escolhe outro em vez de sair.
                        BackHandler(enabled = factory) {
                            val old = copy
                            copy = null
                            app.scope.launch(Dispatchers.IO) { old?.delete() }
                            showFactory()
                        }
                        Frame(now.image)
                    }
                    is Step.Factory -> FactoryScreen(
                        now.images, now.apps, onImage = { keep(it.open) }, onApp = ::openSystemApp,
                        Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    )
                }
            }
        }
    }

    @Composable
    private fun Choose(list: List<WallpaperPicker>) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.which_wallpaper_app), Modifier.padding(20.dp),
                color = Color(LocalColors.current.text), style = MaterialTheme.typography.titleLarge,
            )
            ActionRow(stringResource(R.string.factory_wallpapers), stringResource(R.string.factory_wallpapers_hint), onClick = ::showFactory)
            PickerList(list, selected = null) { picker ->
                app.updateSettings { it.copy(wallpaperPicker = picker.id) }
                open(picker)
            }
        }
    }

    @Composable
    private fun Frame(image: Bitmap) {
        val bitmap = remember(image) { image.asImageBitmap() }
        val size = Size(image.width.toFloat(), image.height.toFloat())
        val bounds = remember { windowManager.maximumWindowMetrics.bounds }
        val screen = Size(bounds.width().toFloat(), bounds.height().toFloat())
        var zoom by rememberSaveable { mutableFloatStateOf(1f) }
        var centerX by rememberSaveable { mutableFloatStateOf(size.width / 2) }
        var centerY by rememberSaveable { mutableFloatStateOf(size.height / 2) }
        val center = Offset(centerX, centerY)
        val area = visibleRect(size, screen, zoom, center)

        androidx.compose.foundation.Canvas(
            Modifier.fillMaxSize().background(Color.Black).pointerInput(image) {
                detectTransformGestures { _, pan, change, _ ->
                    zoom = (zoom * change).coerceIn(1f, MAX_ZOOM)
                    // Parte do que está visível, para o arraste responder na hora nas pontas.
                    val now = visibleRect(size, screen, zoom, Offset(centerX, centerY))
                    val moved = now.center - pan * (now.width / screen.width)
                    centerX = moved.x
                    centerY = moved.y
                }
            },
        ) {
            drawImage(
                bitmap,
                IntOffset(area.left.roundToInt(), area.top.roundToInt()),
                IntSize(area.width.roundToInt().coerceAtLeast(1), area.height.roundToInt().coerceAtLeast(1)),
                dstSize = IntSize(this.size.width.roundToInt(), this.size.height.roundToInt()),
            )
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().themedPanel().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.frame_hint), Modifier.padding(4.dp),
                    color = Color(LocalColors.current.text), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ apply(image, area, WallpaperManager.FLAG_SYSTEM) }) {
                        Text(stringResource(R.string.section_home))
                    }
                    TextButton({ apply(image, area, WallpaperManager.FLAG_LOCK) }) { Text(stringResource(R.string.lock_screen)) }
                    TextButton({ apply(image, area, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) }) {
                        Text(stringResource(R.string.both_screens))
                    }
                    TextButton(::finish) { Text(stringResource(R.string.cancel)) }
                }
            }
        }
    }

    companion object {
        /** Abre direto nos wallpapers do celular. */
        const val EXTRA_FACTORY = "fabrica"
        private const val FACTORY = "nosDeFabrica"
        private const val TAG = "Muryo"
        private const val PICKER_OPEN = "seletorAberto"
        private const val COPY = "copia"
        private const val SOURCE = "origem"
        private const val PREFIX = "wallpaper-"
        private const val FORGOTTEN_MS = 24 * 60 * 60 * 1000L
    }
}
