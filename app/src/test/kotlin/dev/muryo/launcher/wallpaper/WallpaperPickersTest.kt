package dev.muryo.launcher.wallpaper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WallpaperPickersTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pickers = WallpaperPickers(context)

    private fun install(name: String, label: String, vararg actions: String) {
        val component = ComponentName(name, "$name.Pick")
        val packages = shadowOf(context.packageManager)
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = name
                this.name = component.className
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = name; nonLocalizedLabel = label }
            },
        )
        for (action in actions) {
            packages.addIntentFilterForActivity(
                component,
                IntentFilter(action).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addCategory(Intent.CATEGORY_OPENABLE)
                    addDataType("image/*")
                },
            )
        }
    }

    @Test
    fun appAceitoPelasDuasAcoesApareceUmaVez() = runTest {
        install("com.b", "Galeria", Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK)
        install("com.a", "Arquivos", Intent.ACTION_GET_CONTENT)
        val found = pickers.installed()
        assertEquals(listOf("Arquivos", "Galeria"), found.map { it.label })
        assertEquals(listOf(Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK), found.map { it.action })
    }

    @Test
    fun nomesRepetidosMostramOPacote() = runTest {
        install("com.samsung", "Galeria", Intent.ACTION_PICK)
        install("org.livre", "Galeria", Intent.ACTION_PICK)
        install("com.c", "Fotos", Intent.ACTION_PICK)
        assertEquals(
            listOf("com.c" to null, "com.samsung" to "com.samsung", "org.livre" to "org.livre"),
            pickers.installed().map { it.component.packageName to it.hint }.sortedBy { it.first },
        )
    }

    @Test
    fun intentAbreDiretoNoApp() = runTest {
        install("com.b", "Galeria", Intent.ACTION_PICK)
        val intent = pickers.intent(pickers.installed().single())
        assertEquals(ComponentName("com.b", "com.b.Pick"), intent.component)
        assertEquals("image/*", intent.type)
        assertEquals(Intent.ACTION_PICK, intent.action)
    }

    @Test
    fun appRemovidoPerguntaDeNovo() = runTest {
        install("com.b", "Galeria", Intent.ACTION_PICK)
        val installed = pickers.installed()
        assertEquals(installed.single(), chosenPicker(installed.single().id, installed))
        assertNull(chosenPicker("android.intent.action.PICK|com.sumiu/.Pick", installed))
        assertNull(chosenPicker(null, installed))
    }
}
