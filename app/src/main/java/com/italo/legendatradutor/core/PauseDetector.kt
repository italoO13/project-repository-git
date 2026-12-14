package com.italo.legendatradutor.core

/**
 * "Pausou, traduziu": percebe quando VOCÊ pausou o vídeo (tela ou fone)
 * e ignora as pausas que o próprio app mandou.
 * Estados seguem os números do Android: 2 = pausado, 3 = tocando.
 */
class PauseDetector(private val ignoreWindowMs: Long = 2500) {

    companion object {
        const val STATE_PAUSED = 2
        const val STATE_PLAYING = 3
    }

    private var lastState: Int? = null
    private var ownPauseUntil = 0L

    /** Chame logo antes de o app pausar o vídeo. */
    fun markOwnPause(now: Long) { ownPauseUntil = now + ignoreWindowMs }

    /** Devolve true se deve abrir a tradução sozinho. */
    fun onState(state: Int, now: Long): Boolean {
        val previous = lastState
        lastState = state
        if (previous != STATE_PLAYING || state != STATE_PAUSED) return false
        if (now <= ownPauseUntil) return false
        return true
    }

    fun reset() { lastState = null }
}
