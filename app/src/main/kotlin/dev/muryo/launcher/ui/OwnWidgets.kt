package dev.muryo.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.muryo.launcher.R
import dev.muryo.launcher.settings.Finish
import dev.muryo.launcher.settings.Moment
import dev.muryo.launcher.settings.OwnKind
import dev.muryo.launcher.settings.OwnWidget
import dev.muryo.launcher.settings.Stopwatch
import dev.muryo.launcher.settings.WidgetLook
import dev.muryo.launcher.settings.stopwatchText
import dev.muryo.launcher.theme.readableText
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay

@get:StringRes
internal val OwnKind.title: Int
    get() = when (this) {
        OwnKind.CLOCK -> R.string.own_clock
        OwnKind.HANDS -> R.string.own_hands
        OwnKind.STOPWATCH -> R.string.own_stopwatch
        OwnKind.BATTERY -> R.string.own_battery
        OwnKind.DATE -> R.string.own_date
    }

@get:StringRes
internal val WidgetLook.title: Int
    get() = when (this) {
        WidgetLook.THEME -> R.string.look_theme
        WidgetLook.MATERIAL -> R.string.look_material
        WidgetLook.AERO -> R.string.look_aero
        WidgetLook.NEON -> R.string.look_neon
        WidgetLook.RETRO -> R.string.look_retro
        WidgetLook.MINIMAL -> R.string.look_minimal
    }

/** O que um estilo decide: letras, cores e o painel de trás. */
@Immutable
internal class Skin(
    val ink: Color,
    val accent: Color,
    val alert: Color,
    val panel: Modifier,
    val button: Shape = CircleShape,
    /** O fundo dos botões e do trilho da bateria. */
    val raised: Color = ink.copy(alpha = 0.14f),
    val weight: FontWeight = FontWeight.Medium,
    val font: FontFamily? = null,
    val shadow: Shadow? = null,
)

private val AeroShape = RoundedCornerShape(22.dp)
private val NeonShape = RoundedCornerShape(16.dp)
private val AeroFinish = Finish(glass = 0.35f, gloss = 1f)
private val NeonPink = Color(0xFFFF4FD8)
private val NeonBlue = Color(0xFF6DF3FF)
private val RetroGrey = Color(0xFFC6C6C6)

@Composable
internal fun skin(look: WidgetLook): Skin {
    val colors = LocalColors.current
    val font = LocalClockFont.current
    return when (look) {
        WidgetLook.THEME -> Skin(Color(colors.text), Color(colors.accent), Color(colors.alert), Modifier.themedPanel(), font = font)
        WidgetLook.MATERIAL -> {
            val tone = lerp(Color(colors.surface), Color(colors.accent), 0.24f)
            fun on(color: Int) = Color(readableText(color, listOf(tone.toArgb())))
            Skin(
                on(colors.text), on(colors.accent), on(colors.alert), Modifier.clip(RoundedCornerShape(28.dp)).background(tone),
                button = RoundedCornerShape(35), font = font,
            )
        }
        WidgetLook.AERO -> Skin(
            Color(0xFF07364F), Color(0xFF0B6B27), Color(0xFFC0261B),
            Modifier.clip(AeroShape).drawBehind { drawFinish(Color(0xFFE9F8FF), Color(0xFF7BE36B), AeroFinish, below = Color(0xFF86D2F2)) }
                .border(1.dp, finishBorder(Color(0xFF4FB3DE), AeroFinish), AeroShape),
            raised = Color.White.copy(alpha = 0.6f), font = font,
            shadow = Shadow(Color.White.copy(alpha = 0.9f), Offset(0f, 2f), 4f),
        )
        WidgetLook.NEON -> Skin(
            NeonBlue, NeonPink, Color(0xFFFF6B6B),
            Modifier.clip(NeonShape).background(Color(0xF20B0A16)).border(5.dp, NeonPink.copy(alpha = 0.22f), NeonShape).border(1.5.dp, NeonPink, NeonShape),
            raised = NeonPink.copy(alpha = 0.2f), weight = FontWeight.Light, font = font,
            shadow = Shadow(NeonBlue.copy(alpha = 0.85f), Offset.Zero, 18f),
        )
        WidgetLook.RETRO -> Skin(
            Color(0xFF111111), Color(0xFF000080), Color(0xFF9C0000), Modifier.background(RetroGrey).drawBehind { bevel() },
            button = RoundedCornerShape(0.dp), raised = Color(0xFFE4E4E4), weight = FontWeight.Bold, font = FontFamily.Monospace,
        )
        WidgetLook.MINIMAL -> {
            val wall = LocalWallpaperInk.current
            val alert = if (wall.color.luminance() > 0.4f) Color(0xFFFF8A80) else Color(0xFFB3261E)
            Skin(wall.color, wall.color, alert, Modifier, raised = wall.color.copy(alpha = 0.22f), weight = FontWeight.Light, font = font, shadow = wall.shadow)
        }
    }
}

