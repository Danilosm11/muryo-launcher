# Muryo Launcher: relatórios dos 5 agentes

Testaram a versão 0.6, em 25/12/2026. O que está como "corrigido" entrou na 0.7.

## 1. Arrastar, pastas e páginas

Fez 13 testes, um deles com 3.000 sequências aleatórias de movimentos.

| Achado | Situação |
|---|---|
| Com o dock cheio, tirar um app da pasta e soltar sobre outro apagava esse outro | Corrigido: os dois trocam |
| Miniatura da pasta mostrava apps desinstalados | Corrigido |
| App atualizado podia aparecer duas vezes na pasta | Corrigido |
| App desinstalado deixava páginas em branco | Corrigido |
| "Adicionar app" sumia da pasta com o celular deitado ou letra muito grande | Corrigido |
| Menu oferecia mover para baixo de um widget, e nada acontecia | Corrigido |
| App levado da gaveta para uma pasta ficava também no dock | Corrigido |
| "Tirar da pasta" tirava o app da tela inicial | Corrigido: vai para um lugar livre |
| Soltar logo ao chegar em outro ícone podia juntar os dois (suspeita, depois confirmada) | Corrigido |
| Mover pouco o dedo dentro da pasta já a fecha e começa a arrastar (suspeita) | Não mexi |

## 2. Widgets

Fez 11 testes, um deles com 3.000 sequências aleatórias. Nenhum widget sumiu nem cobriu um app.

| Achado | Situação |
|---|---|
| Segurar um widget abria dois menus | Corrigido |
| "Mais largo" não fazia nada com o widget encostado na direita | Corrigido: cresce para o outro lado ou a opção some |
| Desinstalar o app do widget deixava o lugar ocupado até reiniciar (suspeita) | Corrigido, sem teste em celular |
| "Sem espaço" só aparecia depois de configurar o widget | Corrigido, sem teste em celular |
| Não há como reconfigurar um widget depois de colocado | Falta fazer |
| Widgets pessoais e de trabalho aparecem misturados na lista | Falta fazer |
| Número de widget fica reservado se a escolha for interrompida | Não mexi: é limpo ao abrir a lista de novo |

## 3. Opções, exportar e temas

Fez 7 testes. Opções de versões antigas são lidas, e os temas prontos têm bom contraste.

| Achado | Situação |
|---|---|
| Arquivo de opções estragado levava as fontes junto | Corrigido: as fontes ficam, e o arquivo ruim é guardado |
| Arquivo exportado cortado era aceito | Corrigido: é recusado |
| Importação que falha deixava fontes sobrando | Corrigido |
| Sem a chave de assinatura, o script criava outra sem avisar | Corrigido: agora ele para e avisa |

## 4. Gaveta, atalhos, bolinhas e acessibilidade

Fez 9 testes.

| Achado | Situação |
|---|---|
| Atalhos lentos impediam o menu de abrir | Corrigido |
| App escondido voltava depois de uma atualização | Corrigido |
| Widget só se movia arrastando | Corrigido: "Mover para…" no menu |
| Pasta não dizia ao TalkBack que havia notificação | Corrigido |
| App de trabalho não se distinguia do pessoal na pasta (para o TalkBack) e nos escondidos | Corrigido |
| Gaveta em branco com todos os apps escondidos | Corrigido: mostra um aviso |
| Notificação de um app redesenhava os outros | Corrigido |
| Muitas notificações seguidas podiam engasgar (suspeita) | Corrigido: viram uma leitura só |

## 5. Uso real no Galaxy A16

Usou a 0.6 no celular. Nenhuma queda.

| Achado | Situação |
|---|---|
| Gaveta reabria no meio da lista | Corrigido |
| "Nome da pasta" abria sem o teclado | Corrigido, falta ver no celular |
| Relógio e nomes na cor do tema sumiam em partes do wallpaper | Contorno mais forte, falta ver no celular |
| Ícones de linha na cor do tema também somem nas partes claras do wallpaper | Não mexi |
| Nome cortado dentro da pasta ("Calculad…") | Não mexi: a coluna é mais estreita |

| Medida (0.6) | Resultado |
|---|---|
| Voltar ao Muryo | 54 a 67 ms |
| Rolar a gaveta | 1 quadro atrasado em 918 |
| Rolar a lista de widgets | 14 quadros atrasados em 2.730 |
| Memória no começo | 112 MB |
| Memória com a lista de widgets aberta | até 275 MB |
| Memória depois de sair da lista | 166 MB |
