package dev.muryo.launcher

import android.app.Application
import dev.muryo.launcher.apps.AppRepository
import dev.muryo.launcher.apps.SystemAppSource
import dev.muryo.launcher.apps.UsageStore
import dev.muryo.launcher.icons.IconLoader
import dev.muryo.launcher.icons.IconPacks
import dev.muryo.launcher.icons.SystemAppIcons
import dev.muryo.launcher.settings.SettingsStore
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

/** Guarda o que as telas compartilham. Tudo é criado só quando alguém usa. */
class MuryoApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settingsStore by lazy { SettingsStore(File(filesDir, "opcoes.json"), scope) }
    val usage by lazy { UsageStore(File(filesDir, "uso.json"), scope) }
    val iconPacks by lazy { IconPacks(this) }
    val iconLoader by lazy { IconLoader(iconPacks, SystemAppIcons(this), resources.displayMetrics.density) }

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

    /** Atualiza os ícones de calendário quando o dia muda. */
    fun refreshDay() {
        val today = LocalDate.now()
        if (today == iconDay) return
        iconDay = today
        _iconVersion.update { it + 1 }
    }
}
