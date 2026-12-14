package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DemoScriptTest {

    @Test
    fun `legenda certa em cada instante, com intervalos vazios`() {
        val first = DemoScript.lines[0]
        assertNull(DemoScript.subtitleAt(0))
        assertEquals(first.text, DemoScript.subtitleAt(first.startMs + 10))
        assertNull(DemoScript.subtitleAt(first.endMs + 10))
        assertEquals(DemoScript.lines[1].text, DemoScript.subtitleAt(DemoScript.lines[1].startMs))
    }

    @Test
    fun `repete em loop e aceita posicao negativa`() {
        val l = DemoScript.lines[2]
        assertEquals(l.text, DemoScript.subtitleAt(l.startMs + 5 + DemoScript.durationMs))
        assertEquals(DemoScript.subtitleAt(500), DemoScript.subtitleAt(500 - DemoScript.durationMs))
    }

    @Test
    fun `as frases do demo passam pela limpeza sem mudar`() {
        DemoScript.lines.forEach { assertEquals(it.text, TextCleaner.clean(listOf(it.text))) }
    }
}
