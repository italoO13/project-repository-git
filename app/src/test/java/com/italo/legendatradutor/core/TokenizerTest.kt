package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TokenizerTest {

    @Test
    fun `separa palavras mantendo contracoes`() {
        val s = "Don't worry, it’s fine!"
        val words = Tokenizer.words(s)
        assertEquals(listOf("Don't", "worry", "it’s", "fine"), words.map { it.word })
        assertEquals("worry", s.substring(words[1].start, words[1].end))
    }

    @Test
    fun `normaliza para salvar`() {
        assertEquals("it's", Tokenizer.normalize("It’s"))
    }
}
