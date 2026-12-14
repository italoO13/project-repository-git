package com.italo.legendatradutor

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.italo.legendatradutor.core.AudioReview
import com.italo.legendatradutor.core.ReviewScheduler
import com.italo.legendatradutor.core.Utterance
import java.util.Locale

/** Revisão em áudio (~3 min): ouça no fone, no trânsito ou lavando louça. */
class AudioReviewActivity : Activity() {

    companion object {
        @Volatile var instance: AudioReviewActivity? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ready = false
    var script: List<Utterance> = emptyList()
        private set
    @Volatile var index = 0
        private set
    @Volatile var playing = false
        private set
    private lateinit var now: TextView
    private lateinit var progress: TextView
    private lateinit var playButton: android.widget.Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val all = VocabStore(this).all()
        val list = ReviewScheduler.pick(all, System.currentTimeMillis(), n = 12).ifEmpty { all.sortedByDescending { it.savedAt } }
        script = AudioReview.script(list)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(40), dp(20), dp(40)); setBackgroundColor(Color.parseColor("#0E1626"))
        }
        col.addView(label("🎧 Revisão em áudio", 24f))
        col.addView(label("Pode bloquear a tela? Não: deixe aberto e ponha o fone. Leva uns 3 minutos.", 13f, Color.parseColor("#9FB3C8")))
        now = label("", 26f, Color.parseColor("#FFD166")).apply { gravity = Gravity.CENTER; setPadding(0, dp(40), 0, dp(20)) }
        col.addView(now, LinearLayout.LayoutParams(-1, -2))
        progress = label("", 13f, Color.parseColor("#9FB3C8"))
        col.addView(progress)
        playButton = smallButton("▶ Começar") { if (playing) pause() else play() }
        col.addView(playButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
        col.addView(smallButton("Pular ›") { skip() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        setContentView(col)
        render()
        tts = TextToSpeech(this) { st -> ready = st == TextToSpeech.SUCCESS; if (!ready) now.text = "O celular não tem voz instalada (Configurações > Texto para fala)." }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) { handler.post { advance() } }
            @Deprecated("API antiga") override fun onError(id: String?) { handler.post { advance() } }
        })
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        tts?.shutdown()
        super.onDestroy()
    }

    fun play() { playing = true; render(); speakCurrent() }
    fun pause() { playing = false; tts?.stop(); handler.removeCallbacksAndMessages(null); render() }
    fun skip() { tts?.stop(); handler.removeCallbacksAndMessages(null); index = (index + 1).coerceAtMost(script.size); render(); if (playing) speakCurrent() }

    private fun advance() {
        if (!playing) return
        val pause = script.getOrNull(index)?.pauseAfterMs ?: 0
        index++
        render()
        handler.postDelayed({ if (playing) speakCurrent() }, pause)
    }

    private fun speakCurrent() {
        val u = script.getOrNull(index) ?: run { playing = false; render(); return }
        val engine = tts
        if (!ready || engine == null) { handler.postDelayed({ if (playing) speakCurrent() }, 500); return }
        engine.setLanguage(if (u.lang == "en") Locale.US else Locale("pt", "BR"))
        engine.setSpeechRate(if (u.slow) 0.7f else 0.95f)
        engine.speak(u.text, TextToSpeech.QUEUE_FLUSH, null, "u$index")
    }

    private fun render() {
        val u = script.getOrNull(index)
        now.text = u?.text ?: "Fim ✓"
        progress.text = "${index.coerceAtMost(script.size)} / ${script.size}"
        playButton.text = if (playing) "⏸ Pausar" else if (index == 0) "▶ Começar" else "▶ Continuar"
    }

    private fun label(text: String, size: Float, color: Int = Color.WHITE) = (this as android.content.Context).label(text, size, color)
    private fun smallButton(text: String, onClick: (android.view.View) -> Unit) = (this as android.content.Context).smallButton(text, onClick)
    private fun dp(v: Int) = (this as android.content.Context).dp(v)
}
