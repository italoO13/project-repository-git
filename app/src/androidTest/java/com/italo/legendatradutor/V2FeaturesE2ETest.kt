package com.italo.legendatradutor

import android.app.NotificationManager
import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Segunda versão: selecionar texto → traduzir, widget, revisão em áudio, sequência. */
@RunWith(AndroidJUnit4::class)
class V2FeaturesE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext

    @Before fun setUp() { Llm.testOverride = FakeLlm(); LegendaE2ETest.grantEverything() }
    @After fun tearDown() { Llm.testOverride = null }

    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }

    private fun screenshot(name: String) {
        val bmp = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot() ?: return
        File(ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; LegendaE2ETest.dismissSystemDialogs(); Thread.sleep(200) }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_v2_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    @Test
    fun selecionarTextoTraduzirESalvar() {
        File(ctx.filesDir, "vocabulario.tsv").delete()
        ctx.startActivity(Intent(ctx, TranslateTextActivity::class.java)
            .setAction(Intent.ACTION_PROCESS_TEXT)
            .putExtra(Intent.EXTRA_PROCESS_TEXT, "I've been meaning to tell you something.")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitUntil("tela de tradução", 10_000) { TranslateTextActivity.instance != null }
        val a = TranslateTextActivity.instance!!
        waitUntil("tradução", 240_000) { a.panel.shownTranslation?.let { !it.startsWith("Não consegui") } == true || a.panel.shownHints.let { it.isNotEmpty() && !it.contains("…") } }
        inst.runOnMainSync { a.onWord("meaning") }
        waitUntil("significado", 60_000) { a.panel.shownWordMeaning?.let { it.startsWith("meaning:") && !it.endsWith("…") } == true }
        inst.runOnMainSync { a.onSaveWord() }
        waitUntil("salvar", 30_000) { VocabStore(ctx).find("meaning") != null }
        inst.runOnMainSync { a.onSimplify() }
        waitUntil("IA inglês simples", 10_000) { a.panel.shownAi == "🟢 I wanted to tell you something." }
        Thread.sleep(500)
        screenshot("60_selecionar_texto_traduzir")
        inst.runOnMainSync { a.onContinue() }
        waitUntil("fechar", 5_000) { TranslateTextActivity.instance == null }
    }

    @Test
    fun widgetMostraPalavraSalva() {
        VocabStore(ctx).save("struggle", "lutar, ter dificuldade", "He was struggling, but he never complained.", "")
        val (word, meaning, _) = WordWidget.content(ctx)
        Log.i("LegendaE2E", "widget: $word = $meaning")
        assertTrue(VocabStore(ctx).find(word) != null)
        WordWidget.views(ctx) // não pode quebrar
        WordWidget.refresh(ctx)
    }

    @Test
    fun revisaoPorVideo() {
        VocabStore(ctx).save("figure", "descobrir", "She figured out the answer.", "", source = "Série Teste · S01E01")
        VocabStore(ctx).save("exhausted", "exausto", "We're exhausted.", "", source = "Série Teste · S01E01")
        ctx.startActivity(Intent(ctx, ReviewActivity::class.java).putExtra(ReviewActivity.EXTRA_SOURCE, "Série Teste · S01E01")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        waitUntil("revisão do vídeo", 10_000) { ReviewActivity.instance != null }
        assertEquals(2, mainValue { ReviewActivity.instance!!.remaining() })
        screenshot("62_revisao_por_video")
        inst.runOnMainSync { ReviewActivity.instance?.finish() }
        ctx.startActivity(Intent(ctx, VocabActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Thread.sleep(1500)
        screenshot("63_vocabulario_por_video")
        ReviewNotifier.episodeDone(ctx, "Série Teste · S01E01", 2)
        Thread.sleep(500)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertTrue("aviso de revisar o episódio", nm.activeNotifications.any { it.id == ReviewNotifier.EPISODE_ID })
    }

    @Test
    fun revisaoEmAudioAvanca() {
        VocabStore(ctx).save("kept", "continuou", "I didn't think it would work, but I kept going.", "")
        ctx.startActivity(Intent(ctx, AudioReviewActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        waitUntil("tela de áudio", 10_000) { AudioReviewActivity.instance != null }
        val a = AudioReviewActivity.instance!!
        assertTrue("roteiro deveria ter falas", a.script.size >= 4)
        inst.runOnMainSync { a.play() }
        Thread.sleep(1500)
        screenshot("61_revisao_audio")
        // Sem voz instalada no emulador, o "Pular" ainda tem que avançar.
        inst.runOnMainSync { a.skip() }
        waitUntil("avançar", 30_000) { a.index >= 1 }
        inst.runOnMainSync { a.pause(); a.finish() }
    }

    @Test
    fun lembreteDaSequencia() {
        val prefs = Prefs(ctx)
        Log.i("LegendaE2E", "sequência=${prefs.streak()} hoje=${prefs.week().minutesToday}")
        ReviewNotifier.remindStreak(ctx)
        Thread.sleep(500)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (prefs.week().minutesToday < 5) {
            assertTrue("lembrete da sequência", nm.activeNotifications.any { it.id == ReviewNotifier.STREAK_ID })
        }
        assertEquals(true, prefs.streak() >= 0)
    }
}
