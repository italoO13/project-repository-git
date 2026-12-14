package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsCalcTest {

    @Test
    fun `soma no dia e codifica ida e volta`() {
        var all = StatsCalc.add(emptyList(), "2026-12-14", seconds = 60, sentences = 10)
        all = StatsCalc.add(all, "2026-12-14", seconds = 30, opens = 2)
        all = StatsCalc.add(all, "2026-12-13", seconds = 120, sentences = 5, opens = 1)
        assertEquals(StatsCalc.decode(StatsCalc.encode(all)), all)
        assertEquals(DayStats("2026-12-14", 90, 10, 2), all.last())
    }

    @Test
    fun `resumo da semana e porcentagem entendida`() {
        val all = listOf(DayStats("2026-12-14", 600, 40, 4), DayStats("2026-12-13", 1200, 60, 6), DayStats("2026-11-01", 9999, 1, 1))
        val week = StatsCalc.week(all, listOf("2026-12-08", "2026-12-09", "2026-12-10", "2026-12-11", "2026-12-12", "2026-12-13", "2026-12-14"), "2026-12-14")
        assertEquals(30, week.minutesEnglish)
        assertEquals(10, week.minutesToday)
        assertEquals(0.9, week.understoodWithoutHelp!!, 0.0001)
    }

    @Test
    fun `sem frases nao inventa porcentagem`() {
        assertNull(StatsCalc.week(emptyList(), listOf("2026-12-14"), "2026-12-14").understoodWithoutHelp)
    }

    @Test
    fun `guarda so os ultimos dias`() {
        var all = emptyList<DayStats>()
        for (d in 1..70) all = StatsCalc.add(all, "2026-01-%02d".format(d % 28 + 1) + "-$d", seconds = 1)
        assertEquals(60, all.size)
    }
}
