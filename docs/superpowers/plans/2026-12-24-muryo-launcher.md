# Muryo Launcher Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Construir o Muryo Launcher, um launcher Android rápido e muito customizável para o Galaxy A16 4G.

**Architecture:** App nativo de um módulo (`:app`), mais um módulo de medição (`:benchmark`). A lógica (leitura do `.ron`, busca, temas, escolha de ícone) fica em funções Kotlin puras, testadas no computador. As telas Compose recebem estado pronto e devolvem eventos; um único `SettingsStore` guarda todas as opções.

**Tech Stack:** Kotlin 2.5.0, AGP 9.5.3, Gradle 9.9.4, Compose BOM 2026.09.00, Activity Compose 1.13.1, Lifecycle 2.11.1, DataStore 1.3.0, kotlinx.serialization 1.13.0, Coroutines 1.11.0, JUnit 4.13.2, Robolectric 4.18.1, Macrobenchmark 1.5.0.

**Spec:** `docs/superpowers/specs/2026-12-24-launcher-android-design.md`

## Global Constraints

- Nome do app: `Muryo Launcher`. Pacote: `dev.muryo.launcher`. Textos da interface em português, com acentos, em `strings.xml`.
- `minSdk = 34`, `targetSdk = 36`, `compileSdk = 37`, JVM target 17. Só orientação vertical.
- Sem a permissão `INTERNET`. Permissões: apenas `SET_WALLPAPER` e `REQUEST_DELETE_PACKAGES`. A visibilidade dos apps vem de `<queries>`, sem `QUERY_ALL_PACKAGES`.
- Nenhuma dependência além das listadas em Tech Stack e das bibliotecas Compose do BOM (foundation, material3, ui, ui-test).
- Metas no A16, versão release, cerca de 150 apps: filtro até 8 ms; letra até resultado na tela até 50 ms; rolagem com menos de 1% de quadros atrasados; abertura do zero até 800 ms.
- Nada de disco, `PackageManager` ou decodificação de imagem na linha principal.
- O computador tem 7,4 GB de RAM: `org.gradle.jvmargs=-Xmx1536m`, `org.gradle.workers.max=2`, sem emulador. Testes de tela rodam com Robolectric; o resto é conferido no A16.
- **Exigem OK explícito do usuário antes:** baixar e instalar o Android SDK, aceitar as licenças dele e baixar temas de exemplo.
- O pacote principal é `app/src/main/kotlin/dev/muryo/launcher/` (abreviado `main/`) e os testes ficam em `app/src/test/kotlin/dev/muryo/launcher/` (abreviado `test/`).
- Mensagens de commit terminam com `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.

## Review Focus

1. **App do dock removido ou em atualização:** o espaço mostra "+" sem quebrar, e o app volta sozinho quando a atualização termina. (Tarefa 8)
2. **Imagem enorme ou que falha ao abrir (foto de 100 MP, arquivo na nuvem):** a prévia abre reduzida, sem estourar a memória; falha mostra mensagem e mantém o wallpaper. (Tarefa 13)
3. **Pack com mais de 14 mil ícones, trocado duas vezes seguidas:** a tela não trava e vale a última escolha. (Tarefa 7)
4. **`.ron` escrito de outro jeito ou arquivo errado (BOM, comentários, cor sem `Some`, uma foto):** importa ou recusa com mensagem, sem fechar o app. (Tarefa 3)
5. **App que não abre (desativado, suspenso, perfil bloqueado):** mostra "Não foi possível abrir este app" em vez de derrubar o launcher. (Tarefa 6)

## Mapa de arquivos

| Arquivo em `main/` | Responsabilidade |
|---|---|
| `MuryoApp.kt` | Cria e guarda `SettingsStore`, `AppRepository`, `IconLoader`, `FontStore`, `SafeStart` |
| `MainActivity.kt` | Tela inicial e gaveta; trata o botão de início |
| `settings/Settings.kt`, `SettingsStore.kt` | Modelo das opções e gravação |
| `theme/Ron.kt`, `CosmicTheme.kt`, `ThemeOps.kt`, `Contrast.kt` | Leitura do `.ron`, conversão, edição de temas, legibilidade |
| `search/SearchIndex.kt` | Filtro e ordem da busca |
| `apps/AppRepository.kt`, `UsageStore.kt` | Lista de apps, abertura, apps recentes |
| `icons/AppFilter.kt`, `IconPacks.kt`, `IconLoader.kt` | Leitura de packs, escolha, pintura e cache |
| `fonts/FontStore.kt` | Importar, listar e carregar fontes |
| `wallpaper/WallpaperPickers.kt`, `WallpaperActivity.kt`, `Crop.kt` | Escolha, prévia e aplicação |
| `safety/SafeStart.kt` | Modo seguro |
| `ui/MuryoTheme.kt`, `HomeScreen.kt`, `DrawerScreen.kt`, `ItemMenu.kt` | Telas principais |
| `ui/settings/*.kt`, `SettingsActivity.kt` | Uma tela por seção das configurações |

---

### Task 1: Ferramentas e app vazio que abre como launcher

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle.properties`, `app/build.gradle.kts`, `.gitignore`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/{strings,themes}.xml`, `main/MuryoApp.kt`, `main/MainActivity.kt`
- Test: `test/ManifestTest.kt`

**Interfaces:**
- Produces: `class MuryoApp : Application`, `class MainActivity : ComponentActivity`; comandos `./gradlew :app:testDebugUnitTest` e `:app:assembleDebug`.

- [ ] **Step 1: Com o OK do usuário, instalar o SDK em `~/Android/Sdk`**

Baixar o pacote `commandlinetools-linux` listado em `https://dl.google.com/android/repository/repository2-3.xml`, conferir o checksum dali, extrair em `~/Android/Sdk/cmdline-tools/latest`. O usuário aceita as licenças rodando `sdkmanager --licenses`. Depois: `sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;37.0.0"` (se essa versão de build-tools não existir, a mais recente estável que `sdkmanager --list` mostrar). Criar `local.properties` com `sdk.dir`.

- [ ] **Step 2: Criar o projeto Gradle**

Baixar o Gradle 9.9.4 uma vez, conferindo o SHA-256 publicado em `services.gradle.org`, só para gerar o wrapper. O AGP 9 já inclui suporte a Kotlin: não aplicar `org.jetbrains.kotlin.android`; aplicar os plugins `compose` e `serialization` na versão 2.5.0. Release com `isMinifyEnabled = true`, assinado com a chave de debug, já que o app não vai para loja. `.gitignore` inclui `.superpowers/`, `local.properties`, `build/`, `.gradle/`.

- [ ] **Step 3: Escrever o teste**

```kotlin
@RunWith(RobolectricTestRunner::class)
class ManifestTest {
  private val ctx = ApplicationProvider.getApplicationContext<Context>()
  @Test fun respondeAoBotaoDeInicio() {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(ctx.packageName)
    assertEquals("dev.muryo.launcher.MainActivity", ctx.packageManager.resolveActivity(i, 0)!!.activityInfo.name)
  }
  @Test fun soPedeAsPermissoesPrevistas() {
    val p = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
      .requestedPermissions.orEmpty().filter { it.startsWith("android.permission.") }.toSet()
    assertEquals(setOf("android.permission.SET_WALLPAPER", "android.permission.REQUEST_DELETE_PACKAGES"), p)
  }
}
```

- [ ] **Step 4: Rodar e ver falhar:** `./gradlew :app:testDebugUnitTest` → FAIL (activity não declarada).

- [ ] **Step 5: Declarar o manifest e a activity**

`MainActivity`: `launchMode="singleTask"`, `stateNotNeeded="true"`, `screenOrientation="portrait"`, `windowSoftInputMode="adjustResize"`, `exported="true"`, filtro `MAIN` + `HOME` + `DEFAULT`. Tema com `windowShowWallpaper=true` e fundo transparente; `enableEdgeToEdge()`. `<queries>` com: `MAIN`/`LAUNCHER`; `org.adw.launcher.THEMES`; `com.novalauncher.THEME`; `com.gau.go.launcherex.theme`; `GET_CONTENT` e `PICK` com `image/*`. A tela mostra só o texto "Muryo Launcher".

- [ ] **Step 6: Rodar e ver passar:** mesmo comando → PASS; `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL.

- [ ] **Step 7: Conferir no A16**

O usuário ativa a depuração USB e autoriza o computador. Se o "Bloqueador automático" da Samsung impedir a instalação, só o usuário decide desligá-lo, sabendo que isso libera apps de fora da loja e comandos por USB até ele ligar de novo. `adb install -r app/build/outputs/apk/debug/app-debug.apk` → `Success`; o botão de início oferece o Muryo Launcher. Anotar no plano a versão do Android (`adb shell getprop ro.build.version.release`) e a RAM (`adb shell cat /proc/meminfo`).

- [ ] **Step 8: Commit:** `git init`, incluir `docs/` e o projeto, `git commit -m "feat: app vazio que abre como launcher"`

---

### Task 2: Modelo e gravação das opções

**Files:**
- Create: `main/settings/Settings.kt`, `main/settings/SettingsStore.kt`
- Test: `test/settings/SettingsTest.kt`, `test/settings/SettingsStoreTest.kt`

**Interfaces:**
- Produces (todas `@Serializable`; cores são `Int` ARGB):

```kotlin
data class AppKey(val packageName: String, val activity: String, val userSerial: Long)
enum class SearchPlace { BOTTOM, TOP, HIDDEN }
enum class DrawerLayout { GRID, LIST }
enum class AnimationSpeed(val factor: Float) { NORMAL(1f), FAST(0.5f), OFF(0f) }
enum class ThemeOrigin { BUILT_IN, IMPORTED, EDITED }
data class HomeSettings(val search: SearchPlace = BOTTOM, val dockEnabled: Boolean = true, val dockCount: Int = 4,
  val dockApps: List<AppKey?>? = null, val rowEnabled: Boolean = false, val rowApps: List<AppKey?> = List(4) { null },
  val clockEnabled: Boolean = true)
data class DrawerSettings(val layout: DrawerLayout = GRID, val search: SearchPlace = BOTTOM, val columns: Int = 4,
  val iconSizeDp: Int = 48, val showLabels: Boolean = true)
data class ThemeColors(val background: Int, val surface: Int, val surface2: Int, val text: Int,
  val accent: Int, val border: Int, val alert: Int)
data class Borders(val cornerDp: Float = 14f, val widthDp: Float = 2f)
data class MuryoTheme(val id: String, val name: String, val colors: ThemeColors, val borders: Borders, val origin: ThemeOrigin)
data class ImportedFont(val id: String, val name: String)
data class MuryoSettings(val home: HomeSettings, val drawer: DrawerSettings, val themes: List<MuryoTheme>,
  val themeId: String, val iconPack: String?, val tintIcons: Boolean, val fonts: List<ImportedFont>,
  val launcherFontId: String?, val clockFontId: String?, val textScale: Float,
  val wallpaperPicker: String?, val animation: AnimationSpeed)   // todos com valor padrão
val BuiltInTheme: MuryoTheme                       // id "muryo"
val MuryoSettings.activeTheme: MuryoTheme          // BuiltInTheme se o id não existir
fun MuryoSettings.sanitized(): MuryoSettings
fun MuryoSettings.resetKeepingLibrary(): MuryoSettings
enum class LayoutPreset { A, B, C }
fun MuryoSettings.withPreset(p: LayoutPreset): MuryoSettings
class SettingsStore(file: File, scope: CoroutineScope) { val settings: Flow<MuryoSettings>; suspend fun update(f: (MuryoSettings) -> MuryoSettings) }
```

`dockApps == null` significa "primeira abertura"; `clockFontId == null` significa "a mesma do launcher". `BuiltInTheme`: fundo `#14161B`, superfície `#20242C`, superfície 2 `#2D333E`, texto `#E8EAED`, destaque e borda `#7FD1AE`, alerta `#F2777A`.

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun atalhosPreenchemInicioEGaveta() {
  val b = MuryoSettings().withPreset(LayoutPreset.B)
  assertEquals(SearchPlace.TOP, b.home.search); assertTrue(b.home.rowEnabled)
  assertEquals(DrawerLayout.GRID, b.drawer.layout); assertEquals(SearchPlace.TOP, b.drawer.search)
  val c = b.withPreset(LayoutPreset.C)
  assertEquals(SearchPlace.HIDDEN, c.home.search); assertFalse(c.home.rowEnabled); assertTrue(c.home.dockEnabled)
  assertEquals(DrawerLayout.LIST, c.drawer.layout); assertEquals(SearchPlace.BOTTOM, c.drawer.search)
  assertEquals(MuryoSettings(), c.withPreset(LayoutPreset.A))
}
@Test fun atalhoPreservaAppsDoDock()          // dockApps e rowApps iguais antes e depois de withPreset(B)
@Test fun valoresForaDoLimiteSaoCorrigidos() {
  val s = MuryoSettings(home = HomeSettings(dockCount = 99),
    drawer = DrawerSettings(columns = 1, iconSizeDp = 500, search = SearchPlace.HIDDEN), textScale = 9f).sanitized()
  assertEquals(6, s.home.dockCount); assertEquals(3, s.drawer.columns); assertEquals(72, s.drawer.iconSizeDp)
  assertEquals(SearchPlace.BOTTOM, s.drawer.search); assertEquals(1.4f, s.textScale)
}
@Test fun restaurarMantemTemasEFontes()        // themes e fonts mantidos; home, drawer, themeId, iconPack e fontes ativas no padrão
// SettingsStoreTest
@Test fun gravaELeDeNovo()                     // update, novo store no mesmo arquivo, mesmo valor
@Test fun arquivoCorrompidoVoltaAoPadrao()     // arquivo com "{{{" → MuryoSettings()
@Test fun campoDesconhecidoEhIgnorado()        // {"futuro":1} → MuryoSettings()
```

- [ ] **Step 2: Rodar e ver falhar:** `./gradlew :app:testDebugUnitTest --tests '*settings*'` → FAIL.
- [ ] **Step 3: Implementar.** DataStore com serializador JSON (`ignoreUnknownKeys`, `coerceInputValues`) e `ReplaceFileCorruptionHandler`; `sanitized()` é aplicado ao ler e ao gravar. Limites: dock 3–6, colunas 3–6, ícone 36–72, cantos 0–32, espessura 0–4, texto 0,8–1,4.
- [ ] **Step 4: Rodar e ver passar.**
- [ ] **Step 5: Commit:** `feat: modelo e gravação das opções`

---

### Task 3: Importar temas `.ron` do COSMIC

**Files:**
- Create: `main/theme/Ron.kt`, `main/theme/CosmicTheme.kt`, `main/theme/Contrast.kt`
- Create: `app/src/test/resources/themes/{mocha-blue,latte-blue}.ron`
- Test: `test/theme/RonTest.kt`, `test/theme/CosmicThemeTest.kt`, `test/theme/ContrastTest.kt`

**Interfaces:**
- Consumes: `MuryoTheme`, `ThemeColors`, `Borders`, `ThemeOrigin` (Task 2).
- Produces:

```kotlin
sealed interface Ron {
  data class Struct(val name: String?, val fields: Map<String, Ron>) : Ron
  data class Tuple(val name: String?, val items: List<Ron>) : Ron   // Some(x) e Dark(x) são Tuple com nome
  data class Items(val items: List<Ron>) : Ron                      // [a, b]
  data class Entries(val entries: List<Pair<Ron, Ron>>) : Ron       // {a: b}
  data class Str(val value: String) : Ron
  data class Num(val value: Double) : Ron
  data class Ident(val name: String) : Ron                          // None, true, false
}
class RonException(message: String) : Exception(message)
fun parseRon(text: String): Ron
sealed interface ImportResult { data class Ok(val theme: MuryoTheme) : ImportResult; data object Invalid : ImportResult }
fun importCosmicTheme(bytes: ByteArray, fileName: String): ImportResult
fun contrast(a: Int, b: Int): Double                     // WCAG, 1.0 a 21.0
fun readableText(text: Int, backgrounds: List<Int>): Int // mínimo 4.5
```

- [ ] **Step 1: Com o OK do usuário, baixar os exemplos** `catppuccin-mocha-blue+round.ron` e `catppuccin-latte-blue+round.ron` de `github.com/catppuccin/cosmic-desktop` (pasta `themes/cosmic-settings`), com a licença do repositório ao lado.

- [ ] **Step 2: Escrever os testes**

```kotlin
@Test fun importaMochaDeVerdade() {
  val t = (importCosmicTheme(fixture("mocha-blue.ron"), "x.ron") as ImportResult.Ok).theme
  assertEquals("Catppuccin-Mocha-Blue", t.name); assertEquals(ThemeOrigin.IMPORTED, t.origin)
  assertEquals(ThemeColors(0xFF1E1E2E.toInt(), 0xFF313244.toInt(), 0xFF45475A.toInt(), 0xFFCDD6F4.toInt(),
    0xFF89B4FA.toInt(), 0xFF89B4FA.toInt(), 0xFFF38BA8.toInt()), t.colors)
  assertEquals(Borders(16f, 3f), t.borders)
}
@Test fun importaTemaClaroLegivel()      // latte: contraste do texto com background e surface >= 4.5
@Test fun camposNoneUsamAPaleta()        // bg_color, primary/secondary, text_tint, accent, window_hint, destructive = None
                                         // → gray_1, gray_2, neutral_3, neutral_10, accent_blue, a cor de destaque, accent_red
@Test fun semAccentBlueUsaBlue()         // e sem accent_red usa red
@Test fun aceitaVariacoesDeEscrita()     // BOM, comentários // e /* aninhado /* x */ */, vírgula final, #![enable(implicit_some)],
                                         // cor sem Some, campos novos frosted_panel e alpha_map: mesmo resultado
