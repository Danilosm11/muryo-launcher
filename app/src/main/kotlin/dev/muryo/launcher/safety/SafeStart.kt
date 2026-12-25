package dev.muryo.launcher.safety

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val SAFE_MODE_FAILURES = 2

/** Tempo na tela para uma abertura contar como boa. */
const val HEALTHY_AFTER_MS = 10_000L

/** [failures] conta aberturas que falharam em seguida. */
data class StartRecord(val healthy: Boolean = true, val failures: Int = 0)

fun nextStart(previous: StartRecord, lastExitWasCrash: Boolean): StartRecord {
    val failedToOpen = !previous.healthy && lastExitWasCrash
    return StartRecord(healthy = false, failures = if (failedToOpen) previous.failures + 1 else 0)
}

/** Depois de duas falhas ao abrir, o launcher usa as opções padrão sem apagar as do usuário. */
class SafeStart(context: Context, lastExitWasCrash: () -> Boolean = { context.lastExitWasCrash() }) {
    private val saved = context.getSharedPreferences("inicio", Context.MODE_PRIVATE)
    private val _safeMode: MutableStateFlow<Boolean>
    val safeMode: StateFlow<Boolean> get() = _safeMode.asStateFlow()

    init {
        val previous = StartRecord(saved.getBoolean(HEALTHY, true), saved.getInt(FAILURES, 0))
        val record = nextStart(previous, lastExitWasCrash = !previous.healthy && lastExitWasCrash())
        // Gravado na hora: uma falha logo a seguir perderia uma gravação adiada.
        save(record, now = true)
        _safeMode = MutableStateFlow(record.failures >= SAFE_MODE_FAILURES)
    }

    fun markHealthy() = save(StartRecord(), now = false)

    fun leave() {
        save(StartRecord(healthy = false), now = true)
        _safeMode.value = false
    }

    private fun save(record: StartRecord, now: Boolean) = saved.edit(commit = now) {
        putBoolean(HEALTHY, record.healthy)
        putInt(FAILURES, record.failures)
    }

    private companion object {
        const val HEALTHY = "saudavel"
        const val FAILURES = "falhas"
    }
}

private val CRASHES = setOf(
    ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
)

private fun Context.lastExitWasCrash(): Boolean =
    getSystemService(ActivityManager::class.java)
        .getHistoricalProcessExitReasons(packageName, 0, 1)
        .firstOrNull()?.reason in CRASHES
