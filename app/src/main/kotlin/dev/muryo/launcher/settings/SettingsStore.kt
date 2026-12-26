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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal val json = Json {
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

private const val READ_RETRY_MS = 1_000L

/** Um arquivo que não abre não pode derrubar o launcher: vale [default], sem gravar nada, e a leitura é tentada de novo. */
internal fun <T> Flow<T>.orWhileUnreadable(default: T): Flow<T> = retryWhen { cause, attempt ->
    if (cause !is IOException) return@retryWhen false
    Log.w("Muryo", "Arquivo não lido", cause)
    if (attempt == 0L) emit(default)
    delay(READ_RETRY_MS * (attempt + 1).coerceAtMost(30))
    true
}

class SettingsStore(private val file: File, scope: CoroutineScope) {
    /** Cópia das opções que não deu para ler. */
    private val unreadable = File(file.path + ".bak")

    /** Se as opções já se perderam uma vez: as fontes delas não podem ser tratadas como sobra. */
    val lostOnce: Boolean get() = unreadable.exists()

    /** Se as opções se perderam nesta abertura. */
    @Volatile var lostNow = false
        private set

    /** Se o Muryo acabou de ser instalado: nada foi gravado, nem veio de um backup. */
    fun brandNew(): Boolean = !file.exists() && !unreadable.exists()

    private val store = DataStoreFactory.create(
        serializer = JsonSerializer(MuryoSettings.serializer(), MuryoSettings()),
        corruptionHandler = ReplaceFileCorruptionHandler {
            Log.w("Muryo", "Opções ilegíveis", it)
            lostNow = true
            try {
                // Uma perda seguinte costuma ter menos: a cópia mais completa fica.
                if (!unreadable.exists() || file.length() >= unreadable.length()) file.copyTo(unreadable, overwrite = true)
            } catch (e: IOException) {
                Log.w("Muryo", "Cópia não feita", e)
            }
            MuryoSettings()
        },
        scope = scope,
        produceFile = { file },
    )

    val settings: Flow<MuryoSettings> = store.data.orWhileUnreadable(MuryoSettings()).map { it.sanitized() }

    /** `null` se o arquivo não puder ser lido agora. */
    suspend fun read(): MuryoSettings? = try {
        store.data.first().sanitized()
    } catch (e: IOException) {
        Log.w("Muryo", "Opções não lidas", e)
        null
    }

    /** Devolve `false` se não deu para gravar, como com o armazenamento cheio. */
    suspend fun update(f: (MuryoSettings) -> MuryoSettings): Boolean = try {
        store.updateData { f(it).sanitized() }
        true
    } catch (e: IOException) {
        Log.w("Muryo", "Opções não gravadas", e)
        false
    }
}
