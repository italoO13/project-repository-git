package com.italo.legendatradutor

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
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
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, SubtitleAccessibilityService::class.java)
            return enabled.split(":").any { ComponentName.unflattenFromString(it) == me }
        }
    }

    data class Reading(val lines: List<OcrLine>, val packages: Set<String>, val at: Long)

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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Lê só quando alguém precisar (painel/memória); aqui só marca que a tela mudou.
    }

    /** Lê agora todo o texto visível, com a posição na tela. */
    fun readNow(): Reading {
        val lines = mutableListOf<OcrLine>()
        val packages = mutableSetOf<String>()
        val roots = try { windows.mapNotNull { it.root } } catch (e: Exception) { emptyList() }
        val all = roots.ifEmpty { listOfNotNull(rootInActiveWindow) }
        for (root in all) {
            root.packageName?.toString()?.let { packages += it }
            // As janelas do próprio app (botão, legenda dupla) são filtradas depois, pela posição.
            collect(root, lines, 0)
        }
        return Reading(lines, packages, System.currentTimeMillis()).also { last = it }
    }

    private fun collect(node: AccessibilityNodeInfo, out: MutableList<OcrLine>, depth: Int) {
        if (depth > 40 || out.size > 400) return
        val text = node.text?.toString()?.trim().orEmpty().ifEmpty { node.contentDescription?.toString()?.trim().orEmpty() }
        if (text.isNotEmpty() && node.isVisibleToUser) {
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
            collect(child, out, depth + 1)
        }
    }
}
