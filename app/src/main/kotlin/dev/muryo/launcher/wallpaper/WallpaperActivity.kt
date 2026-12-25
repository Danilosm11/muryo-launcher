package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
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
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dev.muryo.launcher.MuryoApp
import dev.muryo.launcher.R
import dev.muryo.launcher.fonts.loadFonts
import dev.muryo.launcher.settings.KnownWallpaper
import dev.muryo.launcher.settings.activeTheme
import dev.muryo.launcher.ui.LocalColors
import dev.muryo.launcher.ui.MuryoTheme
import dev.muryo.launcher.ui.darkBarIcons
import dev.muryo.launcher.ui.prefersDarkText
import dev.muryo.launcher.ui.settings.PickerList
import dev.muryo.launcher.ui.themedPanel
import java.io.File
import java.io.IOException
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
    }

    private val app get() = application as MuryoApp
    private val pickers by lazy { WallpaperPickers(this) }
    private var step by mutableStateOf<Step>(Step.Waiting)

    /** Cópia da imagem escolhida: sobrevive se o sistema fechar o launcher. */
    private var copy: File? = null

    /** Imagem ainda sendo copiada. */
    private var source: Uri? = null
    private var pickerOpen = false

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
        setContent { Root() }
        when {
            copy != null -> lifecycleScope.launch { showCopy() }
            unfinished != null -> receive(unfinished)
            !pickerOpen -> lifecycleScope.launch { start() }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(PICKER_OPEN, pickerOpen)
        outState.putString(COPY, copy?.name)
        outState.putString(SOURCE, source?.toString())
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

    private fun receive(uri: Uri) {
        step = Step.Waiting
        source = uri
        lifecycleScope.launch {
            // Um arquivo por escolha: uma cópia interrompida não estraga a seguinte.
            val target = File(cacheDir, "$PREFIX${UUID.randomUUID()}")
            var done = false
            try {
                done = copyTo(target, uri)
            } finally {
                if (!done) target.delete()
            }
            source = null
            if (!done) return@launch fail()
            copy = target
            showCopy()
        }
    }

    private suspend fun copyTo(target: File, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val input = contentResolver.openInputStream(uri) ?: throw IOException("Sem conteúdo")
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
        val manager = WallpaperManager.getInstance(this)
        if (manager.setBitmap(framed, null, true, which) == 0) throw IOException("Recusado pelo sistema")
        if (which and WallpaperManager.FLAG_SYSTEM != 0) {
            val known = KnownWallpaper(manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM), isLightBehindClock(framed))
            app.settingsStore.update { it.copy(knownWallpaper = known) }
        }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        Log.w(TAG, "Wallpaper não aplicado", e)
        false
    } catch (e: RuntimeException) {
        // O serviço de wallpaper da fabricante pode recusar de formas não documentadas.
        Log.w(TAG, "Wallpaper recusado pelo sistema", e)
        false
    }

    /** Cor média do canto superior esquerdo, onde ficam o relógio e a data. */
    private fun isLightBehindClock(wallpaper: Bitmap): Boolean {
        val corner = Bitmap.createBitmap(wallpaper, 0, 0, (wallpaper.width * 3 / 5).coerceAtLeast(1), (wallpaper.height / 5).coerceAtLeast(1))
        val pixels = IntArray(16 * 16)
        corner.scale(16, 16).getPixels(pixels, 0, 16, 0, 0, 16, 16)
        fun average(shift: Int) = pixels.sumOf { it shr shift and 0xFF } / pixels.size
        return prefersDarkText(false, 0xFF000000.toInt() or (average(16) shl 16) or (average(8) shl 8) or average(0))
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
                    is Step.Frame -> Frame(now.image)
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

    private companion object {
        const val TAG = "Muryo"
        const val PICKER_OPEN = "seletorAberto"
        const val COPY = "copia"
        const val SOURCE = "origem"
        const val PREFIX = "wallpaper-"
        const val FORGOTTEN_MS = 24 * 60 * 60 * 1000L
    }
}
