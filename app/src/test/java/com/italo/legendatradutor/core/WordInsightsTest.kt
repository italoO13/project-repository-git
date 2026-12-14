package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordInsightsTest {

    private val common = setOf("i", "didn't", "think", "it", "would", "work", "but", "kept", "go", "going",
        "every", "day", "we", "need", "to", "talk", "the", "was", "a", "in")

    @Test
    fun `aponta so palavras incomuns`() {
        assertEquals(listOf("stubborn"), WordInsights.hardWords("I kept going, stubborn as a mule", common + setOf("as", "mule")))
    }

    @Test
    fun `reconhece forma flexionada de palavra comum`() {
        assertTrue(WordInsights.hardWords("It worked every day", common).isEmpty())
    }

    @Test
    fun `ignora nome proprio no meio da frase`() {
        assertEquals(emptyList<String>(), WordInsights.hardWords("We need to talk to Daenerys", common))
    }

    @Test
    fun `encontra palavra salva mesmo flexionada`() {
        val saved = setOf("struggle", "hang")
        assertEquals(listOf("struggle"), WordInsights.savedIn("She was struggling in the rain", saved))
        assertTrue(WordInsights.isSaved("struggles", saved))
    }

    @Test
    fun `linha da dica ao vivo`() {
        val line = WordInsights.liveHintLine(listOf("exhausted", "mule", "okay"), mapOf("exhausted" to "exausto", "mule" to "mula", "okay" to "okay"))
        assertEquals("exhausted = exausto  ·  mule = mula", line)
        org.junit.Assert.assertNull(WordInsights.liveHintLine(emptyList(), emptyMap()))
        org.junit.Assert.assertNull(WordInsights.liveHintLine(listOf("x"), mapOf("x" to null)))
    }
}
