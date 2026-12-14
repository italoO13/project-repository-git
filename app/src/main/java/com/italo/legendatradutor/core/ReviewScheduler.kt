package com.italo.legendatradutor.core

/**
 * Revisão espaçada simples (caixas de Leitner).
 * Acertou: a palavra sobe de caixa e volta depois de mais dias. Errou: volta para a caixa 0.
 */
object ReviewScheduler {

    const val DAY = 24L * 60 * 60 * 1000
    private const val RETRY_AFTER_MISS = 10L * 60 * 60 * 1000 // errou: volta em ~10 h

    /** Dias até a próxima revisão, por caixa. */
    val intervalsDays = listOf(0, 1, 2, 4, 8, 16, 32)

    fun due(entries: List<VocabEntry>, now: Long): List<VocabEntry> = entries.filter { it.nextReview <= now }

    /** Palavras para revisar agora: teimosas primeiro, depois as mais atrasadas. */
    fun pick(entries: List<VocabEntry>, now: Long, n: Int = 5): List<VocabEntry> =
        due(entries, now)
            .sortedWith(compareByDescending<VocabEntry> { it.stubborn }.thenBy { it.nextReview }.thenBy { it.savedAt })
            .take(n)

    fun answer(entry: VocabEntry, knew: Boolean, now: Long): VocabEntry =
        if (knew) {
            val box = (entry.box + 1).coerceAtMost(intervalsDays.lastIndex)
            entry.copy(box = box, nextReview = now + intervalsDays[box] * DAY)
        } else {
            entry.copy(box = 0, nextReview = now + RETRY_AFTER_MISS)
        }
}
