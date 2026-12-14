package com.italo.legendatradutor.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameCheckTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    @Test fun `tela preta de DRM`() = assertTrue(FrameCheck.isMostlyBlack(IntArray(1000) { black }))
    @Test fun `video escuro com legenda nao e DRM`() = assertFalse(FrameCheck.isMostlyBlack(IntArray(1000) { if (it % 10 == 0) white else black }))
    @Test fun `vazio nao conta`() = assertFalse(FrameCheck.isMostlyBlack(IntArray(0)))
}
