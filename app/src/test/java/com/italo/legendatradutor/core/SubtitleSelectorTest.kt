package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Capturas simuladas": cada teste descreve o que o OCR leria numa tela real
 * e confere se o app pega só a legenda.
 */
class SubtitleSelectorTest {

    private fun line(text: String, left: Int, top: Int, right: Int, bottom: Int) = OcrLine(text, left, top, right, bottom)

    @Test
    fun `youtube deitado - pega a legenda de duas linhas e ignora o relogio`() {
        val w = 2400; val h = 1080
        val lines = listOf(
            line("How I Learned English in 6 Months", 80, 40, 900, 90),   // título no topo
            line("I didn't think it would work,", 820, 840, 1580, 900),
            line("but I kept going every day", 860, 910, 1540, 970),
            line("3:12 / 10:45", 80, 1000, 330, 1040),                     // relógio do player
        )
        val selected = SubtitleSelector.select(lines, w, h, SubtitleZone.DEFAULT_LANDSCAPE)
        assertEquals(listOf("I didn't think it would work,", "but I kept going every day"), selected.map { it.text })
    }

    @Test
    fun `youtube em pe - pega a legenda dentro do video e ignora titulo e comentarios`() {
        val w = 1080; val h = 2400
        val lines = listOf(
            line("You have to be patient with yourself", 160, 520, 920, 570), // legenda no vídeo
            line("How I Learned English in 6 Months", 40, 700, 1000, 760),    // título abaixo do vídeo (fora da zona? 0.29 está dentro)
            line("1.2M views 2 years ago", 40, 770, 500, 810),
            line("Great video! This helped me a lot", 120, 1500, 1000, 1550), // comentário (fora da zona)
        )
        val selected = SubtitleSelector.select(lines, w, h, SubtitleZone(0.08f, 0.26f))
        assertEquals(listOf("You have to be patient with yourself"), selected.map { it.text })
    }

    @Test
    fun `zona em pe calculada pelo formato da tela exclui o titulo abaixo do video`() {
        val w = 1080; val h = 2400
        val zone = SubtitleZone.portraitFor(w, h)
        val lines = listOf(
            line("I never thought I'd say this", 200, 560, 880, 610),          // legenda perto do fim do vídeo (~0,24)
            line("How I Learned English in 6 Months", 40, 700, 1000, 760),    // título logo abaixo (~0,30)
        )
        assertEquals(listOf("I never thought I'd say this"), SubtitleSelector.select(lines, w, h, zone).map { it.text })
    }

    @Test
    fun `zona em pe tambem funciona em tela 16 por 9`() {
        val zone = SubtitleZone.portraitFor(1080, 1920)
        assertTrue(0.31f * 1920 < zone.end * 1920)   // legenda do demo
        assertTrue(0.385f * 1920 > zone.end * 1920)  // título do demo
    }

    @Test
    fun `ignora botoes nas bordas da tela`() {
        val w = 2400; val h = 1080
        val lines = listOf(
            line("Skip Ad", 2150, 800, 2350, 850),
            line("Subscribe", 40, 850, 260, 900),
            line("We need to talk.", 950, 900, 1450, 960),
        )
        val selected = SubtitleSelector.select(lines, w, h, SubtitleZone.DEFAULT_LANDSCAPE)
        assertEquals(listOf("We need to talk."), selected.map { it.text })
    }

    @Test
    fun `sem legenda devolve lista vazia`() {
        val lines = listOf(OcrLine("12:30", 1000, 900, 1100, 950))
        assertTrue(SubtitleSelector.select(lines, 2400, 1080, SubtitleZone.DEFAULT_LANDSCAPE).isEmpty())
    }

    @Test
    fun `dois blocos separados - fica com o mais baixo`() {
        val w = 2400; val h = 1080
        val lines = listOf(
            line("Breaking News", 1000, 620, 1400, 670),
            line("Where are you going?", 900, 900, 1500, 960),
        )
        val selected = SubtitleSelector.select(lines, w, h, SubtitleZone.DEFAULT_LANDSCAPE)
        assertEquals(listOf("Where are you going?"), selected.map { it.text })
    }
}
