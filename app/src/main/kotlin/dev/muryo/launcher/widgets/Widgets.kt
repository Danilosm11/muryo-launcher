package dev.muryo.launcher.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.util.Size
import android.util.SizeF
import android.view.View
import android.view.ViewGroup

private const val HOST_ID = 1

/** Os widgets de outros apps que o Muryo mostra. */
class Widgets(private val context: Context) {
    val host = AppWidgetHost(context.applicationContext, HOST_ID)
    private val manager = AppWidgetManager.getInstance(context)
    private val views = HashMap<Int, AppWidgetHostView>()

    /** Todos os números que o Android guarda para o Muryo, ou `null` se ele não responder. */
    fun known(): Set<Int>? = attempt("listar widgets") { host.appWidgetIds.toSet() }

    /** `null` se o app do widget não está mais instalado. */
    fun view(id: Int): View? = views[id]?.also { (it.parent as? ViewGroup)?.removeView(it) } ?: attempt("criar widget") {
        manager.getAppWidgetInfo(id)?.let { host.createView(context, id, it) }?.also { views[id] = it }
    }

    /** O nome que o app deu ao widget. */
    fun name(id: Int): String? =
        attempt("ler o nome do widget") { views[id]?.appWidgetInfo?.loadLabel(context.packageManager) }?.ifBlank { null }

    /** O menor tamanho em que o app aceita mostrar o widget, em pixels. */
    fun leastSize(id: Int): Size? = attempt("ler o tamanho do widget") {
        manager.getAppWidgetInfo(id)?.let { Size(it.minResizeWidth, it.minResizeHeight) }
    }

    fun resize(view: View, width: Float, height: Float) {
        attempt("mudar o tamanho do widget") { (view as? AppWidgetHostView)?.updateAppWidgetSize(Bundle(), listOf(SizeF(width, height))) }
    }

    fun delete(id: Int) {
        views.remove(id)
        attempt("apagar widget") { host.deleteAppWidgetId(id) }
    }

    fun listen(on: Boolean) {
        attempt("ouvir widgets") { if (on) host.startListening() else host.stopListening() }
    }

    /** O app do widget ou o próprio Android pode falhar aqui, e isso não pode derrubar o launcher. */
    private fun <T> attempt(what: String, action: () -> T): T? = try {
        action()
    } catch (e: RuntimeException) {
        Log.w("Muryo", "Falha ao $what", e)
        null
    }
}
