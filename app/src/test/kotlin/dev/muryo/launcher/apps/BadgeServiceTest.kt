package dev.muryo.launcher.apps

import android.app.Notification
import android.app.Application
import android.os.Looper
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BadgeServiceTest {
    private val controller = Robolectric.buildService(BadgeService::class.java).create()
    private val service = controller.get()

    /** A leitura é em outra thread; o resultado volta para esta. */
    private fun settle() = repeat(20) {
        Thread.sleep(10)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
    }

    private fun packages() = BadgeService.badges.value.map { it.packageName }.toSet()

    @Test
    fun rajadaDeAvisosTerminaCertaEDesligarLimpa() {
        shadowOf(service).addActiveNotification("a", 1, Notification())
        service.onListenerConnected()
        settle()
        assertEquals(setOf("a"), packages())

        shadowOf(service).addActiveNotification("b", 2, Notification())
        repeat(50) { service.onNotificationPosted(null) }
        settle()
        assertEquals(setOf("a", "b"), packages())

        service.onNotificationPosted(null)
        service.onListenerDisconnected()
        settle()
        assertEquals(emptySet<String>(), packages())
        controller.destroy()
    }
}
