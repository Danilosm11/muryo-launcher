package dev.muryo.launcher.fonts

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.util.Log
import androidx.compose.ui.text.font.FontFamily
import dev.muryo.launcher.settings.ImportedFont
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val MAX_FONT_BYTES = 30 * 1024 * 1024

private const val TRUETYPE = 0x00010000
private const val OPENTYPE = 0x4F54544F // "OTTO"

/** Guarda uma cópia de cada fonte importada. O id é o nome do arquivo. */
class FontStore(private val dir: File) {
    private val loaded = ConcurrentHashMap<String, FontFamily>()

    /** `null` se o arquivo não for uma fonte que o Android consiga usar; [IOException] se não der para copiar. */
    suspend fun import(input: InputStream, fileName: String): ImportedFont? = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val id = UUID.randomUUID().toString()
        val file = File(dir, id)
        var valid = false
        try {
            valid = copyLimited(input, file) && hasWholeTables(file) && opens(file)
        } finally {
            // Qualquer saída que não seja uma fonte pronta apaga a cópia.
            if (!valid) file.delete()
        }
        if (valid) ImportedFont(id, fileName.substringBeforeLast('.').trim().ifEmpty { fileName }) else null
    }

    /** Quais das fontes da lista não têm mais arquivo. */
    suspend fun missing(ids: Set<String>): Set<String> = withContext(Dispatchers.IO) {
        ids.filterTo(HashSet()) { !File(dir, it).exists() }
    }

    /** Apaga cópias que ficaram fora da lista de fontes, se forem anteriores a [before]. */
    suspend fun keepOnly(ids: Set<String>, before: Long) = withContext(Dispatchers.IO) {
        dir.listFiles().orEmpty().filter { it.name !in ids && it.lastModified() < before }.forEach { it.delete() }
    }

    suspend fun family(id: String): FontFamily? {
        loaded[id]?.let { return it }
        return withContext(Dispatchers.IO) {
            val file = fileFor(id) ?: return@withContext null
            // Letras que a fonte não tiver vêm da fonte do sistema.
            try {
                val family = android.graphics.fonts.FontFamily.Builder(Font.Builder(file).build()).build()
                val typeface = Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif").build()
                FontFamily(typeface).also { loaded[id] = it }
            } catch (e: IOException) {
                // O arquivo estragou depois de importado: vale a fonte do sistema.
                Log.w("Muryo", "Fonte não aberta", e)
                null
            } catch (e: IllegalArgumentException) {
                Log.w("Muryo", "Fonte estragada", e)
                null
            }
        }
    }

    suspend fun delete(id: String) {
        loaded.remove(id)
        withContext(Dispatchers.IO) { fileFor(id)?.delete() }
    }

    internal fun fileFor(id: String): File? = File(dir, id).takeIf { File(id).name == id && it.isFile }

    private fun copyLimited(input: InputStream, file: File): Boolean {
        val buffer = ByteArray(64 * 1024)
        var total = 0
        file.outputStream().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) return true
                total += read
                if (total > MAX_FONT_BYTES) return false
                output.write(buffer, 0, read)
            }
        }
    }

    /** O Android aceita arquivos cortados e só falha ao desenhar, então o tamanho é conferido aqui. */
    private fun hasWholeTables(file: File): Boolean = RandomAccessFile(file, "r").use { data ->
        val length = data.length()
        if (length < 12) return false
        val signature = data.readInt()
        if (signature != TRUETYPE && signature != OPENTYPE) return false
        val count = data.readUnsignedShort()
        if (count == 0 || length < 12L + count * 16L) return false
        data.seek(12)
        repeat(count) {
            data.readInt() // nome
            data.readInt() // soma de verificação
            val start = data.readInt().toLong() and 0xFFFFFFFFL
            val size = data.readInt().toLong() and 0xFFFFFFFFL
            if (start + size > length) return false
        }
        true
    }

    private fun opens(file: File): Boolean = try {
        Font.Builder(file).build()
        true
    } catch (e: IOException) {
        Log.w("Muryo", "Fonte não aberta", e)
        false
    } catch (e: IllegalArgumentException) {
        Log.w("Muryo", "Fonte estragada", e)
        false
    }
}
