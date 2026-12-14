package com.italo.legendatradutor.core

/**
 * "Seu inglês": define O QUE vira dica (o [HelpLevel] define COMO a ajuda aparece).
 *
 * [knownWords] = quantas das palavras mais comuns do inglês o app presume que você já conhece;
 * [maxHints] = máximo de dicas por frase (mais do que isso não dá para ler com o vídeo tocando);
 * [learnedAfterSeen] = vezes que uma palavra passa sem consulta até deixar de ser dica.
 */
enum class LearnerLevel(val label: String, val knownWords: Int, val maxHints: Int, val learnedAfterSeen: Int) {
    BEGINNER("Iniciante", 500, 4, 25),
    INTERMEDIATE("Médio", 1500, 3, 15),
    ADVANCED("Avançado", Int.MAX_VALUE, 2, 8);

    fun next() = entries[(ordinal + 1) % entries.size]

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: BEGINNER
    }
}

/** As dicas de uma frase e quanto dela você deve entender sozinho (0 a 100). */
data class HintPick(val words: List<String>, val coverage: Int) {
    /** Abaixo disso há desconhecido demais para aprender só pelo contexto. */
    val tough get() = coverage < HintEngine.COMFORT_COVERAGE
}

/** Escolhe as dicas de uma frase conforme o nível. [orderedWords] vem da mais comum para a menos comum. */
class HintEngine(orderedWords: List<String>, val level: LearnerLevel) {

    companion object {
        const val COMFORT_COVERAGE = 70
    }

    private val rank = HashMap<String, Int>().apply { orderedWords.forEachIndexed { i, w -> putIfAbsent(w, i) } }
    private val known = orderedWords.take(level.knownWords).toHashSet()

    private fun forms(word: String): List<String> {
        val base = WordInsights.baseForms(word)
        return base + listOfNotNull(Idioms.irregular[base.first()])
    }

    fun isHard(word: String, stats: WordStats?): Boolean {
        // Passado irregular ("took") de um verbo que você conhece não é novidade, a menos que já tenha consultado.
        if ((stats?.lookups ?: 0) == 0 && forms(word).any { it in known }) return false
        return AdaptiveDifficulty.isHard(word, known, stats, level.learnedAfterSeen)
    }

    /** Posição na lista de frequência; quem está fora da lista é o mais raro. */
    private fun rarity(word: String) = forms(word).mapNotNull { rank[it] }.minOrNull() ?: Int.MAX_VALUE

    /** As palavras mais raras primeiro na escolha, mostradas na ordem em que aparecem na frase. */
    fun pick(sentence: String, exclude: Set<String> = emptySet(), isHard: (String) -> Boolean): HintPick {
        val hard = WordInsights.hardWords(sentence, Int.MAX_VALUE, isHard)
        val tokens = Tokenizer.words(sentence).map { Tokenizer.normalize(it.word) }
        val coverage = if (tokens.isEmpty()) 100 else 100 * tokens.count { it !in hard } / tokens.size
        val chosen = hard.filter { it !in exclude }.sortedByDescending(::rarity).take(level.maxHints).toSet()
        return HintPick(hard.filter { it in chosen }, coverage)
    }
}
