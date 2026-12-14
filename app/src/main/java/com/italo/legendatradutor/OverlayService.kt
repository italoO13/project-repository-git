package com.italo.legendatradutor

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import com.italo.legendatradutor.core.AiPrompts
import com.italo.legendatradutor.core.AppMatcher
import com.italo.legendatradutor.core.AutoResume
import com.italo.legendatradutor.core.AudioActivityTracker
import com.italo.legendatradutor.core.FrameCheck
import com.italo.legendatradutor.core.SubtitleSelector
import com.italo.legendatradutor.core.TextCleaner
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.HintPick
import com.italo.legendatradutor.core.LearnerLevel
import com.italo.legendatradutor.core.Idioms
import com.italo.legendatradutor.core.ReplayCalc
import com.italo.legendatradutor.core.IntRect
import com.italo.legendatradutor.core.OverlayMath
import com.italo.legendatradutor.core.PanelState
import com.italo.legendatradutor.core.PauseDetector
import com.italo.legendatradutor.core.SubtitleHistory
import com.italo.legendatradutor.core.WordDiff
import com.italo.legendatradutor.core.WordInsights

/**
 * O coração do app: botão flutuante, leitura da legenda, painel de tradução,
 * legenda dupla (modo cansado), "pausou, traduziu" e contagem de tempo em inglês.
 */
class OverlayService : Service(), PanelView.Actions {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"
        const val ACTION_STOP = "com.italo.legendatradutor.STOP"
        const val ACTION_TOGGLE_TIRED = "com.italo.legendatradutor.TOGGLE_TIRED"
        /** "Player" genérico quando a pausa foi percebida pelo áudio. */
        const val AUDIO_PLAYER = "audio"
        private const val CHANNEL = "botao"
        private const val NOTIFICATION_ID = 7

        /** Para testes e para a tela inicial saber se está ligado. */
        @Volatile var instance: OverlayService? = null
            private set

