package com.italo.legendatradutor.core

/** O que o app sabe de uma palavra para você. */
data class WordStats(
    /** Quantas vezes a palavra passou nas legendas. */
    val seen: Int = 0,
    /** Quantas vezes você consultou (tocou nela / pediu tradução). */
    val lookups: Int = 0,
    /** Vezes que passou depois da última consulta, sem você consultar de novo. */
    val seenSinceLookup: Int = 0,
    /** Você marcou "já sei". */
    val known: Boolean = false,
)

/**
 * Dificuldade que se adapta a você (em vez de só a lista fixa de palavras comuns):
 * - "já sei" → nunca mais é dica;
 * - consultou e ainda não "pegou" (passou poucas vezes depois) → é dica, mesmo se for comum;
 * - passou muitas vezes sem você precisar → deixa de ser dica.
 */
object AdaptiveDifficulty {

    const val LEARNED_AFTER_SEEN = 15
    const val LEARNED_AFTER_LOOKUP = 8

    fun isHard(word: String, common: Set<String>, stats: WordStats?, learnedAfterSeen: Int = LEARNED_AFTER_SEEN): Boolean {
        val s = stats ?: WordStats()
        if (s.known) return false
        if (s.lookups > 0) return s.seenSinceLookup < LEARNED_AFTER_LOOKUP
        val isCommon = WordInsights.baseForms(word).any { it in common }
        if (isCommon) return false
        return s.seen < learnedAfterSeen
    }

    fun onSeen(s: WordStats?): WordStats = (s ?: WordStats()).let { it.copy(seen = it.seen + 1, seenSinceLookup = it.seenSinceLookup + 1) }
    fun onLookup(s: WordStats?): WordStats = (s ?: WordStats()).let { it.copy(lookups = it.lookups + 1, seenSinceLookup = 0, known = false) }
    fun onKnown(s: WordStats?): WordStats = (s ?: WordStats()).copy(known = true)

    fun encode(s: WordStats) = "${s.seen}|${s.lookups}|${s.seenSinceLookup}|${if (s.known) 1 else 0}"

    fun decode(text: String?): WordStats? {
        val p = text?.split("|") ?: return null
        if (p.size != 4) return null
        return WordStats(p[0].toIntOrNull() ?: 0, p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0, p[3] == "1")
    }
}

/** "Ouvir a frase de novo": volta até o começo da frase (se souber onde ela começou), senão 5 s. */
object ReplayCalc {

    /** Atraso médio entre a frase aparecer e o app perceber (a leitura roda a cada ~1 s). */
    const val DETECTION_LAG_MS = 1200L

    fun target(sentenceSeenAtPos: Long?, nowPos: Long, fallbackMs: Long = 5000, maxBackMs: Long = 20_000): Long {
        if (sentenceSeenAtPos != null && sentenceSeenAtPos in (nowPos - maxBackMs)..nowPos) {
            return (sentenceSeenAtPos - DETECTION_LAG_MS).coerceAtLeast(0)
        }
        return (nowPos - fallbackMs).coerceAtLeast(0)
    }
}

/**
 * Atalho: segurar o volume − traduz; toque curto continua baixando o volume.
 * Máquina de estados pura (o serviço de acessibilidade só repassa os eventos).
 */
class VolumeGesture(private val holdMs: Long = 550) {

    enum class Action { NONE, TRANSLATE, LOWER_VOLUME }

    private var downAt = -1L
    private var fired = false

    fun onDown(now: Long, repeat: Int): Action {
        if (repeat == 0) { downAt = now; fired = false }
        return onTick(now)
    }

    /** Chamado enquanto o botão está apertado (ou no próprio DOWN repetido). */
    fun onTick(now: Long): Action {
        if (downAt < 0 || fired) return Action.NONE
        if (now - downAt >= holdMs) { fired = true; return Action.TRANSLATE }
        return Action.NONE
    }

    fun onUp(now: Long): Action {
        if (downAt < 0) return Action.NONE
        val action = if (fired) Action.NONE else if (now - downAt >= holdMs) Action.TRANSLATE else Action.LOWER_VOLUME
        downAt = -1; fired = false
        return action
    }
}

/** "Traduzir rápido": quanto tempo o cartão fica antes de o vídeo voltar sozinho. */
object AutoResume {
    const val MIN_MS = 3000L
    const val MAX_MS = 8000L

    /** Proporcional à frase: 2 s + 250 ms por palavra, entre 3 e 8 s. Ou fixo em [fixedSeconds]. */
    fun delayMs(sentence: String?, proportional: Boolean, fixedSeconds: Int = 5): Long {
        if (!proportional) return fixedSeconds.coerceIn(1, 30) * 1000L
        val words = sentence?.let { Tokenizer.words(it).size } ?: 0
        return (2000L + 250L * words).coerceIn(MIN_MS, MAX_MS)
    }
}
