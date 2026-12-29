package dev.muryo.launcher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.muryo.launcher.R
import dev.muryo.launcher.theme.parseHex
import dev.muryo.launcher.theme.toHex
import dev.muryo.launcher.ui.LocalColors

@Composable
fun Swatch(color: Int, sizeDp: Int) {
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape).background(Color(color))
            .border(1.dp, Color(LocalColors.current.text).copy(alpha = 0.5f), CircleShape),
    )
}

/** Matiz de 0 a 360; saturação e brilho de 0 a 1. Guardada à parte para o matiz não se perder nos cinzas. */
private data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    fun toArgb() = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))
}

private fun Int.toHsv(): Hsv {
    val out = FloatArray(3)
    android.graphics.Color.colorToHSV(this, out)
    return Hsv(out[0], out[1], out[2])
}

/** [hardToRead] diz se a cor deixa o texto ilegível: só avisa, a escolha é de quem usa. */
@Composable
fun ColorEditor(
    title: String,
    initial: Int,
    hardToRead: (Int) -> Boolean,
    onPreview: (Int) -> Unit,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember { mutableStateOf<Int?>(initial) }

    BackHandler(onBack = onDismiss)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Text(title, color = Color(LocalColors.current.accent), style = MaterialTheme.typography.titleMedium)
        ColorPicker(initial) {
            picked = it
            it?.let(onPreview)
        }
        val color = picked
        if (color != null && hardToRead(color)) {
            Text(stringResource(R.string.low_contrast), color = Color(LocalColors.current.alert))
        }
        SaveRow(enabled = color != null, onSave = { if (color != null) onSave(color) }, onDismiss)
    }
}

/** O quadrado, a barra e o código da cor. [onPick] recebe cada cor escolhida, ou `null` enquanto o código está incompleto. */
@Composable
internal fun ColorPicker(initial: Int, modifier: Modifier = Modifier, onPick: (Int?) -> Unit) {
    var hsv by remember { mutableStateOf(initial.toHsv()) }
    var text by remember { mutableStateOf(toHex(initial)) }
    val typed = parseHex(text)
    fun pick(new: Hsv) {
        hsv = new
        text = toHex(new.toArgb())
        onPick(new.toArgb())
    }
    Column(modifier, Arrangement.spacedBy(16.dp)) {
        SaturationSquare(hsv, ::pick)
        HueBar(hsv, ::pick)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Swatch(typed ?: hsv.toArgb(), 44)
            TextInput(text, stringResource(R.string.hex), Modifier.weight(1f).testTag("hex"), error = typed == null) { new ->
                text = new
                val color = parseHex(new)
                if (color != null) hsv = color.toHsv()
                onPick(color)
            }
        }
    }
}

@Composable
private fun SaturationSquare(hsv: Hsv, onPick: (Hsv) -> Unit) {
    val current by rememberUpdatedState(hsv)
    val description = stringResource(R.string.color_square)
    Canvas(
        Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(8.dp))
            .semantics { contentDescription = description }
            .followFinger { x, y -> onPick(current.copy(saturation = x, value = 1 - y)) },
    ) {
        val pure = Color(Hsv(hsv.hue, 1f, 1f).toArgb())
        drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
        drawHandle(Offset(hsv.saturation * size.width, (1 - hsv.value) * size.height))
    }
}

private val RAINBOW = (0..6).map { Color(Hsv(it * 60f % 360f, 1f, 1f).toArgb()) }

@Composable
private fun HueBar(hsv: Hsv, onPick: (Hsv) -> Unit) {
    val current by rememberUpdatedState(hsv)
    val description = stringResource(R.string.color_hue)
    Canvas(
        Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp))
            .semantics { contentDescription = description }
            .followFinger { x, _ -> onPick(current.copy(hue = x * 360f)) },
    ) {
        drawRect(Brush.horizontalGradient(RAINBOW))
        drawHandle(Offset(hsv.hue / 360f * size.width, size.height / 2))
    }
}

private fun DrawScope.drawHandle(at: Offset) {
    val radius = 10.dp.toPx()
    drawCircle(Color.Black, radius, at, style = Stroke(4.dp.toPx()))
    drawCircle(Color.White, radius, at, style = Stroke(2.dp.toPx()))
}

/** Informa a posição do dedo, de 0 a 1 em cada eixo, desde o primeiro toque. */
@Composable
private fun Modifier.followFinger(onMove: (Float, Float) -> Unit): Modifier {
    val move by rememberUpdatedState(onMove)
    return pointerInput(Unit) {
        fun report(at: Offset) = move((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            report(down.position)
            drag(down.id) {
                it.consume()
                report(it.position)
            }
        }
    }
}
