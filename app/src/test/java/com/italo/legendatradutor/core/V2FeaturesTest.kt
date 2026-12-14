package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakTest {
    private val days = listOf("2026-12-14", "2026-12-13", "2026-12-12", "2026-12-11")

    @Test fun `conta dias seguidos`() {
        val all = listOf(DayStats("2026-12-14", 400), DayStats("2026-12-13", 300), DayStats("2026-12-12", 600), DayStats("2026-12-11", 10))
        assertEquals(3, StatsCalc.streak(all, days))
    }

    @Test fun `hoje ainda nao bateu - nao quebra a sequencia`() {
        val all = listOf(DayStats("2026-12-14", 60), DayStats("2026-12-13", 300), DayStats("2026-12-12", 300))
        assertEquals(2, StatsCalc.streak(all, days))
    }

    @Test fun `buraco ontem zera`() {
        val all = listOf(DayStats("2026-12-14", 400), DayStats("2026-12-12", 600))
        assertEquals(1, StatsCalc.streak(all, days))
    }
}

class MusicAppsTest {
    @Test fun `spotify e app de musica e aparece o botao`() {
        assertTrue(AppMatcher.isMusic("com.spotify.music"))
        assertTrue(!AppMatcher.isMusic("com.google.android.youtube"))
        assertEquals(true, AppMatcher.shouldShow("com.spotify.music", true, AppMatcher.DEFAULT_APPS))
    }
}

class AudioReviewTest {
    private fun e(w: String, m: String = "sig", s: String = "A sentence with $w.") = VocabEntry(w, m, s, "", 0)

    @Test fun `roteiro por palavra - ingles, pausa, portugues, frase lenta`() {
        val script = AudioReview.script(listOf(e("kept", "continuou")))
        assertEquals(listOf("en", "pt", "en"), script.subList(1, 4).map { it.lang })
        assertEquals("kept", script[1].text)
        assertTrue(script[1].pauseAfterMs >= 2000)
        assertTrue(script[3].slow)
    }

    @Test fun `sem palavras avisa`() {
        assertEquals(1, AudioReview.script(emptyList()).size)
    }

    @Test fun `limita a quantidade`() {
        val script = AudioReview.script((1..30).map { e("w$it") }, maxWords = 5)
        assertEquals(5, script.count { it.lang == "en" && !it.slow })
    }
}

class WordOfTheMomentTest {
    private fun e(w: String, next: Long = 0, lookups: Int = 1) = VocabEntry(w, "m", "s", "t", 0, nextReview = next, lookups = lookups)

    @Test fun `vazio da nulo`() = assertNull(WordOfTheMoment.pick(emptyList(), 0))

    @Test fun `mesma palavra dentro do intervalo e troca depois`() {
        val list = listOf(e("a"), e("b"), e("c"))
        val slot = 30L * 60 * 1000
        assertEquals(WordOfTheMoment.pick(list, 10)!!.word, WordOfTheMoment.pick(list, slot - 1)!!.word)
        val seen = (0 until 6).map { WordOfTheMoment.pick(list, it * slot)!!.word }.toSet()
        assertTrue(seen.size >= 2)
    }

    @Test fun `prefere teimosa vencida`() {
        val list = listOf(e("easy", next = Long.MAX_VALUE), e("hard", next = 0, lookups = 5))
        assertEquals("hard", WordOfTheMoment.pick(list, 0)!!.word)
    }
}
