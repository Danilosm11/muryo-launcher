package dev.muryo.launcher.settings

import android.util.Log
import dev.muryo.launcher.fonts.FontStore
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

private const val SETTINGS_ENTRY = "muryo.json"
private const val FONT_FOLDER = "fonts/"
private const val MAX_SETTINGS_BYTES = 4 * 1024 * 1024

/** Um arquivo pequeno pode se abrir em fontes enormes e encher o celular. */
private const val MAX_ALL_FONTS = 100L * 1024 * 1024

/** Grava as opções e as fontes num arquivo só, que [readSettings] lê em qualquer celular. */
suspend fun writeSettings(settings: MuryoSettings, fonts: FontStore, output: OutputStream) = withContext(Dispatchers.IO) {
    // Uma fonte sem arquivo não entra na lista: ao ler, faltar alguma quer dizer que o arquivo está cortado.
    val whole = settings.fonts.filter { fonts.fileFor(it.id) == null }.fold(settings) { all, font -> all.deleteFont(font.id) }
    ZipOutputStream(output).use { zip ->
        zip.putNextEntry(ZipEntry(SETTINGS_ENTRY))
        zip.write(json.encodeToString(MuryoSettings.serializer(), whole.copy(knownWallpaper = null)).encodeToByteArray())
        for (font in whole.fonts) {
            val file = fonts.fileFor(font.id) ?: continue
            zip.putNextEntry(ZipEntry(FONT_FOLDER + font.id))
            file.inputStream().use { it.copyTo(zip) }
        }
    }
}

/** `null` se o arquivo não for do Muryo. As fontes entram em [fonts] com um id novo. */
suspend fun readSettings(input: InputStream, fonts: FontStore): MuryoSettings? = withContext(Dispatchers.IO) {
    val ids = HashMap<String, String>()
    var read: MuryoSettings? = null
    try {
        read = readAll(input, fonts, ids)
    } finally {
        // Também quando a leitura para no meio.
        if (read == null) withContext(NonCancellable) { ids.values.forEach { fonts.delete(it) } }
    }
    read
}

/** Põe em [ids] o id novo de cada fonte já copiada. */
private suspend fun readAll(input: InputStream, fonts: FontStore, ids: HashMap<String, String>): MuryoSettings? =
    try {
        ZipInputStream(input).use { zip ->
            // As opções vêm primeiro: num arquivo errado, nenhuma fonte chega a ser copiada.
            if (zip.nextEntry?.name != SETTINGS_ENTRY) return null
            val bytes = zip.readNBytes(MAX_SETTINGS_BYTES + 1)
            if (bytes.size > MAX_SETTINGS_BYTES) return null
            val saved = json.decodeFromString(MuryoSettings.serializer(), bytes.decodeToString())
            val names = saved.fonts.associate { it.id to it.name }
            var total = 0L
            while (true) {
                val old = (zip.nextEntry ?: break).name.removePrefix(FONT_FOLDER)
                val name = names[old] ?: continue
                if (old in ids) continue
                val font = fonts.import(zip, name) ?: continue
                ids[old] = font.id
                total += fonts.fileFor(font.id)?.length() ?: 0
                if (total > MAX_ALL_FONTS) return null
            }
            if (ids.keys == names.keys) saved.withFonts(ids).sanitized() else null
        }
    } catch (e: SerializationException) {
        Log.w("Muryo", "Opções ilegíveis", e)
        null
    } catch (e: EOFException) {
        Log.w("Muryo", "Arquivo de opções cortado", e)
        null
    } catch (e: ZipException) {
        Log.w("Muryo", "Arquivo de opções estragado", e)
        null
    }

private fun MuryoSettings.withFonts(ids: Map<String, String>) = copy(
    themes = themes.filter { theme -> BuiltInThemes.none { it.id == theme.id } }.distinctBy { it.id },
    fonts = fonts.distinctBy { it.id }.mapNotNull { font -> ids[font.id]?.let { font.copy(id = it) } },
    launcherFontId = ids[launcherFontId],
    clockFontId = ids[clockFontId],
    knownWallpaper = null,
    // O número de um widget de outro app só existe no celular onde ele foi posto.
    home = home.copy(widgets = home.widgets.filter { it.own != null }),
)
