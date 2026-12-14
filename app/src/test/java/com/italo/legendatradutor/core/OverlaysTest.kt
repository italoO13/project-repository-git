package com.italo.legendatradutor.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlaysTest {

    @Test
    fun `nao le o texto das proprias janelas`() {
        val lines = listOf(OcrLine("Hello there", 100, 900, 600, 950), OcrLine("Olá aí", 100, 820, 600, 870))
        val own = listOf(IntRect(0, 800, 1080, 880))
        assertEquals(listOf("Hello there"), OverlayMath.excludeOwnWindows(lines, own).map { it.text })
    }

    @Test
    fun `legenda dupla fica acima, ou abaixo se nao couber`() {
        assertEquals(800 - 60 - 8, OverlayMath.dualY(800, 860, 60, 8, 1080))
        assertEquals(30 + 8, OverlayMath.dualY(10, 30, 60, 8, 1080))
    }

    @Test
    fun `legenda dupla respeita o deslocamento e nao sai da tela`() {
        assertEquals(500 - 200, OverlayMath.dualWithOffset(500, -200, 60, 2400))
        assertEquals(0, OverlayMath.dualWithOffset(100, -500, 60, 2400))
        assertEquals(2400 - 60, OverlayMath.dualWithOffset(2300, 500, 60, 2400))
    }

    @Test
    fun `recorte do quadro quadrado - em pe e deitado`() {
        assertEquals(IntRect(440, 0, 1160, 1600), OverlayMath.letterboxContent(1600, 1600, 1080, 2400))
        assertEquals(IntRect(0, 440, 1600, 1160), OverlayMath.letterboxContent(1600, 1600, 2400, 1080))
        assertEquals(IntRect(0, 0, 1600, 1600), OverlayMath.letterboxContent(1600, 1600, 0, 0))
    }

    @Test
    fun `botao gruda na borda mais proxima`() {
        assertEquals(8, OverlayMath.snapX(100, 120, 1080, 8))
        assertEquals(1080 - 120 - 8, OverlayMath.snapX(700, 120, 1080, 8))
    }

    @Test
    fun `mostra botao so nos apps da lista quando automatico`() {
        assertEquals(true, AppMatcher.shouldShow("com.google.android.youtube", true, AppMatcher.DEFAULT_APPS))
        assertEquals(false, AppMatcher.shouldShow("com.whatsapp", true, AppMatcher.DEFAULT_APPS))
        assertNull(AppMatcher.shouldShow("com.android.systemui", true, AppMatcher.DEFAULT_APPS))
        assertEquals(true, AppMatcher.shouldShow("com.whatsapp", false, AppMatcher.DEFAULT_APPS))
    }
}
