package com.italo.legendatradutor

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

/**
 * Tradução inglês -> português no próprio celular (ML Kit).
 * Na primeira vez baixa o modelo (~30 MB); depois funciona sem internet.
 */
class TranslatorHelper {

    companion object {
        /** true depois que o modelo inglês→português está no celular (para o painel avisar do download). */
        @Volatile var modelReady = false
    }

    private val translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.PORTUGUESE)
            .build()
    )
    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 300
    }

    fun ensureModel(onDone: (ok: Boolean, error: String?) -> Unit) {
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .addOnSuccessListener { modelReady = true; onDone(true, null) }
            .addOnFailureListener { onDone(false, it.message) }
    }

    /** Callback roda na thread principal. Devolve null se falhar. */
    fun translate(text: String, onResult: (String?) -> Unit) {
        val key = text.trim()
        if (key.isEmpty()) { onResult(""); return }
        cache[key]?.let { onResult(it); return }
        translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
            .onSuccessTask { translator.translate(key) }
            .addOnSuccessListener { result ->
                modelReady = true
                cache[key] = result
                onResult(result)
            }
            .addOnFailureListener { onResult(null) }
    }

    fun close() = translator.close()
}
