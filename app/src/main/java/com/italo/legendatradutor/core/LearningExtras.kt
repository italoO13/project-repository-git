package com.italo.legendatradutor.core

/** Uma fala da revisão em áudio. [lang] = "en" ou "pt". */
data class Utterance(val text: String, val lang: String, val slow: Boolean = false, val pauseAfterMs: Long = 600)

object AudioReview {

    /**
     * Roteiro de ~3 minutos: para cada palavra, diz a palavra em inglês, espera você lembrar,
     * diz o significado em português e a frase do vídeo devagar.
     */
    fun script(entries: List<VocabEntry>, maxWords: Int = 12): List<Utterance> {
        if (entries.isEmpty()) return listOf(Utterance("Você ainda não salvou palavras. Salve algumas no painel enquanto assiste.", "pt"))
        val out = mutableListOf(Utterance("Revisão em áudio. Tente lembrar o significado antes de eu falar.", "pt", pauseAfterMs = 800))
        entries.take(maxWords).forEach { e ->
            out += Utterance(e.word, "en", pauseAfterMs = 2500)
            out += Utterance(e.meaning.ifBlank { "sem significado salvo" }, "pt", pauseAfterMs = 500)
            if (e.sentence.isNotBlank()) out += Utterance(e.sentence, "en", slow = true, pauseAfterMs = 1200)
        }
        out += Utterance("Fim da revisão. Muito bem!", "pt")
        return out
    }
}

object WordOfTheMoment {

    /**
     * Palavra mostrada no widget: troca a cada [slotMs] (padrão 30 min).
     * Prefere as que estão para revisar e as teimosas; é sempre a mesma dentro do mesmo intervalo.
     */
    fun pick(entries: List<VocabEntry>, now: Long, slotMs: Long = 30L * 60 * 1000): VocabEntry? {
        if (entries.isEmpty()) return null
        val due = entries.filter { it.nextReview <= now }
        val pool = (due.filter { it.stubborn } + due + entries).distinctBy { it.word }
        val preferred = pool.take(maxOf(1, minOf(pool.size, due.size.coerceAtLeast(1) * 2)))
        val slot = (now / slotMs).toInt()
        return preferred[Math.floorMod(slot, preferred.size)]
    }
}
