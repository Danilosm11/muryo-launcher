package dev.muryo.launcher.icons

import android.util.Xml
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppFilterTest {
    private fun parse(xml: String) = parseAppFilter(Xml.newPullParser().apply { setInput(StringReader(xml)) })

    @Test
    fun leItensECalendario() {
        val filter = parse(
            """<resources>
              <item component="ComponentInfo{com.a/com.a.Main}" drawable="a" />
              <item component="ComponentInfo{com.b/.Main}" drawable="b" name="B" />
              <calendar component="ComponentInfo{com.cal/com.cal.All}" prefix="dia_" />
            </resources>""",
        )
        assertEquals(mapOf("com.a/com.a.Main" to "a", "com.b/com.b.Main" to "b"), filter.icons)
        assertEquals(mapOf("com.cal/com.cal.All" to "dia_"), filter.calendars)
    }

    @Test
    fun ignoraItensDefeituosos() {
        val filter = parse(
            """<resources><iconback img1="x"/><scale factor="0.7"/>
              <item drawable="sem_component"/><item component="ComponentInfo{com.a/com.a.X}"/>
              <item component=":CALL" drawable="call"/><item component="ComponentInfo{com.a}" drawable="x"/>
              <item component="ComponentInfo{com.ok/com.ok.Main}" drawable="ok"/>
              <item component="ComponentInfo{com.c""",
        )
        assertEquals(mapOf("com.ok/com.ok.Main" to "ok"), filter.icons)
    }

    @Test
    fun quinzeMilItens() {
        val xml = buildString {
            append("<resources>")
            repeat(15_000) { append("""<item component="ComponentInfo{com.p$it/com.p$it.M}" drawable="d$it"/>""") }
            append("</resources>")
        }
        val icons = parse(xml).icons
        assertEquals(15_000, icons.size)
        assertEquals("d14999", icons["com.p14999/com.p14999.M"])
    }
}