/** O relevo das janelas antigas: luz em cima e à esquerda, sombra do outro lado. */
private fun DrawScope.bevel() {
    val line = 2.dp.toPx()
    drawRect(Color.White, size = Size(size.width, line))
    drawRect(Color.White, size = Size(line, size.height))
    drawRect(Color(0xFF6E6E6E), Offset(0f, size.height - line), Size(size.width, line))
    drawRect(Color(0xFF6E6E6E), Offset(size.width - line, 0f), Size(line, size.height))
}

/** Sem [onToggle] e [onReset], os botões do cronômetro só aparecem. */
@Composable
internal fun OwnWidgetView(widget: OwnWidget, modifier: Modifier = Modifier, onToggle: (() -> Unit)? = null, onReset: (() -> Unit)? = null) {
    val skin = skin(widget.look)
    BoxWithConstraints(modifier.fillMaxSize().padding(4.dp).then(skin.panel)) {
        val side = min(maxWidth, maxHeight)
        val wide = maxWidth > maxHeight * 1.4f
        Box(Modifier.fillMaxSize().padding(horizontal = side * 0.12f, vertical = side * 0.09f), Alignment.Center) {
            when (widget.kind) {
                OwnKind.CLOCK -> DigitalClock(skin)
                OwnKind.HANDS -> HandClock(skin)
                OwnKind.STOPWATCH -> StopwatchFace(widget.stopwatch, skin, wide, onToggle, onReset)
                OwnKind.BATTERY -> BatteryFace(skin, wide)
                OwnKind.DATE -> DateFace(skin, wide)
            }
        }
    }
}

/** Uma linha do maior tamanho que couber. */
@Composable
private fun Fit(text: String, skin: Skin, modifier: Modifier, color: Color = skin.ink, weight: FontWeight = skin.weight) {
    // Em dp: com a letra do sistema grande, um mínimo em sp não caberia.
    val sizes = with(LocalDensity.current) { TextAutoSize.StepBased(4.dp.toSp(), 96.dp.toSp(), 0.5.dp.toSp()) }
    Box(modifier, Alignment.Center) {
        BasicText(
            text, maxLines = 1, softWrap = false, autoSize = sizes,
            style = TextStyle(
                color = color, fontWeight = weight, fontFamily = skin.font, shadow = skin.shadow, textAlign = TextAlign.Center,
                // Sem isto, os números mudam de largura e o cronômetro treme.
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

/** Lê [read] de novo a cada aviso do sistema, só com a tela à vista. */
@Composable
internal fun <T> broadcastState(start: T, vararg actions: String, read: (Intent?) -> T): State<T> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latest by rememberUpdatedState(read)
    return produceState(start, lifecycle) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { value = latest(intent) }
        }
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // O aviso da bateria já vem com o último valor.
            value = latest(context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED))
            try {
                awaitCancellation()
            } finally {
                context.unregisterReceiver(receiver)
            }
        }
    }
}

/** A hora, a cada minuto. */
@Composable
internal fun rememberNow(): State<LocalDateTime> =
    broadcastState(LocalDateTime.now(), Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) { LocalDateTime.now() }

private val brazil = Locale.forLanguageTag("pt-BR")
private val shortDate = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", brazil)
private val shortestDate = DateTimeFormatter.ofPattern("d MMM", brazil)
private val weekday = DateTimeFormatter.ofPattern("EEE", brazil)
private val month = DateTimeFormatter.ofPattern("MMM", brazil)

@Composable
private fun DigitalClock(skin: Skin) {
    val now by rememberNow()
    val pattern = if (DateFormat.is24HourFormat(LocalContext.current)) "HH:mm" else "h:mm"
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Numa célula estreita, a data inteira ficaria miúda.
        val date = if (maxWidth < 84.dp) now.format(shortestDate).trimEnd('.') else now.format(shortDate)
        Column(Modifier.fillMaxSize()) {
            Fit(now.format(DateTimeFormatter.ofPattern(pattern)), skin, Modifier.weight(2.6f).fillMaxWidth())
            Fit(date, skin, Modifier.weight(1f).fillMaxWidth(), weight = FontWeight.Normal)
        }
    }
}

