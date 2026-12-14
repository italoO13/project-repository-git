package com.italo.legendatradutor.core

data class SeenSentence(val at: Long, val text: String)

/**
 * Registro das frases que passaram pela tela, para o "O que eu assisti" e as "3 perguntas".
 * Uma sessão termina quando fica mais de [gapMs] sem frases novas.
 */
object SessionLog {

    const val DEFAULT_GAP_MS = 30L * 60 * 1000

    fun encode(all: List<SeenSentence>): String =
        all.joinToString("\n") { "${it.at}\t${it.text.replace("\t", " ").replace("\n", " ")}" }

    fun decode(text: String): List<SeenSentence> = text.lines().mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) null else line.substring(0, tab).toLongOrNull()?.let { SeenSentence(it, line.substring(tab + 1)) }
    }

    fun append(all: List<SeenSentence>, item: SeenSentence, keep: Int = 400): List<SeenSentence> = (all + item).takeLast(keep)

    /** Frases da sessão mais recente (do fim para trás até achar um intervalo grande). */
    fun lastSession(all: List<SeenSentence>, gapMs: Long = DEFAULT_GAP_MS): List<SeenSentence> {
        if (all.isEmpty()) return emptyList()
        var start = all.lastIndex
        while (start > 0 && all[start].at - all[start - 1].at <= gapMs) start--
        return all.subList(start, all.size)
    }

    /** Texto para mandar à IA: no máximo [maxChars] (pega o final, que é o mais recente). */
    fun transcript(session: List<SeenSentence>, maxChars: Int = 2500): String {
        val sb = StringBuilder()
        for (s in session.asReversed()) {
            if (sb.length + s.text.length + 1 > maxChars) break
            sb.insert(0, s.text + "\n")
        }
        return sb.toString().trim()
    }
}
