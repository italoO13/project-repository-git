package com.italo.legendatradutor.core

/** Verificações sobre o quadro capturado. */
object FrameCheck {

    /**
     * Apps com DRM (Netflix, Prime) aparecem pretos na captura.
     * [pixels] = amostra de cores ARGB. Preto = quase tudo com brilho muito baixo.
     */
    fun isMostlyBlack(pixels: IntArray, threshold: Double = 0.97): Boolean {
        if (pixels.isEmpty()) return false
        val dark = pixels.count { p ->
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            r + g + b < 3 * 14
        }
        return dark.toDouble() / pixels.size >= threshold
    }
}
