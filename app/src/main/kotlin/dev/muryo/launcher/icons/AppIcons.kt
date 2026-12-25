package dev.muryo.launcher.icons

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserManager
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import dev.muryo.launcher.settings.AppKey

interface AppIcons {
    fun original(key: AppKey): Drawable

    /** Acrescenta a marca do perfil de trabalho ou de app clonado, se for o caso. */
    fun badge(key: AppKey, bitmap: Bitmap): Bitmap
}

class SystemAppIcons(private val context: Context) : AppIcons {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    override fun original(key: AppKey): Drawable {
        val user = users.getUserForSerialNumber(key.userSerial)
        val info = user?.let {
            launcherApps.resolveActivity(Intent().setClassName(key.packageName, key.activity), it)
        }
        return info?.getIcon(0) ?: context.packageManager.defaultActivityIcon
    }

    override fun badge(key: AppKey, bitmap: Bitmap): Bitmap {
        val user = users.getUserForSerialNumber(key.userSerial) ?: return bitmap
        if (user == Process.myUserHandle()) return bitmap
        return context.packageManager.getUserBadgedIcon(bitmap.toDrawable(context.resources), user)
            .toBitmap(bitmap.width, bitmap.height)
    }
}
