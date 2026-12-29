package dev.muryo.launcher.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import dev.muryo.launcher.settings.GRID_COLUMNS
import dev.muryo.launcher.settings.GRID_ROWS
import dev.muryo.launcher.settings.HomeWidget
import dev.muryo.launcher.settings.PAGE_SLOTS

/**
 * Onde fica cada lugar de uma página de tamanho [area]. Com menos espaço, os lugares encolhem até [tight] e se juntam;
 * as linhas em [whole], as que têm widget, continuam inteiras: um widget menor apareceria cortado.
 */
internal class PageGrid(area: Size, tight: Size, whole: Set<Int>) {
    private val full = Size(area.width / GRID_COLUMNS, area.height / GRID_ROWS)
    private val sizes = List(GRID_ROWS) { if (it in whole) full else tight }

    // A sobra fica embaixo: o que está no alto da tela não sai de lá.
    private val tops = sizes.runningFold(0f) { top, size -> top + size.height }
    private val middle = area.width / 2

    /** [at] é o lugar dentro da página. */
    fun place(at: Int, columns: Int = 1, rows: Int = 1): Rect {
        val row = at / GRID_COLUMNS
        val width = sizes[row].width
        val left = middle + width * (at % GRID_COLUMNS - GRID_COLUMNS / 2f)
        return Rect(left, tops[row], left + width * columns, tops[row + rows])
    }

    /** O lugar que começa mais perto de [corner]. */
    fun nearest(corner: Offset): Int = (0 until PAGE_SLOTS).minBy { (place(it).topLeft - corner).getDistanceSquared() }
}

/** As linhas de [page] que têm algum widget. */
internal fun List<HomeWidget>.rowsOn(page: Int): Set<Int> = filter { it.at / PAGE_SLOTS == page }
    .flatMapTo(HashSet()) { widget -> (widget.at % PAGE_SLOTS / GRID_COLUMNS).let { it until it + widget.rows } }
