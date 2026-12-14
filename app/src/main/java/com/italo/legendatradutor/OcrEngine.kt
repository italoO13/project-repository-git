package com.italo.legendatradutor

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.italo.legendatradutor.core.IntRect
import com.italo.legendatradutor.core.OcrLine
import com.italo.legendatradutor.core.OverlayMath
import com.italo.legendatradutor.core.SubtitleSelector
import com.italo.legendatradutor.core.SubtitleZone
import com.italo.legendatradutor.core.TextCleaner

/** OCR no próprio celular (ML Kit, modelo embutido no APK). */
class OcrEngine {

    data class Block(val text: String, val rect: IntRect)

    data class Reading(
        val width: Int,
        val height: Int,
        val lines: List<OcrLine>,
        val blocks: List<Block>,
    )

    data class SubtitleResult(val sentence: String, val selected: List<OcrLine>, val usable: List<OcrLine>)

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Callback na thread principal; null se o OCR falhar. */
    fun read(bitmap: Bitmap, onResult: (Reading?) -> Unit) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                val lines = mutableListOf<OcrLine>()
                val blocks = mutableListOf<Block>()
                for (block in text.textBlocks) {
                    val blockLines = block.lines.mapNotNull { l ->
                        l.boundingBox?.let { r -> OcrLine(l.text, r.left, r.top, r.right, r.bottom) }
                    }
                    lines += blockLines
                    val r = block.boundingBox
                    val cleaned = TextCleaner.clean(blockLines.map { it.text })
                    if (r != null && cleaned.count { it.isLetter() } >= 3) {
                        blocks += Block(cleaned, IntRect(r.left, r.top, r.right, r.bottom))
                    }
                }
                onResult(Reading(bitmap.width, bitmap.height, lines, blocks.sortedBy { it.rect.top }))
            }
            .addOnFailureListener { onResult(null) }
    }

    fun close() = recognizer.close()

    companion object {
        /** Do que o OCR leu, separa a legenda (ignorando as janelas do próprio app). */
        fun subtitle(reading: Reading, zone: SubtitleZone, ownWindows: List<IntRect>): SubtitleResult {
            val usable = OverlayMath.excludeOwnWindows(reading.lines, ownWindows)
            val selected = SubtitleSelector.select(usable, reading.width, reading.height, zone)
            return SubtitleResult(TextCleaner.clean(selected.map { it.text }), selected, usable)
        }

        fun screenBlocks(reading: Reading, ownWindows: List<IntRect>): List<String> =
            reading.blocks.filterNot { b -> ownWindows.any { it.contains((b.rect.left + b.rect.right) / 2, (b.rect.top + b.rect.bottom) / 2) } }
                .map { it.text }
                .distinct()
    }
}
