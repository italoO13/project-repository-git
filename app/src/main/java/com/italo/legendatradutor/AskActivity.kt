package com.italo.legendatradutor

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.italo.legendatradutor.core.AiPrompts

/** Caixinha por cima do vídeo para escrever (ou falar) uma dúvida sobre a frase. A IA responde em português. */
class AskActivity : Activity() {

    companion object {
        const val EXTRA_SENTENCE = "sentence"
        const val EXTRA_WORD = "word"
        @Volatile var instance: AskActivity? = null
            private set

        fun open(context: Context, sentence: String, word: String?) {
            context.startActivity(Intent(context, AskActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_SENTENCE, sentence)
                .putExtra(EXTRA_WORD, word))
        }
    }

    private val llm get() = Llm.get(this)
    private lateinit var listener: Listener
    private lateinit var input: EditText
    private lateinit var answer: TextView
    private var sentence = ""
    private var word: String? = null
    /** Última resposta completa (para testes). */
    var lastAnswer = ""
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sentence = intent.getStringExtra(EXTRA_SENTENCE).orEmpty()
        word = intent.getStringExtra(EXTRA_WORD)
        if (sentence.isBlank()) { finish(); return }
        listener = Listener(this)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(Color.parseColor("#F2101828"), dp(18).toFloat())
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        card.addView(label("❓ Pergunte à IA", 17f, Color.parseColor("#FFD166")).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) })
        card.addView(label("“$sentence”" + (word?.let { "\nPalavra: $it" } ?: ""), 13f, Color.parseColor("#C9D6E3")).apply { setPadding(0, dp(6), 0, dp(6)) })
        input = EditText(this).apply {
            hint = "Ex.: quando usar ${word?.let { "“$it”" } ?: "isso"}?"
            setHintTextColor(Color.GRAY); setTextColor(Color.WHITE)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { ask(text.toString()); true } else false }
        }
        card.addView(input)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(smallButton("🎤 Falar") { dictate() }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
        row.addView(smallButton("Perguntar") { ask(input.text.toString()) }, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(row)
        answer = label("", 15f, Color.parseColor("#E9D8FD")).apply { setPadding(0, dp(10), 0, 0); setTextIsSelectable(true) }
        card.addView(ScrollView(this).apply { addView(answer) }, LinearLayout.LayoutParams(-1, -2))
        card.addView(smallButton("Fechar") { finish() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val root = FrameLayout(this).apply { setBackgroundColor(Color.argb(110, 0, 0, 0)); setOnClickListener { finish() } }
        root.addView(card, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(8), 0, dp(8), dp(8)) })
        card.setOnClickListener { } // tocar no cartão não fecha
        setContentView(root)
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        if (::listener.isInitialized) listener.stop()
        llm.cancel()
        super.onDestroy()
    }

    /** Pergunta (também usado pelos testes). */
    fun ask(question: String) {
        if (question.isBlank()) { answer.text = "Escreva ou fale sua dúvida primeiro 🙂"; return }
        answer.text = "…"
        var started = false
        llm.generate(AiPrompts.ask(sentence, word, question),
            onStatus = { if (!started) answer.text = it },
            onChunk = { if (!started) { started = true; answer.text = "" }; answer.append(it) },
            onDone = { full, error ->
                if (error != null) answer.text = error
                else { lastAnswer = full.trim(); answer.text = lastAnswer }
            })
    }

    private fun dictate() {
        input.hint = "Ouvindo… (pode falar em português)"
        listener.listen(onPartial = { input.setText(it) }, onResult = { text, error ->
            input.hint = error ?: "Fale de novo"
            if (text.isNotBlank()) { input.setText(text); ask(text) }
        }, language = "pt-BR")
    }

    private fun label(text: String, size: Float, color: Int) = (this as Context).label(text, size, color)
    private fun smallButton(text: String, onClick: (android.view.View) -> Unit) = (this as Context).smallButton(text, onClick)
    private fun dp(v: Int) = (this as Context).dp(v)
}
