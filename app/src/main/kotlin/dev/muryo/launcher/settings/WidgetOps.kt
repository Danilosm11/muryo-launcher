package dev.muryo.launcher.settings

import kotlin.math.ceil
import kotlinx.serialization.Serializable

/** Um widget na tela inicial. [id] é o número que o Android deu a ele; [at] é o lugar do canto de cima, à esquerda. */
@Serializable
data class HomeWidget(val id: Int, val at: Int, val columns: Int, val rows: Int)

private val HomeWidget.valid: Boolean
    get() = at in 0 until GRID_SLOTS && columns in 1..GRID_COLUMNS && rows in 1..GRID_ROWS &&
        at % GRID_COLUMNS + columns <= GRID_COLUMNS && at % PAGE_SLOTS / GRID_COLUMNS + rows <= GRID_ROWS

/** Os lugares que o widget cobre. */
val HomeWidget.cells: List<Int>
    get() = (0 until rows).flatMap { row -> (0 until columns).map { at + row * GRID_COLUMNS + it } }

val HomeSettings.covered: Set<Int>
    get() = if (widgets.isEmpty()) emptySet() else widgets.flatMapTo(HashSet()) { it.cells }

/** Se cabe na página sem cobrir apps nem outros widgets. */
private fun HomeSettings.fits(widget: HomeWidget): Boolean {
    if (!widget.valid) return false
    val taken = widgets.filter { it.id != widget.id }.flatMapTo(HashSet()) { it.cells }
    return widget.cells.none { it in taken || gridApps.getOrNull(it) != null }
}

private fun HomeSettings.replace(widget: HomeWidget) =
    if (fits(widget)) copy(widgets = widgets.map { if (it.id == widget.id) widget else it }) else this

/** `null` se nenhuma página tem espaço. */
fun HomeSettings.addWidget(id: Int, columns: Int, rows: Int): HomeSettings? =
    (0 until GRID_SLOTS).firstNotNullOfOrNull { at -> HomeWidget(id, at, columns, rows).takeIf(::fits) }?.let { copy(widgets = widgets + it) }

/** Onde o widget ficaria com o canto em [to], sem passar da página. */
fun HomeWidget.movedTo(to: Int): HomeWidget {
    val column = (to % GRID_COLUMNS).coerceAtMost(GRID_COLUMNS - columns)
    val row = (to % PAGE_SLOTS / GRID_COLUMNS).coerceAtMost(GRID_ROWS - rows)
    return copy(at = to / PAGE_SLOTS * PAGE_SLOTS + row * GRID_COLUMNS + column)
}

fun HomeSettings.moveWidget(id: Int, to: Int): HomeSettings =
    widgets.firstOrNull { it.id == id }?.let { replace(it.movedTo(to)) } ?: this

fun HomeSettings.resizeWidget(id: Int, columns: Int, rows: Int): HomeSettings =
    widgets.firstOrNull { it.id == id }?.let { replace(it.copy(columns = it.columns + columns, rows = it.rows + rows)) } ?: this

fun HomeSettings.removeWidget(id: Int): HomeSettings = copy(widgets = widgets.filterNot { it.id == id })

/** Só ficam os widgets que cabem, cada um uma vez. */
internal fun HomeSettings.withoutBadWidgets(): HomeSettings =
    widgets.fold(copy(widgets = emptyList())) { home, widget ->
        if (home.widgets.none { it.id == widget.id } && home.fits(widget)) home.copy(widgets = home.widgets + widget) else home
    }

/** Quantos lugares dar a um widget que pede [target] ou, sem dizer, ao menos [minDp]. */
fun cellsFor(target: Int, minDp: Int, cellDp: Float, max: Int): Int =
    (if (target > 0) target else ceil(minDp / cellDp).toInt()).coerceIn(1, max)
