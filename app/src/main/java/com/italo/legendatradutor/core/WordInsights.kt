package com.italo.legendatradutor.core

/**
 * Regras da dica em duas etapas e do destaque de palavras salvas.
 * "Difícil" = fora das ~2500 palavras mais comuns do inglês.
 */
object WordInsights {

    /** Formas simples de plural/passado/gerúndio, para "worked" contar como "work". */
    fun baseForms(word: String): List<String> {
        val w = Tokenizer.normalize(word)
        val forms = mutableListOf(w)
        // Contrações: "you're" conta como "you", "didn't" como "did".
        for (end in listOf("'s", "'re", "'ve", "'ll", "'d", "'m", "n't")) {
            if (w.endsWith(end) && w.length > end.length) forms += w.dropLast(end.length)
        }
        if (w.endsWith("ies") && w.length > 4) forms += w.dropLast(3) + "y"
        if (w.endsWith("es") && w.length > 3) forms += w.dropLast(2)
        if (w.endsWith("s") && w.length > 3) forms += w.dropLast(1)
        if (w.endsWith("ed") && w.length > 4) { forms += w.dropLast(2); forms += w.dropLast(1) }
        if (w.endsWith("ing") && w.length > 5) { forms += w.dropLast(3); forms += w.dropLast(3) + "e" }
        if (w.endsWith("ly") && w.length > 4) forms += w.dropLast(2)
        return forms.distinct()
    }

    private fun known(word: String, common: Set<String>) = baseForms(word).any { it in common }

    /**
     * Palavras da frase que valem uma dica: não são comuns, têm 3+ letras,
     * e não parecem nome próprio (maiúscula no meio da frase).
     */
    fun hardWords(sentence: String, common: Set<String>, limit: Int = 5): List<String> =
        hardWords(sentence, limit) { w -> !known(w, common) }

    /** Versão adaptativa: [isHard] decide (ex.: [AdaptiveDifficulty] com o histórico do usuário). */
    fun hardWords(sentence: String, limit: Int = 5, isHard: (String) -> Boolean): List<String> {
        val tokens = Tokenizer.words(sentence)
        val result = LinkedHashSet<String>()
        tokens.forEachIndexed { index, token ->
            val w = token.word
            val properNoun = index > 0 && w.first().isUpperCase() && !w.equals("I", ignoreCase = false)
            if (w.length >= 3 && !properNoun && isHard(Tokenizer.normalize(w))) result += Tokenizer.normalize(w)
        }
        return result.take(limit)
    }

    /** Palavras salvas que aparecem na frase (comparando também as formas simples). */
    fun savedIn(sentence: String, saved: Set<String>): List<String> {
        if (saved.isEmpty()) return emptyList()
        val result = LinkedHashSet<String>()
        for (token in Tokenizer.words(sentence)) {
            val hit = baseForms(token.word).firstOrNull { it in saved }
            if (hit != null) result += hit
        }
        return result.toList()
    }

    /**
     * Linha da "dica ao vivo": "exhausted = exausto · struggling = com dificuldade".
     * Só entra palavra que já tem tradução; null se não sobrar nenhuma.
     */
    fun liveHintLine(hard: List<String>, translations: Map<String, String?>, max: Int = 3): String? {
        val parts = hard.mapNotNull { w ->
            val t = translations[w]?.trim()
            if (t.isNullOrEmpty() || t.equals(w, ignoreCase = true)) null else "$w = $t"
        }.take(max)
        return if (parts.isEmpty()) null else parts.joinToString("  ·  ")
    }

    /** true se a palavra da frase corresponde a alguma palavra salva. */
    fun isSaved(word: String, saved: Set<String>) = baseForms(word).any { it in saved }
}
