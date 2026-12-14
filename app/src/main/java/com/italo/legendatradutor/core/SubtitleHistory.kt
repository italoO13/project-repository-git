package com.italo.legendatradutor.core

/**
 * Memória das últimas frases vistas. Evita repetir a mesma legenda quando o OCR
 * lê a frase várias vezes com pequenas diferenças ("belive" x "believe").
 */
class SubtitleHistory(private val capacity: Int = 10) {

    private val items = ArrayDeque<String>()

    val size: Int get() = items.size

    /** Do mais recente para o mais antigo. */
    fun recent(): List<String> = items.reversed()

    fun latest(): String? = items.lastOrNull()

    /** Devolve true se a frase entrou como nova. */
    fun add(sentence: String): Boolean {
        val text = sentence.trim()
        if (text.isEmpty()) return false
        val last = items.lastOrNull()
        if (last != null && Similarity.isSame(last, text)) {
            // Mesma frase: fica com a versão mais completa (a legenda às vezes aparece aos poucos).
            if (text.length > last.length) {
                items.removeLast()
                items.addLast(text)
            }
            return false
        }
        items.addLast(text)
        while (items.size > capacity) items.removeFirst()
        return true
    }

    fun clear() = items.clear()
}

object Similarity {

    fun normalize(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.replace(Regex("\\s+"), " ").trim()

    /** 1.0 = iguais, 0.0 = totalmente diferentes. */
    fun ratio(a: String, b: String): Double {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() && y.isEmpty()) return 1.0
        val distance = levenshtein(x, y)
        return 1.0 - distance.toDouble() / maxOf(x.length, y.length)
    }

    /** Mesma frase se for quase igual, ou se uma for o começo da outra (legenda aparecendo aos poucos). */
    fun isSame(a: String, b: String): Boolean {
        val x = normalize(a)
        val y = normalize(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (ratio(x, y) >= 0.8) return true
        val (short, long) = if (x.length <= y.length) x to y else y to x
        return short.length >= 8 && long.startsWith(short)
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            val tmp = previous; previous = current; current = tmp
        }
        return previous[b.length]
    }
}
