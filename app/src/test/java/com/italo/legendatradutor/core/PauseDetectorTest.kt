package com.italo.legendatradutor.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PauseDetectorTest {

    @Test
    fun `voce pausou - abre a traducao`() {
        val d = PauseDetector()
        d.onState(PauseDetector.STATE_PLAYING, 0)
        assertTrue(d.onState(PauseDetector.STATE_PAUSED, 1000))
    }

    @Test
    fun `o app pausou - nao abre de novo`() {
        val d = PauseDetector()
        d.onState(PauseDetector.STATE_PLAYING, 0)
        d.markOwnPause(1000)
        assertFalse(d.onState(PauseDetector.STATE_PAUSED, 1100))
        d.onState(PauseDetector.STATE_PLAYING, 5000)
        assertTrue(d.onState(PauseDetector.STATE_PAUSED, 9000))
    }

    @Test
    fun `cada player tem seu proprio estado`() {
        val d = PauseDetector()
        d.onState(PauseDetector.STATE_PLAYING, 0, "youtube")
        d.onState(PauseDetector.STATE_PAUSED, 10, "spotify")   // spotify já estava parado
        assertTrue(d.onState(PauseDetector.STATE_PAUSED, 20, "youtube"))
    }

    @Test
    fun `pausado repetido ou vindo de parado nao conta`() {
        val d = PauseDetector()
        assertFalse(d.onState(PauseDetector.STATE_PAUSED, 0))
        d.onState(PauseDetector.STATE_PLAYING, 10)
        assertTrue(d.onState(PauseDetector.STATE_PAUSED, 20))
        assertFalse(d.onState(PauseDetector.STATE_PAUSED, 30))
    }
}
