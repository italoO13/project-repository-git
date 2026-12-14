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

class AudioActivityTrackerTest {

    @Test
    fun `som parou e continuou parado - pausou`() {
        val t = AudioActivityTracker(stableMs = 400)
        org.junit.Assert.assertEquals(AudioActivityTracker.Event.STARTED, t.update(true, 0)) // já começa tocando
        org.junit.Assert.assertNull(t.update(false, 100))
        org.junit.Assert.assertNull(t.update(false, 300))
        org.junit.Assert.assertEquals(AudioActivityTracker.Event.PAUSED, t.update(false, 600))
        org.junit.Assert.assertNull(t.update(false, 900))
    }

    @Test
    fun `paradinha curta nao conta`() {
        val t = AudioActivityTracker(stableMs = 400)
        t.update(true, 0)
        t.update(false, 100)
        org.junit.Assert.assertNull(t.update(true, 250))
        org.junit.Assert.assertNull(t.update(true, 900))
    }

    @Test
    fun `voltou a tocar`() {
        val t = AudioActivityTracker(stableMs = 400)
        t.update(false, 0)
        t.update(true, 100)
        org.junit.Assert.assertEquals(AudioActivityTracker.Event.STARTED, t.update(true, 600))
    }
}
