package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FalseCognatesTest {

    @Test
    fun `acha falsos amigos inclusive flexionados`() {
        val found = FalseCognates.find("Actually, I was just pretending to be calm.")
        assertEquals(listOf("actually", "pretend"), found.map { it.word })
        assertTrue(FalseCognates.describe(found[0]).contains("atualmente"))
    }

    @Test
    fun `frase sem falso amigo`() {
        assertTrue(FalseCognates.find("Hang in there, it's going to get easier.").isEmpty())
    }

    @Test
    fun `lista nao tem palavra repetida`() {
        assertEquals(FalseCognates.LIST.size, FalseCognates.LIST.map { it.word }.toSet().size)
    }
}

class WordDiffTest {

    @Test
    fun `fala perfeita`() {
        val r = WordDiff.compare("I didn't think it would work.", "i didnt think it would work")
        assertEquals(1.0, r.score, 0.0001)
        assertTrue(WordDiff.feedback(r).startsWith("Perfeito"))
    }

    @Test
    fun `marca palavra que faltou ou saiu diferente`() {
        val r = WordDiff.compare("I kept going every day", "I kept go every day")
        assertEquals(listOf("going"), r.missed)
        assertEquals(0.8, r.score, 0.0001)
    }

    @Test
    fun `palavras extras faladas nao atrapalham`() {
        val r = WordDiff.compare("Hang in there", "uh hang in there okay")
        assertEquals(1.0, r.score, 0.0001)
    }

    @Test
    fun `nada falado`() {
        val r = WordDiff.compare("Hang in there", "")
        assertEquals(0.0, r.score, 0.0001)
        assertEquals(listOf("Hang", "in", "there"), r.missed)
    }
}

class SessionLogTest {

    @Test
    fun `codifica e pega so a ultima sessao`() {
        val min = 60_000L
        val all = listOf(SeenSentence(0, "old one"), SeenSentence(5 * min, "old two"),
            SeenSentence(200 * min, "new one"), SeenSentence(210 * min, "new two"))
        assertEquals(all, SessionLog.decode(SessionLog.encode(all)))
        assertEquals(listOf("new one", "new two"), SessionLog.lastSession(all).map { it.text })
    }

    @Test
    fun `transcricao respeita o limite e mantem as mais recentes`() {
        val all = (1..100).map { SeenSentence(it.toLong(), "sentence number $it") }
        val t = SessionLog.transcript(all, maxChars = 60)
        assertTrue(t.length <= 60)
        assertTrue(t.endsWith("sentence number 100"))
    }

    @Test
    fun `guarda no maximo o limite`() {
        var all = emptyList<SeenSentence>()
        repeat(500) { all = SessionLog.append(all, SeenSentence(it.toLong(), "s$it"), keep = 400) }
        assertEquals(400, all.size)
        assertEquals("s499", all.last().text)
    }
}

class AiPromptsTest {

    @Test
    fun `limpa resposta de uma frase`() {
        assertEquals("I wanted to tell you for some time.", AiPrompts.oneSentence("Simple English: \"I wanted to tell you for some time.\"\n\nThis keeps the meaning."))
    }

    @Test
    fun `le perguntas numeradas`() {
        val raw = "Here are the questions:\n1. What did he do?\n2) Why was she calm?\n3 - Where are they going?\n"
        assertEquals(listOf("What did he do?", "Why was she calm?", "Where are they going?"), AiPrompts.parseQuestions(raw))
    }

    @Test
    fun `le perguntas sem numero`() {
        assertEquals(listOf("What happened?", "Who was there?"), AiPrompts.parseQuestions("- What happened?\n- Who was there?\nThanks"))
    }

    @Test
    fun `le exemplo novo`() {
        val (en, pt) = AiPrompts.parseExample("English: \"She struggles with math.\"\nTradução: Ela tem dificuldade com matemática.")
        assertEquals("She struggles with math.", en)
        assertEquals("Ela tem dificuldade com matemática.", pt)
    }

    @Test
    fun `perguntas prontas usam a palavra tocada`() {
        val q = AiPrompts.quickQuestions("have")
        assertEquals(4, q.size)
        assertTrue(q.all { it.contains("have") })
        assertTrue(AiPrompts.quickQuestions(null).none { it.contains("“") })
    }

    @Test
    fun `duvida livre leva frase palavra e pergunta`() {
        val p = AiPrompts.ask("I have been there.", "have", "quando usar?")
        assertTrue(p.contains("I have been there.") && p.contains("\"have\"") && p.contains("quando usar?"))
        assertTrue(!AiPrompts.ask("X", null, "y").contains("Palavra em foco"))
    }

    @Test
    fun `pedidos incluem o conteudo`() {
        assertTrue(AiPrompts.simplify("Hang in there").contains("Hang in there"))
        assertTrue(AiPrompts.explain("X", "word").contains("word"))
        assertTrue(!AiPrompts.explain("X", null).contains("3)"))
    }
}
