package dev.muryo.launcher.apps

import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.JsonSerializer
import dev.muryo.launcher.settings.orWhileUnreadable
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

private const val MAX_ENTRIES = 500

@Serializable
private data class Opened(val key: AppKey, val at: Long)

/** Quando cada app foi aberto pelo launcher. Fica separado das opções porque muda a cada abertura. */
class UsageStore(file: File, scope: CoroutineScope) {
    private val store = DataStoreFactory.create(
        serializer = JsonSerializer(ListSerializer(Opened.serializer()), emptyList()),
        corruptionHandler = ReplaceFileCorruptionHandler { emptyList() },
        scope = scope,
        produceFile = { file },
    )

    val lastOpened: Flow<Map<AppKey, Long>> = store.data.orWhileUnreadable(emptyList()).map { list -> list.associate { it.key to it.at } }

    suspend fun markOpened(key: AppKey, now: Long) {
        try {
            store.updateData { list -> (listOf(Opened(key, now)) + list.filterNot { it.key == key }).take(MAX_ENTRIES) }
        } catch (e: IOException) {
            // Só muda a ordem da busca: não vale interromper ninguém.
            Log.w("Muryo", "Uso não gravado", e)
        }
    }
}
