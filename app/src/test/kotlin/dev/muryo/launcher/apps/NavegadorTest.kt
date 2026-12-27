package dev.muryo.launcher.apps

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class NavegadorTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val packages = shadowOf(context.packageManager)
    private val started get() = shadowOf(context).nextStartedActivity

    private fun activity(name: ComponentName, filter: IntentFilter) {
        packages.addOrUpdateActivity(
            ActivityInfo().apply {
                packageName = name.packageName
                this.name = name.className
                exported = true
                applicationInfo = ApplicationInfo().apply { packageName = name.packageName }
            },
        )
        packages.addIntentFilterForActivity(name, filter)
    }

    private fun filter(action: String, category: String, scheme: String? = null) = IntentFilter(action).apply {
        addCategory(category)
        addCategory(Intent.CATEGORY_DEFAULT)
        scheme?.let(::addDataScheme)
    }

    @Test
    fun abreONavegadorPadraoOndeAPessoaParou() {
        val main = ComponentName("nav", "nav.Main")
        activity(main, filter(Intent.ACTION_MAIN, Intent.CATEGORY_LAUNCHER))
        activity(ComponentName("nav", "nav.Web"), filter(Intent.ACTION_VIEW, Intent.CATEGORY_BROWSABLE, "http"))
        shadowOf(context).checkActivities(true)

        assertTrue(openBrowser(context))
        val opened = started
        assertEquals(main, opened.component)
        assertNull("não abre endereço nenhum", opened.data)
        assertTrue(opened.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun semPadraoDeixaOAndroidPerguntar() {
        // Sem checkActivities: o Robolectric não resolve pelo seletor, como o Android faz.
        assertTrue(openBrowser(context))
        assertEquals(setOf(Intent.CATEGORY_APP_BROWSER), started.selector?.categories)
    }

    @Test
    fun semNavegadorAvisaQueNaoAbriu() {
        shadowOf(context).checkActivities(true)
        assertFalse(openBrowser(context))
    }
}
