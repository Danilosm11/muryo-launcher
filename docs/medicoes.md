# Medições no Galaxy A16

SM-A165M (Helio G99), Android 17, One UI 9, tela em 90 Hz, 135 apps instalados pela pessoa.
Versão `release`, medida pelo cabo em 2026-12-25 com `am start -S -W`, `dumpsys gfxinfo` e `atrace`.

| O que | Meta | Medido |
|---|---|---|
| Filtrar a lista | até 8 ms | mediana 0,2 ms, pior 0,4 ms |
| Letra até o quadro com o resultado | até 50 ms | mediana 37 ms; 20 de 26 letras em até 50 ms; pior 70 ms |
| Quadros atrasados ao rolar a gaveta | menos de 1% | 0,05% (1 de 2006) |
| Abrir do zero | até 800 ms | 243 a 313 ms em 5 aberturas |

- A busca passa de 50 ms principalmente ao apagar texto, quando a grade inteira volta.
- A abertura vai até o primeiro quadro, que pode vir antes dos ícones.
- Pela contagem antiga do Android (`Janky frames (legacy)`), a rolagem teve 1,69% de quadros atrasados.
- São poucas repetições: servem para comparar versões, não como garantia.

Os módulos de Macrobenchmark não são usados: o teste do Gradle desinstala o app no fim, o que apagaria
as opções e tiraria o Muryo de launcher padrão. Pelo mesmo motivo, não use `am crash`, `pm clear` nem
`connectedAndroidTest` em um celular de uso diário.

O trecho `search.keyToFrame` (da letra ao quadro) e o `search.filter` aparecem em qualquer gravação do Perfetto.
