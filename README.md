# Legenda Tradutor

App Android para assistir conteúdo em inglês e traduzir a legenda na hora em que você trava.

**Baixar o APK (passou em todos os testes):** https://github.com/italoO13/project-repository-git/releases/download/apk-latest/legenda-tradutor.apk

**Prévia (mais nova, só testes unitários):** https://github.com/italoO13/project-repository-git/releases/download/apk-preview/legenda-tradutor-previa.apk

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
- **IA no celular**: 🟢 inglês simples, 📘 gramática, ⚠ falsos amigos, 🎤 repetir a frase (shadowing), resumo do que você assistiu, 3 perguntas sobre o vídeo, diário de 2 frases, exemplos novos na revisão.
- **Netflix e apps protegidos**: quando a captura vem preta, lê a legenda pela acessibilidade (ou pela legenda instantânea do sistema).
- **Spotify**: abra a letra e toque em EN — o painel mostra os versos para você tocar no que não entendeu.
- **Selecionar texto → “Traduzir com Legenda”** em qualquer app.
- **Widget “Palavra do momento”**, **revisão em áudio** (3 min no fone) e **sequência diária** de 5 minutos.
- **Cartão rápido** fora do vídeo (em pé: abaixo do vídeo; deitado: no alto) e **painel completo** (“⤢ Mais”) abaixo do vídeo ou na lateral.
- **Níveis de ajuda**: Dica · **Dica ao vivo** (só expressões e palavras difíceis *para você*, enquanto o vídeo toca) · Frase · Cansado (legenda dupla arrastável).
- **O app aprende o que você sabe**: palavras que passam muitas vezes sem você precisar deixam de ser dica; toque longo na dica = “já sei”.
- **Expressões e phrasal verbs** (lista offline): “call it a day = encerrar por hoje”, “figure out = descobrir”…
- **⟲ Frase**: volta ao começo da frase (versão completa). **Segurar volume −** abre a tradução (versão completa).
- **❓ Perguntar à IA**: perguntas prontas com a palavra tocada, ou escreva/fale a sua.
- **Vocabulário por vídeo/série** e aviso para revisar as palavras do episódio que acabou.

Limite: na Netflix/Prime/Disney+ a captura de tela é bloqueada (DRM); o app tenta pela acessibilidade, que depende de como cada app desenha a legenda.

## Testes
- `app/src/test`: lógica pura (seleção de legenda, memória, dicas, revisão, estatísticas, estado do painel...).
- `app/src/androidTest`: ponta a ponta no emulador Android 14 usando o **modo demo** (um player falso com MediaSession),
  com OCR e tradução reais, pausa/continuar/voltar 5s, "pausou, traduziu", legenda dupla e revisão.
- O GitHub Actions só publica o APK se tudo passar. Prints e logs de cada execução ficam nos branches `ci-logs-e2e` e `ci-logs-build`.
