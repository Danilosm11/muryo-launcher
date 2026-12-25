package dev.muryo.launcher.apps

import org.junit.Assert.assertEquals
import org.junit.Test

class BadgesTest {
    private val note = Note("a", 0, ongoing = false, summary = false, allowed = true)

    @Test
    fun soContaNotificacaoQueAPessoaPodeLimpar() {
        val notes = listOf(
            note, note, note.copy(userSerial = 10),
            note.copy(packageName = "música", ongoing = true),
            note.copy(packageName = "grupo", summary = true),
            note.copy(packageName = "silenciado", allowed = false),
        )
        assertEquals(setOf(AppOwner("a", 0), AppOwner("a", 10)), badged(notes))
    }
}
