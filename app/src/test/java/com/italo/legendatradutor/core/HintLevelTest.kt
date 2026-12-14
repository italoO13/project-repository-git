package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HintLevelTest {

    /** Lista pequena em ordem de frequência, preenchida para cada palavra cair na faixa certa. */
    private val words = listOf("the", "i", "you", "to", "was", "take", "go", "we") +
        List(600) { "comum$it" } + "weather" + List(1000) { "medio$it" } + "schedule"

    private fun engine(level: LearnerLevel) = HintEngine(words, level)
    private fun pick(level: LearnerLevel, sentence: String, exclude: Set<String> = emptySet()) =
        engine(level).let { e -> e.pick(sentence, exclude) { e.isHard(it, null) } }

    private val sentence = "the weather ruined the schedule"

    @Test fun inicianteRecebeMaisDicasQueAvancado() {
        assertEquals(listOf("weather", "ruined", "schedule"), pick(LearnerLevel.BEGINNER, sentence).words)
        assertEquals(listOf("ruined", "schedule"), pick(LearnerLevel.INTERMEDIATE, sentence).words)
        assertEquals(listOf("ruined"), pick(LearnerLevel.ADVANCED, sentence).words)
    }

    @Test fun noLimiteFicamAsMaisRarasNaOrdemDaFrase() {
        val p = pick(LearnerLevel.ADVANCED, "the zebra saw the weather and the quokka")
        assertEquals(LearnerLevel.ADVANCED.maxHints, p.words.size)
        assertFalse("weather" in p.words)
    }

    @Test fun coberturaContaTodasAsDificeisMesmoAsNaoMostradas() {
        assertEquals(40, pick(LearnerLevel.BEGINNER, sentence).coverage)
        assertTrue(pick(LearnerLevel.BEGINNER, sentence).tough)
        assertEquals(80, pick(LearnerLevel.ADVANCED, sentence).coverage)
        assertFalse(pick(LearnerLevel.ADVANCED, sentence).tough)
    }

    @Test fun palavraDentroDeExpressaoNaoOcupaVaga() {
        assertEquals(listOf("weather", "schedule"), pick(LearnerLevel.BEGINNER, sentence, setOf("ruined")).words)
    }

    @Test fun contracaoEPassadoIrregularDeVerboComumNaoSaoDica() {
        assertEquals(emptyList<String>(), pick(LearnerLevel.BEGINNER, "you're sure we went").words.filter { it != "sure" })
        assertFalse(engine(LearnerLevel.BEGINNER).isHard("took", null))
    }

    @Test fun palavraConsultadaVoltaMesmoSendoComumEJaSeiVence() {
        val e = engine(LearnerLevel.ADVANCED)
        assertTrue(e.isHard("weather", WordStats(lookups = 1)))
        assertFalse(e.isHard("ruined", WordStats(known = true)))
    }

    @Test fun inicianteDemoraMaisParaDarUmaPalavraPorAprendida() {
        val seen = WordStats(seen = 10)
        assertTrue(engine(LearnerLevel.BEGINNER).isHard("ruined", seen))
        assertFalse(engine(LearnerLevel.ADVANCED).isHard("ruined", seen))
    }

    @Test fun nivelDesconhecidoViraIniciante() {
        assertEquals(LearnerLevel.BEGINNER, LearnerLevel.fromName(null))
        assertEquals(LearnerLevel.BEGINNER, LearnerLevel.ADVANCED.next())
    }
}
