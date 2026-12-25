package dev.muryo.launcher

import android.content.pm.ActivityInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManifestTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun respondeAoBotaoDeInicio() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(ctx.packageName)
        val found = ctx.packageManager.resolveActivity(intent, 0)
        assertEquals("dev.muryo.launcher.MainActivity", found?.activityInfo?.name)
    }

    @Test
    fun soPedeAsPermissoesPrevistas() {
        val permissions = ctx.packageManager
            .getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
            .filter { it.startsWith("android.permission.") }
            .toSet()
        assertEquals(
            setOf("android.permission.SET_WALLPAPER", "android.permission.REQUEST_DELETE_PACKAGES"),
            permissions,
        )
    }

    @Test
    fun asTelasFicamNaVertical() {
        val activities = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_ACTIVITIES).activities!!
            .filter { it.name.startsWith("dev.muryo.") }
        assertEquals(4, activities.size)
        for (a in activities) assertEquals(a.name, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.screenOrientation)
    }
}