@Test fun aceitaAltoContraste()          // palette HighContrastDark(( ... ))
@Test fun transparenciaViraCorOpaca()    // surface com alpha 0.5 é misturada sobre background; todas as cores com alpha 0xFF
@Test fun espessuraELimitada()           // active_hint: 20 → widthDp 4f
@Test fun recusaArquivoErrado() {
  for (b in listOf(ByteArray(0), byteArrayOf(-1, -40, -1, -32), "(a:".toByteArray(), "(x: 1)".toByteArray(),
    "(".repeat(100_000).toByteArray(), ByteArray(2_000_000) { 32 }))
    assertEquals(ImportResult.Invalid, importCosmicTheme(b, "x.ron"))
}
@Test fun contrasteConhecido()           // preto e branco = 21.0; cor com ela mesma = 1.0
@Test fun textoLegivelNaoMuda()          // já com 4.5 ou mais: mesma cor
@Test fun textoIlegivelMantemOTom()      // #3A4A6A sobre #1E1E2E: contraste >= 4.5 e matiz com diferença de até 5 graus
```

- [ ] **Step 3: Rodar e ver falhar:** `--tests '*theme*'` → FAIL.
- [ ] **Step 4: Implementar.** Leitor recursivo próprio, com limite de 64 níveis e arquivo de até 1 MB. É tema válido quando a raiz é um `Struct` com `palette`, e cada cor necessária existe no campo ou na paleta. O nome vem de `palette.name`; sem ele, do arquivo sem extensão. `id` é um UUID. Componentes de cor limitados a 0–1 e arredondados. `readableText` muda só a luminosidade HSL, na direção que alcança 4,5 em todos os fundos com a menor mudança; se nenhuma alcançar, usa preto ou branco, o que tiver o maior contraste mínimo.
- [ ] **Step 5: Rodar e ver passar.**
- [ ] **Step 6: Commit:** `feat: importa temas .ron do COSMIC`

---

### Task 4: Biblioteca e edição de temas

**Files:**
- Create: `main/theme/ThemeOps.kt`
- Test: `test/theme/ThemeOpsTest.kt`

**Interfaces:**
- Consumes: Task 2.
- Produces (extensões de `MuryoSettings`, todas devolvem `MuryoSettings`): `addTheme(t: MuryoTheme, activate: Boolean)`, `applyTheme(id: String)`, `renameTheme(id: String, name: String)`, `duplicateTheme(id: String)`, `deleteTheme(id: String)`, `editActiveTheme(change: (MuryoTheme) -> MuryoTheme)`.

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun editarImportadoCriaCopia() {
  val s = base.addTheme(mocha, activate = true).editActiveTheme { it.copy(borders = Borders(0f, 1f)) }
  assertEquals("${mocha.name} (editado)", s.activeTheme.name); assertEquals(ThemeOrigin.EDITED, s.activeTheme.origin)
  assertEquals(mocha, s.themes.single { it.id == mocha.id })
  val s2 = s.editActiveTheme { it.copy(borders = Borders(5f, 1f)) }
  assertEquals(s.themes.size, s2.themes.size); assertEquals(s.themeId, s2.themeId)
}
@Test fun voltarAoTemaTrazAsBordas()      // editar, aplicar outro, voltar: bordas editadas continuam
@Test fun apagarOAtivoVoltaAoEmbutido()   // e o embutido não pode ser apagado nem renomeado
@Test fun nomeVazioNaoRenomeia()
@Test fun duplicarCriaCopiaIndependente() // origem EDITED, nome "X (cópia)", id novo, não muda o tema ativo
```

