package com.italo.legendatradutor.core

data class DemoLine(val text: String, val startMs: Long, val endMs: Long)

/** Roteiro do "vídeo falso" do modo demo: frases com hora de início e fim. */
object DemoScript {

    private val sentences = listOf(
        "I didn't think it would work, but I kept going.",
        "Hang in there, it's going to get easier.",
        "We should catch up sometime next week.",
        "I'm running late, can you cover for me?",
        "That movie was way better than I expected.",
        "Don't give up just because it's hard.",
        "She figured out the answer on her own.",
        "Let's call it a day, we're exhausted.",
        "I've been meaning to tell you something.",
        "It's not a big deal, don't worry about it.",
        "He was struggling, but he never complained.",
        "Could you speak a little slower, please?",
        "Actually, I was just pretending to be calm.",
    )

    const val LINE_MS = 3500L
    const val GAP_MS = 700L

    val lines: List<DemoLine> = sentences.mapIndexed { i, text ->
        val start = i * (LINE_MS + GAP_MS) + 1000
        DemoLine(text, start, start + LINE_MS)
    }

    val durationMs: Long = lines.last().endMs + 1500

    /** Legenda visível no instante [positionMs] (o vídeo repete em loop). */
    fun subtitleAt(positionMs: Long): String? {
        val pos = ((positionMs % durationMs) + durationMs) % durationMs
        return lines.firstOrNull { pos in it.startMs until it.endMs }?.text
    }
}
