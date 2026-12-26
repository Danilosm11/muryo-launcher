package dev.muryo.launcher.apps

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.util.Log
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey

data class Candidate(val packageName: String, val isSystem: Boolean)

/** [resolved] é "android" quando o sistema perguntaria qual app usar: não há um padrão definido. */
fun chooseDefault(resolved: String?, candidates: List<Candidate>): String? =
    resolved?.takeIf { it != "android" }
        ?: (candidates.firstOrNull { it.isSystem } ?: candidates.firstOrNull())?.packageName

/** Um perfil de trabalho com problema não pode esconder os apps pessoais. Só a falha de [own] sai daqui. */
fun <U> readProfiles(profiles: List<U>, own: U, read: (U) -> List<AppEntry>): List<AppEntry> = profiles.flatMap { user ->
    try {
        read(user)
    } catch (e: RuntimeException) {
        if (user == own) throw e
        Log.w("Muryo", "Perfil não lido", e)
        emptyList()
    }
}

class SystemAppSource(private val context: Context) : AppSource {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    override fun installed(): List<AppEntry> = readProfiles(launcherApps.profiles, Process.myUserHandle()) { user ->
        val serial = users.getSerialNumberForUser(user)
        launcherApps.getActivityList(null, user).map { info ->
            val label = info.label.toString()
            AppEntry(
                AppKey(info.componentName.packageName, info.componentName.className, serial), label,
                if (user == Process.myUserHandle()) label else context.packageManager.getUserBadgedLabel(label, user).toString(),
            )
        }
    }

    override fun listen(onChange: (packageName: String) -> Unit) {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) = onChange(packageName)
            override fun onPackageRemoved(packageName: String, user: UserHandle) = onChange(packageName)
            override fun onPackageChanged(packageName: String, user: UserHandle) = onChange(packageName)
            override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                names.forEach(onChange)
            override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) =
                names.forEach(onChange)
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        // Perfil de trabalho criado, removido, pausado ou retomado não passa pelo aviso acima, nem outro idioma, que muda os nomes.
        val profiles = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onChange("")
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
            addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        context.registerReceiver(profiles, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    override fun start(key: AppKey, options: Bundle?) =
        launcherApps.startMainActivity(key.component(), key.user(), null, options)

    override fun showInfo(key: AppKey) =
        launcherApps.startAppDetailsActivity(key.component(), key.user(), null, null)

    override fun uninstall(key: AppKey) = context.startActivity(
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", key.packageName, null))
            .putExtra(Intent.EXTRA_USER, key.user())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    override fun shortcuts(key: AppKey): List<AppShortcut> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery().setActivity(key.component())
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        return launcherApps.getShortcuts(query, key.user()).orEmpty()
            .filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .map { AppShortcut(it.id, (it.shortLabel ?: it.longLabel ?: it.id).toString()) }
    }

    override fun startShortcut(key: AppKey, id: String) =
        launcherApps.startShortcut(key.packageName, id, null, null, key.user())

    override fun defaultPackage(role: DockRole): String? {
        val intent = when (role) {
            DockRole.PHONE -> Intent(Intent.ACTION_DIAL)
            DockRole.BROWSER -> Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            DockRole.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            DockRole.GALLERY -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
        }
        val packages = context.packageManager
        val candidates = packages.queryIntentActivities(intent, 0).map {
            val flags = it.activityInfo.applicationInfo.flags
            Candidate(it.activityInfo.packageName, isSystem = flags and ApplicationInfo.FLAG_SYSTEM != 0)
        }
        return chooseDefault(packages.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName, candidates)
    }

    private fun AppKey.component() = ComponentName(packageName, activity)

    private fun AppKey.user(): UserHandle =
        users.getUserForSerialNumber(userSerial) ?: throw ActivityNotFoundException("Perfil removido")
}