- [ ] **Step 2: Rodar e ver falhar.** **Step 3: Implementar.** **Step 4: Rodar e ver passar:** `--tests '*ThemeOpsTest*'` → PASS.
- [ ] **Step 5: Commit:** `feat: biblioteca de temas`

---

### Task 5: Busca

**Files:**
- Create: `main/search/SearchIndex.kt`
- Test: `test/search/SearchIndexTest.kt`

**Interfaces:**
- Consumes: `AppKey` (Task 2).
- Produces:

```kotlin
data class AppEntry(val key: AppKey, val label: String)
fun normalize(s: String): String                          // sem acento, minúsculo, espaços das pontas removidos
fun sortApps(apps: List<AppEntry>): List<AppEntry>        // Collator pt-BR, força primária
class SearchIndex(sortedApps: List<AppEntry>) { fun query(text: String, lastOpened: Map<AppKey, Long>): List<AppEntry> }
fun sectionLetter(label: String): Char                    // 'A'..'Z' sem acento, senão '#'
```

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun ignoraAcento() = assertEquals(listOf("Câmera"), search("camera"))
@Test fun ordemPorTipoDeEncontro() =      // apps: "Google Maps", "Mapas", "Bitmap"
  assertEquals(listOf("Mapas", "Google Maps", "Bitmap"), search("map"))
