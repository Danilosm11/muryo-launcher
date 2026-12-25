package dev.muryo.launcher.safety

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuebraInicioTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun sequenciasAleatoriasComRelogioMudando() {
        val r = Random(1)
        repeat(150) {
            context.getSharedPreferences("inicio", Context.MODE_PRIVATE).edit().clear().commit()
            var healthy = true
            var failures = 0
            var safe = false
            repeat(20) {
                SystemClock.setCurrentTimeMillis(r.nextLong(1, 4_000_000_000_000))
                val crashed = r.nextInt(3) > 0
                val start = SafeStart(context) { crashed }
                failures = if (!healthy && crashed) failures + 1 else 0
                healthy = false
                // Uma vez ligado, só a pessoa desliga.
                safe = safe || failures >= 2
                assertEquals(safe, start.safeMode.value)
                when (r.nextInt(4)) {
                    0 -> { start.markHealthy(); healthy = true; failures = 0 }
                    1 -> { start.leave(); failures = 0; safe = false; assertFalse(start.safeMode.value) }
                }
            }
        }
    }

    @Test
    fun valoresAbsurdosGravados() {
        val saved = context.getSharedPreferences("inicio", Context.MODE_PRIVATE)
        for (n in listOf(Int.MAX_VALUE, -5)) {
            saved.edit().putBoolean("saudavel", false).putInt("falhas", n).commit()
            println("QUEBRA falhas=$n -> modo seguro ${SafeStart(context) { true }.safeMode.value}")
        }
    }

    @Test
    fun leituraRealDoMotivoDaSaidaNaoDerruba() {
        context.getSharedPreferences("inicio", Context.MODE_PRIVATE).edit().putBoolean("saudavel", false).commit()
        assertFalse(SafeStart(context).safeMode.value)
    }
}
