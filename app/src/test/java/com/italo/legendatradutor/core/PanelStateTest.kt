package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelStateTest {

    @Test
    fun `dica em duas etapas`() {
        val s = PanelState(HelpLevel.HINTS_FIRST)
        s.open(listOf("newest", "older"), readNow = true)
        assertFalse(s.showFullTranslation)
        s.reveal()
        assertTrue(s.showFullTranslation)
        s.older()
        assertEquals("older", s.current())
        assertFalse("ao trocar de frase volta para a etapa 1", s.showFullTranslation)
    }

    @Test
    fun `dica ao vivo abre o painel em duas etapas`() {
        val s = PanelState(HelpLevel.LIVE_HINTS)
        s.open(listOf("a"), true)
        assertFalse(s.showFullTranslation)
        s.reveal()
        assertTrue(s.showFullTranslation)
    }

    @Test
    fun `nivel cheio e cansado mostram tudo de cara`() {
        assertTrue(PanelState(HelpLevel.FULL).apply { open(listOf("a"), true) }.showFullTranslation)
        assertTrue(PanelState(HelpLevel.TIRED).apply { open(listOf("a"), true) }.showFullTranslation)
    }

    @Test
    fun `navega entre frases e marca quando veio da memoria`() {
        val s = PanelState(HelpLevel.FULL)
        s.open(listOf("c", "b", "a"), readNow = false)
        assertTrue(s.fromMemory)
        assertFalse(s.canGoNewer)
        s.older(); s.older()
        assertEquals("a", s.current())
        assertFalse(s.canGoOlder)
        s.newer()
        assertEquals("b", s.current())
        assertFalse(s.fromMemory)
    }

    @Test
    fun `seleciona e desseleciona palavra`() {
        val s = PanelState(HelpLevel.FULL)
        s.open(listOf("Hang in there"), true)
        s.select("Hang")
        assertEquals("hang", s.selectedWord)
        s.select("hang")
        assertNull(s.selectedWord)
    }

    @Test
    fun `texto da tela e volta para legendas`() {
        val s = PanelState(HelpLevel.HINTS_FIRST)
        s.open(listOf("sub"), true)
        s.showScreenText(listOf("Post title", "Comment"))
        assertNull(s.current())
        s.pickBlock(1)
        assertEquals("Comment", s.current())
        assertTrue(s.showFullTranslation)
        s.backToSubtitles()
        assertEquals("sub", s.current())
    }

    @Test
    fun `memoria vazia nao quebra`() {
        val s = PanelState(HelpLevel.FULL)
        s.open(emptyList(), readNow = false)
        assertNull(s.current())
        assertFalse(s.fromMemory)
    }
}
