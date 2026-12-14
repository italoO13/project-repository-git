package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCleanerTest {

    @Test
    fun `junta linhas e tira marcacoes`() {
        assertEquals(
            "I don't know what you mean.",
            TextCleaner.clean(listOf("[Music] I don't know", "what you mean ."))
        )
    }

    @Test
    fun `tira travessao de dialogo e notas musicais`() {
        assertEquals("Hey! Are you okay?", TextCleaner.clean(listOf("- Hey!", "♪ - Are you okay? ♪")))
    }

    @Test
    fun `corrige barra lida no lugar de I`() {
        assertEquals("I think I can do it", TextCleaner.clean(listOf("| think | can do it")))
    }
}
