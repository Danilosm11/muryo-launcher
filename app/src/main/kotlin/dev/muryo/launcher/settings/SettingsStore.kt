package dev.muryo.launcher.settings

import android.util.Log
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private val json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}

/** Grava um valor como JSON; conteúdo ilegível é tratado pelo DataStore como arquivo corrompido. */
class JsonSerializer<T>(private val serializer: KSerializer<T>, override val defaultValue: T) : Serializer<T> {
    override suspend fun readFrom(input: InputStream): T = try {
        json.decodeFromString(serializer, input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Arquivo ilegível", e)
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        output.write(json.encodeToString(serializer, t).encodeToByteArray())
    }
}

class SettingsStore(file: File, scope: CoroutineScope) {
    private val store = DataStoreFactory.create(
        serializer = JsonSerializer(MuryoSettings.serializer(), MuryoSettings()),
        corruptionHandler = ReplaceFileCorruptionHandler { MuryoSettings() },
        scope = scope,
        produceFile = { file },
    )

    val settings: Flow<MuryoSettings> = store.data.map { it.sanitized() }

    /** Devolve `false` se não deu para gravar, como com o armazenamento cheio. */
    suspend fun update(f: (MuryoSettings) -> MuryoSettings): Boolean = try {
        store.updateData { f(it).sanitized() }
        true
    } catch (e: IOException) {
        Log.w("Muryo", "Opções não gravadas", e)
        false
    }
}
