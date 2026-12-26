package dev.muryo.launcher.apps

import android.os.Bundle
import android.util.Log
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.search.SearchIndex
import dev.muryo.launcher.search.sortApps
import dev.muryo.launcher.settings.AppKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DockRole { PHONE, BROWSER, CAMERA, GALLERY }

/** Ação que o próprio app oferece, como "Nova aba". */
data class AppShortcut(val id: String, val label: String)

/** O que o launcher precisa do sistema para listar e abrir apps. */
interface AppSource {
    fun installed(): List<AppEntry>
    fun listen(onChange: (packageName: String) -> Unit)
    fun start(key: AppKey, options: Bundle?)
    fun showInfo(key: AppKey)
    fun uninstall(key: AppKey)
    fun defaultPackage(role: DockRole): String?
    fun shortcuts(key: AppKey): List<AppShortcut> = emptyList()
    fun startShortcut(key: AppKey, id: String) = Unit
}

private const val TAG = "Muryo"
private const val FIRST_RETRY_MS = 500L
private const val LAST_RETRY_MS = 60_000L

class AppRepository(
    private val source: AppSource,
    private val ownPackage: String,
    private val usage: UsageStore,
    private val scope: CoroutineScope,
) {
    private val _apps = MutableStateFlow<List<AppEntry>?>(null)

    /** `null` até a primeira leitura. */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val _index = MutableStateFlow<SearchIndex?>(null)

    /** Os mesmos apps, prontos para a busca. É feito aqui para não atrasar a tela. */
    val index: StateFlow<SearchIndex?> = _index.asStateFlow()

    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Pacotes instalados, removidos ou atualizados. */
    val changes: SharedFlow<String> = _changes.asSharedFlow()

    // Várias mudanças seguidas viram uma releitura só.
    private val reload = Channel<Unit>(Channel.CONFLATED)

    init {
        source.listen { packageName ->
            _changes.tryEmit(packageName)
            reload.trySend(Unit)
        }
        reload.trySend(Unit)
        scope.launch(Dispatchers.IO) {
            var wait = FIRST_RETRY_MS
            for (signal in reload) {
                try {
                    val found = sortApps(source.installed().filter { it.key.packageName != ownPackage })
                    if (found != _apps.value) _index.value = SearchIndex(found)
                    _apps.value = found
                    wait = FIRST_RETRY_MS
                } catch (e: RuntimeException) {
                    // O sistema pode recusar a leitura por um instante, como ao bloquear um perfil: mantém a lista atual.
                    Log.w(TAG, "Falha ao ler os apps", e)
                    delay(wait)
                    wait = (wait * 2).coerceAtMost(LAST_RETRY_MS)
                    reload.trySend(Unit)
                }
            }
        }
    }

    /** Devolve `false` se o app não pôde ser aberto. */
    fun open(key: AppKey, options: Bundle?): Boolean {
        if (!attempt("abrir") { source.start(key, options) }) return false
        scope.launch { usage.markOpened(key, System.currentTimeMillis()) }
        return true
    }

    fun showInfo(key: AppKey) {
        attempt("mostrar informações") { source.showInfo(key) }
    }

    fun uninstall(key: AppKey) {
        attempt("desinstalar") { source.uninstall(key) }
    }

    /** Vazio também quando o Muryo não é o launcher padrão: o Android só mostra os atalhos a ele. */
    suspend fun shortcuts(key: AppKey): List<AppShortcut> = scope.async(Dispatchers.IO) {
        // Fora de quem chama: a leitura não para no meio, e quem chama pode desistir de esperar.
        try {
            source.shortcuts(key)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Atalhos não lidos", e)
            emptyList()
        }
    }.await()

    fun openShortcut(key: AppKey, id: String): Boolean {
        if (!attempt("abrir atalho") { source.startShortcut(key, id) }) return false
        scope.launch { usage.markOpened(key, System.currentTimeMillis()) }
        return true
    }

    /** Telefone, navegador, câmera e galeria; `null` onde não houver app. */
    suspend fun defaultDock(): List<AppKey?> {
        val installed = apps.filterNotNull().first()
        return withContext(Dispatchers.IO) {
            DockRole.entries.map { role ->
                val packageName = try {
                    source.defaultPackage(role)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "App padrão não lido: $role", e)
                    null
                } ?: return@map null
                installed.filter { it.key.packageName == packageName }.minByOrNull { it.key.userSerial }?.key
            }
        }
    }

    /** App desativado, suspenso, removido ou de perfil bloqueado: cada caso lança uma exceção diferente. */
    private fun attempt(what: String, action: () -> Unit): Boolean = try {
        action()
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "Falha ao $what", e)
        false
    }
}
