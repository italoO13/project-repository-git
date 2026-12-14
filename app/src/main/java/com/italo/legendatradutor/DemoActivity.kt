package com.italo.legendatradutor

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.italo.legendatradutor.core.DemoScript

/**
 * "Vídeo falso" para testar tudo sem depender do YouTube.
 * Tem um player de verdade para o Android (MediaSession): o app pausa, continua e volta 5s
 * nele do mesmo jeito que faz no YouTube. Tocar no vídeo pausa, como no YouTube.
 */
class DemoActivity : Activity() {

    companion object {
        const val EXTRA_START_MS = "start_ms"
        const val EXTRA_PAUSED = "paused"
        const val EXTRA_LANDSCAPE = "landscape"
        /** Imita a Netflix: a tela sai preta na captura (FLAG_SECURE). */
        const val EXTRA_SECURE = "secure"
        /** Ao pausar, mostra controles como o YouTube (tempo, capítulo, CC, play). Padrão: sim. */
        const val EXTRA_CONTROLS = "controls"
        @Volatile var instance: DemoActivity? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    /** Áudio silencioso: para o Android o demo "toca som" como um vídeo de verdade (testa a pausa pelo áudio). */
    private var silence: android.media.AudioTrack? = null
    private lateinit var session: MediaSession
    private lateinit var subtitle: TextView
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var video: FrameLayout
    private lateinit var controls: View
    private lateinit var timeLabel: TextView
    private var showControls = true
    @Volatile var positionMs = 0L
        private set
    @Volatile var playing = true
        private set
    /** Velocidade do vídeo falso (1 = normal). Os testes usam mais devagar porque o OCR no emulador é lento. */
    @Volatile var speed = 1f
    private val tick = object : Runnable {
        override fun run() {
            if (playing) positionMs += (100 * speed).toLong()
            render()
            handler.postDelayed(this, 100)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.getStringExtra(MediaControl.EXTRA_COMMAND)) {
                MediaControl.CMD_PAUSE -> setPlaying(false)
                MediaControl.CMD_PLAY -> setPlaying(true)
                MediaControl.CMD_REWIND -> { seek(positionMs - 5000); setPlaying(true) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra(EXTRA_SECURE, false)) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        if (intent.getBooleanExtra(EXTRA_LANDSCAPE, false)) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        positionMs = savedInstanceState?.getLong("pos") ?: intent.getLongExtra(EXTRA_START_MS, 0L)
        playing = savedInstanceState?.getBoolean("playing") ?: !intent.getBooleanExtra(EXTRA_PAUSED, false)
        buildUi()

        session = MediaSession(this, "demo").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = setPlaying(true)
                override fun onPause() = setPlaying(false)
                override fun onSeekTo(pos: Long) = seek(pos)
            })
            setMetadata(MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Vídeo de demonstração")
                .putLong(MediaMetadata.METADATA_KEY_DURATION, DemoScript.durationMs)
                .build())
            isActive = true
        }
        val filter = IntentFilter(MediaControl.ACTION_DEMO)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(receiver, filter)
        instance = this
        startSilence()
        publishState()
        handler.post(tick)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("pos", positionMs)
        outState.putBoolean("playing", playing)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        unregisterReceiver(receiver)
        session.isActive = false
        session.release()
        silence?.let { try { it.stop() } catch (_: Exception) {}; it.release() }
        silence = null
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun buildUi() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F0F0F"))
        }
        showControls = intent.getBooleanExtra(EXTRA_CONTROLS, true)
        video = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.parseColor("#3A2F4F"), Color.parseColor("#14324A")))
            setOnClickListener { userTogglePause() } // tocar no vídeo pausa, como no YouTube
        }
        val scene = label("🎬", 40f, Color.argb(120, 255, 255, 255)).apply { gravity = Gravity.CENTER }
        video.addView(scene, FrameLayout.LayoutParams(-1, -1))
        status = label("", 14f, Color.WHITE).apply {
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        video.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        subtitle = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = if (landscape) 22f else 17f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(190, 0, 0, 0))
            setPadding(dp(8), dp(3), dp(8), dp(3))
        }
        video.addView(subtitle, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(if (landscape) 28 else 14); leftMargin = dp(24); rightMargin = dp(24)
        })
        // Controles "estilo YouTube" (só aparecem pausado): tempo + capítulo logo abaixo da legenda, CC e play.
        controls = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(70, 0, 0, 0))
            val cc = TextView(this@DemoActivity).apply {
                text = "CC"; setTextColor(Color.BLACK); textSize = 14f; setBackgroundColor(Color.WHITE); setPadding(dp(6), dp(2), dp(6), dp(2))
            }
            addView(cc, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { topMargin = dp(10); rightMargin = dp(60) })
            addView(TextView(this@DemoActivity).apply { text = "▶"; textSize = 44f; setTextColor(Color.WHITE) },
                FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            val row = LinearLayout(this@DemoActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            timeLabel = TextView(this@DemoActivity).apply { setTextColor(Color.WHITE); textSize = 14f }
            row.addView(timeLabel)
            row.addView(TextView(this@DemoActivity).apply {
                text = "The year of experiments  ›"; setTextColor(Color.WHITE); textSize = 14f
                background = GradientDrawable().apply { setColor(Color.argb(150, 70, 70, 70)); cornerRadius = dp(14).toFloat() }
                setPadding(dp(10), dp(4), dp(10), dp(4))
            }, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(12) })
            addView(row, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(14); bottomMargin = dp(4) })
            visibility = View.GONE
        }
        video.addView(controls, FrameLayout.LayoutParams(-1, -1))
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        if (landscape) {
            video.addView(progress, FrameLayout.LayoutParams(-1, dp(6), Gravity.BOTTOM))
            root.addView(video, LinearLayout.LayoutParams(-1, -1))
        } else {
            val w = resources.displayMetrics.widthPixels
            root.addView(video, LinearLayout.LayoutParams(-1, w * 9 / 16))
            root.addView(progress, LinearLayout.LayoutParams(-1, dp(6)))
            root.addView(label("Vídeo de demonstração · Legenda Tradutor", 17f, Color.WHITE).apply { setPadding(dp(14), dp(14), dp(14), dp(4)) })
            root.addView(label(
                "Funciona como um vídeo do YouTube: toque no botão EN para pausar e traduzir, " +
                    "ou toque no vídeo para pausar (com “pausou, traduziu” ligado, a tradução abre sozinha).",
                13f, Color.parseColor("#AAAAAA"),
            ).apply { setPadding(dp(14), 0, dp(14), 0) })
        }
        setContentView(root)
    }

    private fun label(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
    }

    private fun dp(v: Int) = (this as Context).dp(v)

    fun currentSubtitle(): String? = DemoScript.subtitleAt(positionMs)

    /** Posição da legenda na tela (para os testes conferirem onde a legenda dupla aparece). */
    fun subtitleTopOnScreen(): Int { val xy = IntArray(2); subtitle.getLocationOnScreen(xy); return xy[1] }

    /** O que acontece quando você toca no vídeo. */
    fun userTogglePause() = setPlaying(!playing)

    private fun startSilence() {
        try {
            val rate = 8000
            val samples = ShortArray(rate) // 1 s de silêncio, em loop
            val track = android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setAudioFormat(android.media.AudioFormat.Builder()
                    .setSampleRate(rate).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, -1)
            silence = track
            if (playing) track.play()
        } catch (_: Exception) { silence = null }
    }

    fun setPlaying(value: Boolean) {
        silence?.let { t -> try { if (value) t.play() else t.pause() } catch (_: Exception) {} }
        playing = value
        publishState()
        render()
    }

    fun seek(pos: Long) {
        positionMs = pos.coerceAtLeast(0)
        publishState()
        render()
    }

    private fun publishState() {
        if (!::session.isInitialized) return
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO)
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, positionMs, if (playing) 1f else 0f, SystemClock.elapsedRealtime())
                .build()
        )
    }

    /** Base do vídeo na tela (para os testes conferirem que o cartão não cobre o vídeo). */
    fun videoBottomOnScreen(): Int { val xy = IntArray(2); video.getLocationOnScreen(xy); return xy[1] + video.height }

    private fun render() {
        if (::controls.isInitialized) {
            val show = !playing && showControls
            controls.visibility = if (show) View.VISIBLE else View.GONE
            // Como no YouTube: com os controles na tela, a legenda sobe para não ficar embaixo deles.
            (subtitle.layoutParams as FrameLayout.LayoutParams).let { lp ->
                val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val want = dp(if (show) 46 else if (landscape) 28 else 14)
                if (lp.bottomMargin != want) { lp.bottomMargin = want; subtitle.layoutParams = lp }
            }
            val t = (positionMs % DemoScript.durationMs) / 1000
            timeLabel.text = "%d:%02d / 17:42".format(t / 60, t % 60)
        }
        val text = currentSubtitle()
        subtitle.text = text ?: ""
        subtitle.visibility = if (text == null) View.INVISIBLE else View.VISIBLE
        val s = (positionMs % DemoScript.durationMs) / 1000
        status.text = (if (playing) "▶ " else "⏸ ") + "%d:%02d".format(s / 60, s % 60)
        progress.progress = ((positionMs % DemoScript.durationMs) * 1000 / DemoScript.durationMs).toInt()
    }
}
