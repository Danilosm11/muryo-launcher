Cansado desses launcher que necessitam premium para funções básicas e não te deixam no controle da tela inicial? Use o Muryo launcher! 100% vibecode, 0% pago, 100% livre.

# Muryo Launcher

Launcher para Android 13 ou mais novo, feito para responder rápido no Galaxy A16 e ser mudado à vontade:
organização da tela, temas `.ron` do COSMIC, cores e bordas, icon packs, fontes e o app que escolhe o wallpaper.
Não usa internet.

## Baixar

O APK pronto está em [Releases](https://github.com/Danilosm11/muryo-launcher/releases/latest).
Também dá para [abrir na Komi Store](https://github-store.org/app/?repo=Danilosm11/muryo-launcher), que instala e avisa das versões novas.

## Gerar e instalar

Precisa do JDK 17 ou mais novo e do Android SDK.

```bash
scripts/gera-apk.sh
adb install -r app/build/outputs/apk/release/muryo-launcher-1.15-release.apk
```

O script assina com a chave própria do Muryo, guardada em `~/.config/muryo-launcher/` e criada com `--nova-chave`.
Guarde uma cópia dessa pasta: sem ela, não dá para atualizar o app sem desinstalar.

O número no nome do arquivo é a versão, definida no começo de `app/build.gradle.kts`.

## Fazer um tema

Um tema é um arquivo `.ron` do COSMIC. O Muryo lê também um campo só dele, que o COSMIC ignora, com valores de 0 a 1:

```ron
(
    // ...o resto do tema do COSMIC...
    muryo: (glass: 0.35, gloss: 1.0),
)
```

`glass` deixa ver o wallpaper através dos painéis; `gloss` põe reflexo e luz neles.

## Testar

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease
```

## Usar

- Na primeira vez que abre, o Muryo coloca o wallpaper dele na tela inicial; a de bloqueio não muda.
- Segure um espaço vazio da tela inicial para abrir as Configurações ou trocar o wallpaper.
- Segure um app e arraste para onde quiser: dock, fileira ou qualquer lugar livre da tela inicial.
  Também funciona a partir da gaveta. Solte em "Remover" para tirar da tela.
- Segure sem arrastar para abrir o menu com os botões de mover, trocar e remover.
- Solte um app em cima de outro para juntar os dois numa pasta; solte entre os ícones para trocar de lugar.
- Toque na pasta para abrir. Toque no alto dela para dar um nome, ou deixe sem nada escrito.
- Leve um app até a beirada da tela para passar de página. Cabem cinco.
- Segure um espaço vazio e toque em "Adicionar widget"; segure o widget para mover, mudar o tamanho ou remover.
- No alto de "Adicionar widget" ficam os do Muryo: relógio, relógio de ponteiros, cronômetro, bateria e data, cada um em
  seis estilos (do tema, Material, Aero, Neon, Retrô e só letras). Segure um deles para mudar o estilo depois.
- Em Configurações, Wallpaper, "Wallpapers do celular" mostra os que vieram no aparelho: o padrão do Android e os do
  fabricante que o celular deixa outros apps lerem.
- Dez temas especiais já vêm prontos, cada um com um wallpaper próprio: Frutiger Aero, Aero, Galaxy Aero, Frutiger Metro,
  Galaxy Metro, Retrô, Catppuccin Mocha, Angelcore, Cybercore e Dreamcore. Toque em um para ver e escolher se quer o wallpaper junto ou só as cores.
- Segure um espaço vazio e toque em "Bloquear a tela inicial" para nada sair do lugar sem querer.
- Escreva uma conta na busca, como 200+10%, e toque no resultado para copiar. Sem nenhum app com o nome, dá para procurar
  na internet ou na Play Store.
- Em Configurações, Gaveta, ligue os usados por último e as letras do lado.
- Em Configurações, Tema e bordas, "Vidro" e "Brilho" fazem o mesmo com qualquer tema.
- Em Configurações, Ícones, escolha o tamanho, o espaço entre os ícones, o formato deles e a luz ou sombra atrás das letras.
- Segure um app e toque em "Pintar ícone" para dar uma cor só a ele. "Tirar a cor", no mesmo lugar, desfaz.
- Os atalhos do próprio app, como o Pix de um banco, aparecem no alto do menu dele com o fundo de outra cor.
- Na gaveta também: solte um app em cima de outro para criar uma pasta. Ela fica no alto; a busca acha todos os apps.
- Mais rápido: toque no + ao lado da busca, ou em "Adicionar apps" com a pasta aberta, e marque todos os apps de uma vez.
- Para levar um app da gaveta à tela inicial, arraste até o lugar da busca. Dentro de uma pasta da gaveta, segure o app e toque em "Adicionar à tela inicial".
- Segure um app na gaveta para escondê-lo. Para mostrar de novo: Configurações, Gaveta.
- Em Configurações, "Exportar opções" guarda tudo num arquivo, menos os widgets de outros apps.
- Deslize para a direita, na gaveta ou na primeira página da tela inicial, para abrir o navegador padrão.
- Em Configurações, Gestos, escolha o que fazem dois toques, deslizar para baixo e deslizar para a direita: navegador, notificações, apagar a tela, busca, um app... Se o Android não deixar ligar a permissão de apagar a tela, abra Apps, Muryo Launcher, o menu ⋮ e toque em Permitir configurações restritas.
  Apagar a tela pede uma permissão de acessibilidade, usada só para isso.
- Deslize para cima para abrir a gaveta; toque na busca para já digitar.
- Se o launcher falhar duas vezes ao abrir, ele entra no modo seguro sem apagar as suas opções,
  e fica nele até você tocar em "Usar minhas opções".

O desenho está em `docs/superpowers/specs/`, e as medições em [docs/medicoes.md](docs/medicoes.md).
