# Legenda Tradutor

App Android que fica em segundo plano durante vídeos em inglês (YouTube, Netflix etc.) para o dono do projeto, iniciante em inglês, aprender. Um toque no botão flutuante "EN" (ou segurar um botão de volume) pausa o vídeo, lê a legenda (OCR do ML Kit, ou acessibilidade na Netflix e apps com DRM), traduz offline EN→PT, mostra um cartão compacto que não cobre o vídeo e volta a tocar. Tem ainda IA local opcional (Gemma 4 E2B via LiteRT-LM, baixada pelo app), vocabulário com revisão espaçada, legenda dupla, dicas ao vivo, estatísticas, widget e bloco rápido.

Aparelho de teste: Poco X7 (HyperOS, Android 14), via depuração USB.

## Git

- Branch de trabalho: `legenda-tradutor` (órfã). A `main` do repositório é outro projeto: não mexer.
- Commits pequenos, em português. Cada push dispara o CI.

## Stack e regras

- Kotlin 2.3.21, AGP 8.10.1, Gradle 8.14.3, JDK 17, compileSdk 35, targetSdk 34, minSdk 26.
- `com.google.ai.edge.litertlm:litertlm-android` fixo em `0.19.1`. Não atualizar para 0.20+ (exige Java 25 e Kotlin 2.4).
- O código do app não usa androidx: views montadas no código.
- `app/src/main/java/com/italo/legendatradutor/core/` é Kotlin puro, sem Android, com testes em `app/src/test`. Toda lógica nova que der vai para lá, com teste.
- Comentários, textos e commits em português.
- Sabores: `leve` (sem AccessibilityService e NotificationListener, para o Play Protect não bloquear instalação pelo navegador) e `completo` (com os dois; manifesto extra em `app/src/completo/AndroidManifest.xml`, flag `BuildConfig.COMPLETO`). Com o cabo, usar o `completo`.
- Os dois sabores têm o mesmo applicationId: `com.italo.legendatradutor`. Instalar um substitui o outro.

## Arquivos principais

Em `app/src/main/java/com/italo/legendatradutor/`:

- `OverlayService.kt`: coração do app (botão flutuante, painel, leitura em segundo plano, legenda dupla, volta automática, gestos). Tem `debugState()` e ganchos para os testes.
- `PanelView.kt`: cartão compacto e painel completo.
- `ScreenCapture.kt`: MediaProjection com tela virtual quadrada fixa, recortada no snapshot, para a rotação não distorcer.
- `SubtitleAccessibilityService.kt` (completo): lê o texto da legenda, ignora botões pequenos; segurar volume − = tradução rápida com volta automática; segurar volume + = explicação; toque curto muda o volume.
- `OcrEngine.kt`, `MediaControl.kt`, `Prefs.kt`, `MainActivity.kt` (ajustes), `DemoActivity.kt` (player falso para testes).
- `core/HintLevel.kt`: "Seu inglês" (Iniciante/Médio/Avançado): palavras presumidas conhecidas, máximo de dicas por frase e % de compreensão. `common_words.txt` precisa continuar em ordem de frequência.
- `core/SubtitleZone.kt`: escolhe qual texto é a legenda (zona da tela, tira relógio do player, rejeita pílulas de UI e setas, dá nota de "cara de legenda" e usa `LanguageGuess` para recusar menus em português).

## Ambiente (Linux)

```bash
export JAVA_HOME=$(ls -d ~/.local/jdk/jdk-17*)
export PATH=$PATH:~/Android/Sdk/platform-tools
```

`local.properties` (fora do git) precisa de `sdk.dir=/home/<usuario>/Android/Sdk`.

## Comandos

```bash
# Testes unitários
./gradlew testCompletoDebugUnitTest      # é o que o CI roda (ou testLeveDebugUnitTest)

# Build e instalação
./gradlew assembleCompletoDebug
adb install -r -d app/build/outputs/apk/completo/debug/app-completo-debug.apk   # -d: o build local tem número menor que o do CI

# Permissões
P=com.italo.legendatradutor
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell appops set $P PROJECT_MEDIA allow
adb shell cmd notification allow_listener $P/$P.MediaListenerService

# Logs e prints
adb logcat -s Legenda LegendaE2E
adb exec-out screencap -p > tela.png

# Cópia do vocabulário (antes de desinstalar)
adb exec-out run-as com.italo.legendatradutor cat files/vocabulario.tsv > vocabulario-backup.tsv
```

As linhas de log `painel: fonte=… frase=… linhas=texto@y` mostram tudo o que o OCR leu e o que foi escolhido.

No HyperOS, liberar à mão: serviço de acessibilidade, "Exibir sobre outros apps", "Iniciar automaticamente" e bateria "Sem restrições".

## Fluxo de um ajuste

1. Mudar o código.
2. Se for lógica do `core`, testar na unidade.
3. Build e `adb install -r` no celular.
4. O dono testa; ler `adb logcat -s Legenda` para entender o que aconteceu.

**Não rodar os testes E2E (`app/src/androidTest`) no celular sem perguntar.** Eles mudam ajustes globais (animações, `hide_error_dialogs`), mexem nas preferências e APAGAM o vocabulário (`vocabulario.tsv`). Usar emulador ou CI.

Antes de qualquer coisa que mude o celular ou apague dados, explicar o que será feito.

## CI (`.github/workflows/android.yml`)

Testes unitários e build → prévia (release `apk-preview`) e E2E em emulador API 34 → `apk-latest` só se tudo passar. Logs e prints nas branches `ci-logs-build` e `ci-logs-e2e`.
