package com.italo.legendatradutor.core

/**
 * Adivinhação rápida de idioma (sem rede): legenda em inglês x menus do app em português.
 * Conta palavras "de ligação" de cada língua.
 */
object LanguageGuess {

    private val en = setOf(
        "the", "a", "an", "and", "or", "but", "to", "of", "in", "on", "at", "for", "with", "is", "are", "was", "were",
        "be", "been", "i", "you", "he", "she", "it", "we", "they", "me", "him", "her", "us", "them", "my", "your",
        "his", "our", "their", "this", "that", "these", "those", "what", "who", "how", "why", "where", "when",
        "do", "does", "did", "don't", "can", "can't", "will", "would", "should", "could", "have", "has", "had",
        "not", "no", "yes", "so", "just", "if", "there", "here", "it's", "i'm", "you're", "let's", "all", "up",
        "out", "about", "from", "get", "got", "go", "know", "like", "oh", "okay", "yeah", "hey", "well", "now",
    )

    private val pt = setOf(
        "o", "os", "as", "e", "é", "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas", "um", "uma",
        "para", "pra", "com", "por", "que", "não", "sim", "se", "ao", "à", "mais", "seu", "sua", "eu", "você",
        "ele", "ela", "nós", "eles", "isso", "esse", "essa", "este", "esta", "mas", "como", "também", "já",
        // menus de players em português
        "idioma", "legendas", "legenda", "velocidade", "episódios", "episódio", "próximo", "temporada",
        "configurações", "qualidade", "áudio", "assistir", "continuar", "pular", "abertura", "reproduzir",
    )

    /**
     * false quando a linha claramente NÃO é inglês (mais palavras típicas do português
     * do que do inglês, ou palavras com acento).
     */
    fun probablyEnglish(text: String): Boolean {
        val words = text.lowercase().split(Regex("[^\\p{L}']+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val accented = words.count { w -> w.any { it in "áàâãéêíóôõúç" } }
        val enHits = words.count { it in en }
        val ptHits = words.count { it in pt } + accented
        return !(ptHits > enHits && ptHits >= 1)
    }
}
