package dev.muryo.launcher

import android.app.Application
import android.widget.Toast
import dev.muryo.launcher.apps.AppRepository
import dev.muryo.launcher.apps.SystemAppSource
import dev.muryo.launcher.apps.UsageStore
import dev.muryo.launcher.fonts.FontStore
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconPacks
import dev.muryo.launcher.icons.SystemAppIcons
import dev.muryo.launcher.settings.MuryoSettings
import dev.muryo.launcher.safety.SafeStart
import dev.muryo.launcher.settings.SettingsStore
import dev.muryo.launcher.settings.safe
import dev.muryo.launcher.settings.withoutMissingPack
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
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
        // A lista de apps começa a ser lida antes de a tela existir.
        scope.launch { apps }
        val started = System.currentTimeMillis()
        scope.launch {
            // Só com a lista lida de verdade: sem ela, toda fonte pareceria sobra.
            val saved = settingsStore.read() ?: return@launch
            fonts.keepOnly(saved.fonts.mapTo(HashSet()) { it.id }, before = started)
        }
    }

    /** As opções que valem na tela: as gravadas ou, no modo seguro, as padrão. */
    fun shown(saved: MuryoSettings, safeMode: Boolean): MuryoSettings = if (safeMode) saved.safe() else saved

    fun updateSettings(change: (MuryoSettings) -> MuryoSettings) {
        scope.launch {
            if (settingsStore.update(change)) return@launch
            withContext(Dispatchers.Main) {
                Toast.makeText(this@MuryoApp, R.string.save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Esquece o pack desinstalado. Devolve `true` se precisou mudar. */
    suspend fun dropMissingPack(): Boolean {
        val installed = iconPacks.installed().mapTo(HashSet()) { it.packageName }
        var dropped = false
        settingsStore.update { old -> old.withoutMissingPack(installed).also { dropped = it != old } }
        return dropped
    }

    /** Atualiza os ícones de calendário quando o dia muda. */
    fun refreshDay() {
        val today = LocalDate.now()
        if (today == iconDay) return
        iconDay = today
        _iconVersion.update { it + 1 }
    }
}
