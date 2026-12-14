package com.italo.legendatradutor

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.italo.legendatradutor.core.CaptionLook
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
        // Sempre responde uma vez: sucesso, falha OU tarefa cancelada (sem isso a leitura contínua travava).
        var answered = false
        fun answer(r: Reading?) { if (!answered) { answered = true; onResult(r) } }
        val task = try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
        } catch (e: Exception) {
            answer(null); return
        }
        task.addOnCompleteListener { t ->
            if (!t.isSuccessful || t.isCanceled) { answer(null); return@addOnCompleteListener }
            val reading = try {
                val text = t.result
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
                Reading(bitmap.width, bitmap.height, lines, blocks.sortedBy { it.rect.top })
            } catch (e: Exception) { null }
            answer(reading)
        }
    }

    fun close() = recognizer.close()

    companion object {
        /** Do que o OCR leu, separa a legenda (ignorando as janelas do próprio app). */
        fun subtitle(reading: Reading, zone: SubtitleZone, ownWindows: List<IntRect>, image: Bitmap? = null): SubtitleResult {
            val usable = OverlayMath.excludeOwnWindows(reading.lines, ownWindows)
            // Com a imagem, usa a "cara de legenda" (texto claro em caixa escura) para escolher.
            val scorer: ((OcrLine) -> Double)? = image?.let { bmp ->
                val lum = { x: Int, y: Int ->
                    val c = bmp.getPixel(x.coerceIn(0, bmp.width - 1), y.coerceIn(0, bmp.height - 1))
                    (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
                }
                { line: OcrLine -> CaptionLook.score(line, lum, bmp.width, bmp.height) }
            }
            val selected = SubtitleSelector.select(usable, reading.width, reading.height, zone, scorer)
            return SubtitleResult(TextCleaner.clean(selected.map { it.text }), selected, usable)
        }

        fun screenBlocks(reading: Reading, ownWindows: List<IntRect>): List<String> =
            reading.blocks.filterNot { b -> ownWindows.any { it.contains((b.rect.left + b.rect.right) / 2, (b.rect.top + b.rect.bottom) / 2) } }
                .map { it.text }
                .distinct()
    }
}
