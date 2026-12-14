package com.italo.legendatradutor

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.ReviewScheduler

/** Tela inicial: ligar o botão, permissões, progresso, ajustes, IA. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var column: LinearLayout
    private val refreshers = mutableListOf<() -> Unit>()

    private val poll = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 2000) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        ReviewNotifier.schedule(this)
        build()
    }

    override fun onResume() { super.onResume(); handler.post(poll) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(poll) }

    private fun refresh() = refreshers.forEach { it() }

    private fun build() {
        refreshers.clear()
        val bg = Color.parseColor("#0E1626")
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(40))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(column) })

        column.addView(label("Legenda Tradutor", 26f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) })
        column.addView(label("Assista em inglês. Travou numa frase? Toque no botão EN.", 14f, Color.parseColor("#9FB3C8")))

        // ---- ligar/desligar
        val status = label("", 15f)
        val toggle = bigButton("") {
            if (OverlayService.instance != null) OverlayService.stop(this)
            else startActivity(Intent(this, CaptureActivity::class.java))
        }
        section("")
        column.addView(status)
        column.addView(toggle, lp(top = 8))
        column.addView(smallButton("▶ Testar no modo demo") {
            if (OverlayService.instance != null) startActivity(Intent(this, DemoActivity::class.java))
            else startActivity(Intent(this, CaptureActivity::class.java).putExtra(CaptureActivity.EXTRA_OPEN_DEMO, true))
        }, lp(top = 8))
        refreshers += {
            val on = OverlayService.instance != null
            status.text = if (on) "● Ligado — o botão EN aparece nos apps de vídeo" else "○ Desligado"
            status.setTextColor(Color.parseColor(if (on) "#7EE2A8" else "#9FB3C8"))
            toggle.text = if (on) "Desligar botão" else "Ligar botão flutuante"
        }

        // ---- permissões
        section("Permissões")
        permissionRow("Aparecer sobre outros apps", "Obrigatória: é o botão EN.",
            { Settings.canDrawOverlays(this) },
            { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) })
        if (Build.VERSION.SDK_INT >= 33) {
            permissionRow("Notificações", "Para a revisão de 1 minuto e o aviso de botão ligado.",
                { checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED },
                { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) })
        }
        if (!BuildConfig.COMPLETO) column.addView(label(
            "Versão leve: ⟲ 5s, “pausou, traduziu” e modo Netflix ficam na versão completa " +
                "(o Play Protect bloqueia essa versão pelo navegador; instale pelo computador).", 13f, Color.parseColor("#FFB86B")), lp(top = 8))
        if (BuildConfig.COMPLETO) permissionRow("Controlar o player", "Para voltar 5s e para “pausou, traduziu”. Ative “Legenda Tradutor” em Acesso a notificações.",
            { MediaControl.hasSessionAccess(this) },
            { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
        if (BuildConfig.COMPLETO) permissionRow("Ler por acessibilidade (Netflix e apps protegidos)",
            "Plano B quando o app bloqueia a captura: lê o texto da legenda. Ative “Legenda Tradutor (ler legenda)” em Acessibilidade > Apps instalados.",
            { SubtitleAccessibilityService.isEnabled(this) },
            { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        permissionRow("Microfone", "Para o 🎤 Repetir (treinar pronúncia) e responder falando na prática.",
            { checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED },
            { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2) })
        permissionRow("Saber qual app está aberto", "Para o botão aparecer só nos apps de vídeo e leitura. Ative em Acesso ao uso.",
            { ForegroundApp.hasAccess(this) },
            { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        if (Build.VERSION.SDK_INT >= 33) {
            column.addView(smallButton("＋ Adicionar atalho nas configurações rápidas") {
                getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(this, LegendaTileService::class.java), "Legenda EN",
                    Icon.createWithResource(this, R.drawable.ic_stat), mainExecutor,
                ) { }
            }, lp(top = 8))
        }

        // ---- progresso
        section("Seu progresso")
        val stats = label("", 15f)
        column.addView(stats)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(smallButton("Revisar agora") { startActivity(Intent(this, ReviewActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        row.addView(smallButton("Vocabulário") { startActivity(Intent(this, VocabActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f))
        column.addView(row, lp(top = 8))
        column.addView(smallButton("🧠 Praticar com a IA (resumo, perguntas, diário)") { startActivity(Intent(this, PracticeActivity::class.java)) }, lp(top = 8))
        column.addView(smallButton("🎧 Revisão em áudio (3 min, para ouvir no fone)") { startActivity(Intent(this, AudioReviewActivity::class.java)) }, lp(top = 8))
        column.addView(label("Dicas: selecione um texto em inglês em qualquer app → “Traduzir com Legenda”. " +
            "Adicione o widget “Palavra do momento” na tela inicial. No Spotify, abra a letra e toque em EN.", 13f, Color.parseColor("#9FB3C8")), lp(top = 8))
        refreshers += {
            val w = prefs.week()
            val vocab = VocabStore(this).all()
            val due = ReviewScheduler.due(vocab, System.currentTimeMillis()).size
            val streak = prefs.streak()
            stats.text = buildString {
                append("🔥 Sequência: $streak dia(s) com 5+ min · ")
                append("Hoje: ${w.minutesToday} min em inglês\n")
                append("Últimos 7 dias: ${w.minutesEnglish} min · ${w.sentencesSeen} frases\n")
                w.understoodWithoutHelp?.let { append("Entendidas sem pedir ajuda: ${(it * 100).toInt()}%\n") }
                append("Palavras salvas: ${vocab.size} · para revisar hoje: $due")
            }
        }

        // ---- ajuda
        section("Nível de ajuda")
        val group = RadioGroup(this)
        val options = listOf(
            HelpLevel.HINTS_FIRST to "Dica primeiro (palavras difíceis → depois a frase)",
            HelpLevel.FULL to "Frase inteira traduzida de cara",
            HelpLevel.TIRED to "Hoje estou cansado (legenda dupla automática)",
        )
        options.forEachIndexed { i, (level, text) ->
            group.addView(RadioButton(this).apply {
                id = 100 + i; this.text = text; setTextColor(Color.WHITE)
                isChecked = prefs.helpLevel == level
            })
        }
        group.setOnCheckedChangeListener { _, id ->
            val level = options[id - 100].first
            prefs.helpLevel = level
            OverlayService.instance?.setLevel(level)
        }
        column.addView(group)
        check("Toque rápido: só um cartão com a tradução, fora do vídeo (⤢ Mais abre o resto)", prefs.quickCard) { prefs.quickCard = it }
        check("“Pausou, traduziu”: abrir a tradução quando eu pausar o vídeo", prefs.autoOpenOnPause) { prefs.autoOpenOnPause = it }
        column.addView(label("Modo cansado: arraste a legenda dupla para onde quiser; toque duas vezes nela para voltar ao automático.", 13f, Color.parseColor("#9FB3C8")), lp(top = 4))
        column.addView(smallButton("Voltar a legenda dupla para a posição automática") {
            prefs.dualOffsetX = 0; prefs.dualOffsetY = 0
            OverlayService.instance?.resetDualPosition()
        }, lp(top = 4))
        check("Ler a legenda o tempo todo (últimas frases e tradução instantânea)", prefs.continuousMemory) { prefs.continuousMemory = it }
        check("Botão discreto (fica meio transparente)", prefs.discreetBubble) { prefs.discreetBubble = it }
        check("Mostrar o botão só nos apps de vídeo e leitura", prefs.autoApps) { prefs.autoApps = it }
        check("Revisão de 1 minuto por notificação, às ${prefs.reviewHour}h", prefs.dailyReview) {
            prefs.dailyReview = it; ReviewNotifier.schedule(this)
        }
        val hourRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val hourLabel = label("Horário da revisão: ${prefs.reviewHour}h", 14f)
        hourRow.addView(hourLabel, LinearLayout.LayoutParams(0, -2, 1f))
        hourRow.addView(smallButton("−") { prefs.reviewHour = (prefs.reviewHour + 23) % 24; hourLabel.text = "Horário da revisão: ${prefs.reviewHour}h"; ReviewNotifier.schedule(this) })
        hourRow.addView(smallButton("+") { prefs.reviewHour = (prefs.reviewHour + 1) % 24; hourLabel.text = "Horário da revisão: ${prefs.reviewHour}h"; ReviewNotifier.schedule(this) }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        column.addView(hourRow, lp(top = 4))

        // ---- tradutor e IA
        section("Tradutor e IA (tudo no celular, sem pagar API)")
        val translatorStatus = label("Tradutor inglês→português: verificando…", 14f)
        column.addView(translatorStatus)
        TranslatorHelper().let { t ->
            t.ensureModel { ok, err ->
                translatorStatus.text = if (ok) "Tradutor inglês→português: pronto ✓ (offline)" else "Tradutor: não baixou ainda (${err ?: "sem internet?"}). Ele tenta de novo sozinho."
                t.close()
            }
        }
        val aiStatus = label("", 14f)
        column.addView(aiStatus, lp(top = 8))
        val aiButton = smallButton("") {
            when (ModelDownloader.status(this)) {
                is ModelDownloader.Status.Running -> ModelDownloader.cancel(this)
                is ModelDownloader.Status.Done -> ModelDownloader.delete(this)
                else -> ModelDownloader.start(this, allowMobileData = prefs.allowMobileModel)
            }
            refresh()
        }
        column.addView(aiButton, lp(top = 6))
        check("Permitir baixar a IA pelos dados móveis", prefs.allowMobileModel) { prefs.allowMobileModel = it }
        refreshers += {
            when (val st = ModelDownloader.status(this)) {
                is ModelDownloader.Status.Done -> { aiStatus.text = "IA (Gemma 4 E2B): pronta ✓ — use “💡 Explicar” no painel"; aiButton.text = "Apagar modelo (libera 2,6 GB)" }
                is ModelDownloader.Status.Running -> { aiStatus.text = "Baixando a IA: ${st.percent}%"; aiButton.text = "Cancelar download" }
                is ModelDownloader.Status.Failed -> { aiStatus.text = "Download da IA falhou (${st.reason})"; aiButton.text = "Tentar de novo" }
                else -> { aiStatus.text = "IA para explicar gírias e expressões: não baixada (2,6 GB, de preferência no Wi-Fi)"; aiButton.text = "Baixar IA (2,6 GB)" }
            }
        }

        // ---- área da legenda
        section("Área onde a legenda aparece")
        column.addView(label("Se o app pegar o texto errado, ajuste aqui e veja o resultado em Diagnóstico.", 13f, Color.parseColor("#9FB3C8")))
        zoneSliders(landscape = false, title = "Celular em pé")
        zoneSliders(landscape = true, title = "Celular deitado")
        column.addView(smallButton("Diagnóstico da última leitura") { startActivity(Intent(this, DiagnosticsActivity::class.java)) }, lp(top = 8))

        refresh()
    }

    private fun zoneSliders(landscape: Boolean, title: String) {
        val m = resources.displayMetrics
        val w = minOf(m.widthPixels, m.heightPixels); val h = maxOf(m.widthPixels, m.heightPixels)
        val z = if (landscape) prefs.zone(true) else prefs.zone(false, w, h)
        val info = label("", 14f)
        column.addView(info, lp(top = 10))
        var start = (z.start * 100).toInt(); var end = (z.end * 100).toInt()
        fun show() { info.text = "$title: de $start% a $end% da altura da tela" }
        show()
        fun bar(value: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
            max = 100; progress = value
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    if (start < end) prefs.setZone(landscape, start / 100f, end / 100f)
                }
            })
        }
        column.addView(bar(start) { start = it; show() })
        column.addView(bar(end) { end = it; show() })
        column.addView(smallButton("Voltar ao padrão ($title)") { prefs.resetZone(landscape); build() }, lp(top = 2))
    }

    // ---- pedacinhos de UI
    private fun section(title: String) {
        if (title.isEmpty()) { column.addView(View(this), lp(top = 12)); return }
        column.addView(label(title, 18f, Color.parseColor("#FFD166")).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) }, lp(top = 26))
    }

    private fun permissionRow(title: String, desc: String, granted: () -> Boolean, ask: () -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val t = label(title, 15f)
        texts.addView(t)
        texts.addView(label(desc, 12f, Color.parseColor("#9FB3C8")))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val b = smallButton("Permitir") { ask() }
        row.addView(b)
        column.addView(row, lp(top = 10))
        refreshers += {
            val ok = granted()
            t.text = (if (ok) "✓ " else "✗ ") + title
            t.setTextColor(Color.parseColor(if (ok) "#7EE2A8" else "#FF9E9E"))
            b.visibility = if (ok) View.GONE else View.VISIBLE
        }
    }

    private fun check(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
        column.addView(CheckBox(this).apply {
            this.text = text; setTextColor(Color.WHITE); isChecked = value
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }, lp(top = 4))
    }

    private fun label(text: String, size: Float, color: Int = Color.WHITE): TextView = (this as android.content.Context).label(text, size, color)
    private fun smallButton(text: String, onClick: (View) -> Unit) = (this as android.content.Context).smallButton(text, onClick)
    private fun bigButton(text: String, onClick: (View) -> Unit) = smallButton(text, onClick).apply {
        textSize = 17f
        background = roundedBackground(Color.parseColor("#2F6FED"), dp(24).toFloat())
        setPadding(dp(16), dp(14), dp(16), dp(14))
    }
    private fun dp(v: Int) = (this as android.content.Context).dp(v)
    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
}
