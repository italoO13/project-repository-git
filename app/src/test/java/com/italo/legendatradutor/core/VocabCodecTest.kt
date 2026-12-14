package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Test

class VocabCodecTest {

    @Test
    fun `ida e volta preserva tab e quebra de linha`() {
        val e = VocabEntry("hang", "pendurar\taguentar", "Hang in there.\nYou got this.", "Aguenta firme.", 1734000000000)
        val decoded = VocabCodec.decodeAll(VocabCodec.encodeAll(listOf(e, e.copy(word = "kept"))))
        assertEquals(listOf(e, e.copy(word = "kept")), decoded)
    }

    @Test
    fun `ignora linha quebrada`() {
        assertEquals(0, VocabCodec.decodeAll("só uma coluna").size)
    }
}