@Test fun empateVaiParaOMaisRecente()     // "Mapa A", "Mapa B" com B aberto depois → B, A; sem uso → A, B
@Test fun vazioDevolveTudo()              // "" e "   " → lista completa na ordem alfabética
@Test fun textoEstranhoNaoQuebra()        // "😀", "[a", "\\", 5.000 letras → lista vazia
@Test fun ordemEmPortugues()              // "Zoom", "Água", "agenda", "Ótimo" → agenda, Água, Ótimo, Zoom
@Test fun letraDaSecao()                  // "Água" → 'A'; "9GAG" e "微信" → '#'
```

- [ ] **Step 2: Rodar e ver falhar.** **Step 3: Implementar.** Nomes normalizados e início de cada palavra calculados no construtor; `query` só percorre a memória. **Step 4: Rodar e ver passar:** `--tests '*SearchIndexTest*'`.
- [ ] **Step 5: Commit:** `feat: busca de apps`

---

### Task 6: Lista de apps e abertura

**Files:**
- Create: `main/apps/AppRepository.kt`, `main/apps/UsageStore.kt`
- Test: `test/apps/AppRepositoryTest.kt`

**Interfaces:**
- Consumes: `AppEntry`, `sortApps` (Task 5).
- Produces:

```kotlin
class UsageStore(file: File, scope: CoroutineScope) { val lastOpened: Flow<Map<AppKey, Long>>; suspend fun markOpened(key: AppKey, now: Long) }
class AppRepository(context: Context, usage: UsageStore, scope: CoroutineScope) {
  val apps: StateFlow<List<AppEntry>?>             // null até a primeira leitura
  fun open(key: AppKey, options: Bundle?): Boolean // false se não abriu
  fun showInfo(key: AppKey); fun uninstall(key: AppKey)
  suspend fun defaultDock(): List<AppKey?>         // telefone, navegador, câmera, galeria
}
```

- [ ] **Step 1: Escrever os testes** (Robolectric, `ShadowLauncherApps`)

```kotlin
@Test fun listaOrdenadaSemOProprioMuryo()
@Test fun instalarERemoverAtualizaALista()
@Test fun abrirMarcaUso()                       // lastOpened recebe a chave
@Test fun appQueFalhaDevolveFalse()             // SecurityException e ActivityNotFoundException → false, sem marcar uso
@Test fun dockPadraoComAppFaltando()            // sem galeria → quarto item null, tamanho 4
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar** com `LauncherApps` (todos os `profiles`, `registerCallback`) fora da linha principal. O dock padrão usa: `ACTION_DIAL`; `ACTION_VIEW` de `https://`; `INTENT_ACTION_STILL_IMAGE_CAMERA`; `CATEGORY_APP_GALLERY`. Cada um é resolvido para a activity de abertura do mesmo pacote. Quem chama `open` mostra "Não foi possível abrir este app" quando recebe `false`.
- [ ] **Step 4: Rodar e ver passar:** `--tests '*AppRepositoryTest*'`.
- [ ] **Step 5: Commit:** `feat: lista e abertura de apps`