        fun start(context: Context, resultCode: Int, data: Intent) {
            val i = Intent(context, OverlayService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, OverlayService::class.java).setAction(ACTION_STOP))
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var vocab: VocabStore
    private lateinit var translator: TranslatorHelper
    private lateinit var ocr: OcrEngine
    private val llm: LlmClient get() = Llm.get(this)
    private lateinit var listener: Listener
    private lateinit var sessionStore: SessionStore
    private val wordStats by lazy { WordStatsStore.get(this) }
    /** Posição do player quando cada frase apareceu (para "⟲ Frase" voltar ao começo dela). */
    private val sentenceStartPos = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > 40
    }
    /** Vídeo/série atual (título do player ou nome do app), para agrupar o vocabulário. */
    private var currentSource = ""
    private var lastLiveWords: List<String> = emptyList()
    private lateinit var speaker: Speaker
    private var capture: ScreenCapture? = null
    private var watcher: MediaWatcher? = null

    private val history = SubtitleHistory(10)
    private val pauseDetector = PauseDetector()
    val panelState by lazy { PanelState(prefs.helpLevel) }

    private var bubble: TextView? = null
    private lateinit var bubbleParams: WindowManager.LayoutParams
    var panel: PanelView? = null
        private set
    private var dual: TextView? = null
    private lateinit var dualParams: WindowManager.LayoutParams
    private var badge: TextView? = null

    var panelOpen = false

        private set
    private var opening = false
    private var wasPlaying = false
    private var memoryInFlight = false
    private var memoryStartedAt = 0L
    private var memoryGeneration = 0
    private var bubbleShownByApp = true
    private var lastScreenBlocks: List<String> = emptyList()
    private var emptyDualTicks = 0
    private var savedCache: Set<String>? = null
    /** Quando a memória contínua leu uma legenda pela última vez (para o "pausou, traduziu"). */
    private var lastMemoryAt = 0L
    /** Painel completo (true) ou cartão rápido (false). */
    var panelExpanded = false
        private set
    private var panelParams: WindowManager.LayoutParams? = null
    private var preAccessibility: String? = null

    /** Como o painel foi aberto: tradução rápida (volta sozinho) ou "entender a frase" (explicação). */
    enum class OpenMode { QUICK, EXPLAIN }
    private var openMode = OpenMode.QUICK
    private var openedByGesture = false
    private val autoResumeRunnable = Runnable { if (panelOpen) closePanel(resume = true) }

    /** Para testes: o último resultado lido quando o painel abriu. */
    @Volatile var lastPanelReadNow = false
        private set
    /** De onde veio a última frase do painel: "tela" (OCR) ou "acessibilidade". Para testes e diagnóstico. */
    @Volatile var lastSource = ""
        private set
    @Volatile var captureReady = false
        private set
    // ------------------------------------------------------------------ ciclo de vida

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WindowManager::class.java)
        prefs = Prefs(this)
        vocab = VocabStore(this)
        translator = TranslatorHelper()
        ocr = OcrEngine()
        listener = Listener(this)
        sessionStore = SessionStore(this)
        speaker = Speaker(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_TOGGLE_TIRED -> {
                setLevel(if (prefs.helpLevel == HelpLevel.TIRED) HelpLevel.HINTS_FIRST else HelpLevel.TIRED)
                return START_NOT_STICKY
            }
        }
        // Android 14+: precisa estar em primeiro plano ANTES de pegar a captura de tela.
        startInForeground()
        if (capture == null) {
            val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
            val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
            else @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_DATA)
            if (data == null) { stopSelf(); return START_NOT_STICKY }
            val projection = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
            if (projection == null) { stopSelf(); return START_NOT_STICKY }
            capture = ScreenCapture(this, projection) { main.post { stopSelf() } }.also { it.start() }
            captureReady = true
            instance = this
            showBubble()
            translator.ensureModel { _, _ -> }
            watcher = MediaWatcher(this, main) { state, player -> onPlayerState(state, player) }
            watcherActive = watcher?.start() == true
            // Sem acesso ao player (versão leve): percebe a pausa pelo áudio parando.
            main.post(audioTick)
            main.post(memoryTick)
            main.postDelayed(statsTick, 15_000)
            main.post(foregroundTick)
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        capture?.onDisplayChanged()
        bubble?.let { b ->
            val m = resources.displayMetrics
            bubbleParams.x = OverlayMath.snapX(bubbleParams.x, b.width.coerceAtLeast(dp(52)), m.widthPixels, dp(4))
            bubbleParams.y = bubbleParams.y.coerceIn(0, (m.heightPixels - dp(60)).coerceAtLeast(0))
            safeUpdate(b, bubbleParams)
        }
        hideDual()
        panel?.let { placePanel(it) }
    }

    override fun onDestroy() {
        instance = null
        captureReady = false
        main.removeCallbacksAndMessages(null)
        watcher?.stop()
        listOf(bubble, panel, dual, badge).forEach { v -> v?.let { safeRemove(it) } }
        bubble = null; panel = null; dual = null; badge = null
        capture?.stop(); capture = null
        wordStats.flush()
        ocr.close(); translator.close(); listener.stop(); speaker.shutdown()
        Llm.release()
        super.onDestroy()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Botão de tradução", NotificationManager.IMPORTANCE_LOW))
    }

    private fun startInForeground() {
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val tiredIntent = PendingIntent.getService(this, 2, Intent(this, OverlayService::class.java).setAction(ACTION_TOGGLE_TIRED), PendingIntent.FLAG_IMMUTABLE)
        val openApp = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val tired = prefs.helpLevel == HelpLevel.TIRED
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Legenda Tradutor ligado")
            .setContentText(if (tired) "Modo cansado: legenda dupla ligada" else "Toque no botão EN para traduzir")
            .setContentIntent(openApp)
            .addAction(Notification.Action.Builder(null, if (tired) "Desligar modo cansado" else "Modo cansado", tiredIntent).build())
            .addAction(Notification.Action.Builder(null, "Parar", stopIntent).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTIFICATION_ID, n)
    }

    // ------------------------------------------------------------------ botão flutuante

    private fun overlayType() = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        val size = dp(52)
        val m = resources.displayMetrics
        bubbleParams = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (prefs.bubbleX >= 0) prefs.bubbleX.coerceAtMost(m.widthPixels - size) else m.widthPixels - size - dp(4)
            y = if (prefs.bubbleY >= 0) prefs.bubbleY.coerceAtMost(m.heightPixels - size) else m.heightPixels / 3
        }
        val b = TextView(this).apply {
            text = "EN"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            elevation = dp(6).toFloat()
        }
        setBubbleStyle(b, BubbleStyle.IDLE)
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false; var longPressed = false
        val longPress = Runnable { if (!dragging) { longPressed = true; buzz(); explainGesture() } }
        b.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = bubbleParams.x; startY = bubbleParams.y; dragging = false; longPressed = false
                    v.alpha = 1f
                    main.postDelayed(longPress, 550) // toque longo = entender a frase
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && (dx * dx + dy * dy) > dp(10) * dp(10)) { dragging = true; main.removeCallbacks(longPress) }
                    if (dragging) {
                        bubbleParams.x = (startX + dx).toInt(); bubbleParams.y = (startY + dy).toInt()
                        safeUpdate(v, bubbleParams)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(longPress)
                    if (longPressed) {
                        // já abriu "entender a frase"
                    } else if (dragging) {
                        bubbleParams.x = OverlayMath.snapX(bubbleParams.x, v.width, resources.displayMetrics.widthPixels, dp(4))
                        safeUpdate(v, bubbleParams)
                        prefs.bubbleX = bubbleParams.x; prefs.bubbleY = bubbleParams.y
                    } else {
                        tapBubble()
                    }
                    scheduleDim()
                }
            }
            true
        }
        bubble = b
        wm.addView(b, bubbleParams)
        scheduleDim()
    }

    private enum class BubbleStyle { IDLE, LOADING, OPEN }

    private fun setBubbleStyle(b: TextView, style: BubbleStyle) {
        val color = when (style) {
            BubbleStyle.IDLE -> if (prefs.helpLevel == HelpLevel.TIRED) "#7B5CC4" else "#2F6FED"
            BubbleStyle.LOADING -> "#F08C00"
            BubbleStyle.OPEN -> "#2E7D32"
        }
        b.background = android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(Color.parseColor(color))
            setStroke(dp(2), Color.argb(160, 255, 255, 255))
        }
        b.text = when (style) { BubbleStyle.IDLE -> "EN"; BubbleStyle.LOADING -> "…"; BubbleStyle.OPEN -> "▶" }
    }

    private val dimRunnable = Runnable { if (!panelOpen && prefs.discreetBubble) bubble?.animate()?.alpha(0.45f)?.setDuration(400)?.start() }

    private fun scheduleDim() {
        main.removeCallbacks(dimRunnable)
        main.postDelayed(dimRunnable, 3000)
    }

    private fun setBubbleVisible(visible: Boolean) {
        bubbleShownByApp = visible
        bubble?.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) { hideDual(); if (panelOpen) closePanel(resume = false) }
    }

    /** Toque no botão = traduzir rápido (também usado pelos testes e pelo volume −). */
    fun tapBubble() {
        if (panelOpen) closePanel(resume = true) else openPanel(userPausedItself = false, mode = OpenMode.QUICK)
    }

    /** Toque longo no botão / volume + segurado = entender a frase (explicação, sem volta automática). */
    fun explainGesture() {
        if (panelOpen) closePanel(resume = true) else openPanel(userPausedItself = false, mode = OpenMode.EXPLAIN)
    }

    /** Vibração curta: você sabe que o atalho funcionou sem olhar. */
    fun buzz() {
        try {
            val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(android.os.VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(android.os.Vibrator::class.java)
            v?.vibrate(android.os.VibrationEffect.createOneShot(30, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }

    private fun cancelAutoResume() {
        main.removeCallbacks(autoResumeRunnable)
        panel?.stopCountdown()
    }

    override fun onPanelTouched() = cancelAutoResume()

    /** Para testes: a volta automática está contando? */
    fun autoResumePending() = panel?.countingDown == true

    // ------------------------------------------------------------------ painel

    private fun openPanel(userPausedItself: Boolean, mode: OpenMode = OpenMode.QUICK) {
        if (panelOpen || opening) return
        opening = true
        openMode = mode
        openedByGesture = !userPausedItself
        bubble?.alpha = 1f
        bubble?.let { setBubbleStyle(it, BubbleStyle.LOADING) }
        // Lê o quadro de ANTES da pausa: depois de pausar, o YouTube mostra os controles
        // (tempo, capítulo, botões) por cima e atrapalha a leitura.
        val frame = capture?.snapshot()
        // Na Netflix (captura preta) a leitura é pela acessibilidade: também antes de pausar.
        preAccessibility = if (SubtitleAccessibilityService.instance != null) readByAccessibility() else null
        val memoryFresh = SystemClock.elapsedRealtime() - lastMemoryAt < 4000 && history.latest() != null
        if (userPausedItself) {
            wasPlaying = true // você pausou no player: o "Continuar" volta a tocar
        } else {
            pauseDetector.markOwnPause(SystemClock.elapsedRealtime())
            wasPlaying = MediaControl.pause(this)
        }
        prefs.addStats(opens = 1)
        hideDual()
        // Você pausou no player: os controles já estão na tela, então vale mais a última legenda lida tocando.
        readForPanel(frame, preferMemory = userPausedItself && memoryFresh)
    }

    private fun readForPanel(frame: Bitmap?, preferMemory: Boolean, retried: Boolean = false) {
        // Imagem reduzida (lado maior ≤ 1600 px): o OCR fica bem mais rápido e continua lendo bem a legenda.
        val bmp = frame?.let { full ->
            val scale = 1600f / maxOf(full.width, full.height)
            if (scale >= 1f) full
            else Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true).also { full.recycle() }
        }
        val ownScale = bmp?.let { it.width.toFloat() / screenSize().first.coerceAtLeast(1) } ?: 1f
        if (bmp == null) {
            val acc = preAccessibility ?: readByAccessibility()
            if (acc != null) { history.add(acc); lastSource = "acessibilidade"; showPanel(true, null) }
            else showPanel(readNow = false, note = "Não consegui capturar a tela")
            return
        }
        val landscape = bmp.width > bmp.height
        val zone = prefs.zone(landscape, bmp.width, bmp.height)
        val black = isBlack(bmp)
        ocr.read(bmp) { reading ->
            val own = ownWindowRects(ownScale)
            val result = reading?.let { OcrEngine.subtitle(it, zone, own, bmp) }
            lastScreenBlocks = reading?.let { OcrEngine.screenBlocks(it, own) } ?: emptyList()
            var sentence = result?.sentence.orEmpty()
            lastSource = "tela"
            if (preferMemory) { sentence = history.latest().orEmpty(); lastSource = "memória" }
            // Plano B: app protegido (tela preta) ou OCR não achou nada → tenta pela acessibilidade.
            if (sentence.isEmpty()) {
                (preAccessibility ?: readByAccessibility())?.let { sentence = it; lastSource = "acessibilidade" }
            }
            android.util.Log.i("Legenda", "painel: fonte=$lastSource frase='$sentence' tentativa=${if (retried) 2 else 1} quadro=${bmp.width}x${bmp.height} linhas=" +
                (reading?.lines?.joinToString(" | ") { "${it.text}@${it.top}" } ?: "(OCR falhou)").take(1200))
            // Nada no quadro de antes da pausa: tenta de novo com um quadro novo (já pausado).
            if (sentence.isEmpty() && !retried && capture != null) {
                main.postDelayed({ readForPanel(capture?.snapshot(), preferMemory = false, retried = true) }, 350)
                return@read
            }
            // Ainda nada (ex.: só os menus do player na tela): usa a última frase lida enquanto tocava,
            // avisando que a legenda já tinha sumido.
            var fromMemoryFallback = false
            if (sentence.isEmpty() && SystemClock.elapsedRealtime() - lastMemoryAt < 20_000) {
                history.latest()?.let { sentence = it; lastSource = "memória"; fromMemoryFallback = true }
            }
            val readNow = sentence.isNotEmpty() && !fromMemoryFallback
            if (readNow && history.add(sentence)) { prefs.addStats(sentences = 1); sessionStore.add(sentence) }
            if (reading != null) Diagnostics.save(this, bmp, zone, reading.lines, result?.selected.orEmpty(),
                sentence + if (lastSource == "acessibilidade") "  (lida pela acessibilidade)" else "")
            val note = when {
                readNow -> null
                black && !BuildConfig.COMPLETO ->
                    "Este app bloqueia a captura (DRM). Para ele, instale a versão completa."
                black && !SubtitleAccessibilityService.isEnabled(this) ->
                    "Este app bloqueia a captura (DRM). Ative “Ler por acessibilidade” na tela inicial."
                black -> "App protegido: a acessibilidade também não achou a legenda. Tente as legendas instantâneas do celular."
                reading == null -> "O OCR falhou"
                else -> null
            }
            showPanel(readNow, note)
        }
    }

    /** Lê a legenda pelo texto da tela (acessibilidade). Null se o serviço estiver desligado ou não achar. */
    private fun readByAccessibility(): String? {
        val svc = SubtitleAccessibilityService.instance
        if (svc == null) { android.util.Log.i("Legenda", "acessibilidade: serviço desligado"); return null }
        val (w, h) = screenSize()
        val reading = svc.readNow()
        android.util.Log.i("Legenda", "acessibilidade: apps=${reading.packages} linhas=" +
            reading.lines.joinToString(" | ") { "${it.text}@${it.top}" }.take(1500) + " legendas=${reading.captionLines}")
        val lines = OverlayMath.excludeOwnWindows(reading.lines, ownWindowRects(1f))
        val selected = SubtitleSelector.select(lines, w, h, prefs.zone(w > h, w, h))
        val fromSubtitle = TextCleaner.clean(selected.map { it.text })
        // Plano C: legenda instantânea do sistema (transcrição do áudio), onde quer que a caixa esteja.
        val result = fromSubtitle.ifEmpty { TextCleaner.clean(reading.captionLines) }.ifEmpty { null }
        if (opening) Diagnostics.saveAccessibility(this, reading.packages, lines, reading.captionLines, result)
        return result
    }

    @Suppress("DEPRECATION")
    private fun screenSize(): Pair<Int, Int> {
        val dm = android.util.DisplayMetrics()
        getSystemService(android.hardware.display.DisplayManager::class.java).getDisplay(android.view.Display.DEFAULT_DISPLAY).getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    private fun isBlack(bmp: Bitmap): Boolean {
        val n = 40
        val sample = IntArray(n * n) { i -> bmp.getPixel((i % n) * (bmp.width - 1) / (n - 1), (i / n) * (bmp.height - 1) / (n - 1)) }
        return FrameCheck.isMostlyBlack(sample)
    }

    private fun showPanel(readNow: Boolean, note: String?) {
        opening = false
        panelOpen = true
        lastPanelReadNow = readNow
        savedCache = null
        panelState.level = prefs.helpLevel
        panelState.open(history.recent(), readNow)
        // Letra de música (Spotify...): a tela inteira é letra, então abre direto em "texto da tela".
        val fg = if (ForegroundApp.hasAccess(this)) ForegroundApp.current(this) else null
        if (AppMatcher.isMusic(fg) && lastScreenBlocks.isNotEmpty()) panelState.showScreenText(lastScreenBlocks)
        panelExpanded = !prefs.quickCard || openMode == OpenMode.EXPLAIN
        val view = panel ?: PanelView(this, this).also { p ->
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            wm.addView(p, params)
            panel = p
            panelParams = params
        }
        placePanel(view)
        view.render(panelState, note)
        val sentence = panelState.current()
        if (openMode == OpenMode.EXPLAIN && sentence != null) {
            // "Entender a frase": tradução + explicação (IA) já abertas.
            panelState.reveal(); view.render(panelState, note)
            if (llm.isReady()) runAi("💡", AiPrompts.understand(sentence))
            else view.setAi("💡 Sem a IA no celular: veja a tradução, as expressões e os falsos amigos acima. " +
                "Baixe a IA na tela inicial para a explicação de gramática.", append = false)
        } else if (openedByGesture && prefs.autoResume && sentence != null) {
            // "Traduzir rápido": volta a tocar sozinho (tempo proporcional à frase), a não ser que você toque no cartão.
            val delay = AutoResume.delayMs(sentence, prefs.autoResumeProportional, prefs.autoResumeSeconds)
            view.startCountdown(delay)
            main.postDelayed(autoResumeRunnable, delay)
        }
        bubble?.let { setBubbleStyle(it, BubbleStyle.OPEN) }
    }

    /**
     * Posiciona o cartão/painel sem cobrir o vídeo:
     * - em pé: logo abaixo do vídeo (o vídeo do YouTube fica no alto);
     * - deitado, cartão rápido: no alto da tela, estreito (a legenda fica embaixo);
     * - deitado, painel completo: coluna na lateral direita.
     */
    private fun placePanel(view: PanelView) {
        val params = panelParams ?: return
        val (w, h) = screenSize()
        val landscape = w > h
        view.compact = !panelExpanded
        if (!landscape) {
            // O vídeo do YouTube em pé fica logo abaixo da barra de status, com altura = largura × 9/16.
            val videoBottom = maxOf((prefs.zone(false, w, h).end * h).toInt(), statusBarHeight() + w * 9 / 16 + dp(4))
            params.gravity = Gravity.TOP or Gravity.START
            params.x = 0
            params.y = videoBottom + dp(4)
            params.width = WindowManager.LayoutParams.MATCH_PARENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            view.maxHeightPx = h - params.y - dp(48)
            view.setPadding(dp(6), 0, dp(6), 0)
        } else if (!panelExpanded) {
            params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            params.x = 0
            params.y = dp(6)
            params.width = (w * 0.62f).toInt()
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            view.maxHeightPx = (h * 0.42f).toInt()
            view.setPadding(0, 0, 0, 0)
        } else {
            params.gravity = Gravity.TOP or Gravity.END
            params.x = 0
            params.y = 0
            params.width = (w * 0.46f).toInt()
            params.height = WindowManager.LayoutParams.MATCH_PARENT
            view.maxHeightPx = h
            view.setPadding(0, 0, 0, 0)
        }
        safeUpdate(view, params)
    }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(28)
    }

    /** Posição do cartão/painel na tela (para testes): esquerda, topo, direita, base. */
    fun panelRectOnScreen(): IntRect? = panel?.let { v ->
        val xy = IntArray(2); v.getLocationOnScreen(xy); IntRect(xy[0], xy[1], xy[0] + v.width, xy[1] + v.height)
    }

    override fun onAsk(question: String) {
        val sentence = panelState.current() ?: return
        runAi("❓", AiPrompts.ask(sentence, panelState.selectedWord, question))
    }

    override fun onAskCustom() {
        val sentence = panelState.current() ?: return
        AskActivity.open(this, sentence, panelState.selectedWord)
    }

    override fun onExpand() {
        panelExpanded = true
        panel?.let { placePanel(it); it.render(panelState) }
    }

    fun closePanel(resume: Boolean) {
        main.removeCallbacks(autoResumeRunnable)
        llm.cancel()
        listener.stop()
        speaker.stop()
        panel?.let { safeRemove(it) }
        panel = null
        panelParams = null
        panelOpen = false
        opening = false
        bubble?.let { setBubbleStyle(it, BubbleStyle.IDLE) }
        scheduleDim()
        if (resume) {
            pauseDetector.markOwnPause(SystemClock.elapsedRealtime())
            MediaControl.resume(this, wasPlaying)
        }
        wasPlaying = false
    }

    /** Redesenha depois de uma ação sua no painel (o que também para a volta automática). */
    private fun rerender() { cancelAutoResume(); panel?.render(panelState) }

    // ---- PanelView.Actions
    override fun translate(text: String, onResult: (String?) -> Unit) = translator.translate(text, onResult)

    override fun savedWords(): Set<String> = savedCache ?: vocab.savedWords().also { savedCache = it }

    override fun hints(sentence: String): HintPick = wordStats.hints(sentence)

    override fun learnerLevel(): LearnerLevel = prefs.learnerLevel

    override fun onCycleLearnerLevel() = setLearnerLevel(prefs.learnerLevel.next())

    fun setLearnerLevel(level: LearnerLevel) {
        prefs.learnerLevel = level
        // A dica que está na tela era do nível antigo.
        if (prefs.helpLevel == HelpLevel.LIVE_HINTS) { hideDual(); lastLiveWords = emptyList() }
        rerender()
        toast("Seu inglês: ${level.label} (até ${level.maxHints} dicas por frase)")
    }

    override fun onKnowWord() {
        val w = panelState.selectedWord ?: return
        wordStats.markKnown(w)
        wordStats.flush()
        toast("Ok! “$w” não aparece mais como dica")
        panelState.select(w) // tira a seleção
        rerender()
    }

    /** O botão está na tela agora (para o atalho de volume). */
    fun bubbleVisible(): Boolean = bubbleShownByApp && bubble?.visibility == View.VISIBLE

    /** Para testes. */
    fun isHardForTest(word: String) = wordStats.isHard(word)

    private fun refreshSource() {
        val title = MediaControl.currentTitle(this)
        val app = (if (ForegroundApp.hasAccess(this)) ForegroundApp.current(this) else null)?.let { pkg ->
            try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { null }
        }
        val src = title ?: app ?: ""
        if (src.isNotBlank() && src != currentSource) {
            val previous = currentSource
            currentSource = src
            // Terminou um vídeo/episódio em que você salvou 3+ palavras: oferece revisar só elas.
            if (previous.isNotBlank()) {
                val n = vocab.all().count { it.source == previous && System.currentTimeMillis() - it.savedAt < 6 * 3600_000L }
                if (n >= 3) ReviewNotifier.episodeDone(this, previous, n)
            }
        }
    }

    /** Fonte atual (para testes). */
    fun currentSourceForTest() = currentSource

    override fun onWord(word: String) {
        panelState.select(word)
        rerender()
        val selected = panelState.selectedWord ?: return
        val sentence = panelState.current() ?: return
        wordStats.onLookup(selected)
        translator.translate(selected) { meaning ->
            translator.translate(sentence) { sentenceT ->
                val becameStubborn = vocab.recordLookup(prefs, selected, meaning ?: "", sentence, sentenceT ?: "", currentSource)
                if (becameStubborn) {
                    savedCache = null
                    toast("“$selected” virou palavra teimosa: salva para revisar")
                    rerender()
                }
            }
        }
    }

    override fun onSaveWord() {
        val word = panelState.selectedWord ?: return
        val sentence = panelState.current() ?: return
        translator.translate(word) { meaning ->
            translator.translate(sentence) { t ->
                vocab.save(word, meaning ?: "", sentence, t ?: "", lookups = prefs.lookups(word).coerceAtLeast(1), source = currentSource)
                savedCache = null
                WordWidget.refresh(this)
                toast("Salva: $word")
                rerender()
            }
        }
    }

    override fun onReveal() { panelState.reveal(); rerender() }
    override fun onOlder() { panelState.older(); rerender() }
    override fun onNewer() { panelState.newer(); rerender() }
    override fun onScreenText() { panelState.showScreenText(lastScreenBlocks); rerender() }
    override fun onPickBlock(index: Int) { panelState.pickBlock(index); rerender() }
    override fun onBackToSubtitles() { panelState.backToSubtitles(); rerender() }

    /** Roda um pedido na IA e mostra a resposta no painel enquanto ela escreve. */
    private fun runAi(icon: String, prompt: String, finalize: ((String) -> String)? = null) {
        val p = panel ?: return
        p.setAi("$icon …", append = false)
        var started = false
        llm.generate(
            prompt,
            onStatus = { st -> if (!started) panel?.setAi("$icon $st", append = false) },
            onChunk = { chunk ->
                val cur = panel ?: return@generate
                if (!started) { started = true; cur.setAi("$icon ", append = false) }
                cur.setAi(chunk, append = true)
            },
            onDone = { full, error ->
                val cur = panel ?: return@generate
                when {
                    error != null -> cur.setAi("$icon $error", append = false)
                    finalize != null -> cur.setAi("$icon " + finalize(full), append = false)
                    !started -> cur.setAi("$icon " + full.trim(), append = false)
                }
            },
        )
    }

    override fun onExplain() {
        val sentence = panelState.current() ?: return
        runAi("💡", AiPrompts.explain(sentence, panelState.selectedWord))
    }

    override fun onSimplify() {
        val sentence = panelState.current() ?: return
        runAi("🟢", AiPrompts.simplify(sentence)) { AiPrompts.oneSentence(it) }
    }

    override fun onGrammar() {
        val sentence = panelState.current() ?: return
        runAi("📘", AiPrompts.grammar(sentence))
    }

    override fun onShadow() {
        val p = panel ?: return
        if (panelState.current() == null) return
        p.setShadow(null, "🎤 Fale a frase em inglês…")
        listener.listen(
            onPartial = { partial -> panel?.setShadow(null, "🎤 $partial") },
            onResult = { text, error ->
                if (error != null) panel?.setShadow(null, "🎤 $error") else onShadowTranscript(text)
            },
        )
    }

    /** Compara o que você falou com a frase (também usado pelos testes). */
    fun onShadowTranscript(spoken: String) {
        val sentence = panelState.current() ?: return
        panel?.setShadow(WordDiff.compare(sentence, spoken), null)
    }

    override fun onSpeak() { panelState.current()?.let { speaker.speakSlow(it) } }

    override fun onRewind() {
        val playing = wasPlaying
        closePanel(resume = false)
        pauseDetector.markOwnPause(SystemClock.elapsedRealtime())
        // Volta até o começo da frase (se o app viu quando ela apareceu); senão, 5 s.
        val now = MediaControl.currentPosition(this)
        val replayed = now != null && MediaControl.seekToAndPlay(this, ReplayCalc.target(panelState.current()?.let { sentenceStartPos[it] }, now))
        if (!replayed && !MediaControl.rewindAndPlay(this)) {
            if (!BuildConfig.COMPLETO) toast("Voltar 5s só na versão completa do app")
            else if (!MediaControl.hasSessionAccess(this)) toast("Para voltar 5s, ative “Controlar o player” na tela inicial do app")
            else toast("Este player não deixa voltar 5s")
            MediaControl.resume(this, playing)
        }
    }

    override fun onContinue() = closePanel(resume = true)

    override fun onCycleLevel() {
        val next = when (prefs.helpLevel) {
            HelpLevel.HINTS_FIRST -> HelpLevel.LIVE_HINTS
            HelpLevel.LIVE_HINTS -> HelpLevel.FULL
            HelpLevel.FULL -> HelpLevel.TIRED
            HelpLevel.TIRED -> HelpLevel.HINTS_FIRST
        }
        setLevel(next)
    }

    fun setLevel(level: HelpLevel) {
        prefs.helpLevel = level
        panelState.level = level
        if (level != HelpLevel.TIRED && level != HelpLevel.LIVE_HINTS) hideDual()
        bubble?.let { if (!panelOpen) setBubbleStyle(it, BubbleStyle.IDLE) }
        rerender()
        startInForeground() // atualiza o texto da notificação
        toast(when (level) {
            HelpLevel.HINTS_FIRST -> "Ajuda: palavras difíceis primeiro"
            HelpLevel.LIVE_HINTS -> "Dica ao vivo: palavras difíceis traduzidas enquanto o vídeo toca"
            HelpLevel.FULL -> "Ajuda: frase inteira"
            HelpLevel.TIRED -> "Modo cansado: legenda dupla ligada"
        })
    }

    // ------------------------------------------------------------------ "pausou, traduziu"

    private fun onPlayerState(state: Int, player: String) {
        val now = SystemClock.elapsedRealtime()
        val userPaused = pauseDetector.onState(state, now, player)
        // Só conta o player do app que está na tela (pausar o Spotify não abre tradução em cima do YouTube).
        val foreground = if (ForegroundApp.hasAccess(this)) ForegroundApp.current(this) else null
        if (foreground != null && foreground != player && player != packageName && player != AUDIO_PLAYER) return
        if (player == AUDIO_PLAYER && speaker.busy()) return // foi o 🔊 Lento do próprio app
        val screenOn = getSystemService(android.os.PowerManager::class.java).isInteractive
        if (userPaused && prefs.autoOpenOnPause && bubbleShownByApp && !panelOpen && screenOn) {
            openPanel(userPausedItself = true)
        } else if (state == PauseDetector.STATE_PLAYING && panelOpen && now > 0) {
            // Você deu play no próprio player: o painel some.
            if (!opening) closePanel(resume = false)
        }
    }

    /** Detecção pela atividade de áudio, usada quando o app não tem acesso ao player. */
    private val audioTracker = AudioActivityTracker()
    /** true quando o app está ouvindo o player direto (acesso às notificações). */
    private var watcherActive = false
    private var lastAccessCheck = 0L
    private val audioTick: Runnable = object : Runnable {
        override fun run() {
            // A permissão "controlar o player" pode ser dada ou tirada com o botão já ligado: confere a cada 3 s.
            val now = SystemClock.elapsedRealtime()
            if (now - lastAccessCheck > 3000) {
                lastAccessCheck = now
                val access = MediaControl.hasSessionAccess(this@OverlayService)
                if (access && !watcherActive) watcherActive = watcher?.start() == true
                if (!access && watcherActive) { watcher?.stop(); watcherActive = false }
            }
            if (!watcherActive) {
                val active = getSystemService(android.media.AudioManager::class.java).isMusicActive
                when (audioTracker.update(active, SystemClock.elapsedRealtime())) {
                    AudioActivityTracker.Event.PAUSED -> onPlayerState(PauseDetector.STATE_PAUSED, AUDIO_PLAYER)
                    AudioActivityTracker.Event.STARTED -> onPlayerState(PauseDetector.STATE_PLAYING, AUDIO_PLAYER)
                    null -> {}
                }
            }
            main.postDelayed(this, 150)
        }
    }

    // ------------------------------------------------------------------ memória contínua + legenda dupla

    private val memoryTick: Runnable = object : Runnable {
        override fun run() {
            // "tired" aqui = algum modo que mostra legenda flutuante ao vivo (cansado ou dica ao vivo).
            val tired = prefs.helpLevel == HelpLevel.TIRED || prefs.helpLevel == HelpLevel.LIVE_HINTS
            val interval = if (tired) 700L else 1200L
            // Vigia: se uma leitura não respondeu em 6 s, libera a próxima (antes ficava travado para sempre).
            if (memoryInFlight && SystemClock.elapsedRealtime() - memoryStartedAt > 6000) {
                android.util.Log.w("Legenda", "memória: leitura sem resposta, liberando")
                memoryInFlight = false
                memoryGeneration++
            }
            if ((tired || prefs.continuousMemory) && !panelOpen && !opening && !memoryInFlight && bubbleShownByApp &&
                MediaControl.isPlaying(this@OverlayService)
            ) {
                readInBackground(tired)
            }
            main.postDelayed(this, interval)
        }
    }

    private fun readInBackground(tired: Boolean) {
        val full = capture?.snapshot() ?: return
        memoryInFlight = true
        memoryStartedAt = SystemClock.elapsedRealtime()
        val generation = ++memoryGeneration
        // Metade do quadro (que já vem reduzido): a leitura contínua fica leve.
        val small = Bitmap.createScaledBitmap(full, (full.width * 0.5f).toInt(), (full.height * 0.5f).toInt(), true)
        if (small != full) full.recycle()
        // Escala entre a imagem lida e a tela de verdade (para posições na tela).
        val scale = small.width.toFloat() / screenSize().first.coerceAtLeast(1)
        val landscape = small.width > small.height
        ocr.read(small) { reading ->
            if (generation != memoryGeneration) return@read  // resposta atrasada de leitura já abandonada
            memoryInFlight = false
            if (reading == null || panelOpen) return@read
            val result = OcrEngine.subtitle(reading, prefs.zone(landscape, reading.width, reading.height), ownWindowRects(scale), small)
            var sentence = result.sentence
            var top = result.selected.minOfOrNull { (it.top / scale).toInt() } ?: 0
            var bottom = result.selected.maxOfOrNull { (it.bottom / scale).toInt() } ?: 0
            if (sentence.isEmpty() && SubtitleAccessibilityService.instance != null) {
                // App protegido: usa o texto da acessibilidade (posição: a da zona da legenda).
                readByAccessibility()?.let {
                    sentence = it
                    val (w, h) = screenSize()
                    val z = prefs.zone(w > h, w, h)
                    top = (z.end * h).toInt() - dp(60); bottom = (z.end * h).toInt() - dp(20)
                }
            }
            if (sentence.isEmpty()) {
                if (tired && ++emptyDualTicks >= 2) hideDual()
                return@read
            }
            if (tired) android.util.Log.v("Legenda", "memória: '$sentence'")
            emptyDualTicks = 0
            lastMemoryAt = SystemClock.elapsedRealtime()
            val isNew = history.add(sentence)
            if (isNew) android.util.Log.i("Legenda", "memória: nova frase='$sentence' nível=${prefs.helpLevel}")
            // Frase nova: tira a tradução antiga da tela na hora (a nova aparece quando ficar pronta).
            if (isNew && tired) hideDual()
            if (isNew) {
                prefs.addStats(sentences = 1)
                sessionStore.add(sentence)
                wordStats.onSentenceSeen(sentence)
                MediaControl.currentPosition(this)?.let { sentenceStartPos[sentence] = it }
                refreshSource()
                // Tradução pronta antes do toque.
                val live = prefs.helpLevel == HelpLevel.LIVE_HINTS
                translator.translate(sentence) { t ->
                    if (prefs.helpLevel == HelpLevel.TIRED && t != null && history.latest() == sentence && !panelOpen) {
                        showDual(t, top, bottom)
                    }
                }
                // Dica ao vivo: expressões (lista offline) + palavras difíceis para VOCÊ (adaptativo).
                val idioms = Idioms.find(sentence)
                val idiomWords = idioms.flatMap { it.tokens }.toSet()
                val hard = wordStats.hints(sentence, exclude = idiomWords).words
                val idiomLine = idioms.take(2).joinToString("  ·  ") { "${it.phrase} = ${it.meaning}" }
                fun showLive(wordLine: String?) {
                    if (!live || history.latest() != sentence || panelOpen) return
                    val line = listOfNotNull(idiomLine.ifBlank { null }, wordLine).joinToString("  ·  ")
                    lastLiveWords = hard
                    if (line.isNotBlank()) showDual(line, top, bottom) else hideDual()
                }
                if (hard.isEmpty()) showLive(null)
                val got = HashMap<String, String?>()
                hard.forEach { w ->
                    translator.translate(w) { t ->
                        got[w] = t
                        if (got.size == hard.size) showLive(WordInsights.liveHintLine(hard, got, max = hard.size))
                    }
                }
                WordInsights.savedIn(sentence, savedWords()).firstOrNull()?.let { showBadge("★ $it") }
            }
        }
    }

    private fun showDual(text: String, subtitleTop: Int, subtitleBottom: Int) {
        val v = dual ?: TextView(this).apply {
            setTextColor(Color.parseColor("#FFE8A3"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedBackground(Color.argb(200, 0, 0, 0), dp(8).toFloat())
        }.also { tv ->
            // Dá para arrastar a legenda dupla (e tocar duas vezes para voltar à posição automática).
            dualParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL }
            tv.visibility = View.INVISIBLE
            attachDualDrag(tv)
            wm.addView(tv, dualParams)
            dual = tv
        }
        v.text = text
        v.maxWidth = (resources.displayMetrics.widthPixels * 0.9f).toInt()
        v.measure(
            View.MeasureSpec.makeMeasureSpec(v.maxWidth, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val screenH = screenSize().second
        dualAutoY = OverlayMath.dualY(subtitleTop, subtitleBottom, v.measuredHeight, dp(6), screenH)
        dualParams.y = OverlayMath.dualWithOffset(dualAutoY, prefs.dualOffsetY, v.measuredHeight, screenH)
        dualParams.x = prefs.dualOffsetX
        safeUpdate(v, dualParams)
        v.visibility = View.VISIBLE
    }

    /** Parte de baixo da legenda dupla na tela (para testes). */
    fun dualBottomOnScreen(): Int? = dual?.takeIf { it.visibility == View.VISIBLE }?.let { v ->
        val xy = IntArray(2); v.getLocationOnScreen(xy); xy[1] + v.height
    }

    private var dualAutoY = 0

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDualDrag(v: View) {
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var lastTap = 0L; var moved = false
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = dualParams.x; startY = dualParams.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (dx * dx + dy * dy > dp(8) * dp(8)) moved = true
                    if (moved) {
                        dualParams.x = (startX + dx).toInt(); dualParams.y = (startY + dy).toInt()
                        safeUpdate(view, dualParams)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val held = e.eventTime - e.downTime
                    if (moved) {
                        prefs.dualOffsetX = dualParams.x
                        prefs.dualOffsetY = dualParams.y - dualAutoY
                    } else if (held > 600 && prefs.helpLevel == HelpLevel.LIVE_HINTS && lastLiveWords.isNotEmpty()) {
                        // Toque longo na dica ao vivo = "já sei" essas palavras.
                        markLiveWordsKnown()
                    } else {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTap < 400) resetDualPosition() // toque duplo: volta ao automático
                        lastTap = now
                    }
                }
            }
            true
        }
    }

    /** "Já sei" para as palavras da dica ao vivo atual (também usado pelos testes). */
    fun markLiveWordsKnown() {
        val words = lastLiveWords
        if (words.isEmpty()) return
        words.forEach { wordStats.markKnown(it) }
        wordStats.flush()
        hideDual()
        toast("Ok! Não mostro mais: ${words.joinToString(", ")}")
        lastLiveWords = emptyList()
    }

    /** Move a legenda dupla (também usado pelos testes) e guarda a posição. */
    fun moveDualBy(dx: Int, dy: Int) {
        val v = dual ?: return
        dualParams.x += dx; dualParams.y += dy
        safeUpdate(v, dualParams)
        prefs.dualOffsetX = dualParams.x
        prefs.dualOffsetY = dualParams.y - dualAutoY
    }

    fun resetDualPosition() {
        prefs.dualOffsetX = 0; prefs.dualOffsetY = 0
        dual?.let { dualParams.x = 0; dualParams.y = dualAutoY; safeUpdate(it, dualParams) }
        toast("Legenda dupla de volta à posição automática")
    }

    /** Estado interno resumido (os testes imprimem quando algo falha). */
    fun debugState(): String = "panelOpen=$panelOpen opening=$opening memoryInFlight=$memoryInFlight bubble=$bubbleShownByApp " +
        "nível=${prefs.helpLevel} tocando=${MediaControl.isPlaying(this)} dual='${dual?.text}' dualVisível=${dual?.visibility == View.VISIBLE} " +
        "watcher=$watcherActive memória=${history.recent().take(3)} últimaLeitura=${SystemClock.elapsedRealtime() - lastMemoryAt}ms"

    /** Texto mostrado na legenda dupla (para testes). */
    fun dualText(): String? = dual?.takeIf { it.visibility == View.VISIBLE }?.text?.toString()

    private fun hideDual() { dual?.visibility = View.INVISIBLE }

    private fun showBadge(text: String) {
        val b = bubble ?: return
        val v = badge ?: TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(8), dp(3), dp(8), dp(3))
            background = roundedBackground(Color.parseColor("#1F7A4D"), dp(10).toFloat())
        }.also { tv ->
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply { gravity = Gravity.TOP or Gravity.START }
            wm.addView(tv, params)
            badge = tv
        }
        v.text = text
        val params = v.layoutParams as WindowManager.LayoutParams
        val leftSide = bubbleParams.x < resources.displayMetrics.widthPixels / 2
        v.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        params.x = if (leftSide) bubbleParams.x + dp(56) else bubbleParams.x - v.measuredWidth - dp(4)
        params.y = bubbleParams.y + dp(12)
        safeUpdate(v, params)
        v.visibility = if (b.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        main.postDelayed({ badge?.visibility = View.GONE }, 3000)
    }

    /** Retângulos das nossas janelas na tela (escalados), para o OCR ignorar. */
    private fun ownWindowRects(scale: Float): List<IntRect> {
        val rects = mutableListOf<IntRect>()
        bubble?.takeIf { it.visibility == View.VISIBLE }?.let {
            rects += IntRect(bubbleParams.x, bubbleParams.y, bubbleParams.x + it.width, bubbleParams.y + it.height)
        }
        // Mesmo escondida, a área da legenda dupla é ignorada: o último quadro pode ainda mostrá-la.
        dual?.takeIf { it.width > 0 }?.let {
            val left = (screenSize().first - it.width) / 2 + dualParams.x
            rects += IntRect(left, dualParams.y, left + it.width, dualParams.y + it.height)
        }
        badge?.takeIf { it.visibility == View.VISIBLE }?.let {
            val p = it.layoutParams as WindowManager.LayoutParams
            rects += IntRect(p.x, p.y, p.x + it.width, p.y + it.height)
        }
        return rects.map { IntRect((it.left * scale).toInt(), (it.top * scale).toInt(), (it.right * scale).toInt(), (it.bottom * scale).toInt()) }
    }

    // ------------------------------------------------------------------ tempo em inglês e app em primeiro plano

    private val statsTick: Runnable = object : Runnable {
        override fun run() {
            if (bubbleShownByApp && MediaControl.isPlaying(this@OverlayService)) prefs.addStats(seconds = 15)
            main.postDelayed(this, 15_000)
        }
    }

    private val foregroundTick: Runnable = object : Runnable {
        override fun run() {
            if (prefs.autoApps && ForegroundApp.hasAccess(this@OverlayService)) {
                val decision = AppMatcher.shouldShow(ForegroundApp.current(this@OverlayService), true, AppMatcher.DEFAULT_APPS)
                if (decision != null && decision != bubbleShownByApp) setBubbleVisible(decision)
            } else if (!bubbleShownByApp) {
                setBubbleVisible(true)
            }
            main.postDelayed(this, 1500)
        }
    }

    // ------------------------------------------------------------------ utilidades

    private fun dp(v: Int) = (this as Context).dp(v)

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun safeUpdate(v: View, p: WindowManager.LayoutParams) { try { wm.updateViewLayout(v, p) } catch (_: Exception) {} }

    private fun safeRemove(v: View) { try { wm.removeView(v) } catch (_: Exception) {} }
}
