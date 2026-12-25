# Muryo Launcher: design

Data: 2026-12-24
Status: aguardando aprovação

Itens marcados com **(minha decisão)** foram preenchidos por mim, não pedidos por você. São os primeiros a conferir.

## 1. Por que existe

Você quer se livrar de duas coisas no Lawnchair: a falta de liberdade para personalizar e a demora para responder, principalmente na busca de apps. O launcher é para o seu Galaxy A16 4G.

Nas suas palavras: "altamente customizável", "icon packs do meu jeito", "seleção de wallpaper do meu jeito".

## 2. Objetivos

1. A busca de apps responde a cada letra, sem espera perceptível.
2. Cada parte do visual muda separadamente: organização, cores, bordas, ícones e fonte.
3. Temas `.ron` do COSMIC baixados da internet funcionam sem conversão.
4. Icon packs já existentes funcionam, com Delta e Arcticons como referência.
5. A troca de wallpaper abre direto no app de galeria que você escolheu.

### Fora da primeira versão

- Pastas, widgets e trocar o ícone de um app só.
- Várias páginas na tela inicial e ícones em posição livre.
- Publicação na Play Store.
- Criar ou redesenhar ícones.
- Busca de contatos, arquivos ou internet: a busca é só de apps.

### O que seria um fracasso

- A busca travar ou engasgar, mesmo com tudo personalizado.
- Uma opção de visual que só funciona em um dos formatos.
- O launcher parar de abrir por causa de um tema, icon pack, fonte ou imagem com defeito.

## 3. Limites conhecidos

- **Fechar apps e tela de recentes:** controlados em boa parte pelo sistema da Samsung. O launcher não promete melhora aí.
- **Icon packs:** valem só dentro do launcher, não em notificações, configurações ou recentes.
- **Aparelho:** Helio G99, tela de 6,7". Saiu com Android 14 e já recebeu o Android 16 (One UI 8 e 8.5). A versão instalada no seu aparelho e a memória dele ainda não foram conferidas.
- **Computador:** Fedora com Java 25. Android SDK, Gradle e `adb` não estão instalados. Instalar exige o seu OK antes.

## 4. Caminhos considerados

| Caminho | Prós | Contras |
|---|---|---|
| **Do zero com Jetpack Compose (escolhido por você)** | Código pequeno; tema e bordas fáceis de mudar | Pastas, arrastar e widgets teriam de ser feitos um a um; fluidez exige cuidado |
| Do zero com Views | Mais controle sobre desempenho | Mais código; cada opção visual custa mais |
| Modificar o Lawnchair | Pastas, widgets e icon packs prontos | Código grande; herda a base que te incomoda |

## 5. Como funciona

### 5.1 Tela inicial

Padrão: organização A, com dock.

```
╭──────────────────╮
│ 14:32            │  relógio e data
│ qui., 24 de dez. │
│                  │
│   (wallpaper)    │
│                  │
│  ▢   ▢   ▢   ▢   │  fileira de apps (desligada)
│ ╭──────────────╮ │
│ │ ▢   ▢   ▢  ▢ │ │  dock
│ ╰──────────────╯ │
│ ╭──────────────╮ │
│ │ Buscar apps  │ │  busca
│ ╰──────────────╯ │
╰──────────────────╯
```

| Opção | Valores | Padrão |
|---|---|---|
| Busca | embaixo, em cima, escondida | embaixo |
| Dock | ligado, desligado | ligado |
| Apps no dock | 3 a 6 | 4 |
| Fileira de apps | ligada, desligada (até 4 apps) | desligada |
| Relógio e data | ligado, desligado | ligado |

As configurações oferecem as três organizações dos mockups como atalhos, que preenchem de uma vez as opções da tela inicial e da gaveta **(minha decisão)**. Depois, cada opção continua mudando sozinha:

| Atalho | Busca na tela inicial | Dock | Fileira | Formato da gaveta | Busca na gaveta |
|---|---|---|---|---|---|
| A (padrão) | embaixo | ligado | desligada | grade | embaixo |
| B | em cima | ligado | ligada | grade | em cima |
| C | escondida | ligado | desligada | lista por letra | embaixo |

O relógio fica ligado nos três.

Gestos e toques **(minha decisão)**:

- Deslizar para cima: abre a gaveta.
- Tocar na busca: abre a gaveta com o teclado aberto.
- Segurar um espaço vazio: menu com "Configurações" e "Trocar wallpaper". É sempre uma forma de chegar às configurações, seja qual for a organização.
- Segurar um app do dock ou da fileira: trocar, remover ou mover para o lado.
- Botão ou gesto de início: fecha a gaveta e volta à tela inicial.