---

### Task 7: Icon packs, pintura e cache

**Files:**
- Create: `main/icons/AppFilter.kt`, `main/icons/IconPacks.kt`, `main/icons/IconLoader.kt`
- Test: `test/icons/AppFilterTest.kt`, `test/icons/IconRecipeTest.kt`, `test/icons/IconLoaderTest.kt`

**Interfaces:**
- Consumes: `AppKey`, `ThemeColors`, `Borders`, `AppRepository.apps`.
- Produces:

```kotlin
data class AppFilter(val icons: Map<String, String>, val calendars: Map<String, String>) // "pacote/activity" → drawable / prefixo
fun parseAppFilter(xml: XmlPullParser): AppFilter
data class IconPackInfo(val packageName: String, val label: String)
class IconPacks(context: Context) { suspend fun installed(): List<IconPackInfo>; suspend fun load(packageName: String): AppFilter? }
enum class IconRecipe { PACK, PACK_TINTED, ORIGINAL, ORIGINAL_ON_SURFACE, MONOCHROME_ON_SURFACE, TONED_ON_SURFACE }
fun iconRecipe(packSelected: Boolean, inPack: Boolean, tint: Boolean, hasMonochrome: Boolean): IconRecipe
data class IconStyle(val pack: String?, val tint: Boolean, val accent: Int, val surface: Int, val cornerDp: Float, val sizePx: Int)
class IconLoader(context: Context, packs: IconPacks, scope: CoroutineScope) {
  fun cached(key: AppKey, style: IconStyle): ImageBitmap?
  suspend fun load(key: AppKey, style: IconStyle): ImageBitmap
  fun invalidate(packageName: String)
}
```

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun leItensECalendario()    // ComponentInfo{com.a/com.a.Main} → "com.a/com.a.Main"; activity ".Main" vira completa
@Test fun ignoraItensDefeituosos()// sem component, sem drawable, ":CALL" e iconback são pulados; XML cortado mantém o já lido
@Test fun receitas() {
  assertEquals(PACK, iconRecipe(true, true, false, true));  assertEquals(PACK_TINTED, iconRecipe(true, true, true, true))
  assertEquals(ORIGINAL, iconRecipe(false, false, false, true))
  assertEquals(ORIGINAL_ON_SURFACE, iconRecipe(true, false, false, true))
  assertEquals(MONOCHROME_ON_SURFACE, iconRecipe(true, false, true, true))
  assertEquals(MONOCHROME_ON_SURFACE, iconRecipe(false, false, true, true))
  assertEquals(TONED_ON_SURFACE, iconRecipe(false, false, true, false))
}
@Test fun pintarEmTonsNaoViraMancha()     // ícone metade preto, metade branco → pelo menos 2 cores diferentes no resultado
@Test fun quinzeMilItens()                // 15.000 itens lidos corretamente
@Test fun trocaRapidaValeAUltima()        // load com pack A e logo com B: o cache de B nunca devolve ícone de A
@Test fun packRemovidoUsaOriginal()       // load com pack inexistente não lança exceção
```

- [ ] **Step 2: Rodar e ver falhar:** `--tests '*icons*'`.
- [ ] **Step 3: Implementar.** Pack: `res/xml/appfilter.xml`, senão `assets/appfilter.xml`; calendário usa prefixo + dia do mês (1–31). `PACK_TINTED`: `SRC_IN` com o destaque; se o ícone do pack for adaptável, usa a camada monocromática ou a da frente, para o fundo não virar um bloco. `TONED_ON_SURFACE`: tons de cinza multiplicados pelo destaque. Marca de perfil com `getUserBadgedIcon`. `LruCache` de 24 MB com chave formada por `AppKey`, `IconStyle` e, para calendário, o dia. Trabalho em `Dispatchers.Default.limitedParallelism(4)`; o `AppFilter` lido fica em memória só para o pack ativo.
- [ ] **Step 4: Rodar e ver passar.**
- [ ] **Step 5: Commit:** `feat: icon packs e pintura de ícones`

---

### Task 8: Tela inicial

**Files:**
- Create: `main/ui/MuryoTheme.kt`, `main/ui/HomeScreen.kt`, `main/ui/ItemMenu.kt`, `main/settings/HomeOps.kt`
- Modify: `main/MuryoApp.kt`, `main/MainActivity.kt`
- Test: `test/settings/HomeOpsTest.kt`, `test/ui/HomeScreenTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 6, 7.
- Produces:

