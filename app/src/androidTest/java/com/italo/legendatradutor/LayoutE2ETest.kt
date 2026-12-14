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
import com.italo.legendatradutor.core.DemoScript
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.Similarity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/** Celular deitado (vídeo em tela cheia): o cartão fica no alto e o painel completo vira coluna lateral. */
@RunWith(AndroidJUnit4::class)
class LayoutE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext

    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }

    private fun screenshot(name: String) {
        val bmp = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot() ?: return
        File(ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; LegendaE2ETest.dismissSystemDialogs(); Thread.sleep(200) }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_layout_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    @Test
    fun deitadoCartaoNoAltoEPainelNaLateral() {
        LegendaE2ETest.grantEverything()
        val prefs = Prefs(ctx)
        prefs.helpLevel = HelpLevel.FULL
        prefs.quickCard = true
        prefs.resetZone(true)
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
        val service = OverlayService.instance!!

        DemoActivity.instance?.let { d -> inst.runOnMainSync { d.finish() } }
        Thread.sleep(500)
        ctx.startActivity(Intent(ctx, DemoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(DemoActivity.EXTRA_START_MS, DemoScript.lines[3].startMs + 200)
            .putExtra(DemoActivity.EXTRA_LANDSCAPE, true))
        // Ao girar, a tela do demo é recriada: espera a instância NOVA, já deitada e tocando.
        waitUntil("demo deitado", 20_000) {
            DemoActivity.instance?.let { d ->
                !d.isFinishing && !d.isDestroyed && d.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && d.playing
            } == true
        }
        Thread.sleep(1500)
        val demo = DemoActivity.instance!!
        waitUntil("legenda recém-aparecida", 30_000) {
            val pos = demo.positionMs % DemoScript.durationMs
            DemoScript.lines.any { pos in it.startMs until it.endMs && it.endMs - pos > 2500 }
        }
        val expected = demo.currentSubtitle()
        inst.runOnMainSync { service.tapBubble() }
        waitUntil("cartão abrir", 90_000) { service.panelOpen }
        Thread.sleep(600)
        screenshot("70_deitado_cartao")
        val got = mainValue { service.panelState.current() }
        Log.i("LegendaE2E", "deitado: esperado=$expected lido=$got")
        assertTrue("deitado leu “$got”, esperado “$expected”", got != null && Similarity.ratio(expected!!, got) >= 0.85)

        val card = mainValue { service.panelRectOnScreen() }!!
        val subTop = mainValue { demo.subtitleTopOnScreen() }
        Log.i("LegendaE2E", "deitado: cartão=$card legenda começa em $subTop")
        assertTrue("o cartão não pode cobrir a legenda (base ${card.bottom}, legenda $subTop)", card.bottom <= subTop)

        inst.runOnMainSync { service.onExpand() }
        Thread.sleep(600)
        screenshot("71_deitado_painel_lateral")
        val side = mainValue { service.panelRectOnScreen() }!!
        val w = ctx.resources.displayMetrics.widthPixels
        Log.i("LegendaE2E", "deitado: painel completo=$side largura=$w")
        assertTrue("o painel completo deve ser uma coluna à direita", side.left >= w / 2 - 10)

        inst.runOnMainSync { service.onContinue() }
        waitUntil("fechar", 10_000) { !service.panelOpen }
        inst.runOnMainSync { demo.finish() }
        Thread.sleep(1500)
    }
}
