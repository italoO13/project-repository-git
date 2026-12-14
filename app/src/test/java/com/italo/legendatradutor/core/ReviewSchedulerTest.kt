package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewSchedulerTest {

    private val now = 1_000_000_000_000L
    private fun e(word: String, next: Long = 0, lookups: Int = 1, box: Int = 0) =
        VocabEntry(word, "m", "s", "t", savedAt = 1, box = box, nextReview = next, lookups = lookups)

    @Test
    fun `escolhe so as vencidas, teimosas primeiro`() {
        val list = listOf(e("a", next = now - 10), e("b", next = now + 99999), e("c", next = now - 5, lookups = 4))
        assertEquals(listOf("c", "a"), ReviewScheduler.pick(list, now).map { it.word })
    }

    @Test
    fun `acertou sobe de caixa e espaca`() {
        val r = ReviewScheduler.answer(e("a", box = 1), knew = true, now = now)
        assertEquals(2, r.box)
        assertEquals(now + 2 * ReviewScheduler.DAY, r.nextReview)
    }

    @Test
    fun `errou volta pra caixa zero e revisa no mesmo dia`() {
        val r = ReviewScheduler.answer(e("a", box = 4), knew = false, now = now)
        assertEquals(0, r.box)
        assertEquals(true, r.nextReview - now < ReviewScheduler.DAY)
    }

    @Test
    fun `caixa nao passa do maximo`() {
        val r = ReviewScheduler.answer(e("a", box = 6), knew = true, now = now)
        assertEquals(6, r.box)
    }

    @Test
    fun `limita a quantidade`() {
        val list = (1..9).map { e("w$it", next = now - it) }
        assertEquals(5, ReviewScheduler.pick(list, now).size)
    }
}
