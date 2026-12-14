package com.italo.legendatradutor.core

/** Uma palavra da frase e onde ela está (para virar um trecho clicável). */
data class WordToken(val word: String, val start: Int, val end: Int)

object Tokenizer {

    private val wordPattern = Regex("""[A-Za-z]+(?:['’][A-Za-z]+)*""")

    fun words(sentence: String): List<WordToken> =
        wordPattern.findAll(sentence).map { WordToken(it.value, it.range.first, it.range.last + 1) }.toList()

    /** Forma usada para buscar e salvar a palavra: minúscula e com apóstrofo reto. */
    fun normalize(word: String): String = word.replace('’', '\'').lowercase()
}
