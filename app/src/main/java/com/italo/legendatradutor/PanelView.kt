package com.italo.legendatradutor

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.italo.legendatradutor.core.FalseCognates
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.HintPick
import com.italo.legendatradutor.core.LearnerLevel
import com.italo.legendatradutor.core.Idioms
import com.italo.legendatradutor.core.ShadowResult
import com.italo.legendatradutor.core.WordDiff
import com.italo.legendatradutor.core.PanelMode
import com.italo.legendatradutor.core.PanelState
import com.italo.legendatradutor.core.Tokenizer
import com.italo.legendatradutor.core.WordInsights

/**
 * O painel que aparece embaixo do vídeo. Só desenha o [PanelState];
 * as ações voltam para o serviço pelo [Actions].
 */
class PanelView(context: Context, private val actions: Actions) : ScrollView(context) {

    interface Actions {
        fun translate(text: String, onResult: (String?) -> Unit)
        fun savedWords(): Set<String>
        /** Dicas da frase no nível de inglês escolhido (e no que você já sabe). */
        fun hints(sentence: String): HintPick
        fun learnerLevel(): LearnerLevel
        fun onCycleLearnerLevel()
        /** "✓ Já sei" na palavra selecionada. */
        fun onKnowWord()
        fun onWord(word: String)
        fun onSaveWord()
        fun onReveal()
        fun onOlder()
        fun onNewer()
        fun onScreenText()
        fun onPickBlock(index: Int)
        fun onBackToSubtitles()
        fun onExplain()
        fun onSimplify()
        fun onGrammar()
        fun onShadow()
        fun onSpeak()
        fun onRewind()
        fun onContinue()
        fun onCycleLevel()
        /** Do cartão rápido para o painel completo. */
        fun onExpand()
        /** Pergunta pronta (um toque) para a IA. */
        fun onAsk(question: String)
        /** Abre a caixinha para escrever/falar uma pergunta. */
        fun onAskCustom()
        /** Você tocou no cartão: para a volta automática. */
        fun onPanelTouched() {}
    }

    /** Cartão rápido (só a tradução) ou painel completo. */
    var compact = true
    /** Altura máxima em pixels (o serviço calcula para não cobrir o vídeo). */
    var maxHeightPx = 0