@Composable
private fun HandClock(skin: Skin) {
    val now by rememberNow()
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    Canvas(Modifier.fillMaxSize().testTag("ponteiros").semantics { contentDescription = time }) {
        val radius = size.minDimension / 2
        fun at(turn: Float, length: Float) = center + Offset(sin(turn * 2 * PI).toFloat(), -cos(turn * 2 * PI).toFloat()) * (radius * length)
        for (hour in 0 until 12) {
            val strong = hour % 3 == 0
            drawLine(skin.ink.copy(alpha = if (strong) 1f else 0.55f), at(hour / 12f, if (strong) 0.8f else 0.87f), at(hour / 12f, 0.96f), radius * if (strong) 0.055f else 0.03f, StrokeCap.Round)
        }
        val minutes = now.minute / 60f
        // Uma sombra leve separa os ponteiros de um wallpaper parecido com eles.
        for ((shift, tint) in listOf(radius * 0.025f to Color.Black.copy(alpha = 0.25f), 0f to null)) {
            val move = Offset(0f, shift)
            drawLine(tint ?: skin.ink, center + move, at((now.hour % 12 + minutes) / 12f, 0.48f) + move, radius * 0.1f, StrokeCap.Round)
            drawLine(tint ?: skin.accent, center + move, at(minutes, 0.72f) + move, radius * 0.065f, StrokeCap.Round)
        }
        drawCircle(skin.ink, radius * 0.08f)
    }
}

private const val TICK_MS = 100L
private const val HOUR_MS = 3_600_000L

/** Se algo cobre a tela inicial, como a gaveta aberta. */
val LocalHomeCovered = compositionLocalOf { false }

internal fun momentNow(context: Context) = Moment(
    System.currentTimeMillis(), SystemClock.elapsedRealtime(), Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
)

