package com.italo.legendatradutor

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Lê a frase em inglês devagar, com a voz do próprio celular. */
class Speaker(context: Context) {

    private var ready = false
    private var pending: String? = null
    private val tts = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            configure()
            pending?.let { speakSlow(it) }
            pending = null
        }
    }

    private fun configure() {
        tts.setLanguage(Locale.US)
        tts.setSpeechRate(0.7f)
    }

    @Volatile private var lastSpeak = 0L

    /** true enquanto fala (e logo depois): o próprio áudio do app não pode parecer "o vídeo voltou a tocar". */
    fun busy(): Boolean = (ready && tts.isSpeaking) || android.os.SystemClock.elapsedRealtime() - lastSpeak < 2000

    fun speakSlow(text: String) {
        lastSpeak = android.os.SystemClock.elapsedRealtime()
        if (!ready) { pending = text; return }
        configure()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "frase")
    }

    fun stop() { if (ready) tts.stop() }

    fun shutdown() = tts.shutdown()
}