    private val header = context.label("", 12f, Color.parseColor("#9FB3C8"))
    private val sentenceView = TextView(context).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
        setLineSpacing(0f, 1.15f)
        movementMethod = LinkMovementMethod.getInstance()
        highlightColor = Color.TRANSPARENT
    }
    private val hintsView = context.label("", 15f, Color.parseColor("#FFD166"))
    private val revealButton = context.smallButton("Ver tradução da frase") { actions.onReveal() }
    /** No cartão rápido o "ver frase" fica junto dos outros botões, para o cartão não crescer. */
    private val quickReveal = context.smallButton("Ver frase") { actions.onReveal() }
    private val translationView = context.label("", 17f, Color.parseColor("#D7E3F4"))
    private val wordRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private val wordView = context.label("", 15f, Color.parseColor("#8EE3C8"))
    private val saveButton = context.smallButton("★ Salvar") { actions.onSaveWord() }
    private val knowButton = context.smallButton("✓ Já sei") { actions.onKnowWord() }
    private val idiomsView = context.label("", 14f, Color.parseColor("#7FD8FF"))
    private val aiView = context.label("", 14f, Color.parseColor("#E9D8FD"))
    private val falseFriendsView = context.label("", 14f, Color.parseColor("#FFB86B"))
    private val shadowView = context.label("", 16f, Color.WHITE)
    private val blocksBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private val olderButton = context.smallButton("‹ Anterior") { actions.onOlder() }
    private val newerButton = context.smallButton("Próxima ›") { actions.onNewer() }
    private val speakButton = context.smallButton("🔊 Lento") { actions.onSpeak() }
    private val explainButton = context.smallButton("💡 Explicar (IA)") { actions.onExplain() }
    private val simplifyButton = context.smallButton("🟢 Inglês simples") { actions.onSimplify() }
    private val grammarButton = context.smallButton("📘 Gramática") { actions.onGrammar() }
    private val askButton = context.smallButton("❓ Perguntar à IA") { askOpen = !askOpen; renderAsk() }
    private val askBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private var askOpen = false
    private var askWord: String? = null
    private val shadowButton = context.smallButton("🎤 Repetir") { actions.onShadow() }
    private val screenButton = context.smallButton("📄 Texto da tela") { actions.onScreenText() }
    private val backButton = context.smallButton("‹ Voltar à legenda") { actions.onBackToSubtitles() }
    private val levelButton = context.smallButton("") { actions.onCycleLevel() }
    private val englishButton = context.smallButton("") { actions.onCycleLearnerLevel() }
    private val coverageView = context.label("", 12f, Color.parseColor("#9FB3C8"))
    private var shownLevel: LearnerLevel? = null
    private val rewindButton = context.smallButton("⟲ Frase") { actions.onRewind() }
    private val continueButton = context.smallButton("Continuar ▶") { actions.onContinue() }.apply {
        background = roundedBackground(Color.parseColor("#2E7D32"), context.dp(18).toFloat())
        setTypeface(typeface, Typeface.BOLD)
    }
    // Botões do cartão rápido
    private val moreButton = context.smallButton("⤢ Mais") { actions.onExpand() }
    private val quickRewind = context.smallButton("⟲ Frase") { actions.onRewind() }
    private val quickContinue = context.smallButton("▶") { actions.onContinue() }.apply {
        background = roundedBackground(Color.parseColor("#2E7D32"), context.dp(18).toFloat())
    }
    private lateinit var row1Scroll: View
    private lateinit var row2: View
    private lateinit var quickRow: View
    /** Barrinha da volta automática (encolhe até o vídeo voltar). */
    private val countdown = android.widget.ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000; progress = 0; visibility = View.GONE
        progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#2FBF71"))
    }
    private var countdownAnim: android.animation.ValueAnimator? = null
    /** true enquanto a contagem está rodando (para testes). */
    val countingDown get() = countdown.visibility == View.VISIBLE

    // Para os testes e para não aplicar tradução velha numa frase nova.
    var shownSentence: String? = null
        private set
    var shownTranslation: String? = null
        private set
    var shownHints: String = ""
        private set
    var highlightedSaved: List<String> = emptyList()
        private set
    var shownWordMeaning: String? = null
        private set
    var shownAi: String = ""
        private set
    var shownFalseFriends: List<String> = emptyList()
        private set
    var shownShadow: String = ""
        private set
    var shownIdioms: List<String> = emptyList()
        private set
    init {
        isFillViewport = false
        background = roundedBackground(Color.parseColor("#F2101828"), context.dp(18).toFloat())
        val pad = context.dp(14)
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        fun gap(v: View, top: Int = 6) = column.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(top) })

        column.addView(countdown, LinearLayout.LayoutParams(-1, context.dp(3)).apply { bottomMargin = context.dp(4) })
        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(header, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(englishButton, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        top.addView(levelButton)
        gap(top, 0)
        gap(sentenceView, 8)
        gap(idiomsView, 4)
        gap(falseFriendsView, 4)
        gap(hintsView)
        gap(coverageView, 2)
        column.addView(revealButton, LinearLayout.LayoutParams(-2, -2).apply { topMargin = context.dp(6) })
        gap(translationView)
        wordRow.addView(wordView, LinearLayout.LayoutParams(0, -2, 1f))
        wordRow.addView(knowButton, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        wordRow.addView(saveButton)
        gap(wordRow, 8)
        gap(shadowView, 8)
        gap(askBox, 6)
        gap(aiView, 8)
        gap(blocksBox, 4)

        val row1 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(olderButton, newerButton, askButton, simplifyButton, shadowButton, speakButton, explainButton, grammarButton, screenButton, backButton).forEach {
            row1.addView(it, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        }
        row1Scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(row1) }
        gap(row1Scroll, 10)

        val r2 = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        r2.addView(rewindButton, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = context.dp(8) })
        r2.addView(continueButton, LinearLayout.LayoutParams(0, -2, 2f))
        row2 = r2
        gap(r2, 8)

        val q = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        q.addView(quickReveal, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        q.addView(moreButton, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        q.addView(quickRewind, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(6) })
        q.addView(quickContinue, LinearLayout.LayoutParams(context.dp(56), -2))
        quickRow = q
        gap(q, 6)
        addView(column)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxH = if (maxHeightPx > 0) maxHeightPx else (resources.displayMetrics.heightPixels * 0.62f).toInt()
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST))
    }

    private fun applyMode() {
        row1Scroll.visibility = if (compact) View.GONE else View.VISIBLE
        row2.visibility = if (compact) View.GONE else View.VISIBLE
        quickRow.visibility = if (compact) View.VISIBLE else View.GONE
        levelButton.visibility = if (compact) View.GONE else View.VISIBLE
        englishButton.visibility = levelButton.visibility
        header.visibility = if (compact) View.GONE else View.VISIBLE
        sentenceView.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 21f)
        translationView.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (compact) 16f else 17f)
        background = roundedBackground(Color.parseColor(if (compact) "#E6101828" else "#F2101828"), context.dp(18).toFloat())
    }

    fun render(state: PanelState, statusNote: String? = null) {
        applyMode()
        val sentence = state.current()
        levelButton.text = when (state.level) {
            HelpLevel.HINTS_FIRST -> "Ajuda: dica"
            HelpLevel.LIVE_HINTS -> "Ajuda: dica ao vivo"
            HelpLevel.FULL -> "Ajuda: frase"
            HelpLevel.TIRED -> "Ajuda: cansado"
        }
        val learner = actions.learnerLevel()
        englishButton.text = "Inglês: ${learner.label.lowercase()}"
        if (learner != shownLevel) { shownLevel = learner; shownHints = "" }
        header.text = statusNote ?: when {
            state.mode == PanelMode.SCREEN_TEXT -> "Texto da tela — toque num trecho"
            state.fromMemory -> "A legenda já tinha sumido — última frase lida"
            sentence == null -> "Não achei legenda na tela"
            else -> "Legenda"
        }

        val screenMode = state.mode == PanelMode.SCREEN_TEXT
        olderButton.visibility = if (!screenMode) View.VISIBLE else View.GONE
        newerButton.visibility = if (!screenMode) View.VISIBLE else View.GONE
        olderButton.isEnabled = state.canGoOlder; olderButton.alpha = if (state.canGoOlder) 1f else 0.4f
        newerButton.isEnabled = state.canGoNewer; newerButton.alpha = if (state.canGoNewer) 1f else 0.4f
        screenButton.visibility = if (!screenMode) View.VISIBLE else View.GONE
        backButton.visibility = if (screenMode) View.VISIBLE else View.GONE
        renderBlocks(state)

        if (sentence == null) {
            shownSentence = null; shownTranslation = null; shownHints = ""
            sentenceView.text = if (screenMode) "" else "Toque em ‹ Anterior para ver frases antigas, ou em 📄 Texto da tela."
            sentenceView.visibility = if (screenMode) View.GONE else View.VISIBLE
            listOf(hintsView, coverageView, revealButton, quickReveal, translationView, wordRow, aiView, falseFriendsView, shadowView, idiomsView).forEach { it.visibility = View.GONE }
            listOf(simplifyButton, shadowButton, speakButton, explainButton, grammarButton).forEach { it.isEnabled = false; it.alpha = 0.4f }
            return
        }
        sentenceView.visibility = View.VISIBLE
        listOf(simplifyButton, shadowButton, speakButton, explainButton, grammarButton).forEach { it.isEnabled = true; it.alpha = 1f }
        val sentenceChanged = sentence != shownSentence
        shownSentence = sentence
        if (sentenceChanged) {
            askOpen = false
            shownTranslation = null; shownHints = ""; shownAi = ""; aiView.text = ""
            shownShadow = ""; shadowView.text = ""
        }
        shadowView.visibility = if (shownShadow.isEmpty()) View.GONE else View.VISIBLE

        // Expressões (lista offline): o tradutor costuma errar essas ao pé da letra.
        val idioms = Idioms.find(sentence)
        shownIdioms = idioms.map { it.phrase }
        idiomsView.text = idioms.joinToString("\n") { Idioms.describe(it) }
        idiomsView.visibility = if (idioms.isEmpty()) View.GONE else View.VISIBLE

        // Falsos amigos (lista fixa, sem IA)
        val friends = FalseCognates.find(sentence)
        shownFalseFriends = friends.map { it.word }
        falseFriendsView.text = friends.joinToString("\n") { FalseCognates.describe(it) }
        falseFriendsView.visibility = if (friends.isEmpty()) View.GONE else View.VISIBLE

        val saved = actions.savedWords()
        val pick = if (state.showFullTranslation) null else actions.hints(sentence)
        val hard = pick?.words.orEmpty()
        coverageView.visibility = if (pick == null) View.GONE else View.VISIBLE
        if (pick != null) coverageView.text =
            if (pick.tough) "Frase puxada: você entende ~${pick.coverage}% sozinho. Vale ver a frase inteira."
            else "Você entende ~${pick.coverage}% sozinho. Tente antes de ver a frase."
        sentenceView.text = buildSentence(sentence, saved, hard.toSet(), state.selectedWord)
        highlightedSaved = WordInsights.savedIn(sentence, saved)

        // Etapa 1: só palavras difíceis
        if (!state.showFullTranslation) {
            hintsView.visibility = View.VISIBLE
            revealButton.visibility = if (compact) View.GONE else View.VISIBLE
            quickReveal.visibility = if (compact) View.VISIBLE else View.GONE
            translationView.visibility = View.GONE
            if (hard.isEmpty()) {
                hintsView.text = "Sem palavras difíceis aqui. Tente entender e depois veja a frase."
                shownHints = hintsView.text.toString()
            } else if (sentenceChanged || shownHints.isEmpty()) {
                hintsView.text = hard.joinToString("   ") { "$it → …" }
                val results = LinkedHashMap<String, String>()
                hard.forEach { w ->
                    actions.translate(w) { t ->
                        if (shownSentence != sentence) return@translate
                        results[w] = t ?: "?"
                        hintsView.text = hard.joinToString("   ") { "$it → ${results[it] ?: "…"}" }
                        shownHints = hintsView.text.toString()
                    }
                }
            }
        } else {
            hintsView.visibility = View.GONE
            revealButton.visibility = View.GONE
            quickReveal.visibility = View.GONE
            translationView.visibility = View.VISIBLE
            if (shownTranslation == null) {
                translationView.text = if (TranslatorHelper.modelReady) "Traduzindo…"
                    else "Baixando o tradutor (30 MB, só na primeira vez)…"
                actions.translate(sentence) { t ->
                    if (shownSentence != sentence) return@translate
                    shownTranslation = t ?: "Não consegui traduzir (o tradutor ainda está baixando?)"
                    translationView.text = shownTranslation
                }
            } else {
                translationView.text = shownTranslation
            }
        }

        // Palavra escolhida
        val word = state.selectedWord
        if (word == null) {
            wordRow.visibility = View.GONE
            shownWordMeaning = null
        } else {
            wordRow.visibility = View.VISIBLE
            val already = WordInsights.isSaved(word, saved)
            saveButton.text = if (already) "✓ Salva" else "★ Salvar"
            saveButton.isEnabled = !already
            if (shownWordMeaning?.startsWith("$word:") != true) {
                wordView.text = "$word: …"
                actions.translate(word) { t ->
                    if (state.selectedWord != word || shownSentence != sentence) return@translate
                    shownWordMeaning = "$word: ${t ?: "?"}"
                    wordView.text = shownWordMeaning
                }
            }
        }
        aiView.visibility = if (shownAi.isEmpty()) View.GONE else View.VISIBLE
        askWord = state.selectedWord
        renderAsk()
    }

    /** Perguntas prontas (com a palavra tocada) + "escrever/falar minha pergunta". */
    private fun renderAsk() {
        askBox.removeAllViews()
        if (!askOpen || compact || shownSentence == null) { askBox.visibility = View.GONE; return }
        askBox.visibility = View.VISIBLE
        askBox.addView(context.label("Toque numa pergunta ou escreva a sua:", 12f, Color.parseColor("#9FB3C8")))
        com.italo.legendatradutor.core.AiPrompts.quickQuestions(askWord).forEach { q ->
            askBox.addView(context.smallButton(q) { askOpen = false; renderAsk(); actions.onAsk(q) }.apply {
                background = roundedBackground(Color.parseColor("#2A2350"), context.dp(14).toFloat())
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(4) })
        }
        askBox.addView(context.smallButton("✍  Escrever ou falar minha pergunta") { askOpen = false; renderAsk(); actions.onAskCustom() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(6) })
    }

    /** Perguntas mostradas agora (para testes). */
    fun askOptionsForTest(): List<String> = if (askBox.visibility == View.VISIBLE)
        (0 until askBox.childCount).mapNotNull { (askBox.getChildAt(it) as? Button)?.text?.toString() } else emptyList()

    fun openAskForTest() { askOpen = true; renderAsk() }

    private fun renderBlocks(state: PanelState) {
        blocksBox.removeAllViews()
        if (state.mode != PanelMode.SCREEN_TEXT) { blocksBox.visibility = View.GONE; return }
        blocksBox.visibility = View.VISIBLE
        if (state.screenBlocks.isEmpty()) {
            blocksBox.addView(context.label("Não achei texto em inglês na tela.", 14f, Color.LTGRAY))
            return
        }
        state.screenBlocks.forEachIndexed { i, text ->
            val picked = state.current() == text
            val item = context.label(text, 14f, if (picked) Color.WHITE else Color.parseColor("#C9D6E3")).apply {
                background = roundedBackground(Color.parseColor(if (picked) "#3A4F7A" else "#22304A"), context.dp(10).toFloat())
                setPadding(context.dp(10), context.dp(6), context.dp(10), context.dp(6))
                maxLines = if (picked) 6 else 2
                setOnClickListener { actions.onPickBlock(i) }
            }
            blocksBox.addView(item, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(4) })
        }
    }

    private fun buildSentence(sentence: String, saved: Set<String>, hard: Set<String>, selected: String?): SpannableString {
        val s = SpannableString(sentence)
        for (token in Tokenizer.words(sentence)) {
            val norm = Tokenizer.normalize(token.word)
            val isSaved = WordInsights.isSaved(token.word, saved)
            val isHard = norm in hard
            s.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) = actions.onWord(token.word)
                override fun updateDrawState(ds: TextPaint) { ds.isUnderlineText = false }
            }, token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            when {
                norm == selected -> s.setSpan(BackgroundColorSpan(Color.parseColor("#3D6BE0")), token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                isSaved -> s.setSpan(BackgroundColorSpan(Color.parseColor("#1F7A4D")), token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (isHard) {
                s.setSpan(UnderlineSpan(), token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.setSpan(ForegroundColorSpan(Color.parseColor("#FFD166")), token.start, token.end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return s
    }

    fun setAi(text: String, append: Boolean) {
        shownAi = if (append) shownAi + text else text
        aiView.text = shownAi
        aiView.visibility = if (shownAi.isEmpty()) View.GONE else View.VISIBLE
    }

    /** Resultado do "🎤 Repetir": palavras certas em verde, erradas em vermelho. */
    fun setShadow(result: ShadowResult?, status: String?) {
        if (result == null) {
            shownShadow = status ?: ""
            shadowView.text = shownShadow
        } else {
            val words = result.words.joinToString(" ") { it.word }
            val feedback = WordDiff.feedback(result)
            val sp = SpannableString(words + "\n" + feedback)
            var pos = 0
            for (w in result.words) {
                val color = Color.parseColor(if (w.ok) "#7EE2A8" else "#FF7B7B")
                sp.setSpan(ForegroundColorSpan(color), pos, pos + w.word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                if (!w.ok) sp.setSpan(UnderlineSpan(), pos, pos + w.word.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                pos += w.word.length + 1
            }
            shownShadow = "🎤 " + feedback
            shadowView.text = sp
        }
        shadowView.visibility = if (shownShadow.isEmpty()) View.GONE else View.VISIBLE
    }

    fun startCountdown(ms: Long) {
        countdownAnim?.cancel()
        countdown.visibility = View.VISIBLE
        countdownAnim = android.animation.ValueAnimator.ofInt(1000, 0).apply {
            duration = ms
            addUpdateListener { countdown.progress = it.animatedValue as Int }
            start()
        }
    }

    fun stopCountdown() {
        countdownAnim?.cancel(); countdownAnim = null
        countdown.visibility = View.GONE
    }

    /** Qualquer toque no cartão = você quer mais tempo: a volta automática para. */
    override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN && countingDown) actions.onPanelTouched()
        return super.onInterceptTouchEvent(ev)
    }

    fun buttonsForTest(): Map<String, Button> = mapOf(
        "reveal" to revealButton, "save" to saveButton, "older" to olderButton, "rewind" to rewindButton, "continue" to continueButton,
    )
}
