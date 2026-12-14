package com.italo.legendatradutor.core

/** Quanto de ajuda o painel dá. */
enum class HelpLevel {
    /** 1º toque: só as palavras difíceis. Toque em "ver frase" para a tradução inteira. */
    HINTS_FIRST,
    /** "Dica ao vivo": enquanto o vídeo toca, só as palavras difíceis aparecem traduzidas em cima da legenda. */
    LIVE_HINTS,
    /** Mostra a tradução inteira de cara. */
    FULL,
    /** "Hoje estou cansado": legenda dupla automática + tradução inteira no painel. */
    TIRED;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: HINTS_FIRST
    }
}

enum class PanelMode { SUBTITLES, SCREEN_TEXT }

/**
 * Estado do painel de tradução, sem nada de Android (para testar sem celular).
 * A tela só desenha o que está aqui.
 */
class PanelState(var level: HelpLevel) {

    var mode = PanelMode.SUBTITLES
        private set
    /** Frases da memória, mais recente primeiro. */
    var sentences: List<String> = emptyList()
        private set
    var index = 0
        private set
    var screenBlocks: List<String> = emptyList()
        private set
    private var pickedBlock: Int? = null
    var revealed = false
        private set
    var selectedWord: String? = null
        private set
    /** true quando a legenda já tinha sumido e mostramos a última lida. */
    var fromMemory = false
        private set

    fun open(recentSentences: List<String>, readNow: Boolean) {
        mode = PanelMode.SUBTITLES
        sentences = recentSentences
        index = 0
        fromMemory = !readNow && recentSentences.isNotEmpty()
        resetSentenceState()
    }

    fun current(): String? = when (mode) {
        PanelMode.SUBTITLES -> sentences.getOrNull(index)
        PanelMode.SCREEN_TEXT -> pickedBlock?.let { screenBlocks.getOrNull(it) }
    }

    val canGoOlder get() = mode == PanelMode.SUBTITLES && index + 1 < sentences.size
    val canGoNewer get() = mode == PanelMode.SUBTITLES && index > 0

    fun older() { if (canGoOlder) { index++; fromMemory = false; resetSentenceState() } }
    fun newer() { if (canGoNewer) { index--; fromMemory = false; resetSentenceState() } }

    fun select(word: String) {
        selectedWord = if (selectedWord == Tokenizer.normalize(word)) null else Tokenizer.normalize(word)
    }

    fun reveal() { revealed = true }

    val showFullTranslation get() =
        (level != HelpLevel.HINTS_FIRST && level != HelpLevel.LIVE_HINTS) || revealed || mode == PanelMode.SCREEN_TEXT

    fun showScreenText(blocks: List<String>) {
        mode = PanelMode.SCREEN_TEXT
        screenBlocks = blocks
        pickedBlock = null
        resetSentenceState()
    }

    fun pickBlock(i: Int) { if (i in screenBlocks.indices) { pickedBlock = i; resetSentenceState() } }

    fun backToSubtitles() { mode = PanelMode.SUBTITLES; pickedBlock = null; resetSentenceState() }

    private fun resetSentenceState() { revealed = false; selectedWord = null }
}
