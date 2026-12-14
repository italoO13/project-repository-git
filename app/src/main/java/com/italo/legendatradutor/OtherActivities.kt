package com.italo.legendatradutor

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.italo.legendatradutor.core.AiPrompts
import com.italo.legendatradutor.core.ReviewScheduler
import com.italo.legendatradutor.core.VocabEntry

private fun Activity.page(build: (LinearLayout) -> Unit) {
    val column = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(24), dp(18), dp(40))
    }
    build(column)
    setContentView(ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0E1626")); addView(column) })
}

private fun Context.title(text: String) = label(text, 24f).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) }

/** Lista das palavras salvas, com exportação para o Anki. */
class VocabActivity : Activity() {

    override fun onResume() { super.onResume(); render() }

    private fun render(): Unit = page { col ->
        val store = VocabStore(this)
        val all = store.all().sortedByDescending { it.savedAt }
        col.addView(title("Vocabulário (${all.size})"))
        col.addView(label("Verde no painel = palavra que você já salvou. ⚑ = teimosa (consultou 3+ vezes).", 13f, Color.parseColor("#9FB3C8")))
        col.addView(smallButton("Exportar para o Anki (compartilhar)") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, store.exportForAnki())
                putExtra(Intent.EXTRA_SUBJECT, "vocabulario.txt")
            }, "Exportar vocabulário"))
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        if (all.isEmpty()) col.addView(label("\nNada salvo ainda. No painel, toque numa palavra e em ★ Salvar.", 15f, Color.LTGRAY))
        // Agrupado por vídeo/série, com revisão só daquele grupo.
        com.italo.legendatradutor.core.VocabCodec.bySource(all).forEach { (src, entries) ->
            val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            head.addView(label("🎬 $src (${entries.size})", 16f, Color.parseColor("#FFD166")).apply { setTypeface(typeface, android.graphics.Typeface.BOLD) },
                LinearLayout.LayoutParams(0, -2, 1f))
            if (src != "Outros") head.addView(smallButton("Revisar") {
                startActivity(Intent(this, ReviewActivity::class.java).putExtra(ReviewActivity.EXTRA_SOURCE, src))
            })
            col.addView(head, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })
            entries.forEach { e -> col.addView(card(e, store), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }
        }
    }

    private fun card(e: VocabEntry, store: VocabStore): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundedBackground(Color.parseColor("#1A2740"), dp(12).toFloat())
        setPadding(dp(12), dp(10), dp(12), dp(10))
        addView(label((if (e.stubborn) "⚑ " else "") + "${e.word} — ${e.meaning}", 17f, Color.parseColor("#8EE3C8")))
        addView(label("“${e.sentence}”", 14f, Color.WHITE))
        if (e.sentenceTranslation.isNotBlank()) addView(label(e.sentenceTranslation, 13f, Color.parseColor("#9FB3C8")))
        addView(label("Caixa ${e.box} · consultas ${e.lookups}", 12f, Color.GRAY))
        addView(smallButton("Apagar") { store.remove(e); render() }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
    }
}

/** Flashcards dentro do app (o mesmo da notificação, com mais calma). */
class ReviewActivity : Activity() {

    companion object {
        /** Revisar só as palavras de um vídeo/série. */
        const val EXTRA_SOURCE = "source"
        @Volatile var instance: ReviewActivity? = null
            private set
    }

    private var source: String? = null

    private var queue: MutableList<VocabEntry> = mutableListOf()
    private var showingBack = false
    private var knewCount = 0
    /** Quantas palavras há para revisar (para testes). */
    fun remaining() = queue.size

