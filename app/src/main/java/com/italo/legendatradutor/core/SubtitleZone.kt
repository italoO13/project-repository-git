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

    private val timestampAnywhere = Regex("""\d{1,2}:\d{2}(:\d{2})?(\s*/\s*\d{1,2}:\d{2}(:\d{2})?)?""")
    /** Relógio mal lido pelo OCR ("O-51", "0.51 / 17.42"): começo da linha com dígitos e separador. */
    private val garbledTimestampStart = Regex("""^[0-9Oo]{1,2}\s?[:\-.]\s?[0-9Oo]{2}(\s*/\s*[0-9Oo]{1,2}\s?[:\-.]\s?[0-9Oo]{2})?\s+""")
    private val letters = Regex("""[A-Za-z]""")
    /** Botões/selos do player que não são legenda. */
    private val uiBadges = setOf("cc", "hd", "4k", "8k", "ad", "on", "off", "live", "auto", "skip", "1x", "2x")

    /** Tira o relógio do player ("1:32 / 17:42") do texto da linha. */
    fun stripTimestamps(text: String): String =
        garbledTimestampStart.replace(timestampAnywhere.replace(text, " ").trim(), "").replace(Regex("\\s+"), " ").trim()

    /** true se a linha parece botão ou selo do player, e não legenda. */
    fun looksLikeUi(text: String): Boolean {
        val t = text.trim()
        if (letters.findAll(t).count() < 2) return true
        val words = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size == 1 && t.lowercase().trim('.', '!', '?') in uiBadges) return true
        // Pílula de capítulo/menu do player ("The year of experiments ›").
        // O OCR costuma ler a setinha como ">" comum.
        if (t.endsWith("›") || t.endsWith("»") || t.endsWith(">") || t.startsWith("‹") || t.startsWith("<")) return true
        return false
    }

    /**
     * Escolhe, entre todas as linhas lidas na tela, as que parecem legenda:
     * - o centro da linha está dentro da zona;
     * - não é relógio do player nem botão (CC, HD...); o relógio é tirado do texto;
     * - fica perto do meio da largura (legendas são centralizadas; menus e botões ficam nas bordas).
     * Linhas vizinhas viram um grupo (legenda de duas linhas). Entre os grupos:
     * - com [captionScore] (aparência de legenda: texto claro em caixa escura), fica o de maior nota;
     * - sem ele, fica o mais baixo da zona.
     */
    fun select(
        lines: List<OcrLine>,
        screenWidth: Int,
        screenHeight: Int,
        zone: SubtitleZone,
        captionScore: ((OcrLine) -> Double)? = null,
    ): List<OcrLine> {
        val zoneTop = zone.start * screenHeight
        val zoneBottom = zone.end * screenHeight
        val candidates = lines.mapNotNull { line ->
            val text = stripTimestamps(line.text)
            if (text.isEmpty() || looksLikeUi(text)) return@mapNotNull null
            // Menus do app em português ("Idioma e legendas", "Velocidade"...) não são a legenda em inglês.
            if (!LanguageGuess.probablyEnglish(text)) return@mapNotNull null
            if (line.centerY.toFloat() !in zoneTop..zoneBottom) return@mapNotNull null
            if (!crossesCenter(line, screenWidth)) return@mapNotNull null
            line.copy(text = text)
        }.sortedBy { it.top }.let { list ->
            // Com a nota visual, descarta o que claramente não tem cara de legenda antes de agrupar
            // (ex.: a linha "1:32 / 17:42 capítulo" logo abaixo da legenda quando o vídeo está pausado).
            if (captionScore == null || list.size < 2) list
            else {
                val scores = list.associateWith(captionScore)
                val best = scores.values.max()
                list.filter { scores.getValue(it) >= best - 0.25 }
            }
        }
        if (candidates.isEmpty()) return emptyList()

        val groups = mutableListOf(mutableListOf(candidates.first()))
        for (line in candidates.drop(1)) {
            val previous = groups.last().last()
            val gap = line.top - previous.bottom
            if (gap <= maxOf(previous.height, line.height) * 1.2) groups.last().add(line)
            else groups.add(mutableListOf(line))
        }
        if (captionScore == null || groups.size == 1) return groups.last()
        // Nota do grupo = média das linhas; empate (diferença pequena) → o mais baixo.
        val scored = groups.mapIndexed { i, g -> Triple(i, g, g.map(captionScore).average()) }
        val best = scored.maxOf { it.third }
        return scored.filter { it.third >= best - 0.05 }.maxBy { it.first }.second
    }

    private fun crossesCenter(line: OcrLine, screenWidth: Int): Boolean {
        val third = screenWidth / 3
        val nearMiddle = kotlin.math.abs(line.centerX - screenWidth / 2) <= screenWidth * 0.25
        return line.right >= third && line.left <= 2 * third && nearMiddle
    }
}

/**
 * "Cara de legenda": legenda de player costuma ser texto claro numa caixa escura e lisa.
 * [luminance] devolve o brilho (0..255) do pixel (x, y) da imagem.
 */
object CaptionLook {

    fun score(line: OcrLine, luminance: (Int, Int) -> Int, imageWidth: Int, imageHeight: Int): Double {
        val left = line.left.coerceIn(0, imageWidth - 1)
        val right = line.right.coerceIn(0, imageWidth - 1)
        val top = line.top.coerceIn(0, imageHeight - 1)
        val bottom = line.bottom.coerceIn(0, imageHeight - 1)
        if (right - left < 4 || bottom - top < 4) return 0.0
        var dark = 0; var bright = 0; var mid = 0; var n = 0
        val stepX = maxOf(1, (right - left) / 40)
        val stepY = maxOf(1, (bottom - top) / 8)
        var y = top
        while (y <= bottom) {
            var x = left
            while (x <= right) {
                val l = luminance(x, y)
                when {
                    l < 70 -> dark++
                    l > 185 -> bright++
                    else -> mid++
                }
                n++
                x += stepX
            }
            y += stepY
        }
        if (n == 0) return 0.0
        val darkF = dark.toDouble() / n
        val brightF = bright.toDouble() / n
        val midF = mid.toDouble() / n
        // Caixa escura (muito escuro), letras claras (alguns claros), pouco "meio-termo" (imagem de vídeo).
        val textOk = if (brightF in 0.04..0.6) 1.0 else 0.4
        return (darkF * 0.8 + (1 - midF) * 0.2) * textOk
    }
}
