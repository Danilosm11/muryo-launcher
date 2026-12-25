# Medições no Galaxy A16

SM-A165M (Helio G99), Android 17, One UI 9, tela em 90 Hz, 135 apps instalados pela pessoa.
Versão 0.2 (`release`), medida pelo cabo em 2026-12-25 com `am start -S -W`, `dumpsys gfxinfo` e `atrace`.

| O que | Meta | Medido |
|---|---|---|
| Filtrar a lista | até 8 ms | mediana 0,2 ms, pior 0,5 ms |
| Letra até o quadro com o resultado | até 50 ms | mediana 37 ms em 26 letras; pior 69 ms |
| Quadros atrasados ao rolar a gaveta | menos de 1% | 0,04% (1 de 2730) |
| Abrir do zero | até 800 ms | 224 a 249 ms em 5 aberturas |

- A busca passa de 50 ms principalmente ao apagar texto, quando a grade inteira volta.
- A abertura vai até o primeiro quadro, que pode vir antes dos ícones.
- Pela contagem antiga do Android (`Janky frames (legacy)`), a rolagem teve 0,66% de quadros atrasados.
- Na versão 0.3, com arrastar e soltar: 231 a 268 ms para abrir (5 vezes) e 1 quadro atrasado em 2528 ao rolar.
- São poucas repetições: servem para comparar versões, não como garantia.

Os módulos de Macrobenchmark não são usados: o teste do Gradle desinstala o app no fim, o que apagaria
as opções e tiraria o Muryo de launcher padrão. Pelo mesmo motivo, não use `am crash`, `pm clear` nem
`connectedAndroidTest` em um celular de uso diário.

O trecho `search.keyToFrame` (da letra ao quadro) e o `search.filter` aparecem em qualquer gravação do Perfetto.

# Motorola Edge 60 Neo

Dimensity 7400, 12 GB de memória, Android 16, 1200 × 2670 a 450 dpi, 120 Hz, navegação por gestos, letra do sistema em 115%.
Versão 0.2 (`release`), medida pelo cabo em 2026-12-25, sem ser o launcher padrão.

| O que | Meta | Medido |
|---|---|---|
| Filtrar a lista | até 8 ms | mediana 0,2 ms, pior 0,2 ms |
| Letra até o quadro com o resultado | até 50 ms | mediana 30 ms em 24 letras; pior 77 ms |
| Quadros atrasados ao rolar a gaveta | menos de 1% | 0,03% (1 de 3388), com a tela a 120 Hz |
| Abrir do zero | até 800 ms | 165 a 310 ms em 5 aberturas |

- Pela contagem antiga do Android, a rolagem teve 1,48% de quadros atrasados.
- Este aparelho dá 256 MB a cada app, então a memória guardada para ícones fica em 32 MB, como no A16.
- Os testes no computador usam 436 × 970 dp a 440 dpi; a tela real tem 427 × 949 dp.
