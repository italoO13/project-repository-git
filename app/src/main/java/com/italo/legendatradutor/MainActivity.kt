package com.italo.legendatradutor

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.LearnerLevel
import com.italo.legendatradutor.core.ReviewScheduler

/** Tela inicial: ligar o botão, progresso, atalhos, como a tradução aparece, permissões, IA e ajustes. */
class MainActivity : Activity() {

    private object C {
        val bg = Color.parseColor("#0B1220")
        val card = Color.parseColor("#141E33")
        val cardAlt = Color.parseColor("#1B2842")
        val accent = Color.parseColor("#3D7BFF")
        val green = Color.parseColor("#2FBF71")
        val amber = Color.parseColor("#FFC857")
        val text = Color.WHITE
        val muted = Color.parseColor("#93A4BF")
        val red = Color.parseColor("#FF7A7A")
    }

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
        window.statusBarColor = C.bg
        window.navigationBarColor = C.bg
        ReviewNotifier.schedule(this)
        build()
    }

    override fun onResume() { super.onResume(); handler.post(poll) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(poll) }
    private fun refresh() = refreshers.forEach { it() }

    private fun build() {
        refreshers.clear()
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(48))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(C.bg); addView(column) })

        hero()
        todayTiles()
        shortcuts()
        howItShows()
        permissions()
        aiCard()
        advanced()
        refresh()
    }

    // ------------------------------------------------------------------ topo

    private fun hero() {
        val card = card(C.cardAlt)
        val title = text("Legenda Tradutor", 26f, C.text, bold = true)
        card.addView(title)
        card.addView(text("Assista em inglês. Travou? Toque no EN.", 14f, C.muted), lp(top = 2))
        val pill = text("", 13f, C.text, bold = true).apply { setPadding(dp(12), dp(5), dp(12), dp(5)) }
        card.addView(pill, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })
        val toggle = button("", C.accent, big = true) {
            if (OverlayService.instance != null) OverlayService.stop(this)
            else startActivity(Intent(this, CaptureActivity::class.java))
        }
        card.addView(toggle, lp(top = 14))
        card.addView(button("▶  Testar no vídeo de demonstração", C.card) {
            if (OverlayService.instance != null) startActivity(Intent(this, DemoActivity::class.java))
            else startActivity(Intent(this, CaptureActivity::class.java).putExtra(CaptureActivity.EXTRA_OPEN_DEMO, true))
        }, lp(top = 8))
        if (!BuildConfig.COMPLETO) card.addView(text(
            "Versão leve. ⟲ 5s e modo Netflix ficam na versão completa (instalada pelo computador).", 12f, C.amber), lp(top = 10))
        column.addView(card)
        refreshers += {
            val on = OverlayService.instance != null
            pill.text = if (on) "●  LIGADO" else "○  DESLIGADO"
            pill.background = round(if (on) Color.parseColor("#1F5E3E") else Color.parseColor("#3A2430"), 40)
            pill.setTextColor(if (on) Color.parseColor("#8CF0B8") else Color.parseColor("#FFB3B3"))
            toggle.text = if (on) "Desligar o botão EN" else "Ligar o botão EN"
            toggle.background = round(if (on) Color.parseColor("#3A2430") else C.accent, 28)
        }
    }

    private fun todayTiles() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val streak = tile("🔥", "Sequência")
        val minutes = tile("⏱", "Hoje")
        val understood = tile("✅", "Sem ajuda")
        val words = tile("📚", "Palavras")
        listOf(streak, minutes, understood, words).forEachIndexed { i, t ->
            row.addView(t.first, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(8) })
        }
        column.addView(row, lp(top = 12))
        refreshers += {
            val w = prefs.week()
            val vocab = VocabStore(this).all()
            streak.second.text = "${prefs.streak()} d"
            minutes.second.text = "${w.minutesToday} min"
            understood.second.text = w.understoodWithoutHelp?.let { "${(it * 100).toInt()}%" } ?: "—"
            words.second.text = "${vocab.size}"
        }
    }

    private fun shortcuts() {
        section("Estudar")
        val due = text("", 12f, C.muted)
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val r1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val r2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        r1.addView(action("🔁", "Revisar") { startActivity(Intent(this, ReviewActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f))
        r1.addView(action("📖", "Vocabulário") { startActivity(Intent(this, VocabActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        r2.addView(action("🧠", "Praticar com IA") { startActivity(Intent(this, PracticeActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f))
        r2.addView(action("🎧", "Revisão em áudio") { startActivity(Intent(this, AudioReviewActivity::class.java)) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        grid.addView(r1)
        grid.addView(r2, lp(top = 8))
        column.addView(grid)
        column.addView(due, lp(top = 6))
        column.addView(text("Dica: selecione um texto em inglês em qualquer app → “Traduzir com Legenda”. No Spotify, abra a letra e toque em EN. Há também o widget “Palavra do momento”.", 12f, C.muted), lp(top = 4))
        refreshers += {
            val n = ReviewScheduler.due(VocabStore(this).all(), System.currentTimeMillis()).size
            due.text = if (n > 0) "$n palavra(s) para revisar hoje" else "Nada para revisar agora"
        }
    }

    // ------------------------------------------------------------------ como a tradução aparece

    private fun howItShows() {
        section("Como a tradução aparece")
        val card = card()
        card.addView(text("Nível de ajuda", 14f, C.text, bold = true))
        val levels = listOf(
            HelpLevel.HINTS_FIRST to "Dica",
            HelpLevel.LIVE_HINTS to "Ao vivo",
            HelpLevel.FULL to "Frase",
            HelpLevel.TIRED to "Cansado",
        )
        val desc = text("", 12f, C.muted)
        val seg = segmented(levels.map { it.second }, levels.indexOfFirst { it.first == prefs.helpLevel }) { i ->
            prefs.helpLevel = levels[i].first
            OverlayService.instance?.setLevel(levels[i].first)
            desc.text = levelDescription(levels[i].first)
        }
        card.addView(seg, lp(top = 8))
        desc.text = levelDescription(prefs.helpLevel)
        card.addView(desc, lp(top = 6))
        divider(card)
        card.addView(text("Seu inglês", 14f, C.text, bold = true))
        val englishDesc = text(learnerDescription(prefs.learnerLevel), 12f, C.muted)
        card.addView(segmented(LearnerLevel.entries.map { it.label }, prefs.learnerLevel.ordinal) { i ->
            val level = LearnerLevel.entries[i]
            prefs.learnerLevel = level
            OverlayService.instance?.setLearnerLevel(level)
            englishDesc.text = learnerDescription(level)
        }, lp(top = 8))
        card.addView(englishDesc, lp(top = 6))
        divider(card)
        switchRow(card, "Toque rápido", "Só um cartão com a tradução, fora do vídeo. “⤢ Mais” abre o resto.", prefs.quickCard) { prefs.quickCard = it }
        switchRow(card, "Pausou, traduziu", "Ao pausar o vídeo no próprio player, a tradução abre sozinha.", prefs.autoOpenOnPause) { prefs.autoOpenOnPause = it }
        if (BuildConfig.COMPLETO) switchRow(card, "Atalhos no volume",
            "Segure volume − = traduzir rápido · segure volume + = entender a frase (explicação). Toque curto continua mudando o volume.",
            prefs.volumeShortcut) { prefs.volumeShortcut = it }
        card.addView(text("No botão EN: toque = traduzir rápido · toque longo = entender a frase.", 12f, C.muted), lp(top = 8))
        switchRow(card, "Voltar a tocar sozinho", "Depois de traduzir rápido, o vídeo continua sozinho. Tocar no cartão para a contagem.", prefs.autoResume) { prefs.autoResume = it }
        switchRow(card, "Tempo proporcional à frase", "Frase curta volta rápido; longa dá mais tempo (3 a 8 s). Desligado = 5 s fixos.", prefs.autoResumeProportional) { prefs.autoResumeProportional = it }
        switchRow(card, "Ler a legenda o tempo todo", "Guarda as últimas frases e deixa a tradução pronta antes do toque.", prefs.continuousMemory) { prefs.continuousMemory = it }
        divider(card)
        card.addView(text("Legenda dupla (modo cansado): arraste para onde quiser; dois toques nela voltam ao automático.", 12f, C.muted))
        card.addView(button("Voltar a legenda dupla para o automático", C.cardAlt) {
            prefs.dualOffsetX = 0; prefs.dualOffsetY = 0
            OverlayService.instance?.resetDualPosition()
        }, lp(top = 8))
        column.addView(card)
    }

    private fun learnerDescription(level: LearnerLevel) = when (level) {
        LearnerLevel.BEGINNER -> "Mais dicas: até ${level.maxHints} por frase, inclusive palavras do dia a dia."
        LearnerLevel.INTERMEDIATE -> "Até ${level.maxHints} dicas por frase; o vocabulário básico fica sem tradução."
        LearnerLevel.ADVANCED -> "Só o que é raro: até ${level.maxHints} dicas por frase."
    } + " Palavras que você consulta continuam aparecendo até fixar."

    private fun levelDescription(level: HelpLevel) = when (level) {
        HelpLevel.HINTS_FIRST -> "Primeiro só as palavras difíceis; depois, se quiser, a frase inteira."
        HelpLevel.LIVE_HINTS -> "Enquanto o vídeo toca, só as expressões e as palavras difíceis PARA VOCÊ aparecem traduzidas. Segure o dedo na dica para dizer “já sei”."
        HelpLevel.FULL -> "A frase inteira traduzida logo no toque."
        HelpLevel.TIRED -> "Legenda dupla automática embaixo da original, sem precisar tocar."
    }

    // ------------------------------------------------------------------ permissões (recolhível)

    private fun permissions() {
        val items = mutableListOf<Triple<String, String, Pair<() -> Boolean, () -> Unit>>>()
        items += Triple("Aparecer sobre outros apps", "Obrigatória: é o botão EN.",
            { Settings.canDrawOverlays(this) } to { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) })
        if (Build.VERSION.SDK_INT >= 33) items += Triple("Notificações", "Revisão de 1 minuto e aviso de botão ligado.",
            { checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED } to { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) })
        items += Triple("Microfone", "Para o 🎤 Repetir e responder falando.",
            { checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED } to { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 2) })
        items += Triple("Saber qual app está aberto", "O botão aparece só nos apps de vídeo, música e leitura. Ative em Acesso ao uso.",
            { ForegroundApp.hasAccess(this) } to { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) })
        if (BuildConfig.COMPLETO) {
            items += Triple("Controlar o player", "⟲ 5s e “pausou, traduziu” mais preciso. Ative em Acesso a notificações.",
                { MediaControl.hasSessionAccess(this) } to { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
            items += Triple("Ler por acessibilidade", "Netflix e apps protegidos. Ative “Legenda Tradutor (ler legenda)”.",
                { SubtitleAccessibilityService.isEnabled(this) } to { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        }
        val (header, body) = collapsible("Permissões", startOpen = !Settings.canDrawOverlays(this))
        items.forEach { (title, desc, fns) ->
            val (granted, ask) = fns
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val icon = text("", 18f, C.green, bold = true)
            row.addView(icon, LinearLayout.LayoutParams(dp(30), -2))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(text(title, 15f, C.text))
            texts.addView(text(desc, 12f, C.muted))
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            val b = button("Permitir", C.accent) { ask() }
            row.addView(b, LinearLayout.LayoutParams(-2, -2))
            body.addView(row, lp(top = 10))
            refreshers += {
                val ok = granted()
                icon.text = if (ok) "✓" else "!"
                icon.setTextColor(if (ok) C.green else C.red)
                b.visibility = if (ok) View.GONE else View.VISIBLE
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            body.addView(button("＋ Atalho nas configurações rápidas", C.cardAlt) {
                getSystemService(StatusBarManager::class.java).requestAddTileService(
                    ComponentName(this, LegendaTileService::class.java), "Legenda EN",
                    Icon.createWithResource(this, R.drawable.ic_stat), mainExecutor,
                ) { }
            }, lp(top = 12))
        }
        refreshers += {
            val ok = items.count { it.third.first() }
            header.text = "Permissões  ·  $ok de ${items.size} prontas"
        }
    }

    // ------------------------------------------------------------------ tradutor e IA

    private fun aiCard() {
        section("Tradutor e IA no celular")
        val card = card()
        val translatorStatus = text("Tradutor inglês→português: verificando…", 14f, C.text)
        card.addView(translatorStatus)
        TranslatorHelper().let { t ->
            t.ensureModel { ok, err ->
                translatorStatus.text = if (ok) "✓  Tradutor pronto (offline)" else "Tradutor ainda não baixou (${err ?: "sem internet?"})"
                t.close()
            }
        }
        divider(card)
        val aiStatus = text("", 14f, C.text)
        card.addView(aiStatus)
        card.addView(text("Gemma 4 E2B: explica gírias e expressões, inglês simples, prática. Roda no celular, sem pagar API.", 12f, C.muted), lp(top = 2))
        val aiButton = button("", C.accent) {
            when (ModelDownloader.status(this)) {
                is ModelDownloader.Status.Running -> ModelDownloader.cancel(this)
                is ModelDownloader.Status.Done -> ModelDownloader.delete(this)
                else -> ModelDownloader.start(this, allowMobileData = prefs.allowMobileModel)
            }
            refresh()
        }
        card.addView(aiButton, lp(top = 10))
        switchRow(card, "Baixar pelos dados móveis", "Se desligado, espera o Wi-Fi (são 2,6 GB).", prefs.allowMobileModel) { prefs.allowMobileModel = it }
        column.addView(card)
        refreshers += {
            when (val st = ModelDownloader.status(this)) {
                is ModelDownloader.Status.Done -> { aiStatus.text = "✓  IA pronta"; aiButton.text = "Apagar a IA (libera 2,6 GB)"; aiButton.background = round(C.cardAlt, 24) }
                is ModelDownloader.Status.Running -> { aiStatus.text = "Baixando a IA… ${st.percent}%"; aiButton.text = "Cancelar download"; aiButton.background = round(C.cardAlt, 24) }
                is ModelDownloader.Status.Failed -> { aiStatus.text = "O download da IA falhou (${st.reason})"; aiButton.text = "Tentar de novo"; aiButton.background = round(C.accent, 24) }
                else -> { aiStatus.text = "IA não baixada"; aiButton.text = "Baixar a IA (2,6 GB)"; aiButton.background = round(C.accent, 24) }
            }
        }
    }

    // ------------------------------------------------------------------ avançado (recolhível)

    private fun advanced() {
        val (_, body) = collapsible("Ajustes avançados", startOpen = false)
        switchRow(body, "Botão discreto", "Fica meio transparente quando você não está usando.", prefs.discreetBubble) { prefs.discreetBubble = it }
        switchRow(body, "Só nos apps de vídeo, música e leitura", "Some no WhatsApp, banco, etc.", prefs.autoApps) { prefs.autoApps = it }
        switchRow(body, "Revisão de 1 minuto por notificação", "5 palavras do que você assistiu, respondidas na própria notificação.", prefs.dailyReview) {
            prefs.dailyReview = it; ReviewNotifier.schedule(this)
        }
        val hourRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val hourLabel = text("Horário da revisão: ${prefs.reviewHour}h", 14f, C.text)
        hourRow.addView(hourLabel, LinearLayout.LayoutParams(0, -2, 1f))
        hourRow.addView(button("−", C.cardAlt) { prefs.reviewHour = (prefs.reviewHour + 23) % 24; hourLabel.text = "Horário da revisão: ${prefs.reviewHour}h"; ReviewNotifier.schedule(this) })
        hourRow.addView(button("+", C.cardAlt) { prefs.reviewHour = (prefs.reviewHour + 1) % 24; hourLabel.text = "Horário da revisão: ${prefs.reviewHour}h"; ReviewNotifier.schedule(this) }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        body.addView(hourRow, lp(top = 10))
        divider(body)
        body.addView(text("Área onde a legenda aparece", 14f, C.text, bold = true))
        body.addView(text("Só mexa se o app pegar o texto errado. Confira o resultado em Diagnóstico.", 12f, C.muted))
        zoneSliders(body, landscape = false, title = "Em pé")
        zoneSliders(body, landscape = true, title = "Deitado")
        body.addView(button("🩺  Diagnóstico da última leitura", C.cardAlt) { startActivity(Intent(this, DiagnosticsActivity::class.java)) }, lp(top = 12))
    }

    private fun zoneSliders(parent: LinearLayout, landscape: Boolean, title: String) {
        val m = resources.displayMetrics
        val w = minOf(m.widthPixels, m.heightPixels); val h = maxOf(m.widthPixels, m.heightPixels)
        val z = if (landscape) prefs.zone(true) else prefs.zone(false, w, h)
        val info = text("", 13f, C.text)
        parent.addView(info, lp(top = 10))
        var start = (z.start * 100).toInt(); var end = (z.end * 100).toInt()
        fun show() { info.text = "$title: de $start% a $end% da altura" }
        show()
        fun bar(value: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
            max = 100; progress = value
            progressTintList = ColorStateList.valueOf(C.accent); thumbTintList = ColorStateList.valueOf(C.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) onChange(p) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) { if (start < end) prefs.setZone(landscape, start / 100f, end / 100f) }
            })
        }
        parent.addView(bar(start) { start = it; show() })
        parent.addView(bar(end) { end = it; show() })
        parent.addView(button("Padrão ($title)", C.cardAlt) { prefs.resetZone(landscape); build() }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
    }

    // ------------------------------------------------------------------ peças visuais

    private fun round(color: Int, radiusDp: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radiusDp).toFloat() }

    private fun card(color: Int = C.card) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(color, 20)
        setPadding(dp(16), dp(16), dp(16), dp(16))
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun button(t: String, color: Int, big: Boolean = false, onClick: (View) -> Unit) = TextView(this).apply {
        text = t; setTextColor(C.text); gravity = Gravity.CENTER
        textSize = if (big) 17f else 14f
        setTypeface(typeface, Typeface.BOLD)
        background = round(color, if (big) 28 else 24)
        setPadding(dp(14), dp(if (big) 15 else 10), dp(14), dp(if (big) 15 else 10))
        isClickable = true; isFocusable = true
        setOnClickListener(onClick)
    }

    private fun section(title: String) {
        column.addView(text(title.uppercase(), 12f, C.muted, bold = true).apply { letterSpacing = 0.08f }, lp(top = 22).apply { bottomMargin = dp(8) })
    }

    private fun divider(parent: LinearLayout) {
        parent.addView(View(this).apply { setBackgroundColor(Color.parseColor("#22314F")) }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(12); bottomMargin = dp(12) })
    }

    /** Bloco com emoji, valor grande e rótulo. Devolve (vista, texto do valor). */
    private fun tile(emoji: String, label: String): Pair<View, TextView> {
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            background = round(C.card, 16); setPadding(dp(6), dp(12), dp(6), dp(12))
        }
        t.addView(text(emoji, 18f, C.text).apply { gravity = Gravity.CENTER })
        val value = text("—", 17f, C.text, bold = true).apply { gravity = Gravity.CENTER }
        t.addView(value)
        t.addView(text(label, 11f, C.muted).apply { gravity = Gravity.CENTER })
        return t to value
    }

    private fun action(emoji: String, label: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        background = round(C.card, 16); setPadding(dp(14), dp(16), dp(14), dp(16))
        isClickable = true; setOnClickListener { onClick() }
        addView(text(emoji, 20f, C.text))
        addView(text(label, 14f, C.text, bold = true), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10) })
    }

    private fun switchRow(parent: LinearLayout, title: String, desc: String, value: Boolean, onChange: (Boolean) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(text(title, 15f, C.text))
        texts.addView(text(desc, 12f, C.muted))
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        val sw = Switch(this).apply {
            isChecked = value
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(C.accent, Color.parseColor("#B8C2D6")))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.parseColor("#5A86E6"), Color.parseColor("#3A4660")))
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        parent.addView(row, lp(top = 10))
    }

    private fun segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; background = round(C.bg, 22); setPadding(dp(4), dp(4), dp(4), dp(4)) }
        val items = mutableListOf<TextView>()
        fun paint(sel: Int) = items.forEachIndexed { i, tv ->
            tv.background = if (i == sel) round(C.accent, 18) else null
            tv.setTextColor(if (i == sel) C.text else C.muted)
        }
        options.forEachIndexed { i, label ->
            val tv = text(label, 14f, C.muted, bold = true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { paint(i); onSelect(i) }
            }
            items += tv
            box.addView(tv, LinearLayout.LayoutParams(0, -2, 1f))
        }
        paint(selected.coerceAtLeast(0))
        return box
    }

    /** Seção que abre e fecha. Devolve (título, corpo). */
    private fun collapsible(title: String, startOpen: Boolean): Pair<TextView, LinearLayout> {
        val card = card()
        val header = text(title, 15f, C.text, bold = true)
        val arrow = text(if (startOpen) "▲" else "▼", 13f, C.muted)
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(header, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(arrow)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = if (startOpen) View.VISIBLE else View.GONE }
        top.setOnClickListener {
            val open = body.visibility != View.VISIBLE
            body.visibility = if (open) View.VISIBLE else View.GONE
            arrow.text = if (open) "▲" else "▼"
        }
        card.addView(top)
        card.addView(body)
        column.addView(card, lp(top = 22))
        return header to body
    }

    private fun dp(v: Int) = (this as android.content.Context).dp(v)
    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
}
