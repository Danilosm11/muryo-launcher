package dev.muryo.launcher.icons

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import android.util.Xml
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class IconPackInfo(val packageName: String, val label: String)

interface PackSource {
    suspend fun installed(): List<IconPackInfo>

    /** `null` se o pack não estiver instalado ou não tiver lista de ícones. */
    suspend fun load(packageName: String): AppFilter?
    fun drawable(packageName: String, name: String): Drawable?
}

private val PACK_ACTIONS = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")

class IconPacks(context: Context) : PackSource {
    private val packages: PackageManager = context.packageManager

    override suspend fun installed(): List<IconPackInfo> = withContext(Dispatchers.IO) {
        PACK_ACTIONS
            .flatMap { packages.queryIntentActivities(Intent(it), 0) }
            .distinctBy { it.activityInfo.packageName }
            .map { IconPackInfo(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(packages).toString()) }
            .sortedBy { it.label.lowercase() }
    }

    @SuppressLint("DiscouragedApi") // Os nomes vêm do pack, não do nosso app.
    override suspend fun load(packageName: String): AppFilter? = withContext(Dispatchers.IO) {
        val resources = resources(packageName) ?: return@withContext null
        val id = resources.getIdentifier("appfilter", "xml", packageName)
        try {
            if (id != 0) {
                resources.getXml(id).use(::parseAppFilter)
            } else {
                resources.assets.open("appfilter.xml").use { input ->
                    parseAppFilter(Xml.newPullParser().apply { setInput(input, null) })
                }
            }
        } catch (e: IOException) {
            Log.w("Muryo", "Icon pack sem appfilter: $packageName", e)
            null
        }
    }

    @SuppressLint("DiscouragedApi")
    override fun drawable(packageName: String, name: String): Drawable? {
        val resources = resources(packageName) ?: return null
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return try {
            resources.getDrawable(id, null)
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    private fun resources(packageName: String): Resources? = try {
        packages.getResourcesForApplication(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }
}
