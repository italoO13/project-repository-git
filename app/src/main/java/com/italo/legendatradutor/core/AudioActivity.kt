package com.italo.legendatradutor.core

/**
 * "Pausou, traduziu" sem permissão especial: observa se há áudio de mídia tocando.
 * Som tocando → parou (e continua parado por [stableMs]) = você pausou.
 * Paradinhas curtas (troca de vídeo, anúncio carregando) são ignoradas pelo tempo de confirmação.
 */
class AudioActivityTracker(private val stableMs: Long = 450) {

    enum class Event { STARTED, PAUSED }

    private var confirmed: Boolean? = null
    private var pending: Boolean? = null
    private var pendingSince = 0L

    /** Informe o estado atual (tocando ou não). Devolve um evento quando a mudança se confirma. */
    fun update(active: Boolean, now: Long): Event? {
        // Primeira leitura: se já está tocando, avisa (senão uma pausa logo em seguida não seria percebida).
        if (confirmed == null) { confirmed = active; return if (active) Event.STARTED else null }
        if (active == confirmed) { pending = null; return null }
        if (pending != active) { pending = active; pendingSince = now; return null }
        if (now - pendingSince < stableMs) return null
        confirmed = active
        pending = null
        return if (active) Event.STARTED else Event.PAUSED
    }
}
