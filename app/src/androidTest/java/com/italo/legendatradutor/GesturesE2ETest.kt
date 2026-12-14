package com.italo.legendatradutor

import android.app.UiAutomation
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import com.italo.legendatradutor.core.AutoResume
import com.italo.legendatradutor.core.DemoScript
import com.italo.legendatradutor.core.HelpLevel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/** Traduzir rápido (volta sozinho) e entender a frase (explicação). */
@RunWith(AndroidJUnit4::class)
class GesturesE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext
    private val fake = FakeLlm()

    @Before fun setUp() { LegendaE2ETest.grantEverything(); Llm.testOverride = fake }
    @After fun tearDown() { Llm.testOverride = null; Prefs(ctx).autoResume = false }

    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }

    private fun screenshot(name: String) {
        val bmp = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot() ?: return
        File(ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; LegendaE2ETest.dismissSystemDialogs(); Thread.sleep(150) }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_gestos_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    private fun service(): OverlayService {
        if (OverlayService.instance == null) {
            ctx.startActivity(Intent(ctx, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val device = UiDevice.getInstance(inst)
            val end = System.currentTimeMillis() + 20_000
            while (OverlayService.instance?.captureReady != true && System.currentTimeMillis() < end) {
                device.findObject(By.text(Pattern.compile("(?i)(start now|start|share screen|iniciar agora|começar agora|compartilhar tela)")))?.click()
                Thread.sleep(500)
            }
        }
        waitUntil("serviço", 5_000) { OverlayService.instance?.captureReady == true }
        return OverlayService.instance!!
    }

    private fun demoAt(lineIndex: Int): DemoActivity {
        DemoActivity.instance?.let { d -> inst.runOnMainSync { d.finish() } }
        Thread.sleep(500)
        ctx.startActivity(Intent(ctx, DemoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(DemoActivity.EXTRA_START_MS, DemoScript.lines[lineIndex].startMs + 100))
        waitUntil("demo", 10_000) { DemoActivity.instance?.playing == true }
        val demo = DemoActivity.instance!!
        inst.runOnMainSync { demo.speed = 0.3f } // frases mais longas na tela (o OCR do emulador é lento)
        Thread.sleep(1500)
        return demo
    }

    @Test
    fun traduzirRapidoVoltaSozinhoEToqueSegura() {
        val prefs = Prefs(ctx)
        prefs.autoResume = true
        prefs.autoResumeProportional = true
        prefs.helpLevel = HelpLevel.FULL
        val service = service()
        if (service.panelOpen) inst.runOnMainSync { service.closePanel(resume = false) }
        val demo = demoAt(1)

        inst.runOnMainSync { service.tapBubble() }
        waitUntil("cartão abrir", 90_000) { service.panelOpen }
        assertTrue("o vídeo deveria pausar", !demo.playing)
        assertTrue("deveria estar contando para voltar", mainValue { service.autoResumePending() })
        screenshot("90_traduzir_rapido_contagem")
        val delay = AutoResume.delayMs(mainValue { service.panelState.current() }, true)
        Log.i("LegendaE2E", "volta automática em ${delay}ms")
        waitUntil("voltar a tocar sozinho", delay + 4000) { !service.panelOpen && demo.playing }

        // Tocar no cartão (qualquer ação) para a contagem: o cartão fica.
        Thread.sleep(1500)
        inst.runOnMainSync { service.tapBubble() }
        waitUntil("cartão abrir (2)", 90_000) { service.panelOpen }
        inst.runOnMainSync { service.onPanelTouched() }
        assertTrue(!mainValue { service.autoResumePending() })
        Thread.sleep(AutoResume.MAX_MS + 1500)
        assertTrue("o cartão deveria continuar aberto depois de tocar nele", service.panelOpen)
        inst.runOnMainSync { service.onContinue() }
        waitUntil("fechar", 10_000) { !service.panelOpen }
        inst.runOnMainSync { demo.finish() }
    }

    @Test
    fun entenderAFraseAbreExplicacao() {
        val prefs = Prefs(ctx)
        prefs.autoResume = true
        val service = service()
        if (service.panelOpen) inst.runOnMainSync { service.closePanel(resume = false) }
        val demo = demoAt(8)
        inst.runOnMainSync { service.buzz(); service.explainGesture() } // = toque longo no EN / segurar volume +
        waitUntil("explicação abrir", 90_000) { service.panelOpen }
        assertTrue("entender a frase abre o painel completo", service.panelExpanded)
        assertTrue("explicação não volta sozinha", !mainValue { service.autoResumePending() })
        waitUntil("explicação da IA", 15_000) { service.panel?.shownAi?.startsWith("💡 Present perfect") == true }
        assertTrue("o pedido é o de entender a frase", fake.prompts.last().contains("gramática principal"))
        Thread.sleep(400)
        screenshot("91_entender_a_frase")
        inst.runOnMainSync { service.onContinue() }
        waitUntil("fechar", 10_000) { !service.panelOpen && demo.playing }
        inst.runOnMainSync { demo.finish() }
    }
}
