package dev.muryo.launcher.apps

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.Assert.assertThrows
import dev.muryo.launcher.settings.AppKey
import dev.muryo.launcher.search.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
class DefaultAppTest {
    private val camera = Candidate("com.sec.camera", isSystem = true)
    private val interceptor = Candidate("io.manager", isSystem = false)

    @Test
    fun respeitaOPadraoDefinido() = assertEquals("io.manager", chooseDefault("io.manager", listOf(camera, interceptor)))

    @Test
    fun semPadraoPrefereOAppDoSistema() {
        // No A16, o App Manager também responde ao pedido de câmera e o Android devolve a tela de escolha.
        assertEquals("com.sec.camera", chooseDefault("android", listOf(interceptor, camera)))
        assertEquals("com.sec.camera", chooseDefault(null, listOf(interceptor, camera)))
    }

    @Test
    fun semAppDoSistemaUsaOPrimeiro() {
        assertEquals("io.manager", chooseDefault("android", listOf(interceptor)))
        assertNull(chooseDefault("android", emptyList()))
    }

    @Test
    fun perfilComFalhaNaoEscondeOsOutrosApps() {
        val mine = AppEntry(AppKey("a", "a.Main", 0), "A")
        fun read(failing: String) = readProfiles(listOf("eu", "trabalho"), own = "eu") {
            if (it == failing) throw SecurityException("bloqueado")
            listOf(mine)
        }
        assertEquals(listOf(mine), read(failing = "trabalho"))
        // Sem o perfil principal a lista não serve: quem chama tenta de novo.
        assertThrows(SecurityException::class.java) { read(failing = "eu") }
    }
}
