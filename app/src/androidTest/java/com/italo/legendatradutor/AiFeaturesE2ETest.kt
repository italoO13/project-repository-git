package com.italo.legendatradutor

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.italo.legendatradutor.core.DemoScript
import com.italo.legendatradutor.core.HelpLevel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.util.regex.Pattern

/** Funções de IA com a IA falsa (o modelo real tem 2,6 GB e não cabe no emulador do CI). */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AiFeaturesE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext
    private val fake = FakeLlm()

    @Before fun setUp() { Llm.testOverride = fake; LegendaE2ETest.grantEverything() }
    @After fun tearDown() { Llm.testOverride = null }

    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }
    private fun onMain(block: () -> Unit) = inst.runOnMainSync(block)

    private fun screenshot(name: String) {
        val bmp = inst.getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot() ?: return
        val dir = ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun dismissSystemDialogs() = LegendaE2ETest.dismissSystemDialogs()

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; dismissSystemDialogs(); Thread.sleep(200) }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_ai_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    private fun startService(): OverlayService {
        OverlayService.instance?.let { return it }
        ctx.startActivity(Intent(ctx, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val device = UiDevice.getInstance(inst)
        val end = System.currentTimeMillis() + 20_000
        while (OverlayService.instance?.captureReady != true && System.currentTimeMillis() < end) {
            device.findObject(By.text(Pattern.compile("(?i)(start now|start|share screen|iniciar agora|começar agora|compartilhar tela)")))?.click()
            Thread.sleep(500)
        }
        waitUntil("serviço", 5_000) { OverlayService.instance?.captureReady == true }
        return OverlayService.instance!!
    }

    @Test
    fun a1_painelComIaFalsoAmigoEShadowing() {
        val prefs = Prefs(ctx)
        prefs.helpLevel = HelpLevel.FULL
        prefs.autoApps = true
        val service = startService()
        // Abre o demo pausado na frase com "actually" e "pretending".
        val line = DemoScript.lines.first { it.text.startsWith("Actually") }
        DemoActivity.instance?.let { d -> onMain { d.finish() } }
        ctx.startActivity(Intent(ctx, DemoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(DemoActivity.EXTRA_START_MS, line.startMs + 300).putExtra(DemoActivity.EXTRA_PAUSED, true))
        waitUntil("demo", 10_000) { DemoActivity.instance != null }
        Thread.sleep(1500)

        onMain { service.tapBubble() }
        waitUntil("painel", 90_000) { service.panelOpen && service.panel != null }
        Log.i("LegendaE2E", "frase lida: ${mainValue { service.panelState.current() }}")

        // Falsos amigos aparecem sozinhos.
        waitUntil("aviso de falso amigo", 5_000) { service.panel?.shownFalseFriends?.containsAll(listOf("actually", "pretend")) == true }

        // Inglês simples: a resposta vem limpa (sem "Simple English:", aspas e a explicação extra).
        onMain { service.onSimplify() }
        waitUntil("inglês simples", 10_000) { service.panel?.shownAi == "🟢 I wanted to tell you something." }
        screenshot("40_ingles_simples_e_falso_amigo")

        onMain { service.onGrammar() }
        waitUntil("gramática", 10_000) { service.panel?.shownAi?.startsWith("📘 Present perfect") == true }

        onMain { service.onExplain() }
        waitUntil("explicação", 10_000) { service.panel?.shownAi?.startsWith("💡 Significa") == true }
        screenshot("41_explicacao_ia")

        // ❓ Perguntar à IA: perguntas prontas com a palavra tocada, e a resposta aparece no painel.
        onMain { service.onExpand(); service.onWord("pretending") }
        onMain { service.panel!!.openAskForTest() }
        val options = mainValue { service.panel!!.askOptionsForTest() }
        Log.i("LegendaE2E", "perguntas prontas: $options")
        assertTrue("perguntas com a palavra tocada", options.any { it.contains("pretending") })
        screenshot("45_perguntar_ia_opcoes")
        onMain { service.onAsk(options.first()) }
        waitUntil("resposta da pergunta", 10_000) { service.panel?.shownAi?.startsWith("❓ Usa-se") == true }
        assertTrue("o pedido leva a pergunta", fake.prompts.last().contains(options.first()))

        // Pergunta escrita na caixinha.
        onMain { service.onAskCustom() }
        waitUntil("caixinha de pergunta", 10_000) { AskActivity.instance != null }
        onMain { AskActivity.instance!!.ask("quando usar have?") }
        waitUntil("resposta na caixinha", 10_000) { AskActivity.instance?.lastAnswer?.startsWith("Usa-se") == true }
        Thread.sleep(400)
        screenshot("46_perguntar_ia_escrita")
        onMain { AskActivity.instance?.finish() }
        Thread.sleep(500)

        // Shadowing: simula o que o reconhecimento de voz transcreveu.
        onMain { service.onShadowTranscript("actually I was just pretend to be calm") }
        waitUntil("resultado do shadowing", 5_000) { service.panel?.shownShadow?.contains("pretending") == true }
        screenshot("42_shadowing")
        onMain { service.onShadowTranscript("Actually, I was just pretending to be calm.") }
        waitUntil("shadowing perfeito", 5_000) { service.panel?.shownShadow?.contains("Perfeito") == true }

        // Fechar o painel cancela a IA em andamento.
        val before = fake.cancelled
        onMain { service.onContinue() }
        assertTrue(fake.cancelled > before)
    }

    @Test
    fun a2_praticarResumoPerguntasDiario() {
        val store = SessionStore(ctx)
        store.clear()
        DemoScript.lines.take(5).forEachIndexed { i, l -> store.add(l.text, at = System.currentTimeMillis() - (5 - i) * 4000L) }
        ctx.startActivity(Intent(ctx, PracticeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        waitUntil("tela praticar", 10_000) { PracticeActivity.instance != null }
        val p = PracticeActivity.instance!!

        onMain { p.summarize() }
        waitUntil("resumo", 10_000) { p.summaryText.contains("Words:") }
        assertTrue("o pedido deve levar as frases assistidas", fake.prompts.last().contains(DemoScript.lines[0].text))

        onMain { p.makeQuestions() }
        waitUntil("3 perguntas", 10_000) { p.questions.size == 3 }
        assertEquals("What did he keep doing?", p.questions[0])

        onMain { p.checkAnswer(0, "He keep going") }
        waitUntil("correção da resposta", 10_000) { p.answerFeedback[0]?.contains("Corrigido") == true }

        onMain { p.correctDiary("Today I watch a video") }
        waitUntil("correção do diário", 10_000) { p.diaryFeedback.contains("Corrected") }
        Thread.sleep(500)
        screenshot("43_praticar")
    }

    @Test
    fun a3_revisaoComExemploNovo() {
        val vocab = VocabStore(ctx)
        vocab.save("kept", "continuou", "I didn't think it would work, but I kept going.", "Não achei que daria certo, mas continuei.")
        // Garante que está vencida.
        vocab.find("kept")?.let { vocab.update(it.copy(nextReview = 0)) }
        ctx.startActivity(Intent(ctx, ReviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        waitUntil("tela revisão", 10_000) { ReviewActivity.instance != null }
        val r = ReviewActivity.instance!!
        onMain { r.showBack(); r.requestExample() }
        waitUntil("exemplo novo", 10_000) { r.newExample?.first == "She kept trying every day." }
        assertEquals("Ela continuou tentando todo dia.", r.newExample?.second)
        Thread.sleep(400)
        screenshot("44_revisao_exemplo_novo")
    }

    @Test
    fun a4_semModeloAvisaSemTravar() {
        Llm.testOverride = null
        if (AiExplainer.isModelReady(ctx)) return
        var error: String? = null
        onMain { Llm.get(ctx).generate("oi", {}, {}, { _, e -> error = e }) }
        waitUntil("aviso de modelo ausente", 10_000) { error == Llm.NOT_READY }
    }
}