Na primeira abertura, o dock vem com os apps padrão de telefone, navegador, câmera e galeria. O que não existir fica vazio, com um "+".

### 5.2 Gaveta de apps

| Opção | Valores | Padrão |
|---|---|---|
| Formato | grade, lista por letra | grade |
| Busca | embaixo, em cima | embaixo |
| Colunas (só na grade) | 3 a 6 | 4 |
| Tamanho do ícone | 36 a 72 dp | 48 dp |
| Mostrar nomes (só na grade) | sim, não | sim |

- Ordem alfabética do português, ignorando acentos.
- Fundo na cor do tema, opaco.
- Segurar um app: adicionar ao dock, adicionar à fileira, informações do app, desinstalar. Se o dock estiver cheio, pergunta qual app substituir.
- Apps instalados, removidos ou atualizados aparecem na hora.
- Apps clonados e do perfil de trabalho aparecem com a marca do sistema **(minha decisão)**.

### 5.3 Busca

- Filtra a cada letra, sem botão de buscar.
- Ignora acentos e maiúsculas: "camera" encontra "Câmera".
- Ordem dos resultados: nome que começa com o texto, depois palavra que começa com ele, depois texto no meio do nome. Empates vão primeiro para os apps abertos mais recentemente pelo launcher.
- "Ir" no teclado abre o primeiro resultado.
- Sem resultados: mostra "Nenhum app encontrado".
- O texto é apagado quando a gaveta fecha.

**Como garantir a velocidade:** nomes já preparados ficam na memória, o filtro nunca lê o disco nem consulta o sistema, e os ícones são carregados fora da linha principal, em cache.

### 5.4 Temas e cores

O launcher usa sete cores. Cada uma vem do `.ron` e pode ser ajustada na mão depois:

| Cor no launcher | Campo no `.ron` | Se faltar |
|---|---|---|
| Fundo | `bg_color` | `palette.gray_1` |
| Superfície (busca, dock, menus) | `primary_container_bg` | `palette.gray_2` |
| Superfície 2 (campos, seleção) | `secondary_container_bg` | `palette.neutral_3` |
| Texto | `text_tint` | `palette.neutral_10` |
| Destaque (ícones pintados, seleção) | `accent` | `palette.accent_blue`, depois `palette.blue` |
| Borda | `window_hint` | a cor de destaque |
| Alerta (desinstalar) | `destructive` | `palette.accent_red`, depois `palette.red` |

Do mesmo arquivo:

- **Cantos:** `corner_radii.radius_m`, usando o primeiro dos quatro valores.
- **Espessura da borda:** `active_hint`, limitada ao intervalo da opção.

Regras de leitura:

- As cores são sRGB de 0 a 1, com `alpha` opcional. Campos opcionais podem ser `Some((...))` ou `None`.
- `palette` pode ser `Dark`, `Light`, `HighContrastDark` ou `HighContrastLight`.
- Campos desconhecidos são ignorados, porque o formato muda entre versões do COSMIC.
- Arquivo inválido: mostra uma mensagem clara e mantém o tema atual.
- As cores são usadas como estão no arquivo. O COSMIC gera variações a partir delas, então o resultado tem a mesma paleta, mas não fica idêntico ao desktop **(minha decisão)**.
- Se o texto importado ficar difícil de ler sobre o fundo ou a superfície (contraste abaixo de 4,5:1), o launcher clareia ou escurece o texto, mantendo o tom. Em cores ajustadas na mão ele só avisa e respeita a sua escolha **(minha decisão)**.

Importação: "Importar tema" abre o seletor de arquivos do Android. O tema mostra uma prévia antes de aplicar e entra em "Meus temas", onde dá para aplicar, renomear, duplicar e apagar. Ajustar uma cor ou borda na mão altera uma cópia e preserva o importado; os próximos ajustes continuam na mesma cópia **(minha decisão)**. A troca vale na hora, sem reiniciar.

O editor de cores tem seletor visual e campo hexadecimal. O launcher já vem com um tema escuro próprio, para funcionar antes da primeira importação.

### 5.5 Bordas

| Opção | Valores | Padrão |
|---|---|---|
| Cantos | 0 a 32 dp | 14 dp |
| Espessura | 0 a 4 dp | 2 dp |
| Cor | qualquer | a do tema |

Valem para busca, dock e menus. Fazem parte do tema: cada tema guarda as suas bordas, e voltar para ele traz de volta os ajustes que você fez **(minha decisão)**. Os padrões da tabela são os do tema que já vem no launcher.

### 5.6 Ícones