```kotlin
val LocalColors: ProvidableCompositionLocal<ThemeColors>; val LocalBorders: ProvidableCompositionLocal<Borders>
val LocalMotion: ProvidableCompositionLocal<AnimationSpeed>
@Composable fun MuryoTheme(settings: MuryoSettings, launcherFont: FontFamily?, clockFont: FontFamily?, content: @Composable () -> Unit)
@Composable fun Modifier.themedPanel(): Modifier                      // superfície + cantos + borda do tema
@Composable fun AppIcon(key: AppKey, sizeDp: Int)
enum class Slots { DOCK, ROW }
data class SlotRef(val slots: Slots, val index: Int)
fun HomeSettings.put(ref: SlotRef, key: AppKey?): HomeSettings
fun HomeSettings.move(ref: SlotRef, delta: Int): HomeSettings
fun HomeSettings.firstFree(slots: Slots, installed: Set<AppKey>): Int? // posição vazia ou de app ausente
sealed interface HomeEvent { data object OpenDrawer; data object OpenSearch; data object OpenSettings; data object ChangeWallpaper
  data class Launch(val key: AppKey); data class PickFor(val ref: SlotRef); data class Remove(val ref: SlotRef); data class Move(val ref: SlotRef, val delta: Int) }
@Composable fun HomeScreen(settings: MuryoSettings, apps: Map<AppKey, AppEntry>, onEvent: (HomeEvent) -> Unit)
```

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun moverTrocaComOVizinho()              // e nas pontas nada muda
@Test fun diminuirODockGuardaOsExcedentes()    // 6 apps, dockCount 4 e de volta a 6: os 6 continuam
// HomeScreenTest (Compose + Robolectric, 411×891 dp)
@Test fun padraoMostraRelogioDockEBusca()      // busca abaixo do dock; fileira ausente
@Test fun todasAsCombinacoesCabem()            // busca × dock × fileira × relógio: cada item visível dentro da tela e sem sobreposição
@Test fun appAusenteMostraMais()               // app do dock fora de `apps` → "+" ; ao voltar para `apps`, o ícone volta
@Test fun toqueNaBuscaAbreBusca()              // OpenSearch
@Test fun segurarOVazioAbreMenu()              // "Configurações" e "Trocar wallpaper", inclusive com tudo desligado
@Test fun segurarAppAbreMenu()                 // "Trocar", "Remover", "Mover para a esquerda", "Mover para a direita"
@Test fun deslizarParaCimaAbreGaveta()         // OpenDrawer
```

- [ ] **Step 2: Rodar e ver falhar:** `--tests '*Home*'`.
- [ ] **Step 3: Implementar.** Ordem na tela, de cima para baixo: busca (se `TOP`), relógio, espaço livre, fileira, dock, busca (se `BOTTOM`). Relógio `HH:mm` ou 12 h conforme o sistema, data curta em pt-BR, atualizado por minuto, com sombra leve para ler sobre o wallpaper. Tamanho do texto: multiplicar `LocalDensity.fontScale` por `textScale`. `MainActivity` só desenha depois da primeira leitura das opções, para não piscar o visual padrão; com `dockApps == null`, grava `defaultDock()`. Voltar na tela inicial não faz nada.
- [ ] **Step 4: Rodar e ver passar.** Conferir no A16: a tela inicial aparece sobre o wallpaper e os apps do dock abrem.
- [ ] **Step 5: Commit:** `feat: tela inicial com dock e busca`

---

### Task 9: Gaveta de apps

**Files:**
- Create: `main/ui/DrawerScreen.kt`, `main/ui/DrawerState.kt`
- Modify: `main/MainActivity.kt`, `main/ui/ItemMenu.kt`
- Test: `test/ui/DrawerScreenTest.kt`

**Interfaces:**
- Consumes: `SearchIndex`, `UsageStore`, `AppIcon`, `themedPanel`, `SlotRef`, `HomeSettings.put/firstFree`.
- Produces:

```kotlin
sealed interface DrawerMode { data object Browse : DrawerMode; data class Pick(val ref: SlotRef) : DrawerMode }
class DrawerState { val open: Boolean; val mode: DrawerMode; val query: String
  fun show(mode: DrawerMode = Browse, focusSearch: Boolean = false); fun hide() }
@Composable fun DrawerScreen(state: DrawerState, settings: MuryoSettings, index: SearchIndex, lastOpened: Map<AppKey, Long>, onEvent: (DrawerEvent) -> Unit)
sealed interface DrawerEvent { data class Launch(val key: AppKey); data class Picked(val ref: SlotRef, val key: AppKey)
  data class AddTo(val slots: Slots, val key: AppKey); data class Info(val key: AppKey); data class Uninstall(val key: AppKey) }
```

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun filtraACadaLetra()                 // digitar "c", "ca": lista muda sem outro toque
@Test fun irAbreOPrimeiro()                  // ação do teclado → Launch do primeiro; sem resultado → nada
@Test fun semResultadoMostraAviso()          // "Nenhum app encontrado"
@Test fun fecharApagaOTexto()                // hide() e show(): query vazia
@Test fun listaMostraLetras()                // LIST: cabeçalho "A" uma vez para "Agenda" e "Água"
@Test fun gradeRespeitaOpcoes()              // 3 e 6 colunas; showLabels=false esconde nomes
@Test fun nomeCompridoECortado()             // 6 colunas, texto a 140%: nome em 1 linha, altura das células igual
@Test fun segurarMostraMenu()                // "Adicionar ao dock", "Adicionar à fileira", "Informações do app", "Desinstalar"
@Test fun dockCheioPerguntaQualTrocar()      // "Qual app substituir?" com os apps atuais
@Test fun modoEscolhaDevolveOApp()           // Pick → Picked, sem abrir o app
```

- [ ] **Step 2: Rodar e ver falhar:** `--tests '*Drawer*'`.
- [ ] **Step 3: Implementar.** `LazyVerticalGrid`/`LazyColumn` com `key` e `contentType`; `imePadding()`. A gaveta acompanha o dedo ao abrir e já fica montada fora da tela depois do primeiro quadro. Voltar, deslizar para baixo no topo da lista ou o botão de início (`onNewIntent`) fecham. "Adicionar à fileira" com a fileira desligada também a liga. O filtro roda dentro de `trace("search.filter")`. Duração padrão de 250 ms multiplicada por `AnimationSpeed.factor`; com 0, sem animação.
- [ ] **Step 4: Rodar e ver passar.** No A16: digitar rápido na busca, abrir apps, usar o botão de início com a gaveta aberta.
- [ ] **Step 5: Commit:** `feat: gaveta de apps com busca`

---

### Task 10: Configurações: tela inicial, gaveta e animações

