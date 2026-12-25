package dev.muryo.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
