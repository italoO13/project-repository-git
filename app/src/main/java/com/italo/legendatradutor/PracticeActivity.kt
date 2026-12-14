package com.italo.legendatradutor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.italo.legendatradutor.core.AiPrompts

/**
 * Praticar com a IA do celular, a partir do que você assistiu:
 * resumo em inglês simples, 3 perguntas sobre o vídeo e diário de 2 frases.
 */
class PracticeActivity : Activity() {

    companion object {
        @Volatile var instance: PracticeActivity? = null
            private set
    }

    private val llm get() = Llm.get(this)
    private lateinit var listener: Listener
    private lateinit var column: LinearLayout
    private lateinit var summaryView: TextView
    private lateinit var questionsBox: LinearLayout
    private lateinit var diaryInput: EditText
    private lateinit var diaryView: TextView

    // Para os testes.
    var summaryText = ""
        private set
    var questions: List<String> = emptyList()
        private set
    val answerFeedback = mutableMapOf<Int, String>()
    var diaryFeedback = ""
        private set

    private var transcript = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        listener = Listener(this)
        transcript = SessionStore(this).lastSessionTranscript()
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(40))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0E1626")); addView(column) })
        column.addView(label("Praticar com a IA", 24f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) })
        if (!llm.isReady()) {
            column.addView(label("A IA ainda não está no celular. Baixe na tela inicial (2,6 GB, de preferência no Wi-Fi).", 15f, Color.parseColor("#FFB86B")))
            column.addView(smallButton("Ir para a tela inicial") { startActivity(Intent(this, MainActivity::class.java)) }, lp(8))
        }
        val count = transcript.lines().count { it.isNotBlank() }
        column.addView(label(
            if (count == 0) "Ainda não há frases do que você assistiu. Assista algo com o botão EN ligado e volte aqui."
            else "Base: as últimas $count frases que passaram pela sua tela.", 13f, Color.parseColor("#9FB3C8")), lp(4))

        // ---- resumo
        section("O que eu assisti")
        summaryView = label("", 15f)
        column.addView(smallButton("Resumir em inglês simples + 5 palavras") { summarize() }, lp(6))
        column.addView(summaryView, lp(6))

        // ---- perguntas
        section("3 perguntas sobre o vídeo")
        column.addView(smallButton("Gerar perguntas") { makeQuestions() }, lp(6))
        questionsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(questionsBox, lp(6))

        // ---- diário
        section("Diário de 2 frases")
        column.addView(label("Escreva (ou fale) duas frases em inglês sobre o seu dia. A IA corrige com gentileza.", 13f, Color.parseColor("#9FB3C8")))
        diaryInput = input("Today I watched…")
        column.addView(diaryInput, lp(6))
        diaryView = label("", 15f)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(smallButton("🎤 Falar") { dictate(diaryInput) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        row.addView(smallButton("Corrigir") { correctDiary(diaryInput.text.toString()) }, LinearLayout.LayoutParams(0, -2, 1f))
        column.addView(row, lp(6))
        column.addView(diaryView, lp(6))
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        listener.stop()
        llm.cancel()
        if (OverlayService.instance == null) Llm.release()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ ações (públicas para os testes)

    fun summarize() {
        if (transcript.isBlank()) { summaryView.text = "Sem frases ainda."; return }
        stream(summaryView, AiPrompts.summary(transcript)) { summaryText = it }
    }

    fun makeQuestions() {
        if (transcript.isBlank()) { questionsBox.removeAllViews(); questionsBox.addView(label("Sem frases ainda.", 14f)); return }
        questionsBox.removeAllViews()
        val status = label("…", 14f)
        questionsBox.addView(status)
        llm.generate(AiPrompts.questions(transcript),
            onStatus = { status.text = it },
            onChunk = { },
            onDone = { full, error ->
                if (error != null) { status.text = error; return@generate }
                questions = AiPrompts.parseQuestions(full)
                questionsBox.removeAllViews()
                if (questions.isEmpty()) questionsBox.addView(label("A IA não devolveu perguntas. Tente de novo.", 14f))
                questions.forEachIndexed { i, q -> questionsBox.addView(questionCard(i, q), lp(8)) }
            })
    }

    fun checkAnswer(index: Int, answer: String, out: TextView? = null) {
        val q = questions.getOrNull(index) ?: return
        val view = out ?: label("", 14f)
        stream(view, AiPrompts.checkAnswer(transcript, q, answer)) { answerFeedback[index] = it }
    }

    fun correctDiary(text: String) {
        if (text.isBlank()) { diaryView.text = "Escreva alguma coisa primeiro 🙂"; return }
        stream(diaryView, AiPrompts.diary(text)) { diaryFeedback = it }
    }

    // ------------------------------------------------------------------ pedacinhos

    private fun questionCard(i: Int, q: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBackground(Color.parseColor("#1A2740"), dp(12).toFloat())
        setPadding(dp(12), dp(10), dp(12), dp(10))
        addView(label("${i + 1}. $q", 16f, Color.parseColor("#FFD166")))
        val answer = input("Your answer…")
        addView(answer)
        val feedback = label("", 14f)
        val row = LinearLayout(this@PracticeActivity).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(smallButton("🎤 Falar") { dictate(answer) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        row.addView(smallButton("Corrigir") { checkAnswer(i, answer.text.toString(), feedback) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(row)
        addView(feedback)
    }

    private fun stream(view: TextView, prompt: String, onFinal: (String) -> Unit) {
        view.text = "…"
        var started = false
        llm.generate(prompt,
            onStatus = { if (!started) view.text = it },
            onChunk = { if (!started) { started = true; view.text = "" }; view.append(it) },
            onDone = { full, error ->
                if (error != null) view.text = error
                else { view.text = full.trim(); onFinal(full.trim()) }
            })
    }

    private fun dictate(target: EditText) {
        target.hint = "Ouvindo…"
        listener.listen(onPartial = { target.setText(it) }, onResult = { text, error ->
            target.hint = error ?: "Fale de novo"
            if (text.isNotBlank()) target.setText(text)
        })
    }

    private fun input(hint: String) = EditText(this).apply {
        this.hint = hint
        setHintTextColor(Color.GRAY)
        setTextColor(Color.WHITE)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        minLines = 2
    }

    private fun section(title: String) {
        column.addView(label(title, 18f, Color.parseColor("#FFD166")).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) }, lp(24))
    }

    private fun label(text: String, size: Float, color: Int = Color.WHITE) = (this as android.content.Context).label(text, size, color)
    private fun smallButton(text: String, onClick: (View) -> Unit) = (this as android.content.Context).smallButton(text, onClick)
    private fun dp(v: Int) = (this as android.content.Context).dp(v)
    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
}
