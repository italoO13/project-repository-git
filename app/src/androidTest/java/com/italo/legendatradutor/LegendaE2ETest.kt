package com.italo.legendatradutor

import android.app.Instrumentation
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.italo.legendatradutor.core.DemoScript
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.Similarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

/**
 * Testes de ponta a ponta no emulador, usando o modo demo como "YouTube falso".
 * Cada etapa salva um print em Android/data/<app>/files/screens para revisão visual.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class LegendaE2ETest {

    companion object {
        private const val TAG = "LegendaE2E"
        private val inst: Instrumentation get() = InstrumentationRegistry.getInstrumentation()
        private val ctx: Context get() = inst.targetContext
        private val pkg get() = ctx.packageName

        fun shell(cmd: String): String {
            val pfd = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).executeShellCommand(cmd)
            return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText().also {
                Log.i(TAG, "shell: $cmd -> ${it.trim()}")
            }
        }

        /** O emulador do CI às vezes mostra "X não está respondendo"; isso cobre a tela e atrapalha. */
        private var lastDismissCheck = 0L

        fun dismissSystemDialogs() {
            // Procurar na tela é caro: no máximo a cada 5 s.
            val now = System.currentTimeMillis()
            if (now - lastDismissCheck < 5000) return
            lastDismissCheck = now
            try {
                // Não espera a tela "ficar parada" (o vídeo falso redesenha sem parar e isso gastava ~10 s).
                androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout = 300
                UiDevice.getInstance(inst).findObject(By.text(Pattern.compile("(?i)^(wait|aguardar)$")))?.click()
            } catch (_: Throwable) {}
        }

        @JvmStatic
        @BeforeClass
        fun grantEverything() {
            shell("settings put global hide_error_dialogs 1")
            // Os testes antigos precisam do painel aberto por mais tempo: a volta automática tem teste próprio.
            Prefs(ctx).autoResume = false
            androidx.test.uiautomator.Configurator.getInstance().uiAutomationFlags =
                android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
            shell("appops set $pkg SYSTEM_ALERT_WINDOW allow")
            shell("appops set $pkg PROJECT_MEDIA allow")
            shell("appops set $pkg GET_USAGE_STATS allow")
            shell("pm grant $pkg android.permission.POST_NOTIFICATIONS")
            shell("pm grant $pkg android.permission.RECORD_AUDIO")
            shell("cmd notification allow_listener $pkg/$pkg.MediaListenerService")
            shell("settings put global window_animation_scale 0")
            shell("settings put global transition_animation_scale 0")
            shell("settings put global animator_duration_scale 0")
            Thread.sleep(1500)
        }
    }

    private fun screenshot(name: String): Bitmap? {
        val bmp = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot() ?: return null
        val dir = File(ctx.getExternalFilesDir("screens"), "").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i(TAG, "screenshot $name")
        return bmp
    }

    private fun onMain(block: () -> Unit) = inst.runOnMainSync(block)

    private fun <T> mainValue(block: () -> T): T {
        var v: T? = null
        inst.runOnMainSync { v = block() }
        @Suppress("UNCHECKED_CAST")
        return v as T
    }

    private fun dismissSystemDialogs() = Companion.dismissSystemDialogs()

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (mainValue(cond)) return
            dismissSystemDialogs()
            Thread.sleep(200)
        }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    private fun openDemo(startMs: Long, paused: Boolean, landscape: Boolean = false, controls: Boolean = true): DemoActivity {
        DemoActivity.instance?.let { d -> onMain { d.finish() } }
        Thread.sleep(500)
        val i = Intent(ctx, DemoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(DemoActivity.EXTRA_START_MS, startMs)
            .putExtra(DemoActivity.EXTRA_PAUSED, paused)
            .putExtra(DemoActivity.EXTRA_LANDSCAPE, landscape)
            .putExtra(DemoActivity.EXTRA_CONTROLS, controls)
        ctx.startActivity(i)
        waitUntil("demo aberto", 10_000) { DemoActivity.instance != null }
        Thread.sleep(if (landscape) 2500 else 1200)
        return DemoActivity.instance!!
    }

    private fun readSubtitleNow(landscape: Boolean): String {
        val bmp = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot()!!
        val latch = CountDownLatch(1)
        var result = ""
        val ocr = OcrEngine()
        onMain {
            ocr.read(bmp) { reading ->
                if (reading != null) {
                    val zone = Prefs(ctx).zone(landscape, reading.width, reading.height)
                    result = OcrEngine.subtitle(reading, zone, emptyList()).sentence
                    Log.i(TAG, "OCR linhas: " + reading.lines.joinToString(" | ") { "${it.text}@${it.top}" })
                }
                latch.countDown()
            }
        }
        assertTrue("OCR não respondeu", latch.await(30, TimeUnit.SECONDS))
        onMain { ocr.close() }
        return result
    }

    private fun assertSimilar(expected: String?, actual: String?, min: Double = 0.85) {
        assertNotNull("esperado nulo", expected)
        assertNotNull("lido nulo (esperado: $expected)", actual)
        val r = Similarity.ratio(expected!!, actual!!)
        Log.i(TAG, "comparando '$expected' x '$actual' = $r")
        assertTrue("Esperado “$expected”, lido “$actual” (similaridade $r)", r >= min)
    }

    // ------------------------------------------------------------------ 1. OCR de verdade na tela do demo

    @Test
    fun t01_ocrLeLegendaComCelularEmPe() {
        Prefs(ctx).resetZone(false)
        val line = DemoScript.lines[0]
        openDemo(line.startMs + 500, paused = true, controls = false)
        screenshot("01_demo_em_pe")
        assertSimilar(line.text, readSubtitleNow(false))
    }

    @Test
    fun t02_ocrLeLegendaComCelularDeitado() {
        Prefs(ctx).resetZone(true)
        val line = DemoScript.lines[4]
        val demo = openDemo(line.startMs + 500, paused = true, landscape = true, controls = false)
        screenshot("02_demo_deitado")
        assertSimilar(line.text, readSubtitleNow(true))
        onMain { demo.finish() }
        Thread.sleep(1500)
    }

    @Test
    fun t03_tradutorOfflineFunciona() {
        val latch = CountDownLatch(1)
        var out: String? = null
        val t = mainValue { TranslatorHelper() }
        onMain { t.translate("Hang in there, it's going to get easier.") { out = it; latch.countDown() } }
        assertTrue("tradutor não respondeu (download do modelo?)", latch.await(240, TimeUnit.SECONDS))
        Log.i(TAG, "tradução: $out")
        assertFalse("tradução vazia", out.isNullOrBlank())
        onMain { t.close() }
    }

    // ------------------------------------------------------------------ 2. Fluxo completo com o botão

    @Test
    fun t04_fluxoCompleto() {
        val prefs = Prefs(ctx)
        prefs.helpLevel = HelpLevel.HINTS_FIRST
        prefs.autoOpenOnPause = true
        prefs.continuousMemory = true
        prefs.autoApps = true
        prefs.resetZone(false)
        File(ctx.filesDir, "vocabulario.tsv").delete()
        ctx.getSharedPreferences("lookups", Context.MODE_PRIVATE).edit().clear().commit()

        // Liga o botão (a permissão de captura já foi dada via appops; se o diálogo aparecer, aceita).
        ctx.startActivity(Intent(ctx, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val device = UiDevice.getInstance(inst)
        val end = System.currentTimeMillis() + 20_000
        while (OverlayService.instance?.captureReady != true && System.currentTimeMillis() < end) {
            device.findObject(By.text(Pattern.compile("(?i)(start now|start|share screen|iniciar agora|começar agora|compartilhar tela)")))?.click()
            Thread.sleep(500)
        }
        waitUntil("serviço com captura pronta", 5_000) { OverlayService.instance?.captureReady == true }
        val service = OverlayService.instance!!

        // Vídeo tocando a partir da 1ª frase.
        val demo = openDemo(DemoScript.lines[0].startMs + 200, paused = false)
        Thread.sleep(1200)
        screenshot("10_demo_tocando_com_botao")

        // ---- Toque no botão: pausa e lê a legenda. Espera estar no começo de uma frase (não no intervalo entre duas).
        waitUntil("legenda recém-aparecida", 30_000) {
            val pos = demo.positionMs % DemoScript.durationMs
            DemoScript.lines.any { pos in it.startMs until it.endMs && it.endMs - pos > 2500 }
        }
        onMain { service.tapBubble() }
        waitUntil("painel abrir", 90_000) { service.panelOpen }
        assertFalse("o vídeo deveria estar pausado", demo.playing)
        val expected = demo.currentSubtitle()
        assertTrue("o painel deveria ter lido a legenda na hora", service.lastPanelReadNow)
        assertSimilar(expected, mainValue { service.panelState.current() })
        val sentence = mainValue { service.panelState.current()!! }

        // Expressões: "kept going" é reconhecido como "keep going" (o tradutor erraria ao pé da letra).
        Log.i(TAG, "expressões no painel: ${service.panel?.shownIdioms}")
        if (sentence.contains("kept going")) assertTrue(service.panel?.shownIdioms?.contains("keep going") == true)

        // Cartão rápido: fica abaixo do vídeo, sem cobri-lo.
        assertTrue("deveria abrir o cartão rápido", !service.panelExpanded)
        Thread.sleep(400)
        val card = mainValue { service.panelRectOnScreen() }!!
        val videoBottom = mainValue { demo.videoBottomOnScreen() }
        Log.i(TAG, "cartão: $card vídeo termina em $videoBottom")
        assertTrue("o cartão não pode cobrir o vídeo (cartão começa em ${card.top}, vídeo termina em $videoBottom)", card.top >= videoBottom - 6)

        // ---- Dica em duas etapas: primeiro só as palavras difíceis.
        assertFalse(mainValue { service.panelState.showFullTranslation })
        waitUntil("dicas traduzidas", 240_000) { service.panel?.shownHints?.let { it.isNotEmpty() && !it.contains("…") } == true }
        Log.i(TAG, "dicas: ${service.panel?.shownHints}")
        screenshot("11_painel_dicas")

        // Painel completo ("⤢ Mais"): em pé, também fica abaixo do vídeo.
        onMain { service.onExpand() }
        Thread.sleep(500)
        val full = mainValue { service.panelRectOnScreen() }!!
        assertTrue("o painel completo não pode cobrir o vídeo", full.top >= videoBottom - 6)
        screenshot("11b_painel_completo_em_pe")

        onMain { service.onReveal() }
        waitUntil("tradução da frase", 60_000) { service.panel?.shownTranslation?.let { !it.startsWith("Não consegui") } == true }
        Log.i(TAG, "tradução: ${service.panel?.shownTranslation}")
        screenshot("12_painel_frase_traduzida")

        // ---- Tocar numa palavra e salvar.
        val word = com.italo.legendatradutor.core.Tokenizer.words(sentence).map { it.word }
            .firstOrNull { it.length >= 4 } ?: com.italo.legendatradutor.core.Tokenizer.words(sentence).first().word
        val key = com.italo.legendatradutor.core.Tokenizer.normalize(word)
        onMain { service.onWord(word) }
        waitUntil("significado da palavra", 60_000) { service.panel?.shownWordMeaning?.let { it.startsWith("$key:") && !it.endsWith("…") } == true }
        onMain { service.onSaveWord() }
        waitUntil("palavra salva", 30_000) { VocabStore(ctx).find(key) != null }
        // Vocabulário por vídeo: a palavra guarda de qual vídeo veio (título do player).
        Log.i(TAG, "origem da palavra: '${VocabStore(ctx).find(key)?.source}'")
        assertEquals("Vídeo de demonstração", VocabStore(ctx).find(key)?.source)
        waitUntil("palavra destacada como salva", 10_000) { service.panel?.highlightedSaved?.contains(key) == true }
        screenshot("13_palavra_salva")

        // ---- Texto da tela.
        onMain { service.onScreenText() }
        val blocks = mainValue { service.panelState.screenBlocks }
        Log.i(TAG, "blocos: $blocks")
        assertTrue("deveria achar texto na tela", blocks.isNotEmpty())
        onMain { service.onPickBlock(0) }
        Thread.sleep(800)
        screenshot("14_texto_da_tela")
        onMain { service.onBackToSubtitles() }

        // ---- IA sem modelo baixado: deve avisar, sem travar.
        Llm.testOverride = null
        onMain { service.onExplain() }
        waitUntil("aviso da IA", 15_000) { service.panel?.shownAi?.contains("Baixe o modelo") == true }

        // ---- Continuar.
        onMain { service.onContinue() }
        waitUntil("vídeo voltar a tocar", 5_000) { demo.playing && !service.panelOpen }

        // ---- Voltar 5 segundos.
        Thread.sleep(6500)
        waitUntil("legenda na tela (2)", 30_000) { demo.currentSubtitle() != null }
        onMain { service.tapBubble() }
        waitUntil("painel abrir (2)", 90_000) { service.panelOpen }
        val before = demo.positionMs
        onMain { service.onRewind() }
        waitUntil("tocar depois de voltar", 5_000) { demo.playing && !service.panelOpen }
        val after = demo.positionMs
        Log.i(TAG, "⟲ frase: $before -> $after")
        assertTrue("deveria ter voltado até o começo da frase (ou 5 s) ($before -> $after)", after in (before - 12_000)..(before - 1_000))

        // ---- "Pausou, traduziu": você pausa no player e o painel abre sozinho.
        // O demo mostra controles "estilo YouTube" ao pausar; o app não pode ler o tempo/capítulo no lugar da legenda.
        Thread.sleep(3000)
        waitUntil("legenda na tela (pausa)", 30_000) {
            val pos = demo.positionMs % DemoScript.durationMs
            DemoScript.lines.any { pos in it.startMs until it.endMs && it.endMs - pos > 2500 }
        }
        Thread.sleep(1500) // deixa a memória contínua ler a frase tocando
        onMain { demo.userTogglePause() }
        val pausedOn = demo.currentSubtitle()
        waitUntil("painel abrir sozinho ao pausar", 90_000) { service.panelOpen }
        screenshot("15_pausou_traduziu")
        Log.i(TAG, "pausou: fonte=${service.lastSource} leu=${mainValue { service.panelState.current() }}")
        assertSimilar(pausedOn, mainValue { service.panelState.current() })
        // Dar play no próprio player fecha o painel.
        onMain { demo.userTogglePause() }
        waitUntil("painel fechar ao dar play no player", 8_000) { !service.panelOpen }

        // ---- Últimas frases: a memória contínua já guardou mais de uma.
        Thread.sleep(6000)
        onMain { service.tapBubble() }
        waitUntil("painel abrir (3)", 90_000) { service.panelOpen }
        val recent = mainValue { service.panelState.sentences }
        Log.i(TAG, "memória: $recent")
        assertTrue("a memória deveria ter 2+ frases: $recent", recent.size >= 2)
        onMain { service.onOlder() }
        screenshot("16_frase_anterior")
        onMain { service.onContinue() }

        // ---- Modo cansado: legenda dupla automática.
        onMain { service.setLevel(HelpLevel.TIRED) }
        waitUntil("legenda dupla aparecer", 120_000) { service.dualText() != null }
        Thread.sleep(500)
        screenshot("17_legenda_dupla")
        Log.i(TAG, "legenda dupla: ${service.dualText()}")
        // Confere que a legenda dupla mostra a tradução da frase ATUAL (com o vídeo tocando)
        // e fica ACIMA da legenda em inglês.
        val helper = mainValue { TranslatorHelper() }
        val translations = HashMap<String, String>()
        for (line in DemoScript.lines) {
            val latch = CountDownLatch(1)
            onMain { helper.translate(line.text) { r -> if (r != null) translations[line.text] = r; latch.countDown() } }
            latch.await(60, TimeUnit.SECONDS)
        }
        onMain { helper.close() }
        onMain { demo.speed = 0.15f } // cada frase fica ~23 s na tela
        try {
            waitUntil("legenda dupla da frase atual", 120_000) {
                val cur = demo.currentSubtitle()
                cur != null && service.dualText() != null && service.dualText() == translations[cur]
            }
        } catch (e: AssertionError) {
            Log.i(TAG, "estado do serviço: ${mainValue { service.debugState() }} demo=${demo.currentSubtitle()} tocando=${demo.playing}")
            throw e
        }
        // Pausa para medir sem o "pausou, traduziu" abrir o painel (que, corretamente, esconde a legenda dupla).
        prefs.autoOpenOnPause = false
        onMain { demo.setPlaying(false) }
        val dualBottom = mainValue { service.dualBottomOnScreen() }
        val subTop = mainValue { demo.subtitleTopOnScreen() }
        Log.i(TAG, "legenda dupla: base=$dualBottom legenda topo=$subTop")
        screenshot("18_legenda_dupla_posicao")
        assertNotNull(dualBottom)
        assertTrue("a tradução deveria ficar acima da legenda (base $dualBottom, legenda $subTop)", dualBottom!! <= subTop + 4)
        // Arrastar a legenda dupla 300 px para cima: a posição é guardada e respeitada.
        onMain { service.moveDualBy(0, -300) }
        Thread.sleep(300)
        val moved = mainValue { service.dualBottomOnScreen() }
        Log.i(TAG, "legenda dupla arrastada: $dualBottom -> $moved")
        assertTrue("deveria ter subido ~300 px", moved != null && moved in (dualBottom - 320)..(dualBottom - 280))
        assertEquals("o deslocamento deveria ficar guardado", -300, prefs.dualOffsetY)
        screenshot("19_legenda_dupla_arrastada")
        onMain { service.resetDualPosition() }
        onMain { demo.speed = 1f; demo.setPlaying(true) }
        prefs.autoOpenOnPause = true
        onMain { service.setLevel(HelpLevel.HINTS_FIRST) }
        waitUntil("legenda dupla sumir", 5_000) { service.dualText() == null }

        // ---- Dica ao vivo: só as palavras difíceis aparecem, enquanto o vídeo toca.
        onMain { service.setLevel(HelpLevel.LIVE_HINTS) }
        val tiredLine = DemoScript.lines.first { it.text.contains("exhausted") }
        onMain { demo.seek(tiredLine.startMs - 300); demo.speed = 0.15f; demo.setPlaying(true) }
        waitUntil("dica ao vivo com a palavra difícil", 120_000) { service.dualText()?.contains("exhausted =") == true }
        Log.i(TAG, "dica ao vivo: ${service.dualText()}")
        // A expressão vem com o sentido certo, não ao pé da letra.
        assertTrue("dica ao vivo deveria trazer a expressão", service.dualText()!!.contains("call it a day = encerrar por hoje"))
        screenshot("19b_dica_ao_vivo")
        // "Já sei" (toque longo na dica): a palavra deixa de ser dica.
        assertTrue(mainValue { service.isHardForTest("exhausted") })
        onMain { service.markLiveWordsKnown() }
        assertTrue("depois do “já sei” não é mais dica", !mainValue { service.isHardForTest("exhausted") })
        onMain { demo.speed = 1f; service.setLevel(HelpLevel.HINTS_FIRST) }
        waitUntil("dica ao vivo sumir", 5_000) { service.dualText() == null }

        // ---- Estatísticas e diagnóstico.
        val week = prefs.week()
        Log.i(TAG, "semana: $week")
        assertTrue("deveria contar as aberturas", week.helpOpens >= 4)
        assertTrue("deveria contar frases vistas", week.sentencesSeen >= 2)
        assertTrue(Diagnostics.imageFile(ctx).exists())
    }

    // ------------------------------------------------------------------ 3. Revisão e telas

    @Test
    fun t05_revisaoPelaNotificacao() {
        val store = VocabStore(ctx)
        store.save("struggle", "lutar", "He was struggling, but he never complained.", "Ele estava com dificuldade, mas nunca reclamou.")
        val n = ReviewNotifier.startSession(ctx)
        assertTrue("deveria ter palavras para revisar", n >= 1)
        Thread.sleep(800)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertTrue("notificação de revisão", nm.activeNotifications.any { it.id == ReviewNotifier.NOTIFICATION_ID })
        UiDevice.getInstance(inst).openNotification()
        Thread.sleep(1200)
        screenshot("20_notificacao_revisao")
        UiDevice.getInstance(inst).pressBack()
        val first = Prefs(ctx).reviewQueue.first()
        ReviewNotifier.handle(ctx, ReviewNotifier.ACTION_SHOW)
        ReviewNotifier.handle(ctx, ReviewNotifier.ACTION_KNEW)
        assertEquals(1, store.find(first)!!.box)
    }

    @Test
    fun t06_telasAbremSemErro() {
        val screens = listOf(
            MainActivity::class.java to "30_tela_inicial",
            VocabActivity::class.java to "31_vocabulario",
            ReviewActivity::class.java to "32_revisao",
            DiagnosticsActivity::class.java to "33_diagnostico",
        )
        for ((cls, name) in screens) {
            ctx.startActivity(Intent(ctx, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            Thread.sleep(2000)
            screenshot(name)
        }
    }

    @Test
    fun t07_desligar() {
        OverlayService.stop(ctx)
        waitUntil("serviço parar", 8_000) { OverlayService.instance == null }
    }
}
