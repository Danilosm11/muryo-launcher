package dev.muryo.launcher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import dev.muryo.launcher.apps.AppRepository
import dev.muryo.launcher.apps.SystemAppSource
import dev.muryo.launcher.apps.UsageStore
import dev.muryo.launcher.fonts.FontStore
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconPacks
import dev.muryo.launcher.icons.PackWatch
import dev.muryo.launcher.icons.SystemAppIcons
import dev.muryo.launcher.safety.SafeStart
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.settings.SettingsStore
import dev.muryo.launcher.settings.deleteFont
import dev.muryo.launcher.settings.safe
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Guarda o que as telas compartilham. Tudo é criado só quando alguém usa. */
class MuryoApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsStore by lazy { SettingsStore(File(filesDir, "opcoes.json"), scope) }
    val usage by lazy { UsageStore(File(filesDir, "uso.json"), scope) }
    lateinit var safeStart: SafeStart
        private set

    val fonts by lazy { FontStore(File(filesDir, "fonts")) }
    val iconPacks by lazy { IconPacks(this) }
    val iconLoader by lazy { IconLoader(iconPacks, SystemAppIcons(this), density = { resources.displayMetrics.density }) }

    private val packWatch = PackWatch()
    private val _iconVersion = MutableStateFlow(0)

    /** Aumenta quando algum ícone precisa ser desenhado de novo. */
    val iconVersion: StateFlow<Int> = _iconVersion.asStateFlow()
    private var iconDay = LocalDate.now()

    val apps by lazy {
        AppRepository(SystemAppSource(this), packageName, usage, scope).also { repository ->
            scope.launch {
                repository.changes.collect { changed ->
                    iconLoader.invalidate(changed)
                    _iconVersion.update { it + 1 }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        safeStart = SafeStart(this)
        // À meia-noite o calendário muda, mesmo com a tela inicial aberta.
        val day = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refreshDay()
        }
        val dayChanges = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        registerReceiver(day, dayChanges, Context.RECEIVER_NOT_EXPORTED)
        // A lista de apps começa a ser lida antes de a tela existir.
        scope.launch { apps }
        val started = System.currentTimeMillis()
        scope.launch {
            // Só com a lista lida de verdade: sem ela, toda fonte pareceria sobra.
            val saved = settingsStore.read() ?: return@launch
            if (settingsStore.lostNow) withContext(Dispatchers.Main) {
                Toast.makeText(this@MuryoApp, R.string.settings_lost, Toast.LENGTH_LONG).show()
            }
            val ids = saved.fonts.mapTo(HashSet()) { it.id }
            if (!settingsStore.lostOnce) fonts.keepOnly(ids, before = started)
            // As fontes não vão para o backup na nuvem: depois de restaurar, só os nomes voltam.
            val lost = fonts.missing(ids)
            if (lost.isNotEmpty()) settingsStore.update { lost.fold(it) { all, id -> all.deleteFont(id) } }
        }
    }

    /** As opções que valem na tela: as gravadas ou, no modo seguro, as padrão. */
    fun shown(saved: MuryoSettings, safeMode: Boolean): MuryoSettings = if (safeMode) saved.safe() else saved

    fun updateSettings(change: (MuryoSettings) -> MuryoSettings) {
        // Entra na fila aqui mesmo: duas mudanças coladas são gravadas na ordem em que foram feitas.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (settingsStore.update(change)) return@launch
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MuryoApp, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Os apps instalados, ou `null` se a lista ainda não foi lida. */
    fun installed(): Set<AppKey>? = apps.apps.value?.mapTo(HashSet()) { it.key }

    /** Se o pack em uso acabou de ser desinstalado. */
    suspend fun packRemoved(pack: String): Boolean =
        packWatch.removed(pack, iconPacks.installed().mapTo(HashSet()) { it.packageName })

    /** Atualiza os ícones de calendário quando o dia muda. */
    fun refreshDay() {
        val today = LocalDate.now()
        if (today == iconDay) return
        iconDay = today
        _iconVersion.update { it + 1 }
    }
}
