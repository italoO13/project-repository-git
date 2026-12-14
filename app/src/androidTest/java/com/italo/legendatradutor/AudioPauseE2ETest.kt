package com.italo.legendatradutor

import android.app.UiAutomation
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Como na versão leve (sem acesso ao player): "pausou, traduziu" tem que funcionar
 * só percebendo que o áudio parou.
 */
@RunWith(AndroidJUnit4::class)
class AudioPauseE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext
    private val pkg get() = ctx.packageName

    private fun ua() = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
    private fun shell(cmd: String) = ParcelFileDescriptor.AutoCloseInputStream(ua().executeShellCommand(cmd)).bufferedReader().readText()
    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }

    private fun screenshot(name: String) {
        val bmp = ua().takeScreenshot() ?: return
        File(ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; LegendaE2ETest.dismissSystemDialogs(); Thread.sleep(200) }
        if (mainValue(cond)) return  // última conferida: a busca de diálogos pode ter gasto o tempo
        screenshot("FAIL_audio_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    @Test
    fun pausouTraduziuPeloAudio() {
        LegendaE2ETest.grantEverything()
        shell("cmd notification disallow_listener $pkg/$pkg.MediaListenerService")
        try {
            waitUntil("sem acesso ao player", 10_000) { !MediaControl.hasSessionAccess(ctx) }
            val prefs = Prefs(ctx)
            prefs.autoOpenOnPause = true
            prefs.helpLevel = HelpLevel.FULL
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
            if (service.panelOpen) inst.runOnMainSync { service.closePanel(resume = false) }

            DemoActivity.instance?.let { d -> inst.runOnMainSync { d.finish() } }
            Thread.sleep(500)
            ctx.startActivity(Intent(ctx, DemoActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(DemoActivity.EXTRA_START_MS, DemoScript.lines[6].startMs + 100))
            waitUntil("demo tocando com som", 15_000) {
                DemoActivity.instance?.playing == true && ctx.getSystemService(android.media.AudioManager::class.java).isMusicActive
            }
            val demo = DemoActivity.instance!!
            Thread.sleep(1200)
            assertFalse(service.panelOpen)
            inst.runOnMainSync { demo.userTogglePause() } // você pausa no player
            val pausedOn = demo.currentSubtitle()
            waitUntil("tradução abrir sozinha (pela pausa do áudio)", 90_000) { service.panelOpen }
            screenshot("80_pausou_traduziu_pelo_audio")
            val got = mainValue { service.panelState.current() }
            Log.i("LegendaE2E", "áudio: pausou em '$pausedOn', leu '$got' (fonte ${service.lastSource})")
            assertTrue("leu “$got”, esperado “$pausedOn”", pausedOn != null && got != null && Similarity.ratio(pausedOn, got) >= 0.85)

            // 🔊 Lento não pode fechar o painel (é o próprio app falando).
            inst.runOnMainSync { service.onSpeak() }
            Thread.sleep(2500)
            assertTrue("o painel deveria continuar aberto", service.panelOpen)

            inst.runOnMainSync { service.onContinue() }
            waitUntil("voltar a tocar", 10_000) { demo.playing && !service.panelOpen }
            inst.runOnMainSync { demo.finish() }
        } finally {
            shell("cmd notification allow_listener $pkg/$pkg.MediaListenerService")
        }
    }
}
