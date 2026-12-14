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
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import com.italo.legendatradutor.core.DemoScript
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.Similarity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.regex.Pattern

/**
 * Simula a Netflix: o demo liga FLAG_SECURE (a captura de tela sai preta).
 * O app precisa perceber e ler a legenda pela acessibilidade; pausar/voltar continuam pelo player.
 */
@RunWith(AndroidJUnit4::class)
class NetflixModeE2ETest {

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx: Context get() = inst.targetContext
    private val pkg get() = ctx.packageName

    /** UiAutomation que NÃO desliga os outros serviços de acessibilidade (o nosso precisa continuar ligado). */
    private fun ua(): UiAutomation = inst.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)

    private fun shell(cmd: String): String {
        val out = ParcelFileDescriptor.AutoCloseInputStream(ua().executeShellCommand(cmd)).bufferedReader().readText()
        Log.i("LegendaE2E", "shell: $cmd -> ${out.trim()}"); return out
    }

    private fun <T> mainValue(block: () -> T): T { var v: T? = null; inst.runOnMainSync { v = block() }; @Suppress("UNCHECKED_CAST") return v as T }

    private fun screenshot(name: String) {
        val bmp = ua().takeScreenshot() ?: return
        File(ctx.getExternalFilesDir("screens")!!.apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun dismissSystemDialogs() = LegendaE2ETest.dismissSystemDialogs()

    private fun waitUntil(what: String, timeoutMs: Long = 15_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (mainValue(cond)) return; dismissSystemDialogs(); Thread.sleep(200) }
        screenshot("FAIL_netflix_" + what.replace(Regex("[^A-Za-z0-9]+"), "_").take(40))
        throw AssertionError("Tempo esgotado esperando: $what")
    }

    @Test
    fun appProtegidoUsaAcessibilidade() {
        Configurator.getInstance().uiAutomationFlags = UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES
        LegendaE2ETest.grantEverything()
        shell("settings put secure enabled_accessibility_services $pkg/$pkg.SubtitleAccessibilityService")
        shell("settings put secure accessibility_enabled 1")
        waitUntil("serviço de acessibilidade conectar", 20_000) { SubtitleAccessibilityService.instance != null }

        Prefs(ctx).helpLevel = HelpLevel.FULL
        Prefs(ctx).autoApps = true
        Prefs(ctx).resetZone(false)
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
        val line = DemoScript.lines[2]
        ctx.startActivity(Intent(ctx, DemoActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            .putExtra(DemoActivity.EXTRA_START_MS, line.startMs + 300)
            .putExtra(DemoActivity.EXTRA_PAUSED, false)
            .putExtra(DemoActivity.EXTRA_SECURE, true))
        waitUntil("demo protegido", 10_000) { DemoActivity.instance != null }
        Thread.sleep(1000)
        val demo = DemoActivity.instance!!

        // Diagnóstico: o que a acessibilidade enxerga agora.
        SubtitleAccessibilityService.instance?.readNow()?.let { r ->
            Log.i("LegendaE2E", "acessibilidade vê: apps=${r.packages} linhas=" + r.lines.joinToString(" | ") { "${it.text}@${it.top}" }.take(2000))
        } ?: Log.i("LegendaE2E", "acessibilidade: instância nula antes do toque")
        inst.runOnMainSync { service.tapBubble() }
        waitUntil("painel abrir", 90_000) { service.panelOpen }
        screenshot("50_netflix_simulada_painel")
        assertEquals("a frase deveria vir da acessibilidade", "acessibilidade", service.lastSource)
        val expected = demo.currentSubtitle()!!
        val got = mainValue { service.panelState.current() } ?: ""
        Log.i("LegendaE2E", "netflix: esperado=$expected lido=$got")
        assertTrue("esperado “$expected”, lido “$got”", Similarity.ratio(expected, got) >= 0.9)
        assertTrue("o vídeo deveria pausar pelo player", !demo.playing)

        // Voltar 5s também funciona no app protegido (é pelo player, não pela tela).
        val before = demo.positionMs
        inst.runOnMainSync { service.onRewind() }
        waitUntil("voltar e tocar", 5_000) { demo.playing && !service.panelOpen }
        assertTrue(demo.positionMs in (before - 5600)..(before - 3800))

        inst.runOnMainSync { demo.finish() }
        shell("settings delete secure enabled_accessibility_services")
    }
}
