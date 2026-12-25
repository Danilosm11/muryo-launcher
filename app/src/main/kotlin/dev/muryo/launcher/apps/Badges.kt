package dev.muryo.launcher.apps

import android.app.Notification
import android.content.ComponentName
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Um app num perfil, sem dizer qual activity. */
data class AppOwner(val packageName: String, val userSerial: Long)

/** O pouco que o Muryo olha de uma notificação: de quem é, nunca o que diz. */
data class Note(val packageName: String, val userSerial: Long, val ongoing: Boolean, val summary: Boolean, val allowed: Boolean)

/** Quem ganha a bolinha. Música tocando e resumos de grupo não contam. */
fun badged(notes: List<Note>): Set<AppOwner> =
    notes.filter { !it.ongoing && !it.summary && it.allowed }.mapTo(HashSet()) { AppOwner(it.packageName, it.userSerial) }

/** O Android só liga este serviço se a pessoa der acesso às notificações. */
class BadgeService : NotificationListenerService() {
    private val users by lazy { getSystemService(UserManager::class.java) }

    private val scope = MainScope()

    /** Avisos em rajada, como os de um download, viram uma leitura só. */
    private val asks = Channel<Unit>(Channel.CONFLATED)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            for (ask in asks) {
                val found = withContext(Dispatchers.IO) { read() }
                if (connected && found != null) _badges.value = found
                delay(PAUSE_MS)
            }
        }
    }

    private var connected = false

    override fun onListenerConnected() {
        connected = true
        refresh()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) = refresh()

    override fun onListenerDisconnected() {
        connected = false
        _badges.value = emptySet()
    }

    override fun onDestroy() {
        scope.cancel()
        _badges.value = emptySet()
        super.onDestroy()
    }

    private fun refresh() {
        asks.trySend(Unit)
    }

    private fun read(): Set<AppOwner>? =
        try {
            val ranking = Ranking()
            badged(
                activeNotifications.orEmpty().map { sbn ->
                    val flags = sbn.notification.flags
                    Note(
                        sbn.packageName, users.getSerialNumberForUser(sbn.user),
                        ongoing = sbn.isOngoing,
                        summary = flags and Notification.FLAG_GROUP_SUMMARY != 0,
                        allowed = !currentRanking.getRanking(sbn.key, ranking) || ranking.canShowBadge(),
                    )
                },
            )
        } catch (e: RuntimeException) {
            // O acesso pode ser retirado entre o aviso e a leitura.
            Log.w("Muryo", "Notificações não lidas", e)
            null
        }

    companion object {
        private const val PAUSE_MS = 250L
        private val _badges = MutableStateFlow<Set<AppOwner>>(emptySet())
        val badges: StateFlow<Set<AppOwner>> = _badges.asStateFlow()

        fun component(packageName: String) = ComponentName(packageName, BadgeService::class.java.name)
    }
}
