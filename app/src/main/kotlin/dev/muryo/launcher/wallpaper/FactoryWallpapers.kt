package dev.muryo.launcher.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.xmlpull.v1.XmlPullParser

/** De quem é uma imagem de fábrica: do Android, da Samsung ou do fabricante que a declara do jeito do Android. */
enum class Maker { ANDROID, SAMSUNG, PHONE }

/** Uma imagem que veio no celular. É lida de onde está: o Muryo não leva cópia dela. */
class FactoryWallpaper(val id: String, val maker: Maker, val open: () -> InputStream)

private const val TAG = "Muryo"

/** A altura da miniatura para cada unidade de largura. */
private const val TALL = 19.5f / 9
private const val SAMSUNG = "com.samsung.android.wallpaper.res"
private const val PARTNER = "com.android.launcher3.action.PARTNER_CUSTOMIZATION"
private const val LIVE_PICKER = "com.android.wallpaper.livepicker"
private const val ANDROID_XML = "http://schemas.android.com/apk/res/android"

/** O que o celular oferece de fábrica. O que ele não entrega a outros apps fica de fora, sem erro. */
class FactoryWallpapers(
    private val context: Context,
    private val resourcesOf: (String) -> Resources = { context.packageManager.getResourcesForApplication(it) },
    private val builtIn: () -> Drawable? = { WallpaperManager.getInstance(context).getBuiltInDrawable() },
) {
    suspend fun all(): List<FactoryWallpaper> = withContext(Dispatchers.IO) {
        (android() + samsung() + partners()).distinctBy { it.id }.filter { it.bounds() != null }
    }

    /** Os apps de wallpaper que vieram com o celular: é por eles que se chega ao que não dá para ler daqui. */
    suspend fun systemApps(): List<WallpaperPicker> = withContext(Dispatchers.IO) {
        reading("Apps de wallpaper") {
            val packages = context.packageManager
            packages.queryIntentActivities(Intent(Intent.ACTION_SET_WALLPAPER), 0)
                .map { it.activityInfo }
                .filter { it.exported && it.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
                .filter { it.packageName != context.packageName && it.packageName != LIVE_PICKER }
                .distinctBy { it.packageName }
                .map {
                    val component = ComponentName(it.packageName, it.name)
                    val label = it.applicationInfo.loadLabel(packages).toString()
                    WallpaperPicker(component.flattenToShortString(), label, Intent.ACTION_SET_WALLPAPER, component)
                }
        }
    }

    private fun android(): List<FactoryWallpaper> = reading("Padrão do Android") {
        val drawable = builtIn() ?: return@reading emptyList()
        val bytes by lazy { ByteArrayOutputStream().also { drawable.toBitmap().compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray() }
        listOf(FactoryWallpaper("android", Maker.ANDROID) { bytes.inputStream() })
    }

    /** A lista da própria Samsung diz quais imagens do pacote são wallpapers. */
    private fun samsung(): List<FactoryWallpaper> = reading("Wallpapers da Samsung") {
        val resources = resourcesOf(SAMSUNG)
        val list = resources.openRawResource(resources.getIdentifier("resources_info", "raw", SAMSUNG)).bufferedReader().use { it.readText() }
        Json.parseToJsonElement(list).jsonObject.getValue("phone").jsonArray
            .mapNotNull { it.jsonObject["filename"]?.jsonPrimitive?.content?.substringBeforeLast('.') }
            .mapNotNull { resources.image(SAMSUNG, resources.getIdentifier(it, "drawable", SAMSUNG), Maker.SAMSUNG) }
    }

    /** O jeito do Android para um fabricante declarar os wallpapers dele. */
    private fun partners(): List<FactoryWallpaper> = reading("Wallpapers do fabricante") {
        context.packageManager.queryBroadcastReceivers(Intent(PARTNER), 0)
            .map { it.activityInfo.applicationInfo }
            // Só o que veio com o celular.
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .map { it.packageName }.distinct()
            .flatMap { name ->
                reading(name) {
                    val resources = resourcesOf(name)
                    (resources.fromXml(name) + resources.fromList(name)).distinct().mapNotNull { resources.image(name, it, Maker.PHONE) }
                }
            }
    }

    private fun Resources.image(packageName: String, id: Int, maker: Maker): FactoryWallpaper? =
        if (id == 0) null else FactoryWallpaper("$packageName:$id", maker) { openRawResource(id) }

    private fun Resources.fromXml(packageName: String): List<Int> {
        val id = getIdentifier("wallpapers", "xml", packageName)
        if (id == 0) return emptyList()
        return getXml(id).use { xml ->
            buildList {
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "static-wallpaper") {
                        add(xml.getAttributeResourceValue(null, "src", xml.getAttributeResourceValue(ANDROID_XML, "src", 0)))
                    }
                }
            }
        }
    }

    private fun Resources.fromList(packageName: String): List<Int> {
        val id = getIdentifier("partner_wallpapers", "array", packageName)
        if (id == 0) return emptyList()
        return getStringArray(id).map { getIdentifier(it, "drawable", packageName) }
    }

    /** São dados de outro app: um defeito neles esconde só a parte dele. */
    private fun <T> reading(what: String, read: () -> List<T>): List<T> = try {
        read()
    } catch (e: Exception) {
        Log.w(TAG, "$what: não lido", e)
        emptyList()
    }
}

/** Largura e altura, sem carregar a imagem; `null` se o Android não a abre. */
private fun FactoryWallpaper.bounds(): BitmapFactory.Options? = try {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, options) }
    options.takeIf { it.outWidth > 0 && it.outHeight > 0 }
} catch (e: Exception) {
    Log.w(TAG, "Imagem de fábrica não aberta", e)
    null
}

/** A imagem pequena, com largura perto de [width]. */
fun FactoryWallpaper.thumbnail(width: Int): Bitmap? {
    val bounds = bounds() ?: return null
    return try {
        // Uma imagem deitada é cortada dos lados: quem manda ali é a altura.
        val tall = (width * TALL).toInt()
        val options = BitmapFactory.Options().apply { inSampleSize = minOf(bounds.outWidth / width, bounds.outHeight / tall).coerceAtLeast(1) }
        open().use { BitmapFactory.decodeStream(it, null, options) }
    } catch (e: Exception) {
        Log.w(TAG, "Miniatura não feita", e)
        null
    }
}
