package com.italo.legendatradutor.core

/**
 * Faixa vertical da tela onde a legenda costuma aparecer, em frações da altura (0.0 = topo, 1.0 = base).
 * Em pé (retrato) o vídeo do YouTube fica no alto; deitado (paisagem) a legenda fica embaixo.
 */
data class SubtitleZone(val start: Float, val end: Float) {
    init {
        require(start in 0f..1f && end in 0f..1f && start < end) { "zona inválida: $start..$end" }
    }

    companion object {
        val DEFAULT_PORTRAIT = SubtitleZone(0.03f, 0.30f)
        val DEFAULT_LANDSCAPE = SubtitleZone(0.55f, 0.98f)

        /**
         * Em pé, o vídeo do YouTube ocupa o topo com altura = largura × 9/16 (logo abaixo da barra de status).
         * A zona vai até o fim do vídeo, para não pegar o título que fica logo embaixo dele.
         */
        fun portraitFor(width: Int, height: Int): SubtitleZone {
            if (width <= 0 || height <= 0 || width >= height) return DEFAULT_PORTRAIT
            val end = ((width * 9f / 16f) + height * 0.035f) / height
            return SubtitleZone(0.02f, end.coerceIn(0.15f, 0.6f))
        }
    }
}

object SubtitleSelector {

    private val timestamp = Regex("""^\d{1,2}:\d{2}(:\d{2})?(\s*/\s*\d{1,2}:\d{2}(:\d{2})?)?$""")
    private val letters = Regex("""[A-Za-z]""")

    /**
     * Escolhe, entre todas as linhas lidas na tela, as que parecem legenda:
     * - o centro da linha está dentro da zona;
     * - tem pelo menos 2 letras e não é um relógio do player (ex.: "1:23 / 4:56");
     * - fica no terço central da largura (legendas são centralizadas; menus e botões ficam nas bordas).
     * Se sobrarem vários grupos, fica com o grupo mais baixo da zona (a legenda costuma ficar embaixo do vídeo).
     */
    fun select(lines: List<OcrLine>, screenWidth: Int, screenHeight: Int, zone: SubtitleZone): List<OcrLine> {
        val zoneTop = zone.start * screenHeight
        val zoneBottom = zone.end * screenHeight
        val candidates = lines.filter { line ->
            val text = line.text.trim()
            line.centerY.toFloat() in zoneTop..zoneBottom &&
                letters.findAll(text).count() >= 2 &&
                !timestamp.matches(text) &&
                crossesCenter(line, screenWidth)
        }.sortedBy { it.top }
        if (candidates.isEmpty()) return emptyList()

        // Agrupa linhas vizinhas (legenda de duas linhas) e devolve o último grupo.
        val groups = mutableListOf(mutableListOf(candidates.first()))
        for (line in candidates.drop(1)) {
            val previous = groups.last().last()
            val gap = line.top - previous.bottom
            if (gap <= maxOf(previous.height, line.height) * 1.2) {
                groups.last().add(line)
            } else {
                groups.add(mutableListOf(line))
            }
        }
        return groups.last()
    }

    private fun crossesCenter(line: OcrLine, screenWidth: Int): Boolean {
        val third = screenWidth / 3
        // A linha precisa encostar no terço central e ter o centro perto do meio da tela.
        val nearMiddle = kotlin.math.abs(line.centerX - screenWidth / 2) <= screenWidth * 0.25
        return line.right >= third && line.left <= 2 * third && nearMiddle
    }
}
