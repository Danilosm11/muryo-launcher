package dev.muryo.launcher.icons

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.ui.AppIcon
import dev.muryo.launcher.ui.IconChoice
import dev.muryo.launcher.ui.LocalIconChoice
import dev.muryo.launcher.ui.LocalIconLoader
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class QuebraPackNaTelaTest {
    @get:Rule val rule = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun iconeDePackComCodificacaoDesconhecidaNaoDerrubaATela() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val zip = File(folder.root, "ruim.apk")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("assets/appfilter.xml"))
            it.write("""<?xml version="1.0" encoding="utf8mb4"?><resources/>""".toByteArray())
            it.closeEntry()
        }
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = "ruim"
            applicationInfo = ApplicationInfo().apply { packageName = "ruim"; sourceDir = zip.path; publicSourceDir = zip.path }
        })
        val assets = context.packageManager.getResourcesForApplication("ruim").assets
        assets.javaClass.getMethod("addAssetPath", String::class.java).invoke(assets, zip.path)
        val loader = IconLoader(IconPacks(context), SystemAppIcons(context), { 1f })
        rule.setContent {
            CompositionLocalProvider(LocalIconLoader provides loader, LocalIconChoice provides IconChoice("ruim", false)) {
                AppIcon(AppKey("a", "b", 0), 48)
            }
        }
        repeat(20) { rule.waitForIdle(); Thread.sleep(20) }
    }
}
