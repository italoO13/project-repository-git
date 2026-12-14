package com.italo.legendatradutor

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import com.italo.legendatradutor.core.AiPrompts
import com.italo.legendatradutor.core.HelpLevel
import com.italo.legendatradutor.core.HintPick
import com.italo.legendatradutor.core.LearnerLevel
import com.italo.legendatradutor.core.PanelState
import com.italo.legendatradutor.core.WordDiff

/**
 * "Selecionar texto → Traduzir com Legenda" (e "Compartilhar → Legenda Tradutor"):
 * abre o mesmo painel por cima do app em que você está, sem sair dele.
 */
class TranslateTextActivity : Activity(), PanelView.Actions {

    companion object {
        @Volatile var instance: TranslateTextActivity? = null
            private set
    }

    private lateinit var prefs: Prefs
    private lateinit var vocab: VocabStore
    private lateinit var translator: TranslatorHelper
    private lateinit var speaker: Speaker
    private lateinit var listener: Listener
    private val llm get() = Llm.get(this)
    val state = PanelState(HelpLevel.FULL)
    lateinit var panel: PanelView
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this); vocab = VocabStore(this); translator = TranslatorHelper()
        speaker = Speaker(this); listener = Listener(this)
        val text = (intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
            ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (text.isEmpty()) { finish(); return }
        state.level = if (prefs.helpLevel == HelpLevel.HINTS_FIRST || prefs.helpLevel == HelpLevel.LIVE_HINTS) HelpLevel.HINTS_FIRST else HelpLevel.FULL
        state.open(listOf(text.take(600)), readNow = true)
        panel = PanelView(this, this).apply { compact = false }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(90, 0, 0, 0))
            setOnClickListener { finish() } // tocar fora fecha
        }
        root.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply {
            setMargins(dp(6), 0, dp(6), dp(6))
        })
        setContentView(root)
        panel.render(state, "Texto selecionado")
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        llm.cancel(); listener.stop(); speaker.shutdown(); translator.close()
        if (OverlayService.instance == null) Llm.release()
        super.onDestroy()
    }

    private fun rerender() = panel.render(state, "Texto selecionado")

    override fun translate(text: String, onResult: (String?) -> Unit) = translator.translate(text, onResult)
    override fun savedWords(): Set<String> = vocab.savedWords()
    override fun hints(sentence: String): HintPick = WordStatsStore.get(this).hints(sentence)
    override fun learnerLevel(): LearnerLevel = prefs.learnerLevel
    override fun onCycleLearnerLevel() { prefs.learnerLevel = prefs.learnerLevel.next(); rerender() }
    override fun onKnowWord() {
        val w = state.selectedWord ?: return
        WordStatsStore.get(this).markKnown(w); WordStatsStore.get(this).flush()
        Toast.makeText(this, "Ok! “$w” não aparece mais como dica", Toast.LENGTH_SHORT).show()
        state.select(w); rerender()
    }

    override fun onWord(word: String) {
        state.select(word); rerender()
        val selected = state.selectedWord ?: return
        val sentence = state.current() ?: return
        translator.translate(selected) { m -> translator.translate(sentence) { t ->
            if (vocab.recordLookup(prefs, selected, m ?: "", sentence, t ?: "")) {
                Toast.makeText(this, "“$selected” virou palavra teimosa: salva para revisar", Toast.LENGTH_SHORT).show(); rerender()
            }
        } }
    }

    override fun onSaveWord() {
        val word = state.selectedWord ?: return
        val sentence = state.current() ?: return
        translator.translate(word) { m -> translator.translate(sentence) { t ->
            vocab.save(word, m ?: "", sentence, t ?: "")
            Toast.makeText(this, "Salva: $word", Toast.LENGTH_SHORT).show()
            WordWidget.refresh(this)
            rerender()
        } }
    }

    override fun onReveal() { state.reveal(); rerender() }
    override fun onOlder() {}
    override fun onNewer() {}
    override fun onScreenText() { Toast.makeText(this, "Aqui o texto já é o que você selecionou", Toast.LENGTH_SHORT).show() }
    override fun onPickBlock(index: Int) {}
    override fun onBackToSubtitles() {}

    private fun runAi(icon: String, prompt: String, finalize: ((String) -> String)? = null) {
        panel.setAi("$icon …", false)
        var started = false
        llm.generate(prompt,
            onStatus = { if (!started) panel.setAi("$icon $it", false) },
            onChunk = { if (!started) { started = true; panel.setAi("$icon ", false) }; panel.setAi(it, true) },
            onDone = { full, error ->
                when {
                    error != null -> panel.setAi("$icon $error", false)
                    finalize != null -> panel.setAi("$icon " + finalize(full), false)
                    !started -> panel.setAi("$icon " + full.trim(), false)
                }
            })
    }

    override fun onExplain() { state.current()?.let { runAi("💡", AiPrompts.explain(it, state.selectedWord)) } }
    override fun onSimplify() { state.current()?.let { runAi("🟢", AiPrompts.simplify(it)) { r -> AiPrompts.oneSentence(r) } } }
    override fun onGrammar() { state.current()?.let { runAi("📘", AiPrompts.grammar(it)) } }
    override fun onSpeak() { state.current()?.let { speaker.speakSlow(it) } }

    override fun onShadow() {
        val sentence = state.current() ?: return
        panel.setShadow(null, "🎤 Fale a frase em inglês…")
        listener.listen(onPartial = { panel.setShadow(null, "🎤 $it") }, onResult = { text, error ->
            if (error != null) panel.setShadow(null, "🎤 $error") else panel.setShadow(WordDiff.compare(sentence, text), null)
        })
    }

    override fun onExpand() {}
    override fun onAsk(question: String) { state.current()?.let { runAi("❓", AiPrompts.ask(it, state.selectedWord, question)) } }
    override fun onAskCustom() { state.current()?.let { AskActivity.open(this, it, state.selectedWord) } }
    override fun onRewind() = finish()
    override fun onContinue() = finish()
    override fun onCycleLevel() {
        state.level = if (state.level == HelpLevel.HINTS_FIRST) HelpLevel.FULL else HelpLevel.HINTS_FIRST
        rerender()
    }

    private fun dp(v: Int) = (this as android.content.Context).dp(v)
}