**Files:**
- Create: `main/SettingsActivity.kt`, `main/ui/settings/{SettingsRoot,Controls,HomeSection,DrawerSection,AnimationSection}.kt`
- Modify: `app/src/main/AndroidManifest.xml`, `main/MainActivity.kt`
- Test: `test/ui/settings/LayoutSettingsTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 8.
- Produces: `enum class Section { HOME, DRAWER, THEME, ICONS, FONT, WALLPAPER, ANIMATION }`; `@Composable fun SettingsRoot(settings: MuryoSettings, onUpdate: ((MuryoSettings) -> MuryoSettings) -> Unit, onSection: (Section) -> Unit)`; controles `ChoiceRow`, `SwitchRow`, `SliderRow`, `ActionRow`, usados nas Tasks 11 a 13.

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun atalhoBPreencheTudo()              // tocar em "B" → settings == antes.withPreset(B)
@Test fun cadaOpcaoGravaOSeuValor()          // busca, dock, nº de apps, fileira, relógio, formato, busca da gaveta, colunas, ícone, nomes, animação
@Test fun opcoesSoDaGradeSomemNaLista()      // LIST: "Colunas" e "Mostrar nomes" ausentes
@Test fun restaurarPedeConfirmacao()         // "Restaurar padrão" só age depois de confirmar
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Raiz com as sete seções, "Restaurar padrão" e "Definir como launcher padrão" (`RoleManager.createRequestRoleIntent(ROLE_HOME)`, escondido se já for). Usa as cores do tema.
- [ ] **Step 4: Rodar e ver passar:** `--tests '*LayoutSettingsTest*'`. No A16: mudar opções e voltar mostra o resultado na hora; reiniciar o celular mantém tudo.
- [ ] **Step 5: Commit:** `feat: configurações de organização`

---

### Task 11: Configurações: tema e bordas

**Files:**
- Create: `main/ui/settings/{ThemeSection,ColorEditor,ThemePreview}.kt`
- Test: `test/ui/settings/ThemeSectionTest.kt`, `test/theme/HexTest.kt`

**Interfaces:**
- Consumes: Tasks 3, 4 e controles da Task 10.
- Produces: `fun parseHex(s: String): Int?` (aceita `#RGB`, `#RRGGBB`, com ou sem `#`; sempre opaca), `fun toHex(argb: Int): String`.

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun hexValidoEInvalido()              // "89b4fa" → 0xFF89B4FA; "#fff" → 0xFFFFFFFF; "xyz", "", "#12345" → null
@Test fun importarMostraPreviaAntes()       // tema só entra em "Meus temas" após "Aplicar"; "Cancelar" não muda nada
@Test fun arquivoInvalidoMostraMensagem()   // "Este arquivo não é um tema do COSMIC." e tema ativo igual
@Test fun corNaMaoAvisaBaixoContraste()     // aviso visível e a cor escolhida é gravada sem ajuste
@Test fun bordasEditamACopia()              // mexer em "Cantos" em tema importado → tema ativo com origem EDITED
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Seletor `OpenDocument` com `*/*`, já que `.ron` não tem tipo próprio; leitura limitada a 1 MB + 1 byte fora da linha principal. "Meus temas" oferece aplicar, renomear, duplicar e apagar. Editor das sete cores com quadro de saturação e brilho, barra de matiz e campo hexadecimal. Bordas: cantos 0–32, espessura 0–4 e cor. Durante o arraste a mudança aparece na tela e só é gravada ao soltar.
- [ ] **Step 4: Rodar e ver passar.** No A16: importar um `.ron` baixado e ver a tela inicial mudar sem reiniciar.
- [ ] **Step 5: Commit:** `feat: importação e edição de temas`

---

### Task 12: Configurações: ícones e fonte

**Files:**
- Create: `main/fonts/FontStore.kt`, `main/ui/settings/{IconSection,FontSection}.kt`
- Modify: `main/MuryoApp.kt`, `main/MainActivity.kt`, `main/SettingsActivity.kt`
- Test: `test/fonts/FontStoreTest.kt`, `test/ui/settings/IconFontSectionTest.kt`

**Interfaces:**
- Consumes: `IconPacks.installed()`, `MuryoTheme(launcherFont, clockFont)`, `ImportedFont`.
- Produces: `class FontStore(dir: File) { suspend fun import(input: InputStream, fileName: String): ImportedFont?; suspend fun family(id: String): FontFamily?; suspend fun delete(id: String) }`

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun importaTtfEOtf()                  // cópia continua válida depois de apagar o original
@Test fun recusaOutrosArquivos()            // vazio, PNG, .ttc, TTF cortado, mais de 30 MB → null e nenhum arquivo sobra na pasta
@Test fun fonteSumidaUsaADoSistema()        // family("inexistente") → null
@Test fun apagarFonteEmUsoVoltaAoSistema()  // launcherFontId e clockFontId → null
@Test fun trocarTemaNaoTrocaFonte()
@Test fun packRemovidoVoltaEAvisa()         // pack ativo fora de installed() → iconPack null e aviso "O icon pack foi removido"
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Fontes em `filesDir/fonts/<uuid>`; validar a assinatura (`00 01 00 00` ou `OTTO`) e carregar com `Typeface.Builder` antes de aceitar. As fontes de teste são geradas ou livres (licença OFL), guardadas em `test/resources` com a licença. Seção Ícones: lista de packs com "Ícones originais" no topo e "Pintar com a cor do tema". Seção Fonte: fonte do launcher, do relógio, tamanho 80–140%, importar e apagar, com prévia "Muryo 14:32 Ação".
- [ ] **Step 4: Rodar e ver passar.** No A16: alternar Delta, Arcticons e originais; pintar com Arcticons; importar uma `.ttf` e uma `.otf`.
- [ ] **Step 5: Commit:** `feat: configurações de ícones e fonte`

---

### Task 13: Wallpaper

**Files:**
- Create: `main/wallpaper/{WallpaperPickers,Crop,WallpaperActivity}.kt`, `main/ui/settings/WallpaperSection.kt`
- Modify: `app/src/main/AndroidManifest.xml`, `main/MainActivity.kt`, `main/SettingsActivity.kt`
- Test: `test/wallpaper/CropTest.kt`, `test/wallpaper/WallpaperPickersTest.kt`

**Interfaces:**
- Consumes: `MuryoSettings.wallpaperPicker`.
- Produces:

