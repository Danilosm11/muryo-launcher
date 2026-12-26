package dev.muryo.launcher.settings

import kotlinx.serialization.Serializable

/** Os widgets que o próprio Muryo desenha. */
enum class OwnKind(val columns: Int, val rows: Int) { CLOCK(2, 1), HANDS(2, 2), STOPWATCH(2, 2), BATTERY(2, 1), DATE(1, 1) }

/** [THEME] segue o tema do launcher; os outros têm sempre a mesma cara. [MINIMAL] escreve direto no wallpaper. */
enum class WidgetLook { THEME, MATERIAL, AERO, NEON, RETRO, MINIMAL }

/** [wall] é a hora do celular, que pode ser mudada; [ticks] só anda para a frente, mas recomeça a cada [boot]. */
data class Moment(val wall: Long, val ticks: Long = wall, val boot: Int = 0)

/** Continua contando com o launcher fechado. Só depois de religar o celular a conta segue a hora dele. */
@Serializable
data class Stopwatch(val startedAt: Long? = null, val before: Long = 0, val ticks: Long? = null, val boot: Int = 0) {
    fun elapsed(now: Moment): Long {
        if (startedAt == null) return before
        val passed = if (ticks != null && boot == now.boot) now.ticks - ticks else now.wall - startedAt
        return before + passed.coerceAtLeast(0)
    }

    fun toggled(now: Moment): Stopwatch =
        if (startedAt == null) copy(startedAt = now.wall, ticks = now.ticks, boot = now.boot) else Stopwatch(before = elapsed(now))
}

@Serializable
data class OwnWidget(val kind: OwnKind = OwnKind.CLOCK, val look: WidgetLook = WidgetLook.THEME, val stopwatch: Stopwatch = Stopwatch())

/** Os números do Android são positivos, e -1 é de ninguém. */
private const val FIRST_OWN_ID = -2

/** `null` se nenhuma página tem espaço. */
fun HomeSettings.addOwnWidget(kind: OwnKind, look: WidgetLook, installed: Set<AppKey>? = null): HomeSettings? {
    val id = minOf(FIRST_OWN_ID, (widgets.minOfOrNull { it.id } ?: 0) - 1)
    return addWidget(id, kind.columns, kind.rows, installed)?.changeOwn(id) { OwnWidget(kind, look) }
}

private fun HomeSettings.changeOwn(id: Int, change: (OwnWidget?) -> OwnWidget?): HomeSettings =
    copy(widgets = widgets.map { if (it.id == id) it.copy(own = change(it.own)) else it })

fun HomeSettings.styleWidget(id: Int, look: WidgetLook): HomeSettings = changeOwn(id) { it?.copy(look = look) }

fun HomeSettings.toggleStopwatch(id: Int, now: Moment): HomeSettings = changeOwn(id) { it?.copy(stopwatch = it.stopwatch.toggled(now)) }

fun HomeSettings.resetStopwatch(id: Int): HomeSettings = changeOwn(id) { it?.copy(stopwatch = Stopwatch()) }

/** "0:07,3"; com uma hora ou mais, "1:02:03". */
fun stopwatchText(millis: Long): String {
    val seconds = millis / 1000
    return if (seconds < 3600) {
        "%d:%02d,%d".format(seconds / 60, seconds % 60, millis % 1000 / 100)
    } else {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    }
}
