package dev.muryo.launcher.apps

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.net.toUri

/** Abre a busca do app da pessoa. O Muryo não usa a internet: só entrega o texto, e só quando ela toca. */
fun searchWeb(context: Context, text: String): Boolean =
    context.openFirst(
        Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text),
        Intent(Intent.ACTION_VIEW, "https://www.google.com/search?q=${Uri.encode(text)}".toUri()),
    )

fun searchStore(context: Context, text: String): Boolean =
    context.openFirst(
        Intent(Intent.ACTION_VIEW, "market://search?c=apps&q=${Uri.encode(text)}".toUri()),
        Intent(Intent.ACTION_VIEW, "https://play.google.com/store/search?c=apps&q=${Uri.encode(text)}".toUri()),
    )

/** O próprio Android avisa que copiou. */
fun copyText(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(text, text))

private fun Context.openFirst(vararg intents: Intent): Boolean = intents.any { intent ->
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        Log.w("Muryo", "Sem app para ${intent.action}", e)
        false
    } catch (e: SecurityException) {
        Log.w("Muryo", "Recusado: ${intent.action}", e)
        false
    }
}