```kotlin
data class WallpaperPicker(val id: String, val label: String, val action: String, val component: ComponentName) // id = "action|componente"
class WallpaperPickers(context: Context) { suspend fun installed(): List<WallpaperPicker>; fun intent(p: WallpaperPicker): Intent }
fun sampleSize(width: Int, height: Int, maxSide: Int): Int
fun visibleRect(image: Size, screen: Size, zoom: Float, center: Offset): Rect  // em pixels da imagem; zoom 1 = cobre a tela
```

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun recorteNuncaSaiDaImagem()   // retrato, paisagem, quadrada e 10×10; zoom 1 e 5; centros nas pontas: dentro da imagem e com a proporção da tela
@Test fun fotoGigantEReduzida()       // 12.000×9.000 com maxSide 4680 → resultado com lado de até 4680
@Test fun appAceitoPelasDuasAcoesApareceUmaVez()   // prefere ACTION_PICK
@Test fun intentAbreDiretoNoApp()     // component definido e type "image/*"
@Test fun appRemovidoPerguntaDeNovo() // id salvo fora de installed() → tela de escolha
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** `WallpaperActivity` cuida de todo o fluxo: sem app padrão, pergunta "Qual app usar para escolher wallpapers?" e grava; abre o app; copia a imagem escolhida para `cacheDir` fora da linha principal; mostra a prévia com arrastar e pinça; botões "Tela inicial", "Bloqueio" e "As duas"; desenha o recorte no tamanho da tela e aplica com `WallpaperManager.setBitmap(..., which)`. Decodifica com `ImageDecoder` reduzido por `sampleSize`. O caminho da cópia fica em `rememberSaveable`, para sobreviver se o sistema fechar o launcher enquanto a galeria está aberta. Qualquer falha mostra "Não foi possível usar esta imagem" e mantém o wallpaper; cancelar fecha sem mudar nada.
- [ ] **Step 4: Rodar e ver passar.** No A16: testar a galeria da Samsung e uma da Play Store, com uma foto de 50 MP da câmera.
- [ ] **Step 5: Commit:** `feat: escolha de wallpaper pelo app padrão`

---

### Task 14: Modo seguro

**Files:**
- Create: `main/safety/SafeStart.kt`
- Modify: `main/MuryoApp.kt`, `main/MainActivity.kt`, `main/SettingsActivity.kt`
- Test: `test/safety/SafeStartTest.kt`

**Interfaces:**
- Consumes: Tasks 2, 8, 10.
- Produces: `data class StartRecord(val healthy: Boolean = true, val failures: Int = 0)`; `fun nextStart(previous: StartRecord, lastExitWasCrash: Boolean): StartRecord`; `class SafeStart(context: Context) { val safeMode: StateFlow<Boolean>; fun markHealthy(); fun leave() }`

- [ ] **Step 1: Escrever os testes**

```kotlin
@Test fun duasFalhasSeguidasAtivam()      // failures chega a 2 → safeMode
@Test fun fechadoPeloSistemaNaoConta()    // não saudável, mas lastExitWasCrash=false → failures 0
@Test fun aberturaSaudavelZera()
@Test fun modoSeguroNaoApagaNada()        // opções gravadas iguais antes e depois
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar.** Ao iniciar, grava com `commit()` que a abertura ainda não é saudável; vira saudável após 10 s na tela. O motivo da última saída vem de `getHistoricalProcessExitReasons` (`REASON_CRASH`, `REASON_CRASH_NATIVE`, `REASON_ANR`). Em modo seguro, as duas telas usam `MuryoSettings()` com os apps do dock do usuário e mostram "O Muryo abriu no modo seguro porque falhou duas vezes", com "Usar minhas opções" (`leave()`) e "Abrir configurações". As mudanças feitas nas configurações são gravadas nas opções reais.
- [ ] **Step 4: Rodar e ver passar:** `--tests '*SafeStartTest*'`, depois a suíte inteira.
- [ ] **Step 5: Commit:** `feat: modo seguro`

---

### Task 15: Medir no A16 e fechar

**Files:**
- Create: `benchmark/build.gradle.kts`, `benchmark/src/main/kotlin/dev/muryo/benchmark/{StartupBenchmark,DrawerBenchmark,ProfileGenerator}.kt`, `docs/medicoes.md`, `README.md`
- Modify: `settings.gradle.kts`, `app/build.gradle.kts`, `main/ui/DrawerScreen.kt`

**Interfaces:**
- Consumes: `trace("search.filter")` (Task 9).
- Produces: trecho assíncrono `search.keyToFrame`, da letra digitada até o quadro com o resultado.

- [ ] **Step 1: Criar o módulo e as medições.** `StartupTimingMetric` com abertura fria, 10 vezes; `FrameTimingMetric` rolando a gaveta, 10 vezes; `TraceSectionMetric` para `search.filter` e `search.keyToFrame`, digitando "camera". Medir com o Muryo fora do posto de launcher padrão, porque o sistema reabre o padrão sozinho e estraga a abertura fria. Os trechos medidos precisam funcionar na versão release (`<profileable android:shell="true"/>`).
- [ ] **Step 2: Gerar o perfil de inicialização** com `ProfileGenerator` (abrir, abrir gaveta, buscar, rolar) e incluí-lo no app com o plugin `androidx.baselineprofile` 1.5.0.
- [ ] **Step 3: Rodar** `./gradlew :benchmark:connectedBenchmarkAndroidTest` e anotar em `docs/medicoes.md` o valor mediano e o pior, com a versão do Android e o número de apps. Cada meta de Global Constraints atingida, ou o número real registrado e a causa investigada com superpowers:systematic-debugging.
- [ ] **Step 4: Conferir a lista da seção 7 do design no A16:** todas as combinações de organização; cinco `.ron` reais, incluindo um claro; Delta e Arcticons; duas galerias; duas fontes em 80% e 140%. Registrar cada item como passou ou falhou.
- [ ] **Step 5: README** com como compilar, instalar e voltar ao launcher anterior (Configurações > Aplicativos > Escolher apps padrão > Tela inicial).
- [ ] **Step 6: Suíte completa:** `./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleRelease` → BUILD SUCCESSFUL.
- [ ] **Step 7: Commit:** `feat: medições e versão para uso diário`

Depois disso começa a semana de uso como launcher padrão, que só o usuário pode avaliar.
