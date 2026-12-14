package com.italo.legendatradutor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.italo.legendatradutor.core.OcrLine
import com.italo.legendatradutor.core.SubtitleZone
import java.io.File

fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

fun roundedBackground(color: Int, radius: Float): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = radius }

fun Context.label(text: String, sizeSp: Float = 15f, color: Int = Color.WHITE): TextView =
    TextView(this).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }

fun Context.smallButton(text: String, onClick: (View) -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        background = roundedBackground(Color.parseColor("#33415C"), dp(18).toFloat())
        minHeight = 0
        minimumHeight = 0
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener(onClick)
    }

object CommonWords {
    @Volatile private var cache: List<String>? = null

    /** Da mais comum para a menos comum. */
    fun get(context: Context): List<String> = cache ?: synchronized(this) {
        cache ?: context.assets.open("common_words.txt").bufferedReader().readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }.also { cache = it }
    }
}

/** Guarda a última captura com as áreas marcadas, para a tela de diagnóstico. */
object Diagnostics {

    fun imageFile(context: Context) = File(context.filesDir, "diagnostico.jpg")
    fun accessibilityFile(context: Context) = File(context.filesDir, "diagnostico_acessibilidade.txt")

    fun saveAccessibility(context: Context, packages: Set<String>, lines: List<OcrLine>, captions: List<String>, chosen: String?) {
        try {
            accessibilityFile(context).writeText(buildString {
                append("Leitura pela acessibilidade (plano B para Netflix e apps protegidos)\n")
                append("Apps na tela: ${packages.joinToString()}\n")
                append("Frase escolhida: ${chosen ?: "(nenhuma)"}\n")
                append("Legenda instantânea do sistema: ${captions.joinToString(" / ").ifEmpty { "(nenhuma)" }}\n\n")
                append("Textos encontrados:\n")
                lines.take(80).forEach { append("· ").append(it.text).append("  [y=${it.top}..${it.bottom}]\n") }
            })
        } catch (_: Throwable) {}
    }
    fun textFile(context: Context) = File(context.filesDir, "diagnostico.txt")

    fun save(context: Context, bitmap: Bitmap, zone: SubtitleZone, all: List<OcrLine>, selected: List<OcrLine>, sentence: String) {
        Thread {
            try {
                val scale = 720f / maxOf(bitmap.width, bitmap.height).coerceAtLeast(720)
                val w = (bitmap.width * scale).toInt()
                val h = (bitmap.height * scale).toInt()
                val out = Bitmap.createScaledBitmap(bitmap, w, h, true)
                val canvas = Canvas(out)
                val zonePaint = Paint().apply { color = Color.argb(60, 255, 220, 0); style = Paint.Style.FILL }
                canvas.drawRect(0f, zone.start * h, w.toFloat(), zone.end * h, zonePaint)
                val stroke = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 3f }
                for (line in all) {
                    stroke.color = if (line in selected) Color.GREEN else Color.RED
                    canvas.drawRect(RectF(line.left * scale, line.top * scale, line.right * scale, line.bottom * scale), stroke)
                }
                imageFile(context).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                textFile(context).writeText(buildString {
                    append("Tela: ${bitmap.width}x${bitmap.height}\n")
                    append("Zona da legenda: ${(zone.start * 100).toInt()}% a ${(zone.end * 100).toInt()}% da altura\n\n")
                    append("Frase escolhida:\n${sentence.ifEmpty { "(nenhuma)" }}\n\n")
                    append("Tudo que o OCR leu (verde = escolhido):\n")
                    all.forEach { append(if (it in selected) "✔ " else "· ").append(it.text).append("  [y=${it.top}..${it.bottom}]\n") }
                })
            } catch (_: Throwable) {
            }
        }.start()
    }
}
