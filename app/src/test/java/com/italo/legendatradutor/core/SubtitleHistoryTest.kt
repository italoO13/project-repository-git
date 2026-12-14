package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleHistoryTest {

    @Test
    fun `nao repete a mesma frase lida com erro de OCR`() {
        val h = SubtitleHistory()
        assertTrue(h.add("I can't believe you did that"))
        assertFalse(h.add("I can't belive you did that"))
        assertEquals(1, h.size)
    }

    @Test
    fun `legenda aparecendo aos poucos fica com a versao completa`() {
        val h = SubtitleHistory()
        h.add("When I was a kid")
        h.add("When I was a kid, I wanted to be a pilot")
        assertEquals(listOf("When I was a kid, I wanted to be a pilot"), h.recent())
    }

    @Test
    fun `guarda no maximo a capacidade, mais recente primeiro`() {
        val h = SubtitleHistory(capacity = 3)
        listOf("first sentence here", "second one is different", "third line of text", "fourth and last one").forEach { h.add(it) }
        assertEquals(listOf("fourth and last one", "third line of text", "second one is different"), h.recent())
    }

    @Test
    fun `frases diferentes entram`() {
        val h = SubtitleHistory()
        h.add("Where are you?")
        assertTrue(h.add("I'm at home."))
        assertEquals("I'm at home.", h.latest())
    }
}
