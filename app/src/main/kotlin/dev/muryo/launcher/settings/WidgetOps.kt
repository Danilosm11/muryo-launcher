package dev.muryo.launcher.settings

import kotlin.math.ceil
import kotlinx.serialization.Serializable

/**
 * Um widget na tela inicial. [id] é o número que o Android deu a ele; [at] é o lugar do canto de cima, à esquerda.
 * Com [own], é um dos que o Muryo desenha, e o número é negativo.
 */
@Serializable
data class HomeWidget(val id: Int, val at: Int, val columns: Int, val rows: Int, val own: OwnWidget? = null)

private val HomeWidget.valid: Boolean
    get() = at in 0 until GRID_SLOTS && columns in 1..GRID_COLUMNS && rows in 1..GRID_ROWS &&
        at % GRID_COLUMNS + columns <= GRID_COLUMNS && at % PAGE_SLOTS / GRID_COLUMNS + rows <= GRID_ROWS

/** Os lugares que o widget cobre. */
val HomeWidget.cells: List<Int>
    get() = (0 until rows).flatMap { row -> (0 until columns).map { at + row * GRID_COLUMNS + it } }

val HomeSettings.covered: Set<Int>
    get() = if (widgets.isEmpty()) emptySet() else widgets.flatMapTo(HashSet()) { it.cells }

/** Se cabe na página sem cobrir outros widgets nem apps. Com [installed], o lugar de um app que já saiu conta como livre. */
fun HomeSettings.fits(widget: HomeWidget, installed: Set<AppKey>? = null): Boolean {
    if (!widget.valid) return false
    val taken = widgets.filter { it.id != widget.id }.flatMapTo(HashSet()) { it.cells }
    return widget.cells.none { at -> at in taken || gridApps.getOrNull(at)?.let { installed == null || present(it, installed) != null } == true }
}

/** O que restou de apps desinstalados sai de baixo do widget; o resto fica, porque o app pode voltar. */
private fun HomeSettings.clearedUnder(widget: HomeWidget): HomeSettings {
    val cells = widget.cells
    if (cells.all { gridApps.getOrNull(it) == null }) return this
    return copy(gridApps = gridApps.mapIndexed { i, key -> key.takeIf { i !in cells } })
}

private fun HomeSettings.replace(widget: HomeWidget, installed: Set<AppKey>?) =
    if (fits(widget, installed)) clearedUnder(widget).copy(widgets = widgets.map { if (it.id == widget.id) widget else it }) else this

/** `null` se nenhuma página tem espaço. */
fun HomeSettings.addWidget(id: Int, columns: Int, rows: Int, installed: Set<AppKey>? = null): HomeSettings? =
    (0 until GRID_SLOTS).firstNotNullOfOrNull { at -> HomeWidget(id, at, columns, rows).takeIf { fits(it, installed) } }
        ?.let { clearedUnder(it).copy(widgets = widgets + it) }

/** Onde o widget ficaria com o canto em [to], sem passar da página. */
fun HomeWidget.movedTo(to: Int): HomeWidget {
    val column = (to % GRID_COLUMNS).coerceAtMost(GRID_COLUMNS - columns)
    val row = (to % PAGE_SLOTS / GRID_COLUMNS).coerceAtMost(GRID_ROWS - rows)
    return copy(at = to / PAGE_SLOTS * PAGE_SLOTS + row * GRID_COLUMNS + column)
}

fun HomeSettings.moveWidget(id: Int, to: Int, installed: Set<AppKey>? = null): HomeSettings =
    widgets.firstOrNull { it.id == id }?.let { replace(it.movedTo(to), installed) } ?: this

/** Cresce para a direita e para baixo ou, sem espaço ali, para o outro lado. Sem espaço nenhum, nada muda. */
fun HomeSettings.resizeWidget(id: Int, columns: Int, rows: Int, installed: Set<AppKey>? = null): HomeSettings {
    val sized = widgets.firstOrNull { it.id == id }?.let { it.copy(columns = it.columns + columns, rows = it.rows + rows) } ?: return this
    val other = sized.shifted(-columns.coerceAtLeast(0), -rows.coerceAtLeast(0))
    return listOfNotNull(sized, other).firstOrNull { fits(it, installed) }?.let { replace(it, installed) } ?: this
}

/** `null` se passaria da borda da página. */
private fun HomeWidget.shifted(columns: Int, rows: Int): HomeWidget? {
    if (at % GRID_COLUMNS + columns < 0 || at % PAGE_SLOTS / GRID_COLUMNS + rows < 0) return null
    return copy(at = at + columns + rows * GRID_COLUMNS).takeIf { it.valid && it.at / PAGE_SLOTS == at / PAGE_SLOTS }
}

/** Para onde o widget vai com um passo ou uma página, ou `null` se não cabe lá. */
fun HomeSettings.stepWidget(id: Int, columns: Int = 0, rows: Int = 0, pages: Int = 0, installed: Set<AppKey>? = null): Int? {
    val widget = widgets.firstOrNull { it.id == id } ?: return null
    return widget.shifted(columns, rows)?.let { it.copy(at = it.at + pages * PAGE_SLOTS) }?.takeIf { fits(it, installed) }?.at
}

fun HomeSettings.removeWidget(id: Int): HomeSettings = copy(widgets = widgets.filterNot { it.id == id })

/** Só ficam os widgets que cabem, cada um uma vez. */
internal fun HomeSettings.withoutBadWidgets(): HomeSettings =
    widgets.fold(copy(widgets = emptyList())) { home, widget ->
        if (home.widgets.none { it.id == widget.id } && home.fits(widget)) home.copy(widgets = home.widgets + widget) else home
    }

/** Quantos lugares dar a um widget que pede [target] ou, sem dizer, ao menos [minDp]. */
fun cellsFor(target: Int, minDp: Int, cellDp: Float, max: Int): Int =
    (if (target > 0) target else ceil(minDp / cellDp).toInt()).coerceIn(1, max)
