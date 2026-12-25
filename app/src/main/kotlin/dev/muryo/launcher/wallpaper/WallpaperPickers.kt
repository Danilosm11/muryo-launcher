package dev.muryo.launcher.wallpaper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [id] é "ação|componente", o que fica gravado nas opções.
 * [hint] só existe quando dois apps têm o mesmo nome.
 */
data class WallpaperPicker(
    val id: String,
    val label: String,
    val action: String,
    val component: ComponentName,
    val hint: String? = null,
)

/** O app gravado, se ainda estiver instalado. */
fun chosenPicker(id: String?, installed: List<WallpaperPicker>): WallpaperPicker? = installed.firstOrNull { it.id == id }

/** Os apps que sabem escolher uma imagem. */
class WallpaperPickers(private val context: Context) {
    suspend fun installed(): List<WallpaperPicker> = withContext(Dispatchers.IO) {
        val packages = context.packageManager
        // PICK primeiro: abre a galeria, e não um seletor de arquivos.
        listOf(Intent.ACTION_PICK, Intent.ACTION_GET_CONTENT)
            .flatMap { action ->
                packages.queryIntentActivities(request(action), 0)
                    .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
                    .map { found ->
                        val component = ComponentName(found.activityInfo.packageName, found.activityInfo.name)
                        val label = found.activityInfo.applicationInfo.loadLabel(packages).toString()
                        WallpaperPicker("$action|${component.flattenToShortString()}", label, action, component)
                    }
            }
            .distinctBy { it.component.packageName }
            .sortedWith(compareBy(Collator.getInstance(Locale.forLanguageTag("pt-BR"))) { it.label })
            .let { all ->
                val repeated = all.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys
                all.map { if (it.label in repeated) it.copy(hint = it.component.packageName) else it }
            }
    }

    fun intent(p: WallpaperPicker): Intent = request(p.action).setComponent(p.component)

    private fun request(action: String) = Intent(action).setType("image/*").apply {
        if (action == Intent.ACTION_GET_CONTENT) addCategory(Intent.CATEGORY_OPENABLE)
    }
}
