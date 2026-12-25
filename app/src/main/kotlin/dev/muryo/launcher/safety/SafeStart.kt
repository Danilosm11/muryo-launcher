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

/** Um encerramento do launcher, do histórico do Android. */
data class Exit(val crash: Boolean, val at: Long)

private const val LOOP_MS = 60_000L

/** Duas falhas coladas, a última agora há pouco. [exits] vem do mais novo para o mais velho. */
fun crashLoop(exits: List<Exit>, now: Long): Boolean {
    val (last, before) = exits.take(2).takeIf { it.size == 2 } ?: return false
    return last.crash && before.crash && now - last.at < LOOP_MS && last.at - before.at < LOOP_MS
}

/**
 * Depois de duas falhas ao abrir, o launcher usa as opções padrão sem apagar as do usuário.
 * Fica assim até a pessoa pedir as opções dela de volta: abrir bem no modo seguro não prova que elas funcionam.
 */
class SafeStart(
    context: Context,
    looping: () -> Boolean = { crashLoop(context.lastExits(2), System.currentTimeMillis()) },
    lastExitWasCrash: () -> Boolean = { context.lastExits(1).firstOrNull()?.crash == true },
) {
    private val saved = context.getSharedPreferences("inicio", Context.MODE_PRIVATE)
    private val _safeMode: MutableStateFlow<Boolean>
    val safeMode: StateFlow<Boolean> get() = _safeMode.asStateFlow()

    init {
        val previous = StartRecord(saved.getBoolean(HEALTHY, true), saved.getInt(FAILURES, 0))
        val record = nextStart(previous, lastExitWasCrash = !previous.healthy && lastExitWasCrash())
        // O histórico cobre o armazenamento cheio, quando a contagem não é gravada.
        val safe = saved.getBoolean(SAFE, false) || record.failures >= SAFE_MODE_FAILURES || looping()
        _safeMode = MutableStateFlow(safe)
        // Gravado na hora: uma falha logo a seguir perderia uma gravação adiada.
        save(record, now = true)
    }

    fun markHealthy() = save(StartRecord(), now = false)

    fun leave() {
        _safeMode.value = false
        save(StartRecord(healthy = false), now = true)
    }

    private fun save(record: StartRecord, now: Boolean) = saved.edit(commit = now) {
        putBoolean(HEALTHY, record.healthy)
        putInt(FAILURES, record.failures)
        putBoolean(SAFE, _safeMode.value)
    }

    private companion object {
        const val HEALTHY = "saudavel"
        const val FAILURES = "falhas"
        const val SAFE = "modoSeguro"
    }
}

private val CRASHES = setOf(
    ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
)

private fun Context.lastExits(count: Int): List<Exit> =
    getSystemService(ActivityManager::class.java)
        .getHistoricalProcessExitReasons(packageName, 0, count)
        .map { Exit(it.reason in CRASHES, it.timestamp) }
