package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveDifficultyTest {
    private val common = setOf("work", "day", "keep")

    @Test fun `ja sei nunca mais e dica`() =
        assertFalse(AdaptiveDifficulty.isHard("exhausted", common, AdaptiveDifficulty.onKnown(null)))

    @Test fun `palavra rara e dica ate passar muitas vezes`() {
        var s: WordStats? = null
        assertTrue(AdaptiveDifficulty.isHard("exhausted", common, s))
        repeat(AdaptiveDifficulty.LEARNED_AFTER_SEEN) { s = AdaptiveDifficulty.onSeen(s) }
        assertFalse(AdaptiveDifficulty.isHard("exhausted", common, s))
    }

    @Test fun `palavra comum que voce consultou vira dica ate pegar`() {
        var s: WordStats? = AdaptiveDifficulty.onLookup(null)
        assertTrue(AdaptiveDifficulty.isHard("keep", common, s))
        repeat(AdaptiveDifficulty.LEARNED_AFTER_LOOKUP) { s = AdaptiveDifficulty.onSeen(s) }
        assertFalse(AdaptiveDifficulty.isHard("keep", common, s))
    }

    @Test fun `consultar de novo zera o aprendizado`() {
        var s: WordStats? = null
        repeat(20) { s = AdaptiveDifficulty.onSeen(s) }
        s = AdaptiveDifficulty.onLookup(s)
        assertTrue(AdaptiveDifficulty.isHard("exhausted", common, s))
    }

    @Test fun `codifica ida e volta`() {
        val s = WordStats(3, 2, 1, true)
        assertEquals(s, AdaptiveDifficulty.decode(AdaptiveDifficulty.encode(s)))
        assertEquals(null, AdaptiveDifficulty.decode("lixo"))
    }

    @Test fun `hardWords adaptativo`() {
        val known = setOf("exhausted")
        assertEquals(listOf("tired"), WordInsights.hardWords("We are exhausted and tired") { it == "tired" || (it !in known && it.length > 8) })
    }
}

class IdiomsTest {
    private fun phrases(s: String) = Idioms.find(s).map { it.phrase }

    @Test fun `expressoes do demo`() {
        assertEquals(listOf("call it a day"), phrases("Let's call it a day, we're exhausted."))
        assertEquals(listOf("hang in there"), phrases("Hang in there, it's going to get easier."))
        assertEquals(listOf("catch up"), phrases("We should catch up sometime next week."))
    }

    @Test fun `phrasal verb no passado irregular e regular`() {
        assertEquals(listOf("figure out"), phrases("She figured out the answer on her own."))
        assertEquals(listOf("get over it"), phrases("He finally got over it"))
        assertEquals(listOf("get over"), phrases("She got over the breakup"))
        assertTrue(phrases("I ran out of milk").contains("run out of"))
    }

    @Test fun `lacuna someone`() {
        assertTrue(phrases("I'm running late, can you cover for me?").contains("cover for someone"))
    }

    @Test fun `prefere a expressao mais longa`() {
        val p = phrases("It's not a big deal, don't worry about it.")
        assertTrue(p.contains("not a big deal"))
        assertFalse(p.contains("a big deal"))
    }

    @Test fun `expressoes que o tradutor erra`() {
        assertEquals(listOf("been meaning to"), phrases("I've been meaning to tell you something."))
        assertEquals(listOf("way better"), phrases("That movie was way better than I expected."))
    }

    @Test fun `frase sem expressao`() = assertTrue(phrases("The cat is on the table").isEmpty())

    @Test fun `lista sem repeticao`() = assertEquals(Idioms.LIST.size, Idioms.LIST.map { it.phrase }.toSet().size)
}

class ReplayAndVolumeTest {
    @Test fun `volta ao comeco da frase quando sabe`() {
        assertEquals(10_000 - ReplayCalc.DETECTION_LAG_MS, ReplayCalc.target(10_000, 13_000))
    }

    @Test fun `sem saber volta 5 s`() {
        assertEquals(8_000, ReplayCalc.target(null, 13_000))
        assertEquals(8_000, ReplayCalc.target(1_000, 13_000, maxBackMs = 5_000)) // frase velha demais
    }

    @Test fun `nao passa do zero`() = assertEquals(0, ReplayCalc.target(null, 2_000))

    @Test fun `segurar volume traduz e toque curto abaixa`() {
        val g = VolumeGesture(holdMs = 500)
        assertEquals(VolumeGesture.Action.NONE, g.onDown(0, 0))
        assertEquals(VolumeGesture.Action.TRANSLATE, g.onTick(600))
        assertEquals(VolumeGesture.Action.NONE, g.onUp(700))
        assertEquals(VolumeGesture.Action.NONE, g.onDown(1000, 0))
        assertEquals(VolumeGesture.Action.LOWER_VOLUME, g.onUp(1100))
    }

    @Test fun `repeticao de tecla segurada dispara uma vez so`() {
        val g = VolumeGesture(holdMs = 500)
        g.onDown(0, 0)
        assertEquals(VolumeGesture.Action.TRANSLATE, g.onDown(550, 5))
        assertEquals(VolumeGesture.Action.NONE, g.onDown(600, 6))
        assertEquals(VolumeGesture.Action.NONE, g.onUp(800))
    }
}

class VocabSourceTest {
    @Test fun `origem ida e volta e formato antigo continua valendo`() {
        val e = VocabEntry("kept", "continuou", "s", "t", 5, box = 1, nextReview = 2, lookups = 3, source = "Friends · S01E02")
        assertEquals(e, VocabCodec.decode(VocabCodec.encode(e)))
        val old = VocabCodec.decode("kept\tcontinuou\ts\tt\t5\t1\t2\t3")!!
        assertEquals("", old.source)
    }

    @Test fun `agrupa por video, mais recente primeiro`() {
        val list = listOf(
            VocabEntry("a", "", "", "", 1, source = "Friends"),
            VocabEntry("b", "", "", "", 5, source = "Matt D'Avella"),
            VocabEntry("c", "", "", "", 3, source = ""),
            VocabEntry("d", "", "", "", 2, source = "Friends"),
        )
        val g = VocabCodec.bySource(list)
        assertEquals(listOf("Matt D'Avella", "Outros", "Friends"), g.map { it.first })
        assertEquals(listOf("d", "a"), g.last().second.map { it.word })
    }
}

class AutoResumeTest {
    @Test fun `proporcional a frase entre 3 e 8 s`() {
        assertEquals(3000, AutoResume.delayMs("Yes.", true))
        assertEquals(2000L + 250 * 8, AutoResume.delayMs("I didn't think it would work at all", true))
        assertEquals(8000, AutoResume.delayMs((1..60).joinToString(" ") { "word" }, true))
        assertEquals(3000, AutoResume.delayMs(null, true))
    }

    @Test fun `fixo`() = assertEquals(5000, AutoResume.delayMs("qualquer frase", false, 5))
}
