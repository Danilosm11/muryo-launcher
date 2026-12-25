package dev.muryo.launcher.apps

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import dev.muryo.launcher.search.AppEntry
import dev.muryo.launcher.settings.AppKey

class SystemAppSource(private val context: Context) : AppSource {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    override fun installed(): List<AppEntry> = launcherApps.profiles.flatMap { user ->
        val serial = users.getSerialNumberForUser(user)
        launcherApps.getActivityList(null, user).map { info ->
            AppEntry(
                AppKey(info.componentName.packageName, info.componentName.className, serial),
                info.label.toString(),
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

    override fun defaultPackage(role: DockRole): String? {
        val intent = when (role) {
            DockRole.PHONE -> Intent(Intent.ACTION_DIAL)
            DockRole.BROWSER -> Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            DockRole.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            DockRole.GALLERY -> Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY)
        }
        val found = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        // "android" é a tela que pergunta qual app usar: não há um padrão definido.
        return found?.activityInfo?.packageName?.takeIf { it != "android" }
    }

    private fun AppKey.component() = ComponentName(packageName, activity)

    private fun AppKey.user(): UserHandle =
        users.getUserForSerialNumber(userSerial) ?: throw ActivityNotFoundException("Perfil removido")
}
