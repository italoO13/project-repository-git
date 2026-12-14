package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Casos reais do YouTube pausado (controles na tela), reproduzidos com "imagens" sintéticas. */
class CaptionLookTest {

    private val w = 1080
    private val h = 2400
    private val subtitle = OcrLine("and just willing to do demonic shits.", 225, 565, 935, 620)
    private val chapterRow = OcrLine("1:32 / 17:42 The year of experiments", 40, 660, 790, 720)

    /** Legenda = caixa preta com letras brancas; resto = vídeo (tons médios variados). */
    private val lum: (Int, Int) -> Int = { x, y ->
        when {
            y in 565..620 && x in 225..935 -> if ((x / 7 + y / 5) % 5 == 0) 245 else 15
            y in 660..720 && x in 290..790 -> if ((x / 7 + y / 5) % 5 == 0) 240 else 110   // pílula cinza do capítulo
            else -> 90 + ((x * 31 + y * 17) % 80)
        }
    }

    private fun score(l: OcrLine) = CaptionLook.score(l, lum, w, h)

    @Test
    fun `legenda tem nota maior que a linha do tempo e capitulo`() {
        assertTrue(score(subtitle) > score(chapterRow) + 0.2)
    }

    @Test
    fun `youtube pausado em pe - escolhe a legenda e nao o capitulo`() {
        val zone = SubtitleZone.portraitFor(w, h)
        val picked = SubtitleSelector.select(listOf(subtitle, chapterRow), w, h, zone) { score(it) }
        assertEquals(listOf(subtitle.text), picked.map { it.text })
    }

    @Test
    fun `tira o relogio do texto`() {
        assertEquals("The year of experiments", SubtitleSelector.stripTimestamps("0:59 / 17:42 The year of experiments"))
        assertEquals("Hello", SubtitleSelector.stripTimestamps("Hello 1:02:33"))
        assertEquals("The year of experiments", SubtitleSelector.stripTimestamps("O-51 / 17.42 The year of experiments"))
        assertEquals("I was there at 10 am", SubtitleSelector.stripTimestamps("I was there at 10 am"))
    }

    @Test
    fun `botoes do player nao sao legenda`() {
        assertTrue(SubtitleSelector.looksLikeUi("CC"))
        assertTrue(SubtitleSelector.looksLikeUi("HD"))
        assertTrue(!SubtitleSelector.looksLikeUi("Yeah."))
        assertTrue(SubtitleSelector.looksLikeUi("The year of experiments  ›"))
        val lines = listOf(OcrLine("CC", 1000, 800, 1100, 850))
        assertTrue(SubtitleSelector.select(lines, 2400, 1080, SubtitleZone.DEFAULT_LANDSCAPE).isEmpty())
    }

    @Test
    fun `deitado com controles - legenda no meio e capitulo embaixo`() {
        val lw = 2400; val lh = 1080
        val sub = OcrLine("It's making me much more manic", 920, 700, 1660, 760)
        val chap = OcrLine("1:30 / 17:42 The year of experiments", 200, 820, 900, 880)
        val l: (Int, Int) -> Int = { x, y ->
            when {
                y in 700..760 && x in 920..1660 -> if ((x / 7 + y / 5) % 5 == 0) 245 else 15
                else -> 90 + ((x * 31 + y * 17) % 80)
            }
        }
        val picked = SubtitleSelector.select(listOf(sub, chap), lw, lh, SubtitleZone.DEFAULT_LANDSCAPE) { CaptionLook.score(it, l, lw, lh) }
        assertEquals(listOf(sub.text), picked.map { it.text })
    }

    @Test
    fun `menus da netflix em portugues nao sao legenda`() {
        assertTrue(!LanguageGuess.probablyEnglish("Idioma e legendas O Velocidade Episódios"))
        assertTrue(!LanguageGuess.probablyEnglish("Próximo episódio"))
        assertTrue(LanguageGuess.probablyEnglish("We should catch up sometime next week."))
        assertTrue(LanguageGuess.probablyEnglish("Hang in there"))
        assertTrue(LanguageGuess.probablyEnglish("Jonas, wait!"))
        val w = 2400; val h = 1080
        val menu = OcrLine("Idioma e legendas   Velocidade   Episódios", 700, 900, 1700, 960)
        val sub = OcrLine("Where are you going?", 900, 780, 1500, 840)
        assertEquals(listOf("Where are you going?"), SubtitleSelector.select(listOf(sub, menu), w, h, SubtitleZone.DEFAULT_LANDSCAPE).map { it.text })
        assertTrue(SubtitleSelector.select(listOf(menu), w, h, SubtitleZone.DEFAULT_LANDSCAPE).isEmpty())
    }

    @Test
    fun pilulaDeCapituloComSetaComumNaoEhLegenda() {
        // Caso real do emulador: legenda em 374 e pílula "0:27 /17:42 The year of experiments >" em 446.
        val w = 720; val h = 1600
        val sub = OcrLine("She figured out the answer on her own.", 120, 360, 600, 388)
        val pill = OcrLine("0:27 /17:42 The year of experiments >", 100, 432, 620, 460)
        val zone = SubtitleZone.portraitFor(w, h)
        assertTrue(SubtitleSelector.looksLikeUi("The year of experiments >"))
        assertEquals(listOf("She figured out the answer on her own."), SubtitleSelector.select(listOf(sub, pill), w, h, zone).map { it.text })
    }
}
