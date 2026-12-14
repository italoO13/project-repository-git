package com.italo.legendatradutor.core

data class VocabEntry(
    val word: String,
    val meaning: String,
    val sentence: String,
    val sentenceTranslation: String,
    val savedAt: Long,
    /** Caixa da revisão espaçada (0 = nova). */
    val box: Int = 0,
    /** Quando revisar de novo (epoch ms). 0 = já. */
    val nextReview: Long = 0,
    /** Quantas vezes você consultou essa palavra. 3+ = "palavra teimosa", prioridade. */
    val lookups: Int = 1,
    /** De onde veio (título do vídeo/série ou app). Vazio = desconhecido. */
    val source: String = "",
) {
    val stubborn: Boolean get() = lookups >= 3
}

/**
 * Salva o vocabulário em texto separado por TAB, uma palavra por linha.
 * Aceita o formato antigo (5 colunas) e o novo (8 colunas).
 */
object VocabCodec {

    fun encode(entry: VocabEntry): String = listOf(
        entry.word, entry.meaning, entry.sentence, entry.sentenceTranslation, entry.savedAt.toString(),
        entry.box.toString(), entry.nextReview.toString(), entry.lookups.toString(), entry.source,
    ).joinToString("\t") { escape(it) }

    fun decode(line: String): VocabEntry? {
        val parts = line.split("\t")
        if (parts.size != 5 && parts.size != 8 && parts.size != 9) return null
        val savedAt = parts[4].toLongOrNull() ?: return null
        val base = VocabEntry(unescape(parts[0]), unescape(parts[1]), unescape(parts[2]), unescape(parts[3]), savedAt)
        if (parts.size == 5) return base
        return base.copy(
            box = parts[5].toIntOrNull() ?: 0,
            nextReview = parts[6].toLongOrNull() ?: 0,
            lookups = parts[7].toIntOrNull() ?: 1,
            source = if (parts.size == 9) unescape(parts[8]) else "",
        )
    }

    /** Agrupa por vídeo/série (mais recente primeiro); sem origem vai para "Outros". */
    fun bySource(entries: List<VocabEntry>): List<Pair<String, List<VocabEntry>>> =
        entries.groupBy { it.source.ifBlank { "Outros" } }
            .map { (k, v) -> k to v.sortedByDescending { it.savedAt } }
            .sortedByDescending { (_, v) -> v.maxOf { it.savedAt } }

    fun encodeAll(entries: List<VocabEntry>): String = entries.joinToString("\n") { encode(it) }

    fun decodeAll(text: String): List<VocabEntry> =
        text.lines().filter { it.isNotBlank() }.mapNotNull { decode(it) }

    private fun escape(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

    private fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    '\\' -> out.append('\\')
                    else -> { out.append(c); out.append(s[i + 1]) }
                }
                i += 2
            } else {
                out.append(c); i++
            }
        }
        return out.toString()
    }
}