- Lista os icon packs instalados no formato comum dos launchers Android (`appfilter.xml`). Trocar de pack vale na hora.
- Ícones de calendário do pack acompanham o dia. Relógios animados ficam de fora.
- **Pintar com a cor do tema:** opção feita para packs de linha, como o Arcticons. Vem desligada, porque achata ícones coloridos como os do Delta.
- **App sem ícone no pack:** ícone original sobre um fundo na cor da superfície, com os cantos do tema.
- **Pintura ligada em app sem ícone no pack:** usa a versão de uma cor só que o app oferecer ao Android. Se não houver, pinta o ícone original em tons da cor de destaque, sem virar uma mancha lisa. Também funciona sem nenhum pack escolhido **(minha decisão)**.
- **Pack desinstalado:** volta aos ícones originais e avisa.

### 5.7 Wallpaper

1. Em Configurações, você escolhe o "app para selecionar wallpaper" entre os instalados que aceitam escolher uma imagem.
2. "Trocar wallpaper" abre direto nesse app.
3. Escolhida a imagem, o launcher mostra uma prévia com ajuste de enquadramento e pergunta: tela inicial, bloqueio ou as duas **(minha decisão)**.
4. Ele aplica o wallpaper no aparelho.

Sem app padrão, pergunta na primeira vez. Se o app foi removido, pergunta de novo. Se você cancelar, nada muda. O wallpaper não altera as cores do tema.

### 5.8 Animações

Normal (padrão), rápida (metade do tempo) ou desligada. Valem só dentro do launcher.

### 5.9 Fonte

| Opção | Valores | Padrão |
|---|---|---|
| Fonte do launcher | a do sistema ou uma importada | a do sistema |
| Fonte do relógio | a mesma do launcher ou outra importada | a mesma |
| Tamanho do texto | 80% a 140% | 100% |

- "Importar fonte" abre o seletor de arquivos e aceita `.ttf` e `.otf`. O launcher guarda uma cópia, então apagar o arquivo original não afeta nada.
- A lista mostra cada fonte importada com uma prévia, e dá para apagar.
- Vale para nomes dos apps, busca, relógio, menus e configurações. Não muda a fonte dos outros apps.
- A fonte é separada do tema: trocar de tema não troca a fonte **(minha decisão)**.
- Letras que a fonte não tiver, como acentos, usam a fonte do sistema.
- Arquivo inválido: mostra uma mensagem e mantém a fonte atual.
- Nomes compridos são cortados com reticências, sem quebrar a grade.

### 5.10 Configurações

Uma tela dentro do próprio launcher, com as seções Tela inicial, Gaveta, Tema, Ícones, Fonte, Wallpaper e Animações. Usa as cores do tema. Mudanças valem na hora e continuam salvas depois de reiniciar o celular. Tem "Restaurar padrão", que volta as opções ao padrão sem apagar "Meus temas" nem as fontes importadas, e um botão para definir o launcher como padrão do aparelho.

## 6. Desempenho e segurança

Metas, medidas no A16 com a versão final (não a de desenvolvimento) e cerca de 150 apps:

| O que | Meta |
|---|---|
| Filtrar a lista a cada letra | até 8 ms |
| Letra digitada até o resultado na tela | até 50 ms |
| Rolar a gaveta | menos de 1% de quadros atrasados |
| Abrir do zero até a tela inicial | até 800 ms |

- Sem acesso à internet: o launcher nem pede essa permissão **(minha decisão)**.
- Permissões previstas: ver os apps instalados, pedir desinstalação e trocar o wallpaper.
- Se o launcher falhar duas vezes seguidas ao abrir, ele inicia com tema, ícones, fonte e organização padrão, sem apagar os seus **(minha decisão)**.

## 7. Como saber que está pronto

- As metas da seção 6 são atingidas no A16.
- Todas as combinações de busca, dock, fileira e formato da gaveta aparecem sem cortes.
- Cinco temas `.ron` reais, incluindo um claro, importam corretamente.
- Delta e Arcticons funcionam.
- Uma fonte `.ttf` e uma `.otf` importadas funcionam, com acentos, em 80% e em 140% do tamanho.
- O wallpaper troca usando a galeria da Samsung e pelo menos uma da Play Store.
- Você usa o launcher como padrão por uma semana sem precisar voltar ao Lawnchair.

Têm testes automáticos: leitura do `.ron`, busca, leitura do icon pack e as configurações salvas.

## 8. O que fica com quem constrói

- Bibliotecas, organização do código e forma de salvar as configurações.
- Nome técnico do pacote. O nome do app é Muryo Launcher, escolhido por você.
- Kotlin, versão mínima Android 14, instalação por APK via cabo USB **(minha decisão)**.
- Textos em português, espaçamentos e curvas de animação.
- Só orientação vertical na primeira versão **(minha decisão)**.
