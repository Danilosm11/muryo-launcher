package dev.muryo.launcher.settings

import androidx.datastore.core.CorruptionException
import dev.muryo.launcher.theme.addTheme
import dev.muryo.launcher.theme.applyTheme
import dev.muryo.launcher.theme.deleteTheme
import dev.muryo.launcher.theme.duplicateTheme
import dev.muryo.launcher.theme.editActiveTheme
import dev.muryo.launcher.theme.renameTheme
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuebraOpcoesTest {
    @get:Rule val folder = TemporaryFolder()
    private val serializer = JsonSerializer(MuryoSettings.serializer(), MuryoSettings())

    private fun write(s: MuryoSettings) = runBlocking { ByteArrayOutputStream().also { serializer.writeTo(s, it) }.toByteArray() }
    /** null = tratado como corrompido. */
    private fun read(bytes: ByteArray): MuryoSettings? = runBlocking {
        try { serializer.readFrom(bytes.inputStream()) } catch (_: CorruptionException) { null }
    }

    private fun <T> withStore(file: File, block: suspend (SettingsStore) -> T): T = runBlocking {
        val job = Job()
        try { block(SettingsStore(file, CoroutineScope(Dispatchers.IO + job))) } finally { job.cancelAndJoin() }
    }

    private fun Random.text() = listOf("", " ", "\u0000", "\"\\\n", "😀", "ı", "a".repeat(5000), "مرحبا", "null")[nextInt(9)]
    private fun Random.int() = listOf(0, -1, 1, Int.MAX_VALUE, Int.MIN_VALUE, nextInt())[nextInt(6)]
    private fun Random.float() = listOf(0f, -1f, Float.MAX_VALUE, -Float.MAX_VALUE, Float.MIN_VALUE, nextFloat())[nextInt(6)]
    private fun Random.key() = if (nextInt(3) == 0) null else AppKey(text(), text(), listOf(0L, Long.MAX_VALUE, Long.MIN_VALUE)[nextInt(3)])
    private fun Random.keys() = List(nextInt(9)) { key() }
    private fun <T> Random.of(list: List<T>) = list[nextInt(list.size)]
    private fun Random.theme() = MuryoTheme(
        text(), text(), ThemeColors(int(), int(), int(), int(), int(), int(), int()), Borders(float(), float()), of(ThemeOrigin.entries),
    )
    private fun Random.settings() = MuryoSettings(
        HomeSettings(of(SearchPlace.entries), nextBoolean(), int(), if (nextBoolean()) keys() else null, nextBoolean(), keys(), nextBoolean(), nextBoolean(), of(ClockColor.entries)),
        DrawerSettings(of(DrawerLayout.entries), of(SearchPlace.entries), int(), int(), nextBoolean()),
        List(nextInt(4)) { theme() }, text(), text(), nextBoolean(), List(nextInt(3)) { ImportedFont(text(), text()) },
        text(), text(), float(), text(), KnownWallpaper(int(), nextBoolean()), of(AnimationSpeed.entries),
    )

    @Test
    fun idaEVoltaComExtremos() {
        val r = Random(1)
        repeat(3_000) {
            val s = r.settings()
            assertEquals(s, read(write(s)))
            val clean = s.sanitized()
            assertEquals(clean, clean.sanitized())
            assertEquals(clean, read(write(clean)))
            assertTrue(clean.home.dockCount in DOCK_RANGE && clean.home.rowApps.size == ROW_SLOTS)
            assertTrue(clean.drawer.columns in COLUMN_RANGE && clean.drawer.iconSizeDp in ICON_SIZE_RANGE && clean.textScale in TEXT_SCALE_RANGE)
            clean.activeTheme; clean.safe(); clean.resetKeepingLibrary()
            LayoutPreset.entries.forEach { p -> clean.withPreset(p).let { assertEquals(it, it.withPreset(p)) } }
        }
    }

    private val full = MuryoSettings(
        home = HomeSettings(dockApps = listOf(AppKey("a", "b", 1), null), rowApps = listOf(AppKey("c", "d", 2), null, null, null)),
        themes = listOf(BuiltInTheme.copy(id = "t", name = "T", origin = ThemeOrigin.EDITED)), themeId = "t",
        iconPack = "p", fonts = listOf(ImportedFont("f", "F")), launcherFontId = "f", clockFontId = "f", wallpaperPicker = "w",
        knownWallpaper = KnownWallpaper(1, true),
    )

    private val allJson = Json { encodeDefaults = true }

    /** Todas as cópias de [e] com uma folha ou ramo trocado. */
    private fun variants(e: JsonElement, path: String, swap: JsonElement): List<Pair<String, JsonElement>> = listOf(path to swap) + when (e) {
        is JsonObject -> e.flatMap { (k, v) -> variants(v, "$path.$k", swap).map { (p, n) -> p to JsonObject(e + (k to n)) } }
        is JsonArray -> e.flatMapIndexed { i, v -> variants(v, "$path[$i]", swap).map { (p, n) -> p to JsonArray(e.toMutableList().also { it[i] = n }) } }
        else -> emptyList()
    }

    @Test
    fun camposTrocadosDeTipoNuncaDerrubam() {
        val root = allJson.encodeToJsonElement(MuryoSettings.serializer(), full)
        val swaps = mapOf(
            "null" to JsonNull, "texto" to JsonPrimitive("FUTURO"), "número" to JsonPrimitive(99999999999999999L), "fração" to JsonPrimitive(1.5),
            "1e999" to Json.parseToJsonElement("1e999"), "bool" to JsonPrimitive(true), "lista" to JsonArray(emptyList()), "objeto" to JsonObject(emptyMap()),
        )
        for ((name, swap) in swaps) {
            val lost = mutableListOf<String>()
            for ((path, element) in variants(root, "", swap)) {
                val got = read(element.toString().toByteArray())
                if (got == null) lost += path else got.sanitized()
            }
            println("QUEBRA json trocado por $name apaga tudo em: $lost")
        }
    }

    @Test
    fun jsonCortadoOuSujoNuncaDerruba() {
        val bytes = write(full)
        for (n in bytes.indices) read(bytes.copyOf(n))
        val r = Random(2)
        repeat(20_000) { read(bytes.copyOf().also { b -> repeat(r.nextInt(1, 4)) { b[r.nextInt(b.size)] = r.nextInt(256).toByte() } })?.sanitized() }
    }

    @Test
    fun arquivoVazioNaoDerruba() {
        val file = folder.newFile("vazio.json")
        assertEquals(MuryoSettings(), withStore(file) { it.settings.first() })
    }

    @Test
    fun versaoFuturaMantemOQueEntende() {
        val json = """{"futuro":{"a":[1]},"iconPack":"p","animation":"TURBO","home":{"search":"LADO","dockCount":5,"novo":1},"drawer":{"layout":"ESPIRAL","columns":5}}"""
        val s = read(json.toByteArray())!!
        assertEquals(MuryoSettings(iconPack = "p", home = HomeSettings(dockCount = 5), drawer = DrawerSettings(columns = 5)), s)
    }

    @Test
    fun gravacoesSimultaneasNaoSePerdem() {
        val file = File(folder.root, "opcoes.json")
        val s = withStore(file) { store ->
            val jobs = CoroutineScope(Dispatchers.Default)
            List(60) { i -> jobs.launch { store.update { it.copy(fonts = it.fonts + ImportedFont("$i", "$i")) } } }.forEach { it.join() }
            store.settings.first()
        }
        assertEquals((0 until 60).map { "$it" }.toSet(), s.fonts.map { it.id }.toSet())
    }

    @Test
    fun dockEFileiraEmSequenciasAleatorias() {
        val r = Random(3)
        repeat(2_000) {
            var h = HomeSettings(dockApps = if (r.nextBoolean()) null else r.keys())
            repeat(40) {
                val slots = r.of(Slots.entries)
                val other = Slots.entries.first { it != slots }
                val shown = h.visible(slots)
                val otherShown = h.visible(other)
                val index = r.nextInt(shown.size)
                when (r.nextInt(4)) {
                    0 -> {
                        val key = r.key()
                        val next = h.put(SlotRef(slots, index), key)
                        assertEquals(shown.toMutableList().also { it[index] = key }, next.visible(slots))
                        h = next
                    }
                    1 -> {
                        val delta = r.nextInt(-7, 8)
                        val next = h.move(SlotRef(slots, index), delta)
                        val target = index + delta
                        val expected = shown.toMutableList()
                        if (target in shown.indices) { expected[index] = shown[target]; expected[target] = shown[index] }
                        assertEquals(expected, next.visible(slots))
                        h = next
                    }
                    2 -> {
                        val installed = shown.filterNotNull().filter { r.nextBoolean() }.toSet()
                        val free = h.firstFree(slots, installed)
                        assertEquals(shown.indices.firstOrNull { i -> shown[i].let { it == null || installed.current(it) == null } }, free)
                    }
                    else -> {
                        // Encolher e crescer o dock devolve os mesmos apps.
                        val old = h.dockCount
                        val dock = h.visible(Slots.DOCK)
                        h = h.copy(dockCount = 3).let { it.move(SlotRef(Slots.DOCK, 0), 1).move(SlotRef(Slots.DOCK, 1), -1) }.copy(dockCount = old)
                        assertEquals(dock, h.visible(Slots.DOCK))
                        h = MuryoSettings(home = h.copy(dockCount = r.nextInt(3, 7))).sanitized().home
                        continue0()
                    }
                }
                if (h.visible(other).size == otherShown.size) assertEquals(otherShown, h.visible(other))
            }
        }
    }
    private fun continue0() = Unit

    @Test
    fun temasEmSequenciasAleatorias() {
        val r = Random(4)
        repeat(1_000) {
            var s = MuryoSettings()
            repeat(40) { step ->
                val ids = s.themes.map { it.id } + BuiltInTheme.id + "não existe"
                val id = r.of(ids)
                val before = s
                s = when (r.nextInt(6)) {
                    0 -> s.addTheme(BuiltInTheme.copy(id = "$it-$step", name = "n$step", origin = ThemeOrigin.IMPORTED), r.nextBoolean())
                    1 -> s.applyTheme(id)
                    2 -> s.renameTheme(id, r.text())
                    3 -> s.duplicateTheme(id)
                    4 -> s.deleteTheme(if (r.nextBoolean()) s.themeId else id)
                    else -> s.editActiveTheme { t -> t.copy(id = "x", origin = ThemeOrigin.BUILT_IN, colors = t.colors.copy(accent = r.nextInt())) }
                }
                assertEquals(s.themes.size, s.themes.map { it.id }.toSet().size)
                assertEquals("tema ativo existe", s.themeId, s.activeTheme.id)
                assertTrue(s.themes.none { it.id == BuiltInTheme.id || it.origin == ThemeOrigin.BUILT_IN || it.name.isBlank() })
                // Importados só mudam de nome.
                for (t in before.themes.filter { it.origin == ThemeOrigin.IMPORTED }) {
                    s.themes.firstOrNull { it.id == t.id }?.let { assertEquals(t.colors, it.colors) }
                }
            }
        }
    }
}
