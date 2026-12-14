package com.italo.legendatradutor.core

/** Uma linha de texto lida pelo OCR, com a posição dela na tela (em pixels). */
data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val centerY: Int get() = (top + bottom) / 2
    val centerX: Int get() = (left + right) / 2
    val height: Int get() = bottom - top
}
