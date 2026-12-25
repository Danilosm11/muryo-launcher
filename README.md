# Muryo Launcher

Launcher para Android 14 ou mais novo, feito para responder rápido no Galaxy A16 e ser mudado à vontade:
organização da tela, temas `.ron` do COSMIC, cores e bordas, icon packs, fontes e o app que escolhe o wallpaper.
Não usa internet.

## Gerar e instalar

Precisa do JDK 17 ou mais novo e do Android SDK.

```bash
scripts/gera-apk.sh
adb install -r app/build/outputs/apk/release/muryo-launcher-0.5-release.apk
```

O script assina com a chave própria do Muryo, guardada em `~/.config/muryo-launcher/` e criada na primeira vez.
Guarde uma cópia dessa pasta: sem ela, não dá para atualizar o app sem desinstalar.

O número no nome do arquivo é a versão, definida no começo de `app/build.gradle.kts`.

## Testar

```bash
./gradlew :app:testDebugUnitTest :app:lintRelease
```

## Usar

- Segure um espaço vazio da tela inicial para abrir as Configurações ou trocar o wallpaper.
- Segure um app e arraste para onde quiser: dock, fileira ou qualquer lugar livre da tela inicial.
  Também funciona a partir da gaveta. Solte em "Remover" para tirar da tela.
- Segure sem arrastar para abrir o menu com os botões de mover, trocar e remover.
- Deslize para cima para abrir a gaveta; toque na busca para já digitar.
- Se o launcher falhar duas vezes ao abrir, ele entra no modo seguro sem apagar as suas opções,
  e fica nele até você tocar em "Usar minhas opções".

O desenho está em `docs/superpowers/specs/`, e as medições em [docs/medicoes.md](docs/medicoes.md).
