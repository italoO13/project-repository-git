package com.italo.legendatradutor.core

/** Uma palavra da frase original e se você a falou certo. */
data class SpokenWord(val word: String, val ok: Boolean)

data class ShadowResult(val words: List<SpokenWord>, val score: Double) {
    val missed: List<String> get() = words.filterNot { it.ok }.map { it.word }
}

/**
 * Compara a frase do vídeo com o que você falou (transcrito pelo celular).
 * Alinha as palavras (maior subsequência comum) e marca as que faltaram ou saíram diferentes.
 */
object WordDiff {

    private fun norm(w: String) = Tokenizer.normalize(w).replace("'", "")

    fun compare(target: String, spoken: String): ShadowResult {
        val t = Tokenizer.words(target).map { it.word }
        val s = Tokenizer.words(spoken).map { norm(it.word) }
        val tn = t.map { norm(it) }
        // Tabela da maior subsequência comum.
        val dp = Array(tn.size + 1) { IntArray(s.size + 1) }
        for (i in tn.indices.reversed()) for (j in s.indices.reversed()) {
            dp[i][j] = if (tn[i] == s[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
        val ok = BooleanArray(tn.size)
        var i = 0; var j = 0
        while (i < tn.size && j < s.size) {
            when {
                tn[i] == s[j] -> { ok[i] = true; i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        val words = t.mapIndexed { k, w -> SpokenWord(w, ok[k]) }
        val score = if (words.isEmpty()) 0.0 else words.count { it.ok }.toDouble() / words.size
        return ShadowResult(words, score)
    }

    fun feedback(r: ShadowResult): String = when {
        r.words.isEmpty() -> "Não ouvi nada. Tente de novo."
        r.score >= 0.95 -> "Perfeito! 🎉"
        r.score >= 0.75 -> "Quase! Treine: " + r.missed.joinToString(", ")
        else -> "Vamos de novo, devagar. Faltou: " + r.missed.joinToString(", ")
    }
}