@Composable
private fun StopwatchFace(watch: Stopwatch, skin: Skin, wide: Boolean, onToggle: (() -> Unit)?, onReset: (() -> Unit)?) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    val covered = LocalHomeCovered.current
    val shown by produceState(remember { watch.elapsed(momentNow(context)) }, watch, lifecycle, covered) {
        val boot = momentNow(context).boot
        fun read() = watch.elapsed(Moment(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot))
        value = read()
        // Parado, coberto ou fora da tela, não gasta nada.
        if (watch.startedAt != null && !covered) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    value = read()
                    // Com uma hora ou mais, os décimos não aparecem.
                    delay(if (value < HOUR_MS) TICK_MS else 1000 - value % 1000)
                }
            }
        }
    }
    val running = watch.startedAt != null
    val buttons: @Composable (Modifier) -> Unit = { place ->
        BoxWithConstraints(place, Alignment.Center) {
            val size = min(min(maxHeight, (maxWidth - 8.dp) / 2), 56.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundButton(stringResource(if (running) R.string.stopwatch_pause else R.string.stopwatch_start), skin, onToggle, Modifier.size(size)) {
                    if (running) drawPause(skin.accent) else drawPlay(skin.accent)
                }
                RoundButton(stringResource(R.string.stopwatch_reset), skin, onReset, Modifier.size(size)) { drawReset(skin.ink) }
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Fit(stopwatchText(shown), skin, Modifier.weight(1.2f).fillMaxHeight().testTag("tempo"))
            buttons(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Fit(stopwatchText(shown), skin, Modifier.weight(1.3f).fillMaxWidth().testTag("tempo"))
            buttons(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun RoundButton(label: String, skin: Skin, onClick: (() -> Unit)?, modifier: Modifier, icon: DrawScope.() -> Unit) {
    Canvas(
        modifier.clip(skin.button).background(skin.raised)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
    ) {
        if (skin.font == FontFamily.Monospace) bevel()
        icon()
    }
}

private fun DrawScope.drawPlay(color: Color) = drawPath(
    Path().apply {
        moveTo(size.width * 0.38f, size.height * 0.28f)
        lineTo(size.width * 0.74f, size.height * 0.5f)
        lineTo(size.width * 0.38f, size.height * 0.72f)
        close()
    },
    color,
)

private fun DrawScope.drawPause(color: Color) {
    val bar = Size(size.width * 0.11f, size.height * 0.4f)
    for (x in listOf(0.33f, 0.56f)) drawRoundRect(color, Offset(size.width * x, size.height * 0.3f), bar, CornerRadius(bar.width * 0.3f))
}

/** Uma seta que dá a volta. */
private fun DrawScope.drawReset(color: Color) {
    val radius = size.minDimension * 0.2f
    drawArc(color, -60f, 290f, useCenter = false, center - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(size.minDimension * 0.07f, cap = StrokeCap.Round))
    val tip = center + Offset(cos(-PI / 3).toFloat(), sin(-PI / 3).toFloat()) * radius
    val arm = size.minDimension * 0.11f
    drawPath(
        Path().apply {
            moveTo(tip.x - arm * 1.1f, tip.y - arm * 0.5f)
            lineTo(tip.x + arm * 0.6f, tip.y - arm * 0.9f)
            lineTo(tip.x + arm * 0.3f, tip.y + arm)
            close()
        },
        color,
    )
}

internal data class Battery(val percent: Int, val charging: Boolean)

/** `null` se o sistema não disser. */
internal fun readBattery(intent: Intent?): Battery? {
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: return null
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
    if (level < 0 || scale <= 0) return null
    return Battery((level * 100 / scale).coerceIn(0, 100), intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
}

private const val LOW_BATTERY = 15

@Composable
private fun BatteryFace(skin: Skin, wide: Boolean) {
    val battery by broadcastState<Battery?>(null, Intent.ACTION_BATTERY_CHANGED, read = ::readBattery)
    val percent = battery?.percent
    val fill = if (percent != null && percent <= LOW_BATTERY && battery?.charging == false) skin.alert else skin.accent
    val picture: @Composable (Modifier) -> Unit = { place ->
        Canvas(place) { drawBattery((percent ?: 0) / 100f, battery?.charging == true, skin, fill) }
    }
    val words: @Composable (Modifier) -> Unit = { place ->
        // Sem espaço para a palavra, o raio no desenho já diz.
        BoxWithConstraints(place) {
            val room = maxWidth >= 56.dp && maxHeight >= 36.dp
            Column {
                Fit(percent?.let { "$it%" } ?: "–", skin, Modifier.weight(2f).fillMaxWidth())
                if (battery?.charging == true && room) {
                    Fit(stringResource(R.string.charging), skin, Modifier.weight(1f).fillMaxWidth(), weight = FontWeight.Normal)
                }
            }
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            picture(Modifier.weight(1f).fillMaxHeight(0.62f))
            words(Modifier.weight(1.1f).fillMaxHeight(0.92f))
        }
    } else {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            picture(Modifier.weight(1f).fillMaxWidth(0.8f))
            words(Modifier.weight(1.2f).fillMaxWidth())
        }
    }
}

private fun DrawScope.drawBattery(level: Float, charging: Boolean, skin: Skin, fill: Color) {
    val height = minOf(size.height, size.width * 0.52f)
    val tip = height * 0.1f
    val body = Size(size.width - tip * 1.4f, height)
    val top = (size.height - height) / 2
    val line = height * 0.07f
    val round = CornerRadius(if (skin.button == CircleShape) height * 0.26f else height * 0.12f)
    drawRoundRect(skin.raised, Offset(0f, top), body, round)
    drawRoundRect(skin.ink, Offset(line / 2, top + line / 2), Size(body.width - line, body.height - line), round, Stroke(line))
    drawRoundRect(skin.ink, Offset(body.width + tip * 0.3f, top + height * 0.32f), Size(tip, height * 0.36f), CornerRadius(tip * 0.4f))
    val gap = line * 2
    val inside = body.width - gap * 2
    if (level > 0f) {
        val full = Size((inside * level).coerceAtLeast(line), height - gap * 2)
        val inner = CornerRadius((round.x - gap).coerceAtLeast(0f))
        drawRoundRect(fill, Offset(gap, top + gap), full, inner)
        // Um reflexo discreto, que não briga com nenhum estilo.
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(gap, top + gap), Size(full.width, full.height * 0.42f), inner)
    }
    if (charging) {
        val x = body.width / 2
        val y = top + height / 2
        val u = height * 0.3f
        val bolt = Path().apply {
            moveTo(x + u * 0.25f, y - u)
            lineTo(x - u * 0.6f, y + u * 0.15f)
            lineTo(x - u * 0.05f, y + u * 0.15f)
            lineTo(x - u * 0.25f, y + u)
            lineTo(x + u * 0.6f, y - u * 0.15f)
            lineTo(x + u * 0.05f, y - u * 0.15f)
            close()
        }
        drawPath(bolt, Color.Black.copy(alpha = 0.45f), style = Stroke(line))
        drawPath(bolt, Color.White)
    }
}

@Composable
private fun DateFace(skin: Skin, wide: Boolean) {
    val now by rememberNow()
    val day = now.dayOfMonth.toString()
    val week = now.format(weekday).trimEnd('.')
    val name = now.format(month).trimEnd('.')
    if (wide) {
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Fit(day, skin, Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(0.8f)) {
                Fit(week, skin, Modifier.weight(1f).fillMaxWidth(), skin.accent)
                Fit(name, skin, Modifier.weight(1f).fillMaxWidth(), weight = FontWeight.Normal)
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Fit(week, skin, Modifier.weight(1f).fillMaxWidth(), skin.accent)
            Fit(day, skin, Modifier.weight(2.2f).fillMaxWidth())
            Fit(name, skin, Modifier.weight(1f).fillMaxWidth(), weight = FontWeight.Normal)
        }
    }
}
