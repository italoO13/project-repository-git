# Legenda Tradutor

App Android para assistir conteúdo em inglês e traduzir a legenda na hora em que você trava.

**Baixar o APK:** https://github.com/italoO13/project-repository-git/releases/download/apk-latest/legenda-tradutor.apk

## O que faz
- Botão flutuante **EN**: toque → o vídeo pausa e aparece a legenda com tradução. Toque de novo → continua.
- **Pausou, traduziu**: se você pausar o vídeo no próprio player (ou no fone), a tradução abre sozinha.
- **Dica em duas etapas**: primeiro só as palavras difíceis, depois a frase inteira.
- **Toque numa palavra** para ver o significado e salvar (com a frase do vídeo).
- **Palavras salvas** aparecem em verde quando voltam a aparecer; um selo ★ avisa no botão.
- **Últimas frases**: se a legenda já sumiu, volte nas frases anteriores.
- **⟲ 5s**: volta 5 segundos e continua (para ouvir de novo). **🔊 Lento**: ouve a frase devagar.
- **📄 Texto da tela**: traduz qualquer texto em inglês na tela (posts, comentários, artigos).
- **💡 Explicar (IA)**: gírias, phrasal verbs e expressões explicados por uma IA que roda no celular (Gemma 4 E2B, offline, sem API paga).
- **Modo cansado**: legenda dupla automática, para não trocar o conteúdo para português nos dias difíceis.
- **Revisão de 1 minuto** por notificação (revisão espaçada; palavras "teimosas" primeiro) e exportação para o Anki.
- **Progresso**: minutos em inglês, frases vistas e % entendidas sem pedir ajuda.
- Atalho nas configurações rápidas, botão discreto, botão só nos apps de vídeo.

Limite: Netflix, Prime Video e Disney+ bloqueiam a leitura da tela (DRM).

## Testes
- `app/src/test`: lógica pura (seleção de legenda, memória, dicas, revisão, estatísticas, estado do painel...).
- `app/src/androidTest`: ponta a ponta no emulador Android 14 usando o **modo demo** (um player falso com MediaSession),
  com OCR e tradução reais, pausa/continuar/voltar 5s, "pausou, traduziu", legenda dupla e revisão.
- O GitHub Actions só publica o APK se tudo passar. Prints e logs de cada execução ficam nos branches `ci-logs-e2e` e `ci-logs-build`.
