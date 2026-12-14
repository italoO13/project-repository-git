package com.italo.legendatradutor

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.provider.Settings
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.italo.legendatradutor.core.VolumeGesture
import android.view.accessibility.AccessibilityNodeInfo
import com.italo.legendatradutor.core.OcrLine

/**
 * Plano B para apps que bloqueiam a captura de tela (Netflix, Prime...):
 * lê o TEXTO que está na tela pela acessibilidade. Também lê as "legendas instantâneas" do sistema.
 * Só guarda a última leitura na memória; nada é salvo nem enviado.
 */
class SubtitleAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: SubtitleAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (!BuildConfig.COMPLETO) return false
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, SubtitleAccessibilityService::class.java)
            return enabled.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }

    /** [captionLines] = texto das "legendas instantâneas" do sistema (Google, HyperOS...), se estiverem ligadas. */
    data class Reading(val lines: List<OcrLine>, val packages: Set<String>, val at: Long, val captionLines: List<String> = emptyList())

    @Volatile var last: Reading? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    // ---- Atalhos (toque curto continua mudando o volume):
    //  segurar volume − = traduzir rápido (volta sozinho);  segurar volume + = entender a frase (explicação).
    private val downGesture = VolumeGesture()
    private val upGesture = VolumeGesture()
    private val handler = Handler(Looper.getMainLooper())
    private val downHold = Runnable { if (downGesture.onTick(SystemClock.uptimeMillis()) == VolumeGesture.Action.TRANSLATE) fire(false) }
    private val upHold = Runnable { if (upGesture.onTick(SystemClock.uptimeMillis()) == VolumeGesture.Action.TRANSLATE) fire(true) }

    override fun onKeyEvent(event: KeyEvent): Boolean = handleVolume(event)

    /** Público para os testes. Devolve true se o app "pegou" a tecla. */
    fun handleVolume(event: KeyEvent): Boolean {
        val isUp = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> false
            KeyEvent.KEYCODE_VOLUME_UP -> true
            else -> return false
        }
        val svc = OverlayService.instance ?: return false
        if (!Prefs(this).volumeShortcut || !svc.bubbleVisible()) return false
        val gesture = if (isUp) upGesture else downGesture
        val hold = if (isUp) upHold else downHold
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (gesture.onDown(event.eventTime, event.repeatCount) == VolumeGesture.Action.TRANSLATE) fire(isUp)
                if (event.repeatCount == 0) { handler.removeCallbacks(hold); handler.postDelayed(hold, 600) }
            }
            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(hold)
                when (gesture.onUp(event.eventTime)) {
                    VolumeGesture.Action.LOWER_VOLUME -> getSystemService(AudioManager::class.java).adjustStreamVolume(
                        AudioManager.STREAM_MUSIC, if (isUp) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    VolumeGesture.Action.TRANSLATE -> fire(isUp)
                    VolumeGesture.Action.NONE -> {}
                }
            }
        }
        return true
    }

    private fun fire(explain: Boolean) {
        val svc = OverlayService.instance ?: return
        svc.buzz()
        if (explain) svc.explainGesture() else svc.tapBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lê só quando alguém precisar (painel/memória); aqui só marca que a tela mudou.
    }

    /** Lê agora todo o texto visível, com a posição na tela. */
    fun readNow(): Reading {
        val lines = mutableListOf<OcrLine>()
        val packages = mutableSetOf<String>()
        val roots = try { windows.mapNotNull { it.root } } catch (e: Exception) { emptyList() }
        val all = roots.ifEmpty { listOfNotNull(rootInActiveWindow) }
        val captions = mutableListOf<String>()
        for (root in all) {
            val pkg = root.packageName?.toString().orEmpty()
            packages += pkg
            if (isCaptionApp(pkg)) {
                val tmp = mutableListOf<OcrLine>()
                collect(root, tmp, 0)
                captions += tmp.map { it.text }.filter { t -> t.count { it.isLetter() } >= 2 }
                continue
            }
            // As janelas do próprio app (botão, legenda dupla) são filtradas depois, pela posição.
            collect(root, lines, 0)
        }
        return Reading(lines, packages, System.currentTimeMillis(), captions.takeLast(2)).also { last = it }
    }

    /** Apps de "legenda instantânea" conhecidos (Live Caption do Google, AI Subtitles da Xiaomi...). */
    private fun isCaptionApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p == "com.google.android.as" || p.contains("aiasst") || p.contains("caption") || p.contains("subtitle")
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<OcrLine>, depth: Int, insideButton: Boolean = false) {
        if (depth > 40 || out.size > 400) return
        // Botões e menus do player nunca são a legenda. Só conta como botão o que é clicável E pequeno:
        // a área inteira do vídeo costuma ser "clicável" (mostra os controles) e a legenda fica dentro dela.
        val bounds = Rect().also { node.getBoundsInScreen(it) }
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val small = bounds.height() < screenH * 0.2
        val button = insideButton || (small && (node.isClickable || node.isCheckable)) ||
            node.className?.toString()?.let { it.endsWith("Button") } == true
        val text = node.text?.toString()?.trim().orEmpty().ifEmpty { node.contentDescription?.toString()?.trim().orEmpty() }
        if (text.isNotEmpty() && node.isVisibleToUser && !button) {
            val r = Rect()
            node.getBoundsInScreen(r)
            if (r.width() > 0 && r.height() > 0) {
                // Um nó com várias linhas vira várias "linhas" com a mesma área dividida.
                val parts = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                val h = r.height() / parts.size.coerceAtLeast(1)
                parts.forEachIndexed { i, p -> out += OcrLine(p, r.left, r.top + i * h, r.right, r.top + (i + 1) * h) }
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collect(child, out, depth + 1, button)
        }
    }
}
