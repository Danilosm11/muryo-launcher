package dev.muryo.launcher.apps

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Só apaga e bloqueia a tela, o que o Android deixa apenas para um serviço de acessibilidade.
 * Não recebe nenhum aviso e não pode ler o que está na tela: veja `res/xml/apagar_tela.xml`.
 */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        running = this
        _ready.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (running === this) {
            running = null
            _ready.value = false
        }
        super.onDestroy()
    }

    companion object {
        // Sai daqui em [onDestroy].
        @SuppressLint("StaticFieldLeak")
        private var running: LockService? = null
        private val _ready = MutableStateFlow(false)

        /** Se a pessoa já deu a permissão. */
        val ready: StateFlow<Boolean> = _ready.asStateFlow()

        /** Se a pessoa já permitiu, mesmo que o Android ainda não tenha ligado o serviço, como logo depois de o Muryo abrir. */
        fun allowed(context: Context): Boolean {
            val on = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val own = ComponentName(context, LockService::class.java)
            return on.split(':').any { ComponentName.unflattenFromString(it) == own }
        }

        fun lock(): Boolean = running?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
    }
}

/** O Android não tem um jeito público de abrir as notificações; este é o que os launchers usam. */
@SuppressLint("WrongConstant", "PrivateApi")
fun openNotifications(context: Context): Boolean = try {
    val bar = context.getSystemService("statusbar")
    Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(bar)
    true
} catch (e: ReflectiveOperationException) {
    Log.w("Muryo", "Notificações não abertas", e)
    false
} catch (e: RuntimeException) {
    Log.w("Muryo", "Notificações não abertas", e)
    false
}