    /** Exemplo novo criado pela IA para a palavra atual (inglês, português). Público para os testes. */
    var newExample: Pair<String, String>? = null
        private set
    private var exampleStatus = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        source = intent.getStringExtra(EXTRA_SOURCE)
        val all = VocabStore(this).all()
        queue = (source?.let { src -> all.filter { it.source == src }.sortedByDescending { it.savedAt } }
            ?: ReviewScheduler.pick(all, System.currentTimeMillis(), n = 20)).toMutableList()
        instance = this
        render()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        Llm.get(this).cancel()
        if (OverlayService.instance == null) Llm.release()
        super.onDestroy()
    }

    fun showBack() { showingBack = true; render() }

    /** Pede à IA uma frase nova com a palavra, para não decorar só a frase do vídeo. */
    fun requestExample() {
        val e = queue.firstOrNull() ?: return
        exampleStatus = "✨ …"; newExample = null; render()
        Llm.get(this).generate(AiPrompts.example(e.word, e.meaning),
            onStatus = { exampleStatus = "✨ $it"; render() },
            onChunk = { },
            onDone = { full, error ->
                if (error != null) exampleStatus = "✨ $error"
                else { newExample = AiPrompts.parseExample(full); exampleStatus = "" }
                render()
            })
    }

    private fun render(): Unit = page { col ->
        col.addView(title("Revisão"))
        val e = queue.firstOrNull()
        if (e == null) {
            col.addView(label(if (knewCount > 0) "\nPronto! Você acertou $knewCount. ✓" else "\nNada para revisar agora. Salve palavras no painel enquanto assiste.", 17f))
            col.addView(smallButton("Fechar") { finish() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
            return@page
        }
        col.addView(label((source?.let { "“$it” · " } ?: "") + "${queue.size} restantes", 13f, Color.parseColor("#9FB3C8")))
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundedBackground(Color.parseColor("#1A2740"), dp(16).toFloat())
            setPadding(dp(16), dp(24), dp(16), dp(24))
            addView(label(e.word, 30f, Color.parseColor("#FFD166")).apply { gravity = Gravity.CENTER })
            addView(label("“${e.sentence}”", 16f).apply { gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0) })
            if (showingBack) {
                addView(label(e.meaning, 22f, Color.parseColor("#8EE3C8")).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, 0) })
                addView(label(e.sentenceTranslation, 14f, Color.parseColor("#9FB3C8")).apply { gravity = Gravity.CENTER })
                newExample?.let { (en, pt) ->
                    addView(label("✨ $en", 16f, Color.parseColor("#E9D8FD")).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) })
                    addView(label(pt, 13f, Color.parseColor("#9FB3C8")).apply { gravity = Gravity.CENTER })
                }
                if (exampleStatus.isNotEmpty()) addView(label(exampleStatus, 14f, Color.parseColor("#E9D8FD")).apply { gravity = Gravity.CENTER })
                addView(smallButton("✨ Novo exemplo (IA)") { requestExample() }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(12) })
            }
        }
        col.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (!showingBack) {
            row.addView(smallButton("Ver resposta") { showingBack = true; render() }, LinearLayout.LayoutParams(0, -2, 1f))
        } else {
            row.addView(smallButton("✗ Errei") { answer(e, false) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(8) })
            row.addView(smallButton("✓ Sabia") { answer(e, true) }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        col.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
    }

    private fun answer(e: VocabEntry, knew: Boolean) {
        val store = VocabStore(this)
        store.find(e.word)?.let { store.update(ReviewScheduler.answer(it, knew, System.currentTimeMillis())) }
        if (knew) knewCount++
        WordWidget.refresh(this)
        queue.removeAt(0)
        showingBack = false
        newExample = null; exampleStatus = ""
        render()
    }
}

/** Mostra o que o app viu na última leitura: amarelo = zona da legenda, verde = escolhido, vermelho = ignorado. */
class DiagnosticsActivity : Activity() {

    override fun onResume() {
        super.onResume()
        page { col ->
            col.addView(title("Diagnóstico"))
            col.addView(label("Amarelo = área da legenda · Verde = o que virou a frase · Vermelho = ignorado.\nSe errar, tire um print desta tela e mande para quem está ajustando o app.", 13f, Color.parseColor("#9FB3C8")))
            val img = Diagnostics.imageFile(this)
            if (img.exists()) {
                col.addView(ImageView(this).apply {
                    adjustViewBounds = true
                    setImageBitmap(BitmapFactory.decodeFile(img.absolutePath))
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            }
            val acc = Diagnostics.accessibilityFile(this)
            if (acc.exists()) col.addView(TextView(this).apply {
                text = acc.readText(); setTextColor(Color.parseColor("#FFD166")); textSize = 13f; setTextIsSelectable(true)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            val txt = Diagnostics.textFile(this)
            col.addView(TextView(this).apply {
                text = if (txt.exists()) txt.readText() else "Ainda não houve nenhuma leitura. Ligue o botão e toque em EN."
                setTextColor(Color.WHITE); textSize = 13f; setTextIsSelectable(true)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
    }
}
